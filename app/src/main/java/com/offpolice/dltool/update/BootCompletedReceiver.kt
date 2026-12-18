package com.offpolice.dltool.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val prefs = context.getSharedPreferences("dl_tool_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("app_auto_check", true)) {
            return
        }

        UpdateNotificationHelper.ensureNotificationChannel(context)
        UpdateNotificationHelper.clearStaleNotifiedVersionIfUpdated(context)
        UpdateNotificationHelper.schedulePeriodicCheck(context)
        UpdateNotificationHelper.scheduleImmediateBackgroundCheck(context)
    }
}
