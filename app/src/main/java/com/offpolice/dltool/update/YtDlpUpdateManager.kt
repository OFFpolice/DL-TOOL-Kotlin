package com.offpolice.dltool.update

import android.content.Context
import com.offpolice.dltool.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

data class YtDlpUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String,
    val releaseNotes: String,
    val publishedAt: String,
    val assetUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val sha256SumsUrl: String,
    val hasUpdate: Boolean,
    val lastCheckTime: String,
    val isOverrideActive: Boolean
)

sealed class YtDlpUpdateCheckResult {
    data class Success(val info: YtDlpUpdateInfo) : YtDlpUpdateCheckResult()
    data class Error(val message: String) : YtDlpUpdateCheckResult()
}

data class YtDlpInstallResult(
    val overrideDir: File,
    val backupDir: File?,
    val version: String
)

object YtDlpUpdateManager {

    const val REPOSITORY = "yt-dlp/yt-dlp"
    private const val API_URL = "https://api.github.com/repos/$REPOSITORY/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_REDIRECTS = 6
    private const val MAX_ARCHIVE_BYTES = 25L * 1024L * 1024L
    private const val MAX_CHECKSUM_BYTES = 1L * 1024L * 1024L
    private const val MAX_EXTRACTED_BYTES = 60L * 1024L * 1024L
    private const val MAX_ZIP_ENTRIES = 5_000

    private val BLOCKED_EXTENSIONS = setOf(
        "so", "dll", "exe", "dylib", "dex", "jar", "apk", "bat", "sh"
    )

    private fun isAllowedGitHubUrl(rawUrl: String): Boolean {
        return try {
            val url = URL(rawUrl)
            if (!url.protocol.equals("https", ignoreCase = true)) return false
            val host = url.host.lowercase(Locale.US)
            host == "api.github.com" ||
                host == "github.com" ||
                host == "objects.githubusercontent.com" ||
                host == "release-assets.githubusercontent.com" ||
                host.endsWith(".githubusercontent.com")
        } catch (_: Exception) {
            false
        }
    }

    fun getOverrideRoot(context: Context): File = File(context.filesDir, "yt_dlp_override")

    fun getActiveOverrideDir(context: Context): File? {
        val activeDir = File(getOverrideRoot(context), "active")
        val initFile = File(activeDir, "yt_dlp/__init__.py")
        val versionFile = File(activeDir, "yt_dlp/version.py")
        return if (activeDir.isDirectory && initFile.isFile && versionFile.isFile) {
            activeDir
        } else {
            null
        }
    }

    fun clearOverrideDir(context: Context) {
        val root = getOverrideRoot(context)
        if (root.exists()) {
            runCatching { root.deleteRecursively() }
        }
    }

    fun rollbackOverride(context: Context, backupDir: File?) {
        val root = getOverrideRoot(context)
        val activeDir = File(root, "active")
        runCatching {
            if (activeDir.exists()) activeDir.deleteRecursively()
            if (backupDir != null && backupDir.exists()) {
                backupDir.renameTo(activeDir)
            }
        }
    }

    fun commitBackupCleanup(backupDir: File?) {
        if (backupDir != null && backupDir.exists()) {
            runCatching { backupDir.deleteRecursively() }
        }
    }

    suspend fun checkLatestRelease(
        currentVersion: String,
        isOverrideActive: Boolean,
        lastCheckTime: String
    ): YtDlpUpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanCurrent = currentVersion.trim()
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DL-TOOL-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext YtDlpUpdateCheckResult.Error("Релизы yt-dlp не найдены на GitHub")
            }
            if (code == 403 || code == 429) {
                return@withContext YtDlpUpdateCheckResult.Error("Превышен лимит запросов GitHub, попробуйте позже")
            }
            if (code !in 200..299) {
                return@withContext YtDlpUpdateCheckResult.Error("Ошибка GitHub API: HTTP $code")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)

            val tagName = json.optString("tag_name", "").trim()
            val latestVer = tagName.removePrefix("v").removePrefix("V").trim()
                .ifBlank { cleanCurrent }
            val releaseNotes = GitHubUpdateManager.sanitizeReleaseNotes(json.optString("body", ""))
            val publishedAt = GitHubUpdateManager.formatPublishedDate(json.optString("published_at", ""))

            var assetUrl = ""
            var assetName = ""
            var assetSizeBytes = 0L
            var sha256SumsUrl = ""

            var wheelUrl = ""
            var wheelName = ""
            var wheelSizeBytes = 0L

            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "").trim()
                    val url = asset.optString("browser_download_url", "").trim()
                    val size = asset.optLong("size", 0L)
                    if (!isAllowedGitHubUrl(url)) continue

                    when {
                        name == "SHA2-256SUMS" -> {
                            sha256SumsUrl = url
                        }
                        name == "yt-dlp" -> {
                            assetUrl = url
                            assetName = name
                            assetSizeBytes = size
                        }
                        name.startsWith("yt_dlp-", ignoreCase = true) &&
                            name.endsWith("-py3-none-any.whl", ignoreCase = true) -> {
                            wheelUrl = url
                            wheelName = name
                            wheelSizeBytes = size
                        }
                    }
                }
            }

            if (assetUrl.isBlank() && wheelUrl.isNotBlank()) {
                assetUrl = wheelUrl
                assetName = wheelName
                assetSizeBytes = wheelSizeBytes
            }

            if (assetUrl.isBlank()) {
                return@withContext YtDlpUpdateCheckResult.Error("В последнем релизе yt-dlp не найден пакет Python")
            }

            val hasUpdate = if (cleanCurrent.isBlank()) {
                true
            } else {
                GitHubUpdateManager.compareVersions(latestVer, cleanCurrent) > 0
            }

            YtDlpUpdateCheckResult.Success(
                YtDlpUpdateInfo(
                    currentVersion = cleanCurrent,
                    latestVersion = latestVer,
                    tagName = tagName,
                    releaseNotes = releaseNotes,
                    publishedAt = publishedAt,
                    assetUrl = assetUrl,
                    assetName = assetName,
                    assetSizeBytes = assetSizeBytes,
                    sha256SumsUrl = sha256SumsUrl,
                    hasUpdate = hasUpdate,
                    lastCheckTime = lastCheckTime,
                    isOverrideActive = isOverrideActive
                )
            )
        } catch (e: Exception) {
            YtDlpUpdateCheckResult.Error(e.localizedMessage ?: "Не удалось проверить обновления yt-dlp")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadAndInstallUpdate(
        context: Context,
        info: YtDlpUpdateInfo,
        onProgress: (progress: Float, text: String) -> Unit
    ): Result<YtDlpInstallResult> = withContext(Dispatchers.IO) {
        if (!isAllowedGitHubUrl(info.assetUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Недопустимый источник загрузки yt-dlp"))
        }

        val cacheDir = File(context.cacheDir, "yt_dlp_updates").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val safeAssetName = info.assetName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "yt-dlp" }
        val archiveFile = File(cacheDir, safeAssetName)
        val strippedZipFile = File(cacheDir, "$safeAssetName.zip")
        val overrideRoot = getOverrideRoot(context).apply { mkdirs() }
        val stagingDir = File(overrideRoot, "staging_${System.currentTimeMillis()}")

        try {
            reportProgress(onProgress, 0.02f, "Подключение к GitHub...")

            downloadFileWithRedirects(
                url = info.assetUrl,
                targetFile = archiveFile,
                maxBytes = MAX_ARCHIVE_BYTES,
                expectedSize = info.assetSizeBytes
            ) { dlProgress, dlText ->
                reportProgress(onProgress, dlProgress * 0.72f, "Загрузка: $dlText")
            }

            if (info.sha256SumsUrl.isNotBlank() && isAllowedGitHubUrl(info.sha256SumsUrl)) {
                reportProgress(onProgress, 0.76f, "Проверка контрольной суммы SHA-256...")
                verifySha256IfListed(archiveFile, info.assetName, info.sha256SumsUrl, cacheDir)
            }

            reportProgress(onProgress, 0.84f, "Распаковка yt-dlp...")
            extractYtDlpPackage(archiveFile, strippedZipFile, stagingDir)

            val initFile = File(stagingDir, "yt_dlp/__init__.py")
            val versionFile = File(stagingDir, "yt_dlp/version.py")
            if (!initFile.isFile || !versionFile.isFile) {
                return@withContext Result.failure(
                    IllegalStateException("Загруженный архив не содержит пакет yt_dlp")
                )
            }

            reportProgress(onProgress, 0.94f, "Установка библиотеки...")
            val activeDir = File(overrideRoot, "active")
            val backupDir = File(overrideRoot, "backup_${System.currentTimeMillis()}")
            var createdBackup: File? = null

            if (activeDir.exists()) {
                if (activeDir.renameTo(backupDir)) {
                    createdBackup = backupDir
                } else {
                    activeDir.deleteRecursively()
                }
            }

            if (!stagingDir.renameTo(activeDir)) {
                stagingDir.copyRecursively(activeDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            reportProgress(onProgress, 1f, "Завершение...")
            Result.success(
                YtDlpInstallResult(
                    overrideDir = activeDir,
                    backupDir = createdBackup,
                    version = info.latestVersion
                )
            )
        } catch (e: Exception) {
            runCatching { stagingDir.deleteRecursively() }
            Result.failure(e)
        } finally {
            runCatching { cacheDir.deleteRecursively() }
        }
    }

    private suspend fun reportProgress(
        onProgress: (Float, String) -> Unit,
        progress: Float,
        text: String
    ) {
        withContext(Dispatchers.Main) {
            onProgress(progress.coerceIn(0f, 1f), text)
        }
    }

    private suspend fun downloadFileWithRedirects(
        url: String,
        targetFile: File,
        maxBytes: Long,
        expectedSize: Long,
        onProgress: suspend (progress: Float, text: String) -> Unit
    ) {
        var currentUrl = url
        var connection: HttpURLConnection? = null
        try {
            var redirectCount = 0
            while (redirectCount < MAX_REDIRECTS) {
                if (!isAllowedGitHubUrl(currentUrl)) {
                    throw SecurityException("Перенаправление на неразрешённый хост")
                }
                connection?.disconnect()
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("User-Agent", "DL-TOOL-Android/${BuildConfig.VERSION_NAME}")
                    setRequestProperty("Accept", "application/octet-stream, text/plain, */*")
                }
                connection = conn

                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Пустой редирект при загрузке файла")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirectCount++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Ошибка загрузки: HTTP $code")
                }
                break
            }

            if (redirectCount >= MAX_REDIRECTS) {
                throw IllegalStateException("Слишком много перенаправлений при загрузке")
            }

            val conn = connection ?: throw IllegalStateException("Не удалось подключиться к GitHub")
            val contentLength = conn.contentLengthLong.takeIf { it > 0 } ?: expectedSize
            if (contentLength > maxBytes) {
                throw IllegalStateException("Размер файла превышает допустимый лимит")
            }

            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var lastReportTime = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloaded += read
                        if (downloaded > maxBytes) {
                            throw IllegalStateException("Превышен допустимый размер загрузки")
                        }
                        output.write(buffer, 0, read)

                        val now = System.currentTimeMillis()
                        if (now - lastReportTime >= 100L || (contentLength > 0 && downloaded >= contentLength)) {
                            lastReportTime = now
                            val p = if (contentLength > 0) {
                                (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val text = if (contentLength > 0) {
                                "${GitHubUpdateManager.formatMb(downloaded)} / ${GitHubUpdateManager.formatMb(contentLength)}"
                            } else {
                                GitHubUpdateManager.formatMb(downloaded)
                            }
                            onProgress(p, text)
                        }
                    }
                    output.flush()
                }
            }

            if (!targetFile.exists() || targetFile.length() == 0L) {
                throw IllegalStateException("Загруженный файл пуст")
            }
        } finally {
            connection?.disconnect()
        }
    }

    private suspend fun verifySha256IfListed(
        archiveFile: File,
        assetName: String,
        sha256SumsUrl: String,
        cacheDir: File
    ) {
        val sumsFile = File(cacheDir, "SHA2-256SUMS")
        try {
            downloadFileWithRedirects(
                url = sha256SumsUrl,
                targetFile = sumsFile,
                maxBytes = MAX_CHECKSUM_BYTES,
                expectedSize = 0L
            ) { _, _ -> }
        } catch (_: Exception) {
            return
        }

        val expectedHash = sumsFile.readLines()
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"), limit = 2)
                if (parts.size != 2) return@mapNotNull null
                val hash = parts[0].lowercase(Locale.US)
                val name = parts[1].removePrefix("*").trim()
                if (name == assetName && hash.length == 64) hash else null
            }
            .firstOrNull()
            ?: return

        val actualHash = computeSha256(archiveFile)
        if (!actualHash.equals(expectedHash, ignoreCase = true)) {
            throw SecurityException("Контрольная сумма SHA-256 пакета yt-dlp не совпадает")
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun extractYtDlpPackage(
        archiveFile: File,
        strippedZipFile: File,
        stagingDir: File
    ) {
        stagingDir.mkdirs()
        val stagingCanonicalPrefix = stagingDir.canonicalPath + File.separator

        val zipToOpen = try {
            ZipFile(archiveFile).use { /* verify readable */ }
            archiveFile
        } catch (_: Exception) {
            stripZipPreamble(archiveFile, strippedZipFile)
            strippedZipFile
        }

        ZipFile(zipToOpen).use { zip ->
            val entries = zip.entries()
            var entryCount = 0
            var totalBytes = 0L
            val buffer = ByteArray(16 * 1024)

            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw SecurityException("Слишком много файлов в архиве yt-dlp")
                }

                val rawName = entry.name.replace('\\', '/')
                if (!rawName.startsWith("yt_dlp/")) continue
                if (rawName.contains("__pycache__/")) continue
                if (rawName.startsWith("/") || rawName.contains("..")) {
                    throw SecurityException("Небезопасный путь в архиве yt-dlp")
                }

                val ext = rawName.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext in BLOCKED_EXTENSIONS) continue

                val outFile = File(stagingDir, rawName)
                val outCanonical = outFile.canonicalPath
                if (!outCanonical.startsWith(stagingCanonicalPrefix)) {
                    throw SecurityException("Выход пути за пределы каталога при распаковке")
                }

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(outFile).use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                totalBytes += read
                                if (totalBytes > MAX_EXTRACTED_BYTES) {
                                    throw SecurityException("Превышен допустимый размер распаковки yt-dlp")
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun stripZipPreamble(source: File, destination: File) {
        val bytes = source.readBytes()
        var offset = -1
        for (i in 0..(bytes.size - 4)) {
            if (bytes[i] == 0x50.toByte() &&
                bytes[i + 1] == 0x4B.toByte() &&
                bytes[i + 2] == 0x03.toByte() &&
                bytes[i + 3] == 0x04.toByte()
            ) {
                offset = i
                break
            }
        }
        if (offset < 0) {
            throw IllegalStateException("Архив yt-dlp повреждён")
        }
        FileOutputStream(destination).use { out ->
            out.write(bytes, offset, bytes.size - offset)
            out.flush()
        }
    }
}
