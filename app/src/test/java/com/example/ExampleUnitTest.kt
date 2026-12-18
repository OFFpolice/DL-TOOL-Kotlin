package com.example

import com.offpolice.dltool.notifications.ActiveDownloadController
import com.offpolice.dltool.notifications.ProgressNotificationThrottler
import com.offpolice.dltool.update.AppUpdateInfo
import com.offpolice.dltool.update.GitHubUpdateManager
import com.offpolice.dltool.update.UpdateNotificationHelper
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun githubVersionComparison_isCorrect() {
    assertTrue(GitHubUpdateManager.compareVersions("v1.0.1", "1.0.0") > 0)
    assertTrue(GitHubUpdateManager.compareVersions("1.0.10", "1.0.2") > 0)
    assertTrue(GitHubUpdateManager.compareVersions("v1.1.0", "1.0.9") > 0)
    assertEquals(0, GitHubUpdateManager.compareVersions("v1.0.0", "1.0.0"))
    assertTrue(GitHubUpdateManager.compareVersions("1.0.0", "1.0.1") < 0)
  }

  @Test
  fun versionNormalization_isCorrect() {
    assertEquals("1.2.3", GitHubUpdateManager.normalizeVersion("v1.2.3"))
    assertEquals("1.2.3", GitHubUpdateManager.normalizeVersion(" V1.2.3 "))
    assertEquals("1.0.0", GitHubUpdateManager.normalizeVersion(""))
    assertTrue(GitHubUpdateManager.getCurrentVersionName(null).isNotBlank())
  }

  @Test
  fun releaseNotesSanitization_removesAllLinks() {
    val raw = """
      ## What's Changed
      * Исправлена загрузка видео by @OFFpolice in https://github.com/OFFpolice/DL-TOOL/pull/12
      * Новый [дизайн окна](https://example.com/details)
      Подробнее: https://telegram.me/BroadcastOFF
      **Full Changelog**: https://github.com/OFFpolice/DL-TOOL/compare/v1.0.0...v1.0.1
    """.trimIndent()
    val cleaned = GitHubUpdateManager.sanitizeReleaseNotes(raw)
    assertFalse(cleaned.contains("http"))
    assertFalse(cleaned.contains("www."))
    assertFalse(cleaned.contains("Full Changelog"))
    assertTrue(cleaned.contains("Исправлена загрузка видео"))
    assertTrue(cleaned.contains("Новый дизайн окна"))
  }

  @Test
  fun progressNotificationThrottler_preventsRateLimitAndAllowsCompletion() {
    val throttler = ProgressNotificationThrottler(minIntervalMs = 850L)
    assertTrue(throttler.shouldEmit(nowMs = 1000L, percent = 10))
    assertFalse(throttler.shouldEmit(nowMs = 1200L, percent = 20))
    assertFalse(throttler.shouldEmit(nowMs = 1800L, percent = 50))
    assertTrue(throttler.shouldEmit(nowMs = 1900L, percent = 60))
    assertTrue(throttler.shouldEmit(nowMs = 1950L, percent = 100))
    throttler.reset()
    assertTrue(throttler.shouldEmit(nowMs = 1960L, percent = 0))
  }

  @Test
  fun activeDownloadController_invokesRegisteredCancelHandler() {
    var cancelled = false
    val handler: () -> Unit = { cancelled = true }
    ActiveDownloadController.registerCancelHandler(handler)
    assertTrue(ActiveDownloadController.requestCancel())
    assertTrue(cancelled)
    ActiveDownloadController.clearCancelHandler(handler)
    assertFalse(ActiveDownloadController.requestCancel())
  }

  @Test
  fun updateNotificationSummary_containsVersionSizeAndSanitizedNotes() {
    val info = AppUpdateInfo(
      currentVersion = "v1.0.0",
      latestVersion = "v1.0.2",
      tagName = "v1.0.2",
      releaseTitle = "v1.0.2",
      releaseNotes = "* Ускорена загрузка https://example.com\n* Исправлен баг",
      publishedAt = "18.12.2026",
      apkUrl = "https://example.com/app.apk",
      apkName = "dl-tool.apk",
      apkSizeBytes = 15L * 1024L * 1024L,
      hasUpdate = true,
      lastCheckTime = "18 дек, 12:00"
    )
    val summary = UpdateNotificationHelper.buildUpdateSummary(info)
    assertTrue(summary.contains("v1.0.2"))
    assertTrue(summary.contains("v1.0.0"))
    assertTrue(summary.contains("15.0 МБ"))
    assertTrue(summary.contains("Ускорена загрузка"))
    assertFalse(summary.contains("https://"))
  }
}
