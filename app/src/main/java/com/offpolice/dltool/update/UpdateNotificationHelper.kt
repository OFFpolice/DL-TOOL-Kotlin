package com.offpolice.dltool.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.offpolice.dltool.MainActivity
import com.offpolice.dltool.R

object UpdateNotificationHelper {

    const val CHANNEL_ID = "dl_tool_app_updates"
    const val NOTIFICATION_ID = 2001
    const val EXTRA_OPEN_APP_UPDATE = "extra_open_app_update"

    private const val PREFS_NAME = "dl_tool_prefs"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_app_version"
    private const val KEY_JOB_CONFIG_VERSION = "update_job_config_version"
    private const val CURRENT_JOB_CONFIG_VERSION = 2

    private const val PERIODIC_JOB_ID = 4102
    private const val ONE_OFF_JOB_ID = 4103
    private const val PERIODIC_INTERVAL_MS = 30L * 60L * 1000L
    private const val PERIODIC_FLEX_MS = 10L * 60L * 1000L

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Обновления приложения",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Уведомления о выходе новых версий DL-TOOL"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun notifyIfNewVersion(
        context: Context,
        info: AppUpdateInfo,
        force: Boolean = false
    ) {
        if (!info.hasUpdate) return
        if (!hasNotificationPermission(context)) return

        val latestVersion = GitHubUpdateManager.normalizeVersion(info.latestVersion)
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
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_update)
            .setContentTitle("Доступно обновление DL-TOOL")
            .setContentText("Вышла версия v$latestVersion. Нажмите, чтобы обновить приложение.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Вышла версия v$latestVersion (у вас v${GitHubUpdateManager.normalizeVersion(info.currentVersion)}). Нажмите, чтобы открыть окно обновления."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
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
