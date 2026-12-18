package com.offpolice.dltool.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.offpolice.dltool.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val hasUpdate: Boolean,
    val lastCheckTime: String
)

sealed class AppUpdateCheckResult {
    data class Success(val info: AppUpdateInfo) : AppUpdateCheckResult()
    data class Error(val message: String) : AppUpdateCheckResult()
}

object GitHubUpdateManager {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000

    fun normalizeVersion(version: String?): String {
        return version
            ?.trim()
            ?.removePrefix("v")
            ?.removePrefix("V")
            ?.takeIf { it.isNotBlank() }
            ?: "1.0.0"
    }

    fun getCurrentVersionName(context: Context? = null): String {
        val pkgVersion = if (context != null) {
            try {
                val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
                packageInfo.versionName
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        return normalizeVersion(pkgVersion?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME)
    }

    fun sanitizeReleaseNotes(rawNotes: String): String {
        if (rawNotes.isBlank()) return ""

        val markdownLinkRegex = Regex("""\[([^\]]+)\]\((https?://[^)\s]+|www\.[^)\s]+)\)""", RegexOption.IGNORE_CASE)
        val bareUrlRegex = Regex("""(?:https?://|ftp://|www\.)\S+""", RegexOption.IGNORE_CASE)
        val inUrlSuffixRegex = Regex("""\s+(?:in|в)\s+(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
        val changelogLineRegex = Regex("""^\s*(?:\*{0,2}\s*full\s+changelog\s*\*{0,2}|полный\s+список\s+изменений)\b.*$""", RegexOption.IGNORE_CASE)
        val multiSpaceRegex = Regex("""[ \t]{2,}""")

        val cleanedLines = rawNotes
            .replace("\r\n", "\n")
            .lines()
            .mapNotNull { originalLine ->
                if (changelogLineRegex.matches(originalLine)) {
                    return@mapNotNull null
                }

                var line = originalLine
                line = markdownLinkRegex.replace(line) { match ->
                    val label = match.groupValues[1].trim()
                    if (bareUrlRegex.containsMatchIn(label)) "" else label
                }
                line = inUrlSuffixRegex.replace(line, "")
                line = bareUrlRegex.replace(line, "")
                line = line.replace("()", "").replace("[]", "")
                line = line.replace(Regex("""^\s*#+\s*"""), "")
                line = multiSpaceRegex.replace(line, " ").trim()

                if (line.equals("Подробнее:", ignoreCase = true) ||
                    line.equals("Ссылки:", ignoreCase = true) ||
                    line.equals("Ссылка:", ignoreCase = true) ||
                    line == "*" || line == "-" || line == "•"
                ) {
                    return@mapNotNull null
                }

                line
            }

        val result = StringBuilder()
        var previousBlank = true
        for (line in cleanedLines) {
            if (line.isBlank()) {
                if (!previousBlank) {
                    result.append('\n')
                    previousBlank = true
                }
            } else {
                result.append(line).append('\n')
                previousBlank = false
            }
        }
        return result.toString().trim()
    }

    suspend fun checkLatestRelease(
        repository: String = BuildConfig.GITHUB_REPO,
        lastCheckTime: String,
        context: Context? = null
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanRepo = repository.trim().trim('/')
        if (cleanRepo.isEmpty() || !cleanRepo.contains('/')) {
            return@withContext AppUpdateCheckResult.Error("Источник обновлений не настроен")
        }

        val currentVer = getCurrentVersionName(context)
        val apiUrl = "https://api.github.com/repos/$cleanRepo/releases/latest"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DL-TOOL-Android/$currentVer")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext AppUpdateCheckResult.Error("Обновления пока не найдены")
            }
            if (code == 403 || code == 429) {
                return@withContext AppUpdateCheckResult.Error("Превышен лимит запросов к серверу обновлений, попробуйте позже")
            }
            if (code !in 200..299) {
                return@withContext AppUpdateCheckResult.Error("Ошибка сервера обновлений: HTTP $code")
            }

            val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseBody)

            val tagName = json.optString("tag_name", "").trim()
            val latestVer = normalizeVersion(tagName.ifEmpty { currentVer })
            val releaseTitle = json.optString("name", tagName).ifBlank { "Версия $latestVer" }
            val releaseNotes = sanitizeReleaseNotes(json.optString("body", ""))
            val publishedRaw = json.optString("published_at", "")
            val publishedAt = formatPublishedDate(publishedRaw)

            var apkUrl = ""
            var apkName = "dl-tool-$tagName.apk"
            var apkSizeBytes = 0L

            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkName = name
                        apkSizeBytes = asset.optLong("size", 0L)
                        if (name.contains("dl-tool", ignoreCase = true) || name.contains("release", ignoreCase = true)) {
                            break
                        }
                    }
                }
            }

            val hasUpdate = compareVersions(latestVer, currentVer) > 0

            AppUpdateCheckResult.Success(
                AppUpdateInfo(
                    currentVersion = currentVer,
                    latestVersion = latestVer,
                    tagName = tagName,
                    releaseTitle = releaseTitle,
                    releaseNotes = releaseNotes,
                    publishedAt = publishedAt,
                    apkUrl = apkUrl,
                    apkName = apkName,
                    apkSizeBytes = apkSizeBytes,
                    hasUpdate = hasUpdate,
                    lastCheckTime = lastCheckTime
                )
            )
        } catch (e: Exception) {
            AppUpdateCheckResult.Error(e.localizedMessage ?: "Не удалось проверить обновления")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        apkName: String,
        expectedSize: Long,
        onProgress: (progress: Float, text: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (apkUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Ссылка на APK не найдена в релизе"))
        }

        val updatesDir = File(context.cacheDir, "apk_updates")
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        } else {
            updatesDir.listFiles()?.forEach { oldFile ->
                if (oldFile.isFile) {
                    runCatching { oldFile.delete() }
                }
            }
        }

        val safeName = apkName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "dl-tool-update.apk" }
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.part")

        var currentConnection: HttpURLConnection? = null
        try {
            var currentUrl = apkUrl
            var redirectCount = 0
            while (redirectCount < 6) {
                currentConnection?.disconnect()
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "DL-TOOL-Android/${BuildConfig.VERSION_NAME}")
                    setRequestProperty("Accept", "application/octet-stream")
                }
                currentConnection = conn

                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: return@withContext Result.failure(IllegalStateException("Пустой редирект при загрузке APK"))
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirectCount++
                    continue
                }
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("Ошибка загрузки APK: HTTP $code"))
                }
                break
            }

            val conn = currentConnection
                ?: return@withContext Result.failure(IllegalStateException("Не удалось подключиться к серверу"))

            val contentLength = conn.contentLengthLong.takeIf { it > 0 } ?: expectedSize
            var downloaded = 0L

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var lastReportTime = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastReportTime >= 100L || (contentLength > 0 && downloaded >= contentLength)) {
                            lastReportTime = now
                            val progress = if (contentLength > 0) {
                                (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val text = if (contentLength > 0) {
                                "${formatMb(downloaded)} / ${formatMb(contentLength)}"
                            } else {
                                formatMb(downloaded)
                            }
                            withContext(Dispatchers.Main) {
                                onProgress(progress, text)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (!tempFile.exists() || tempFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Загруженный APK файл пуст"))
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            Result.success(targetFile)
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            Result.failure(e)
        } finally {
            currentConnection?.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createInstallUnknownAppsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
        return try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                putExtra(Intent.EXTRA_RETURN_RESULT, true)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun compareVersions(latest: String, current: String): Int {
        val latestParts = parseVersionParts(latest)
        val currentParts = parseVersionParts(current)
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l.compareTo(c)
        }
        return 0
    }

    private fun parseVersionParts(version: String): List<Int> {
        val clean = version.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return clean.split(".")
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
    }

    internal fun formatPublishedDate(isoString: String): String {
        if (isoString.isBlank()) return ""
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            val date = parser.parse(isoString)
            if (date != null) {
                SimpleDateFormat("dd.MM.yyyy", Locale("ru")).format(date)
            } else {
                isoString.take(10)
            }
        } catch (_: Exception) {
            isoString.take(10)
        }
    }

    fun formatMb(bytes: Long): String {
        if (bytes <= 0L) return "0 МБ"
        return String.format(Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))
    }
}
