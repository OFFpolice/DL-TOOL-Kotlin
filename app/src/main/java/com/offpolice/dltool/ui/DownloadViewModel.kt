package com.offpolice.dltool.ui

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offpolice.dltool.BuildConfig
import com.offpolice.dltool.data.AppDatabase
import com.offpolice.dltool.data.DownloadItem
import com.offpolice.dltool.data.DownloadRepository
import com.offpolice.dltool.notifications.ActiveDownloadController
import com.offpolice.dltool.notifications.DownloadNotificationHelper
import com.offpolice.dltool.notifications.NotificationChannels
import com.offpolice.dltool.update.AppUpdateCheckResult
import com.offpolice.dltool.update.AppUpdateInfo
import com.offpolice.dltool.update.GitHubUpdateManager
import com.offpolice.dltool.update.UpdateNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform

data class VideoFormatOption(
    val formatId: String,
    val label: String,
    val ext: String,
    val size: String,
    val isAudio: Boolean
)

data class VideoInfo(
    val url: String,
    val title: String,
    val thumbnail: String,
    val uploader: String,
    val duration: String,
    val formats: List<VideoFormatOption>
)

open class PyDownloadProgressListener {
    @Volatile
    var cancelledFlag: Boolean = false

    open fun onProgress(downloadedBytes: Long, totalBytes: Long, percent: Float, speedBytesPerSec: Long) {}
    open fun isCancelled(): Boolean = cancelledFlag
}

class DownloadViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val repository = DownloadRepository(database.downloadDao())
    private val sharedPrefs = application.getSharedPreferences("dl_tool_prefs", Context.MODE_PRIVATE)

    val urlInput = MutableStateFlow("")
    val downloadStatus = MutableStateFlow("Готов к скачиванию")
    val statusMessage = MutableStateFlow("Вставьте ссылку и нажмите «Скачать»")
    val isLoading = MutableStateFlow(false)
    val videoInfoState = MutableStateFlow<VideoInfo?>(null)

    val isDownloading = MutableStateFlow(false)
    val downloadProgress = MutableStateFlow(0f)
    val activeDownloadTitle = MutableStateFlow("")
    val activeDownloadProgressText = MutableStateFlow("")
    private var activeDownloadJob: Job? = null
    private var currentFilePath: String? = null
    private var currentDbId: Int? = null
    private var currentHash: String? = null
    private var currentProgressListener: PyDownloadProgressListener? = null
    private val cancelCallback: () -> Unit = {
        viewModelScope.launch(Dispatchers.Main) {
            cancelDownload()
        }
    }

    val requestedTabNavigation = MutableStateFlow<Int?>(null)

    fun requestNavigateToTab(tab: Int) {
        requestedTabNavigation.value = tab
    }

    fun consumeTabNavigation() {
        requestedTabNavigation.value = null
    }

    fun cancelDownload() {
        currentProgressListener?.cancelledFlag = true
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        DownloadNotificationHelper.cancelProgressNotification(getApplication())

        val filePath = currentFilePath
        val folder = downloadFolder.value
        val hash = currentHash
        if (filePath != null) {
            deletePartialFiles(folder, hash ?: "", filePath)
        }

        val dbId = currentDbId
        if (dbId != null) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.deleteDownloadById(dbId)
            }
        }

        isDownloading.value = false
        downloadProgress.value = 0f
        isLoading.value = false
        downloadStatus.value = "Загрузка отменена"
        statusMessage.value = "Вставьте ссылку и нажмите «Скачать»"
        Toast.makeText(getApplication(), "Загрузка отменена", Toast.LENGTH_SHORT).show()
    }

    private fun deletePartialFiles(targetFolder: String, baseName: String, fullFilePath: String) {
        try {
            val mainFile = java.io.File(fullFilePath)
            if (mainFile.exists()) mainFile.delete()

            val partFile = java.io.File("$fullFilePath.part")
            if (partFile.exists()) partFile.delete()

            val ytdlFile = java.io.File("$fullFilePath.ytdl")
            if (ytdlFile.exists()) ytdlFile.delete()

            if (targetFolder.isNotEmpty()) {
                val dir = java.io.File(targetFolder)
                if (dir.exists() && dir.isDirectory) {
                    val searchPrefix = if (baseName.isNotEmpty()) baseName.substringBeforeLast(".") else ""
                    dir.listFiles()?.forEach { f ->
                        if (searchPrefix.isNotEmpty() && f.name.contains(searchPrefix)) {
                            try { f.delete() } catch (_: Exception) {}
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    companion object {
        val DEFAULT_DOWNLOAD_PATH: String
            get() {
                return try {
                    val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    if (publicDir != null) {
                        java.io.File(publicDir, "DL-TOOL").absolutePath
                    } else {
                        "${Environment.getExternalStorageDirectory().absolutePath}/Download/DL-TOOL"
                    }
                } catch (e: Exception) {
                    "${Environment.getExternalStorageDirectory().absolutePath}/Download/DL-TOOL"
                }
            }
    }

    private fun ensurePythonStarted(context: Context = getApplication()) {
        if (!Python.isStarted()) {
            synchronized(this) {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(context))
                }
            }
        }
    }

    val downloadFolder = MutableStateFlow(
        sharedPrefs.getString("download_folder", DEFAULT_DOWNLOAD_PATH) ?: DEFAULT_DOWNLOAD_PATH
    )

    private fun formatCheckTime(timeMs: Long): String {
        if (timeMs <= 0) return ""
        val sdf = java.text.SimpleDateFormat("dd MMM, HH:mm", java.util.Locale("ru"))
        return sdf.format(java.util.Date(timeMs))
    }

    // --- Notifications & App Update ---
    val isDownloadNotificationsEnabled = MutableStateFlow(
        sharedPrefs.getBoolean(NotificationChannels.KEY_DOWNLOAD_NOTIFICATIONS_ENABLED, true)
    )
    val isAppAutoCheckEnabled = MutableStateFlow(
        sharedPrefs.getBoolean("app_auto_check", true)
    )
    val appUpdateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val isCheckingAppUpdate = MutableStateFlow(false)
    val isDownloadingAppUpdate = MutableStateFlow(false)
    val appUpdateDownloadProgress = MutableStateFlow(0f)
    val appUpdateProgressText = MutableStateFlow("")
    val showAppUpdateDialog = MutableStateFlow(false)
    val needsInstallPermission = MutableStateFlow(false)
    val pendingInstallApkFile = MutableStateFlow<File?>(null)

    fun setDownloadNotificationsEnabled(enabled: Boolean) {
        isDownloadNotificationsEnabled.value = enabled
        sharedPrefs.edit().putBoolean(NotificationChannels.KEY_DOWNLOAD_NOTIFICATIONS_ENABLED, enabled).apply()
        if (!enabled) {
            DownloadNotificationHelper.cancelProgressNotification(getApplication())
        }
    }

    fun setAppAutoCheckEnabled(enabled: Boolean) {
        isAppAutoCheckEnabled.value = enabled
        sharedPrefs.edit().putBoolean("app_auto_check", enabled).apply()
        val context = getApplication<Application>()
        if (enabled) {
            UpdateNotificationHelper.schedulePeriodicCheck(context)
        } else {
            UpdateNotificationHelper.cancelPeriodicCheck(context)
        }
    }

    fun dismissAppUpdateDialog() {
        if (!isDownloadingAppUpdate.value) {
            showAppUpdateDialog.value = false
            needsInstallPermission.value = false
        }
    }

    fun onNotificationPermissionGranted() {
        val info = appUpdateInfo.value ?: return
        if (info.hasUpdate && isAppAutoCheckEnabled.value) {
            UpdateNotificationHelper.notifyIfNewVersion(getApplication(), info)
        }
    }

    fun openUpdateFromNotification() {
        UpdateNotificationHelper.cancelUpdateNotification(getApplication())
        val info = appUpdateInfo.value
        if (info != null && info.hasUpdate) {
            needsInstallPermission.value = false
            showAppUpdateDialog.value = true
        } else {
            checkAppUpdate(isManual = true)
        }
    }

    fun checkAppUpdate(isManual: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            if (isCheckingAppUpdate.value) return@launch
            isCheckingAppUpdate.value = true
            try {
                val now = System.currentTimeMillis()
                val checkTimeStr = formatCheckTime(now)
                val result = GitHubUpdateManager.checkLatestRelease(
                    repository = BuildConfig.GITHUB_REPO,
                    lastCheckTime = checkTimeStr,
                    context = getApplication()
                )
                when (result) {
                    is AppUpdateCheckResult.Success -> {
                        sharedPrefs.edit().putLong("app_last_check", now).apply()
                        appUpdateInfo.value = result.info
                        if (result.info.hasUpdate) {
                            if (isManual || isAppAutoCheckEnabled.value) {
                                UpdateNotificationHelper.notifyIfNewVersion(getApplication(), result.info)
                                needsInstallPermission.value = false
                                showAppUpdateDialog.value = true
                            }
                        } else if (isManual) {
                            viewModelScope.launch(Dispatchers.Main) {
                                Toast.makeText(
                                    getApplication(),
                                    "Установлена актуальная версия DL-TOOL (v${result.info.currentVersion})",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                    is AppUpdateCheckResult.Error -> {
                        if (isManual) {
                            viewModelScope.launch(Dispatchers.Main) {
                                Toast.makeText(getApplication(), result.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            } finally {
                isCheckingAppUpdate.value = false
            }
        }
    }

    fun downloadAndInstallAppUpdate() {
        val info = appUpdateInfo.value ?: return
        val context = getApplication<Application>()
        UpdateNotificationHelper.cancelUpdateNotification(context)

        val existingApk = pendingInstallApkFile.value
        if (existingApk != null && existingApk.exists()) {
            installDownloadedApk(existingApk)
            return
        }

        if (info.apkUrl.isBlank()) {
            Toast.makeText(context, "В этом релизе нет APK файла", Toast.LENGTH_SHORT).show()
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            isDownloadingAppUpdate.value = true
            appUpdateDownloadProgress.value = 0f
            appUpdateProgressText.value = ""
            needsInstallPermission.value = false
            try {
                val result = GitHubUpdateManager.downloadApk(
                    context = context,
                    apkUrl = info.apkUrl,
                    apkName = info.apkName,
                    expectedSize = info.apkSizeBytes
                ) { progress, text ->
                    appUpdateDownloadProgress.value = progress
                    appUpdateProgressText.value = text
                }

                result.onSuccess { apkFile ->
                    pendingInstallApkFile.value = apkFile
                    viewModelScope.launch(Dispatchers.Main) {
                        installDownloadedApk(apkFile)
                    }
                }.onFailure { err ->
                    viewModelScope.launch(Dispatchers.Main) {
                        Toast.makeText(context, "Ошибка загрузки APK: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                isDownloadingAppUpdate.value = false
            }
        }
    }

    private fun installDownloadedApk(apkFile: File) {
        val context = getApplication<Application>()
        if (!GitHubUpdateManager.canInstallPackages(context)) {
            needsInstallPermission.value = true
            return
        }
        needsInstallPermission.value = false
        GitHubUpdateManager.launchApkInstaller(context, apkFile)
            .onFailure { err ->
                Toast.makeText(context, "Не удалось запустить установщик: ${err.message}", Toast.LENGTH_LONG).show()
            }
    }

    fun retryInstallPendingApk() {
        val context = getApplication<Application>()
        val apkFile = pendingInstallApkFile.value ?: return
        if (GitHubUpdateManager.canInstallPackages(context)) {
            needsInstallPermission.value = false
            installDownloadedApk(apkFile)
        } else {
            Toast.makeText(context, "Разрешение на установку ещё не выдано", Toast.LENGTH_SHORT).show()
        }
    }

    val allDownloads: StateFlow<List<DownloadItem>> = repository.allDownloads.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    init {
        val context = getApplication<Application>()
        ActiveDownloadController.registerCancelHandler(cancelCallback)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                ensurePythonStarted(context)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        NotificationChannels.ensureAllChannels(context)
        UpdateNotificationHelper.clearStaleNotifiedVersionIfUpdated(context)
        if (sharedPrefs.getBoolean("app_auto_check", true)) {
            UpdateNotificationHelper.schedulePeriodicCheck(context)
            checkAppUpdate(isManual = false)
        }
    }

    override fun onCleared() {
        ActiveDownloadController.clearCancelHandler(cancelCallback)
        super.onCleared()
    }

    fun onUrlChange(newUrl: String) {
        val trimmed = newUrl.trim()
        if (trimmed.isEmpty()) {
            urlInput.value = ""
            return
        }

        // If whole string was pasted with surrounding spaces, handle trimmed value
        val targetUrl = if (newUrl.startsWith("http://") || newUrl.startsWith("https://") || newUrl.startsWith("HTTP://") || newUrl.startsWith("HTTPS://")) {
            trimmed
        } else {
            newUrl
        }

        // Forbid spaces, control characters, emojis, or non-ASCII characters
        for (ch in targetUrl) {
            if (Character.isWhitespace(ch) || Character.isISOControl(ch)) return
            val type = Character.getType(ch)
            if (type == Character.SURROGATE.toInt() ||
                type == Character.OTHER_SYMBOL.toInt() ||
                type == Character.NON_SPACING_MARK.toInt() ||
                ch.code > 127
            ) {
                return
            }
        }

        val lower = targetUrl.lowercase()
        val isBuildingHttp = "http://".startsWith(lower)
        val isBuildingHttps = "https://".startsWith(lower)
        val startsWithHttp = lower.startsWith("http://") || lower.startsWith("https://")

        if (isBuildingHttp || isBuildingHttps || startsWithHttp) {
            urlInput.value = targetUrl
        }
    }

    fun saveDownloadFolder(newFolder: String) {
        downloadFolder.value = newFolder
        sharedPrefs.edit().putString("download_folder", newFolder).apply()
        Toast.makeText(getApplication(), "Папка сохранена", Toast.LENGTH_SHORT).show()
    }

    fun restoreDefaultFolder() {
        downloadFolder.value = DEFAULT_DOWNLOAD_PATH
        sharedPrefs.edit().putString("download_folder", DEFAULT_DOWNLOAD_PATH).apply()
        Toast.makeText(getApplication(), "Сброшено: Download/DL-TOOL", Toast.LENGTH_SHORT).show()
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            allDownloads.value.forEach { item ->
                try {
                    val f = java.io.File(item.filePath)
                    if (f.exists()) f.delete()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                try {
                    MediaScannerConnection.scanFile(
                        getApplication(),
                        arrayOf(item.filePath),
                        null,
                        null
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                repository.deleteDownload(item)
            }
        }
    }

    fun deleteItem(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val item = allDownloads.value.find { it.id == id }
            if (item != null) {
                try {
                    val f1 = java.io.File(item.filePath)
                    if (f1.exists()) {
                        f1.delete()
                    }
                    val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    val f2 = java.io.File(publicDir, item.filename)
                    if (f2.exists()) {
                        f2.delete()
                    }
                    val f3 = java.io.File(publicDir, "DL-TOOL/${item.filename}")
                    if (f3.exists()) {
                        f3.delete()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                try {
                    MediaScannerConnection.scanFile(
                        getApplication(),
                        arrayOf(item.filePath),
                        null,
                        null
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            repository.deleteDownloadById(id)
        }
    }

    fun dismissVideoInfo() {
        videoInfoState.value = null
    }

    fun downloadVideo() {
        fetchVideoInfo()
    }

    fun fetchVideoInfo() {
        val url = urlInput.value.trim()
        if (url.isEmpty()) {
            downloadStatus.value = "Ошибка"
            statusMessage.value = "Поле ввода ссылки пустое"
            Toast.makeText(getApplication(), "Введите ссылку на видео", Toast.LENGTH_SHORT).show()
            return
        }

        if (!url.startsWith("http://") && !url.startsWith("https://") && !url.startsWith("HTTP://") && !url.startsWith("HTTPS://")) {
            downloadStatus.value = "Ошибка"
            statusMessage.value = "Ссылка должна начинаться с http:// или https://"
            Toast.makeText(getApplication(), "Ссылка должна начинаться с http:// или https://", Toast.LENGTH_SHORT).show()
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            viewModelScope.launch(Dispatchers.Main) {
                isLoading.value = true
                downloadStatus.value = "Получение информации..."
                statusMessage.value = "Извлечение превью и доступных форматов..."
            }

            try {
                ensurePythonStarted()
                val py = Python.getInstance()
                val downloaderModule = py.getModule("downloader")
                val resultPyObject = downloaderModule.callAttr("get_video_info", url)
                val resultMap = resultPyObject.asMap()

                val success = resultMap[com.chaquo.python.PyObject.fromJava("success")]?.toBoolean() ?: false
                val title = resultMap[com.chaquo.python.PyObject.fromJava("title")]?.toString() ?: "Видео"
                val thumbnail = resultMap[com.chaquo.python.PyObject.fromJava("thumbnail")]?.toString() ?: ""
                val uploader = resultMap[com.chaquo.python.PyObject.fromJava("uploader")]?.toString() ?: ""
                val duration = resultMap[com.chaquo.python.PyObject.fromJava("duration")]?.toString() ?: ""
                val errorMsg = resultMap[com.chaquo.python.PyObject.fromJava("error")]?.toString() ?: "Ошибка получения данных"

                if (success) {
                    val formatsPyList = resultMap[com.chaquo.python.PyObject.fromJava("formats")]?.asList()
                    val options = mutableListOf<VideoFormatOption>()

                    formatsPyList?.forEach { item ->
                        val itemMap = item.asMap()
                        options.add(
                            VideoFormatOption(
                                formatId = itemMap[com.chaquo.python.PyObject.fromJava("format_id")]?.toString() ?: "best",
                                label = itemMap[com.chaquo.python.PyObject.fromJava("label")]?.toString() ?: "Качество",
                                ext = itemMap[com.chaquo.python.PyObject.fromJava("ext")]?.toString() ?: "mp4",
                                size = itemMap[com.chaquo.python.PyObject.fromJava("size")]?.toString() ?: "Размер н/д",
                                isAudio = itemMap[com.chaquo.python.PyObject.fromJava("is_audio")]?.toBoolean() ?: false
                            )
                        )
                    }

                    val info = VideoInfo(
                        url = url,
                        title = title,
                        thumbnail = thumbnail,
                        uploader = uploader,
                        duration = duration,
                        formats = options
                    )

                    viewModelScope.launch(Dispatchers.Main) {
                        isLoading.value = false
                        videoInfoState.value = info
                    }
                } else {
                    viewModelScope.launch(Dispatchers.Main) {
                        isLoading.value = false
                        downloadStatus.value = "Ошибка"
                        statusMessage.value = errorMsg
                        Toast.makeText(getApplication(), "Ошибка: $errorMsg", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                viewModelScope.launch(Dispatchers.Main) {
                    isLoading.value = false
                    downloadStatus.value = "Ошибка"
                    statusMessage.value = e.message ?: "Ошибка получения данных"
                    Toast.makeText(getApplication(), "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun confirmDownload(option: VideoFormatOption) {
        val info = videoInfoState.value ?: return
        if (option.formatId == "thumbnail") {
            downloadThumbnail(info.thumbnail, info.title)
            return
        }
        val url = info.url
        videoInfoState.value = null

        val notifTitle = info.title.ifEmpty { "Загрузка медиа" }
        DownloadNotificationHelper.startProgressSession(
            context = getApplication(),
            title = notifTitle,
            subtitle = "Подготовка к скачиванию..."
        )

        val listener = object : PyDownloadProgressListener() {
            override fun onProgress(downloadedBytes: Long, totalBytes: Long, percent: Float, speedBytesPerSec: Long) {
                val frac = (percent / 100f).coerceIn(0f, 1f)
                downloadProgress.value = frac

                val downloadedStr = formatBytes(downloadedBytes)
                val totalStr = formatBytes(totalBytes)

                val speedStr = if (speedBytesPerSec < 1024 * 1024) {
                    "%.0f КБ/с".format(speedBytesPerSec / 1024.0)
                } else {
                    "%.1f МБ/с".format(speedBytesPerSec / (1024.0 * 1024.0))
                }

                val text = if (totalBytes > 0) {
                    "$downloadedStr из $totalStr (%.0f%%) • $speedStr".format(percent)
                } else {
                    "$downloadedStr • $speedStr"
                }

                activeDownloadProgressText.value = text
                DownloadNotificationHelper.showDownloadProgress(
                    context = getApplication(),
                    title = notifTitle,
                    progressText = text,
                    percent = percent.toInt().coerceIn(0, 100),
                    indeterminate = totalBytes <= 0L
                )
            }

            override fun isCancelled(): Boolean = cancelledFlag
        }
        currentProgressListener = listener

        activeDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            viewModelScope.launch(Dispatchers.Main) {
                isLoading.value = true
                isDownloading.value = true
                downloadProgress.value = 0f
                activeDownloadTitle.value = info.title.ifEmpty { "Загрузка видео..." }
                activeDownloadProgressText.value = "Подготовка к скачиванию..."
                downloadStatus.value = "Загрузка..."
                statusMessage.value = "Скачивание [${option.label}]..."
            }

            val hash = url.md5()
            val uniqueSuffix = (System.currentTimeMillis() % 100000L).toString()
            val baseName = "${hash}_$uniqueSuffix"
            currentHash = baseName
            val filename = "$baseName.${option.ext}"
            var targetFolder = downloadFolder.value
            if (targetFolder.isEmpty()) {
                targetFolder = DEFAULT_DOWNLOAD_PATH
            }
            val fullFilePath = "$targetFolder/$filename"
            currentFilePath = fullFilePath

            val dbItem = DownloadItem(
                url = url,
                title = info.title.ifEmpty { "Видео $hash" },
                filename = filename,
                filePath = fullFilePath,
                status = "DOWNLOADING"
            )
            val dbId = repository.insertDownload(dbItem).toInt()
            currentDbId = dbId

            var success = false
            var extractedTitle = info.title
            var actualFilePath = fullFilePath
            var actualFileSize = 0L
            var errorMessage = "Неизвестная ошибка"

            try {
                ensurePythonStarted()
                val py = Python.getInstance()
                val downloaderModule = py.getModule("downloader")
                val resultPyObject = downloaderModule.callAttr("download_video", url, targetFolder, filename, option.formatId, listener)
                val resultMap = resultPyObject.asMap()

                success = resultMap[com.chaquo.python.PyObject.fromJava("success")]?.toBoolean() ?: false
                val pyTitle = resultMap[com.chaquo.python.PyObject.fromJava("title")]?.toString() ?: ""
                if (pyTitle.isNotEmpty()) extractedTitle = pyTitle
                val pyFilePath = resultMap[com.chaquo.python.PyObject.fromJava("filepath")]?.toString() ?: ""
                if (pyFilePath.isNotEmpty()) {
                    actualFilePath = pyFilePath
                    currentFilePath = pyFilePath
                }
                val pyFileSize = resultMap[com.chaquo.python.PyObject.fromJava("filesize")]?.toLong() ?: 0L
                actualFileSize = if (pyFileSize > 0L) pyFileSize else java.io.File(actualFilePath).let { if (it.exists()) it.length() else 0L }
                errorMessage = resultMap[com.chaquo.python.PyObject.fromJava("error")]?.toString() ?: "Ошибка yt-dlp"
            } catch (e: Exception) {
                success = false
                errorMessage = e.message ?: "Ошибка загрузки"
            }

            if (listener.cancelledFlag || errorMessage == "DOWNLOAD_CANCELLED") {
                DownloadNotificationHelper.cancelProgressNotification(getApplication())
                deletePartialFiles(targetFolder, baseName, actualFilePath)
                repository.deleteDownloadById(dbId)
                return@launch
            }

            if (success) {
                try {
                    MediaScannerConnection.scanFile(
                        getApplication(),
                        arrayOf(actualFilePath),
                        null,
                        null
                    )
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            val updatedStatus = if (success) "COMPLETED" else "FAILED"
            val finalTitle = if (extractedTitle.isNotEmpty()) extractedTitle else "Видео $hash"
            val finalFileName = java.io.File(actualFilePath).name.ifEmpty { filename }
            val currentItem = allDownloads.value.find { it.id == dbId } ?: dbItem.copy(id = dbId)
            repository.updateDownload(currentItem.copy(
                status = updatedStatus,
                title = finalTitle,
                filename = finalFileName,
                filePath = actualFilePath,
                fileSize = actualFileSize
            ))

            if (success) {
                DownloadNotificationHelper.showDownloadCompleted(
                    context = getApplication(),
                    itemId = dbId,
                    title = finalTitle,
                    filePath = actualFilePath,
                    fileSizeBytes = actualFileSize
                )
            } else {
                DownloadNotificationHelper.showDownloadFailed(
                    context = getApplication(),
                    title = finalTitle,
                    errorMessage = errorMessage
                )
            }

            viewModelScope.launch(Dispatchers.Main) {
                isLoading.value = false
                isDownloading.value = false
                downloadProgress.value = 0f
                if (success) {
                    downloadStatus.value = "Готово к скачиванию"
                    statusMessage.value = "Скачивание успешно завершено"
                    urlInput.value = ""
                    Toast.makeText(getApplication(), "Скачивание завершено!", Toast.LENGTH_SHORT).show()
                } else {
                    downloadStatus.value = "Ошибка скачивания"
                    statusMessage.value = errorMessage
                    Toast.makeText(getApplication(), "Ошибка: $errorMessage", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun downloadThumbnail(thumbnailUrl: String, title: String) {
        val info = videoInfoState.value
        val url = thumbnailUrl.ifEmpty { info?.thumbnail.orEmpty() }
        val videoTitle = (if (title.isNotEmpty()) title else info?.title.orEmpty()).ifEmpty { "Обложка" }
        videoInfoState.value = null

        if (url.isEmpty()) {
            Toast.makeText(getApplication(), "Ссылка на обложку отсутствует", Toast.LENGTH_SHORT).show()
            return
        }

        activeDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            DownloadNotificationHelper.startProgressSession(
                context = getApplication(),
                title = "Обложка: $videoTitle",
                subtitle = "Сохранение обложки..."
            )

            viewModelScope.launch(Dispatchers.Main) {
                isLoading.value = true
                isDownloading.value = true
                downloadProgress.value = 0.3f
                activeDownloadTitle.value = "Загрузка обложки: $videoTitle"
                activeDownloadProgressText.value = "Сохранение обложки..."
                downloadStatus.value = "Загрузка..."
                statusMessage.value = "Скачивание обложки..."
            }

            val safeTitle = videoTitle.replace(Regex("[^a-zA-Z0-9а-яА-Я_\\-]"), "_").take(30)
            val hash = System.currentTimeMillis().toString().takeLast(6)
            val filename = "cover_${safeTitle}_$hash.jpg"

            var targetFolder = downloadFolder.value
            if (targetFolder.isEmpty()) {
                targetFolder = DEFAULT_DOWNLOAD_PATH
            }
            val folderFile = java.io.File(targetFolder)
            if (!folderFile.exists()) {
                folderFile.mkdirs()
            }
            val fullFilePath = "$targetFolder/$filename"

            val dbItem = DownloadItem(
                url = url,
                title = "Обложка: $videoTitle",
                filename = filename,
                filePath = fullFilePath,
                status = "DOWNLOADING"
            )
            val dbId = repository.insertDownload(dbItem).toInt()

            var success = false
            var fileSize = 0L
            var errorMessage = "Не удалось сохранить обложку"

            try {
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.instanceFollowRedirects = true
                conn.inputStream.use { input ->
                    java.io.File(fullFilePath).outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                val savedFile = java.io.File(fullFilePath)
                fileSize = if (savedFile.exists()) savedFile.length() else 0L
                success = fileSize > 0L
                if (success) {
                    try {
                        MediaScannerConnection.scanFile(
                            getApplication(),
                            arrayOf(fullFilePath),
                            null,
                            null
                        )
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Ошибка скачивания"
            }

            val savedItem = dbItem.copy(
                id = dbId,
                fileSize = fileSize,
                status = if (success) "COMPLETED" else "FAILED"
            )
            repository.updateDownload(savedItem)

            if (success) {
                DownloadNotificationHelper.showDownloadCompleted(
                    context = getApplication(),
                    itemId = dbId,
                    title = "Обложка: $videoTitle",
                    filePath = fullFilePath,
                    fileSizeBytes = fileSize
                )
            } else {
                DownloadNotificationHelper.showDownloadFailed(
                    context = getApplication(),
                    title = "Обложка: $videoTitle",
                    errorMessage = errorMessage
                )
            }

            viewModelScope.launch(Dispatchers.Main) {
                isLoading.value = false
                isDownloading.value = false
                downloadProgress.value = if (success) 1.0f else 0f
                if (success) {
                    downloadStatus.value = "Завершено"
                    statusMessage.value = "Обложка сохранена!"
                    Toast.makeText(getApplication(), "Обложка сохранена: $filename", Toast.LENGTH_SHORT).show()
                } else {
                    downloadStatus.value = "Ошибка"
                    statusMessage.value = "Ошибка: $errorMessage"
                    Toast.makeText(getApplication(), "Ошибка: $errorMessage", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun startSystemDownload(originalUrl: String, directUrl: String) {
        val context = getApplication<Application>()
        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

        // Create filenames matching screenshots
        val hash = originalUrl.md5()
        val filename = "$hash.mp4"
        val title = "Видео $hash"

        try {
            val request = DownloadManager.Request(Uri.parse(directUrl))
                .setTitle("Загрузка видео")
                .setDescription(filename)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            // Calculate relative save path
            val relativeDir = getRelativeDownloadDir()
            if (relativeDir.isEmpty()) {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
            } else {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$relativeDir/$filename")
            }

            // Insert placeholder item inside Database
            viewModelScope.launch(Dispatchers.IO) {
                val dbId = repository.insertDownload(
                    DownloadItem(
                        url = originalUrl,
                        title = title,
                        filename = filename,
                        filePath = "${downloadFolder.value}/$filename",
                        status = "DOWNLOADING"
                    )
                ).toInt()

                // Register standard download status listener
                monitorDownloadStatus(downloadManager, dbId)
            }

            Toast.makeText(context, "Загрузка началась", Toast.LENGTH_SHORT).show()

        } catch (e: Exception) {
            isLoading.value = false
            downloadStatus.value = "Ошибка системы"
            statusMessage.value = e.localizedMessage ?: "Не удалось запустить DownloadManager"
        }
    }

    private fun getRelativeDownloadDir(): String {
        val folder = downloadFolder.value
        val prefix = "/storage/emulated/0/Download"
        return if (folder.startsWith(prefix)) {
            folder.removePrefix(prefix).trimStart('/')
        } else {
            ""
        }
    }

    private fun monitorDownloadStatus(downloadManager: DownloadManager, dbId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            var downloading = true
            var checkCount = 0
            while (downloading && checkCount < 120) { // Timeout after 60 seconds
                delay(500)
                checkCount++
                
                val q = DownloadManager.Query()
                val cursor = downloadManager.query(q)
                if (cursor != null && cursor.moveToFirst()) {
                    var found = false
                    do {
                        val desc = cursor.getString(cursor.getColumnIndex(DownloadManager.COLUMN_DESCRIPTION) ?: 0)
                        val status = cursor.getInt(cursor.getColumnIndex(DownloadManager.COLUMN_STATUS) ?: 0)
                        
                        // Compare filename or description
                        val dbItem = allDownloads.value.find { it.id == dbId }
                        if (dbItem != null && desc == dbItem.filename) {
                            found = true
                            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                                repository.updateDownload(dbItem.copy(status = "COMPLETED"))
                                downloading = false
                                viewModelScope.launch(Dispatchers.Main) {
                                    isLoading.value = false
                                    downloadStatus.value = "Готово к скачиванию"
                                    statusMessage.value = "Скачивание успешно завершено"
                                }
                            } else if (status == DownloadManager.STATUS_FAILED) {
                                repository.updateDownload(dbItem.copy(status = "FAILED"))
                                downloading = false
                                viewModelScope.launch(Dispatchers.Main) {
                                    isLoading.value = false
                                    downloadStatus.value = "Сбой загрузки"
                                    statusMessage.value = "DownloadManager сообщил об ошибке"
                                }
                            }
                            break
                        }
                    } while (cursor.moveToNext())
                    cursor.close()
                    if (!found && !downloading) {
                        break
                    }
                } else {
                    cursor?.close()
                }
            }
            
            // Fallback: If timeout or loop ended, set to completed/checked
            if (downloading) {
                val dbItem = allDownloads.value.find { it.id == dbId }
                if (dbItem != null && dbItem.status == "DOWNLOADING") {
                    repository.updateDownload(dbItem.copy(status = "COMPLETED"))
                }
                viewModelScope.launch(Dispatchers.Main) {
                    isLoading.value = false
                    downloadStatus.value = "Готово к скачиванию"
                    statusMessage.value = "Вставьте ссылку и нажмите «Скачать»"
                }
            }
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 Б"
        return when {
            bytes < 1024 -> "$bytes Б"
            bytes < 1024 * 1024 -> "%.0f КБ".format(bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> "%.1f МБ".format(bytes / (1024.0 * 1024.0))
            else -> "%.2f ГБ".format(bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun String.md5(): String {
        return try {
            val md = MessageDigest.getInstance("MD5")
            val bytes = md.digest(this.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            this.hashCode().toString()
        }
    }
}
