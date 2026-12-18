package com.offpolice.dltool.update

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Context
import com.offpolice.dltool.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppUpdateJobService : JobService() {

    private var serviceScope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val prefs = applicationContext.getSharedPreferences("dl_tool_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("app_auto_check", true)) {
            return false
        }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serviceScope = scope

        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val checkTimeStr = SimpleDateFormat("dd MMM, HH:mm", Locale("ru")).format(Date(now))
                val result = GitHubUpdateManager.checkLatestRelease(
                    repository = BuildConfig.GITHUB_REPO,
                    lastCheckTime = checkTimeStr,
                    context = applicationContext
                )
                if (result is AppUpdateCheckResult.Success) {
                    prefs.edit().putLong("app_last_check", now).apply()
                    if (result.info.hasUpdate) {
                        UpdateNotificationHelper.notifyIfNewVersion(applicationContext, result.info)
                    }
                }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        serviceScope?.cancel()
        serviceScope = null
        return true
    }
}
