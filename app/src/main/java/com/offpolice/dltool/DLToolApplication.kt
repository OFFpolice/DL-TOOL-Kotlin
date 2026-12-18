package com.offpolice.dltool

import android.app.Application
import android.content.Context
import com.offpolice.dltool.notifications.NotificationChannels
import com.offpolice.dltool.update.UpdateNotificationHelper

class DLToolApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureAllChannels(this)
        UpdateNotificationHelper.clearStaleNotifiedVersionIfUpdated(this)
        val prefs = getSharedPreferences("dl_tool_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("app_auto_check", true)) {
            UpdateNotificationHelper.schedulePeriodicCheck(this)
        }
    }
}
