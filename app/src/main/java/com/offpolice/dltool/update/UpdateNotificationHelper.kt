package com.offpolice.dltool.update

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.offpolice.dltool.MainActivity
import com.offpolice.dltool.R
import com.offpolice.dltool.notifications.DownloadNotificationActionReceiver
import com.offpolice.dltool.notifications.NotificationChannels

object UpdateNotificationHelper {

    const val CHANNEL_ID = NotificationChannels.CHANNEL_APP_UPDATES
    const val NOTIFICATION_ID = 2001
    const val EXTRA_OPEN_APP_UPDATE = "extra_open_app_update"

    private const val PREFS_NAME = NotificationChannels.PREFS_NAME
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_app_version"
    private const val KEY_JOB_CONFIG_VERSION = "update_job_config_version"
    private const val CURRENT_JOB_CONFIG_VERSION = 2

    private const val PERIODIC_JOB_ID = 4102
    private const val ONE_OFF_JOB_ID = 4103
    private const val DISMISS_REQUEST_CODE = 2099
    private const val ACTION_UPDATE_REQUEST_CODE = 2098
    private const val PERIODIC_INTERVAL_MS = 30L * 60L * 1000L
    private const val PERIODIC_FLEX_MS = 10L * 60L * 1000L

    fun ensureNotificationChannel(context: Context) {
        NotificationChannels.ensureAllChannels(context)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return NotificationChannels.hasNotificationPermission(context)
    }

    fun clearStaleNotifiedVersionIfUpdated(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastNotified = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null) ?: return
        val currentVersion = GitHubUpdateManager.getCurrentVersionName(context)
        if (GitHubUpdateManager.compareVersions(lastNotified, currentVersion) <= 0) {
            prefs.edit().remove(KEY_LAST_NOTIFIED_VERSION).apply()
            cancelUpdateNotification(context)
        }
    }

    fun cancelUpdateNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    fun buildUpdateSummary(info: AppUpdateInfo): String {
        val latestVersion = GitHubUpdateManager.normalizeVersion(info.latestVersion)
        val currentVersion = GitHubUpdateManager.normalizeVersion(info.currentVersion)
        val sizePart = if (info.apkSizeBytes > 0L) " • ${GitHubUpdateManager.formatMb(info.apkSizeBytes)}" else ""
        val header = "Версия v$latestVersion (установлена v$currentVersion)$sizePart"

        val cleanedNotes = GitHubUpdateManager.sanitizeReleaseNotes(info.releaseNotes)
        if (cleanedNotes.isBlank()) {
            return "$header\nНажмите, чтобы открыть окно обновления."
        }
        val previewLines = cleanedNotes
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(3)
            .joinToString("\n")
            .take(220)

        return if (previewLines.isNotBlank()) "$header\n$previewLines" else header
    }

    fun notifyIfNewVersion(
        context: Context,
        info: AppUpdateInfo,
        force: Boolean = false
    ) {
        if (!info.hasUpdate) return
        if (!hasNotificationPermission(context)) return
        if (NotificationChannels.isChannelBlocked(context, CHANNEL_ID)) return

        val latestVersion = GitHubUpdateManager.normalizeVersion(info.latestVersion)
        val currentVersion = GitHubUpdateManager.getCurrentVersionName(context)
        if (GitHubUpdateManager.compareVersions(latestVersion, currentVersion) <= 0) {
            clearStaleNotifiedVersionIfUpdated(context)
            return
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastNotified = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
        if (!force && lastNotified == latestVersion) {
            return
        }

        ensureNotificationChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_APP_UPDATE, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val updateActionPendingIntent = PendingIntent.getActivity(
            context,
            ACTION_UPDATE_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissIntent = Intent(context, DownloadNotificationActionReceiver::class.java).apply {
            action = DownloadNotificationActionReceiver.ACTION_DISMISS_UPDATE
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            DISMISS_REQUEST_CODE,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val summary = buildUpdateSummary(info)
        val sizePart = if (info.apkSizeBytes > 0L) " • ${GitHubUpdateManager.formatMb(info.apkSizeBytes)}" else ""

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_update)
            .setColor(NotificationChannels.BRAND_ACCENT_COLOR)
            .setContentTitle("Доступно обновление DL-TOOL")
            .setContentText("Версия v$latestVersion$sizePart готова к установке")
            .setSubText("v$latestVersion")
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Обновить", updateActionPendingIntent)
            .addAction(0, "Позже", dismissPendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_LAST_NOTIFIED_VERSION, latestVersion).apply()
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun schedulePeriodicCheck(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val configVersion = prefs.getInt(KEY_JOB_CONFIG_VERSION, 0)
        val existingJob = scheduler.allPendingJobs.firstOrNull { it.id == PERIODIC_JOB_ID }

        if (existingJob != null && existingJob.isPersisted && configVersion == CURRENT_JOB_CONFIG_VERSION) {
            return
        }

        val intervalMs = maxOf(PERIODIC_INTERVAL_MS, JobInfo.getMinPeriodMillis())
        val flexMs = maxOf(PERIODIC_FLEX_MS, JobInfo.getMinFlexMillis()).coerceAtMost(intervalMs)

        val componentName = ComponentName(context, AppUpdateJobService::class.java)
        val jobInfo = JobInfo.Builder(PERIODIC_JOB_ID, componentName)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setPeriodic(intervalMs, flexMs)
            .build()

        if (scheduler.schedule(jobInfo) == JobScheduler.RESULT_SUCCESS) {
            prefs.edit().putInt(KEY_JOB_CONFIG_VERSION, CURRENT_JOB_CONFIG_VERSION).apply()
        }
    }

    fun scheduleImmediateBackgroundCheck(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val componentName = ComponentName(context, AppUpdateJobService::class.java)
        val jobInfo = JobInfo.Builder(ONE_OFF_JOB_ID, componentName)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(5_000L)
            .setPersisted(true)
            .build()

        scheduler.schedule(jobInfo)
    }

    fun cancelPeriodicCheck(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        scheduler.cancel(PERIODIC_JOB_ID)
        scheduler.cancel(ONE_OFF_JOB_ID)
    }
}
