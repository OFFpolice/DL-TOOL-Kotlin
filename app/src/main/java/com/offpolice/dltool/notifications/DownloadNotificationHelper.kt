package com.offpolice.dltool.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.offpolice.dltool.MainActivity
import com.offpolice.dltool.R
import java.io.File

class ProgressNotificationThrottler(
    private val minIntervalMs: Long = 850L
) {
    private var lastEmitTimeMs: Long = 0L
    private var lastPercent: Int = -1

    @Synchronized
    fun shouldEmit(nowMs: Long, percent: Int, force: Boolean = false): Boolean {
        if (force) {
            lastEmitTimeMs = nowMs
            lastPercent = percent
            return true
        }
        val elapsed = nowMs - lastEmitTimeMs
        val reachedCompletion = percent >= 100 && lastPercent < 100
        if (lastEmitTimeMs == 0L || elapsed >= minIntervalMs || reachedCompletion) {
            lastEmitTimeMs = nowMs
            lastPercent = percent
            return true
        }
        return false
    }

    @Synchronized
    fun reset() {
        lastEmitTimeMs = 0L
        lastPercent = -1
    }
}

object DownloadNotificationHelper {

    const val PROGRESS_NOTIFICATION_ID = 2002
    const val FAILED_NOTIFICATION_ID = 2003
    private const val COMPLETE_NOTIFICATION_BASE_ID = 3000

    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val TAB_DOWNLOAD = 0
    const val TAB_SAVED = 1

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val audioExtensions = setOf("m4a", "mp3", "aac", "wav", "flac", "ogg", "opus")

    private val progressThrottler = ProgressNotificationThrottler(minIntervalMs = 850L)

    @Volatile
    private var activeSessionStartMs: Long = 0L

    fun startProgressSession(context: Context, title: String, subtitle: String) {
        activeSessionStartMs = System.currentTimeMillis()
        progressThrottler.reset()
        showDownloadProgress(
            context = context,
            title = title,
            progressText = subtitle,
            percent = 0,
            indeterminate = true,
            force = true
        )
    }

    fun showDownloadProgress(
        context: Context,
        title: String,
        progressText: String,
        percent: Int,
        indeterminate: Boolean = false,
        force: Boolean = false
    ) {
        if (!NotificationChannels.areDownloadNotificationsEnabled(context)) return
        if (!NotificationChannels.hasNotificationPermission(context)) return
        if (NotificationChannels.isChannelBlocked(context, NotificationChannels.CHANNEL_DOWNLOAD_PROGRESS)) return

        val clampedPercent = percent.coerceIn(0, 100)
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!progressThrottler.shouldEmit(nowElapsed, clampedPercent, force)) {
            return
        }

        NotificationChannels.ensureAllChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_DOWNLOAD)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            PROGRESS_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(context, DownloadNotificationActionReceiver::class.java).apply {
            action = DownloadNotificationActionReceiver.ACTION_CANCEL_DOWNLOAD
        }
        val cancelPendingIntent = PendingIntent.getBroadcast(
            context,
            PROGRESS_NOTIFICATION_ID + 100,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val startedAt = activeSessionStartMs.takeIf { it > 0L } ?: System.currentTimeMillis()

        val builder = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_DOWNLOAD_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setColor(NotificationChannels.BRAND_ACCENT_COLOR)
            .setContentTitle(title.ifBlank { "Загрузка файла..." })
            .setContentText(progressText.ifBlank { "Скачивание..." })
            .setProgress(100, clampedPercent, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .setShowWhen(true)
            .setWhen(startedAt)
            .setUsesChronometer(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Отмена", cancelPendingIntent)

        if (!indeterminate) {
            builder.setSubText("$clampedPercent%")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }

        try {
            NotificationManagerCompat.from(context).notify(PROGRESS_NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun showDownloadCompleted(
        context: Context,
        itemId: Int,
        title: String,
        filePath: String,
        fileSizeBytes: Long = 0L
    ) {
        cancelProgressNotification(context)
        if (!NotificationChannels.areDownloadNotificationsEnabled(context)) return
        if (!NotificationChannels.hasNotificationPermission(context)) return
        if (NotificationChannels.isChannelBlocked(context, NotificationChannels.CHANNEL_DOWNLOAD_STATUS)) return

        NotificationChannels.ensureAllChannels(context)

        val notificationId = COMPLETE_NOTIFICATION_BASE_ID + (itemId.coerceAtLeast(1) % 900)
        val openSavedIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_SAVED)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openSavedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val file = File(filePath)
        val sizeSuffix = formatCompactSize(fileSizeBytes)
        val cleanTitle = title.ifBlank { file.name.ifBlank { "Медиафайл" } }
        val summaryText = if (sizeSuffix.isNotEmpty()) "$cleanTitle • $sizeSuffix" else cleanTitle

        val builder = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_DOWNLOAD_STATUS)
            .setSmallIcon(R.drawable.ic_notification_done)
            .setColor(NotificationChannels.BRAND_ACCENT_COLOR)
            .setContentTitle("Загрузка завершена")
            .setContentText(summaryText)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPendingIntent)

        val previewBitmap = loadPreviewBitmap(file)
        if (previewBitmap != null) {
            builder.setLargeIcon(previewBitmap)
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(previewBitmap)
                    .setSummaryText(summaryText)
            )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
        }

        if (file.exists() && file.isFile) {
            createOpenFilePendingIntent(context, notificationId + 2000, file)?.let { openFilePi ->
                builder.addAction(0, "Открыть", openFilePi)
            }
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun showDownloadFailed(
        context: Context,
        title: String,
        errorMessage: String
    ) {
        cancelProgressNotification(context)
        if (!NotificationChannels.areDownloadNotificationsEnabled(context)) return
        if (!NotificationChannels.hasNotificationPermission(context)) return
        if (NotificationChannels.isChannelBlocked(context, NotificationChannels.CHANNEL_DOWNLOAD_STATUS)) return

        NotificationChannels.ensureAllChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_DOWNLOAD)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            FAILED_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detail = listOfNotNull(
            title.takeIf { it.isNotBlank() },
            errorMessage.takeIf { it.isNotBlank() }
        ).joinToString(" — ").ifBlank { "Не удалось скачать файл" }

        val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_DOWNLOAD_STATUS)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setColor(0xFFEF4444.toInt())
            .setContentTitle("Ошибка загрузки")
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(FAILED_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun cancelProgressNotification(context: Context) {
        activeSessionStartMs = 0L
        progressThrottler.reset()
        NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
    }

    private fun createOpenFilePendingIntent(
        context: Context,
        requestCode: Int,
        file: File
    ): PendingIntent? {
        return try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val ext = file.extension.lowercase()
            val mimeType = when (ext) {
                in imageExtensions -> "image/*"
                in audioExtensions -> "audio/*"
                else -> "video/*"
            }
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            PendingIntent.getActivity(
                context,
                requestCode,
                viewIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun loadPreviewBitmap(file: File): Bitmap? {
        if (!file.exists() || !file.isFile) return null
        val ext = file.extension.lowercase()
        if (ext in audioExtensions) return null
        return runCatching {
            if (ext in imageExtensions) {
                decodeSampledBitmap(file.absolutePath, 512, 288)
            } else {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }.getOrNull()
    }

    private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var inSampleSize = 1
        val halfHeight = bounds.outHeight / 2
        val halfWidth = bounds.outWidth / 2
        while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun formatCompactSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024 -> "$bytes Б"
            bytes < 1024 * 1024 -> "%.0f КБ".format(bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> "%.1f МБ".format(bytes / (1024.0 * 1024.0))
            else -> "%.2f ГБ".format(bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}
