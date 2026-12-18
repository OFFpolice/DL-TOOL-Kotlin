package com.example

import com.offpolice.dltool.update.GitHubUpdateManager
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
}
