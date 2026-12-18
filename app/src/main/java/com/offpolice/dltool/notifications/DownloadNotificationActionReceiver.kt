package com.offpolice.dltool.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.offpolice.dltool.update.UpdateNotificationHelper

class DownloadNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_CANCEL_DOWNLOAD -> {
                ActiveDownloadController.requestCancel()
                DownloadNotificationHelper.cancelProgressNotification(context)
            }
            ACTION_DISMISS_UPDATE -> {
                UpdateNotificationHelper.cancelUpdateNotification(context)
            }
        }
    }

    companion object {
        const val ACTION_CANCEL_DOWNLOAD = "com.offpolice.dltool.action.CANCEL_DOWNLOAD"
        const val ACTION_DISMISS_UPDATE = "com.offpolice.dltool.action.DISMISS_UPDATE"
    }
}
