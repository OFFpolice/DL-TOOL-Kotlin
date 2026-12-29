package com.offpolice.dltool.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.offpolice.dltool.data.DownloadItem
import com.offpolice.dltool.ui.DownloadViewModel
import com.offpolice.dltool.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class SavedMediaType {
    VIDEO,
    AUDIO,
    IMAGE
}

private data class ResolvedMediaInfo(
    val file: File?,
    val mediaType: SavedMediaType,
    val extension: String,
    val fileSizeBytes: Long,
    val previewBitmap: Bitmap?,
    val durationText: String
)

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val AUDIO_EXTENSIONS = setOf("m4a", "mp3", "aac", "wav", "flac", "ogg", "opus")

@Composable
fun HistoryScreen(
    viewModel: DownloadViewModel,
    modifier: Modifier = Modifier
) {
    val downloads by viewModel.allDownloads.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppHeaderTitle()

            AnimatedVisibility(
                visible = downloads.isNotEmpty(),
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally()
            ) {
                GlassSecondaryButton(
                    onClick = { viewModel.clearHistory() },
                    shape = CircleShape,
                    contentColor = LightBlue,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("clear_history_button")
                ) {
                    Text(
                        text = "Очистить все",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LightBlue
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Crossfade(
            targetState = downloads.isEmpty(),
            animationSpec = tween(durationMillis = 300),
            label = "downloads_crossfade",
            modifier = Modifier.weight(1f)
        ) { isEmpty ->
            if (isEmpty) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(28.dp),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 32.dp),
                        modifier = Modifier.widthIn(max = 320.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            GlassIconBadge(tint = AccentCyan, size = 64.dp, cornerRadius = 20.dp) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Сохранено",
                                    tint = LightBlue,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Сохраненных файлов пока нет",
                                color = TextWhite,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Скачанные видео, аудио и обложки появятся здесь",
                                color = TextGray,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 112.dp)
                ) {
                    items(downloads, key = { it.id }) { item ->
                        SavedItemCard(
                            item = item,
                            onClick = { openDownloadedFile(context, item) },
                            onDelete = { viewModel.deleteItem(item.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedMediaThumbnail(
    mediaInfo: ResolvedMediaInfo,
    modifier: Modifier = Modifier
) {
    val bitmap = mediaInfo.previewBitmap
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(GlassBaseInset)
            .border(1.dp, Color.White.copy(alpha = 0.20f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = when (mediaInfo.mediaType) {
                    SavedMediaType.IMAGE -> "Превью обложки"
                    SavedMediaType.AUDIO -> "Обложка аудио"
                    SavedMediaType.VIDEO -> "Превью видео"
                },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (mediaInfo.mediaType == SavedMediaType.VIDEO) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        } else {
            val (icon, tint) = when (mediaInfo.mediaType) {
                SavedMediaType.AUDIO -> Icons.Default.Audiotrack to StatusGreen
                SavedMediaType.IMAGE -> Icons.Default.Image to LightBlue
                SavedMediaType.VIDEO -> Icons.Default.PlayArrow to AccentCyan
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }

        if (mediaInfo.durationText.isNotEmpty()) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
            ) {
                Text(
                    text = mediaInfo.durationText,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
fun SavedItemCard(
    item: DownloadItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initialExt = remember(item.filePath, item.filename) {
        val fromPath = item.filePath.substringAfterLast('.', "").lowercase()
        val fromName = item.filename.substringAfterLast('.', "").lowercase()
        fromPath.ifBlank { fromName }
    }
    val initialType = remember(initialExt, item.title) {
        detectMediaType(initialExt, item.title)
    }

    val mediaState = produceState(
        initialValue = ResolvedMediaInfo(
            file = null,
            mediaType = initialType,
            extension = initialExt,
            fileSizeBytes = item.fileSize,
            previewBitmap = null,
            durationText = ""
        ),
        key1 = item.id,
        key2 = item.filePath,
        key3 = item.status
    ) {
        value = withContext(Dispatchers.IO) {
            resolveMediaInfo(item)
        }
    }

    val mediaInfo = mediaState.value

    Row(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(
                shape = RoundedCornerShape(18.dp),
                baseTint = GlassBaseDark,
                sheenAlpha = 0.11f,
                bottomTintAlpha = 0.05f,
                borderTopAlpha = 0.34f,
                shadowElevation = 8.dp
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("saved_item_card_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SavedMediaThumbnail(
            mediaInfo = mediaInfo,
            modifier = Modifier.size(width = 76.dp, height = 54.dp)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title.ifEmpty { item.filename },
                color = TextWhite,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(5.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                val statusLabel = when (item.status) {
                    "COMPLETED" -> when (mediaInfo.mediaType) {
                        SavedMediaType.AUDIO -> "Аудио"
                        SavedMediaType.IMAGE -> "Обложка"
                        SavedMediaType.VIDEO -> "Видео"
                    }
                    "FAILED" -> "Ошибка"
                    else -> "Загрузка..."
                }
                val statusColor = when (item.status) {
                    "COMPLETED" -> StatusGreen
                    "FAILED" -> StatusRed
                    else -> AccentCyan
                }

                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )

                if (item.status == "COMPLETED") {
                    if (mediaInfo.extension.isNotBlank()) {
                        Text(text = " • ", color = TextMuted, fontSize = 11.sp)
                        Text(
                            text = mediaInfo.extension.uppercase(),
                            color = LightBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Text(text = " • ", color = TextMuted, fontSize = 11.sp)
                    val sizeText = when {
                        mediaInfo.file == null -> "Файл не найден"
                        mediaInfo.fileSizeBytes > 0L -> formatSavedFileSize(mediaInfo.fileSizeBytes)
                        else -> "0 Б"
                    }
                    Text(
                        text = sizeText,
                        color = TextGray,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("delete_saved_item_${item.id}")
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Удалить",
                tint = TextGray,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun detectMediaType(extension: String, title: String): SavedMediaType {
    val ext = extension.lowercase()
    return when {
        ext in IMAGE_EXTENSIONS || title.startsWith("Обложка:") -> SavedMediaType.IMAGE
        ext in AUDIO_EXTENSIONS -> SavedMediaType.AUDIO
        else -> SavedMediaType.VIDEO
    }
}

private fun resolveMediaInfo(item: DownloadItem): ResolvedMediaInfo {
    val file = findExistingFile(item)
    val ext = (file?.extension?.takeIf { it.isNotBlank() }
        ?: item.filePath.substringAfterLast('.', "").takeIf { it.isNotBlank() }
        ?: item.filename.substringAfterLast('.', "")).lowercase()
    val mediaType = detectMediaType(ext, item.title)
    val fileSize = when {
        file != null && file.exists() -> file.length()
        else -> item.fileSize
    }

    var previewBitmap: Bitmap? = null
    var durationText = ""

    if (file != null && file.exists() && file.length() > 0L) {
        when (mediaType) {
            SavedMediaType.IMAGE -> {
                previewBitmap = decodeSampledBitmap(file.absolutePath, 240, 180)
            }
            SavedMediaType.VIDEO -> {
                var retriever: MediaMetadataRetriever? = null
                try {
                    retriever = MediaMetadataRetriever()
                    retriever.setDataSource(file.absolutePath)
                    val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    if (durationMs > 0L) {
                        durationText = formatDurationMs(durationMs)
                    }
                    val frameTimeUs = if (durationMs > 2000L) 1_000_000L else 0L
                    previewBitmap = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                } catch (_: Exception) {
                    previewBitmap = null
                } finally {
                    try {
                        retriever?.release()
                    } catch (_: Exception) {}
                }
            }
            SavedMediaType.AUDIO -> {
                var retriever: MediaMetadataRetriever? = null
                try {
                    retriever = MediaMetadataRetriever()
                    retriever.setDataSource(file.absolutePath)
                    val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    if (durationMs > 0L) {
                        durationText = formatDurationMs(durationMs)
                    }
                    val embedded = retriever.embeddedPicture
                    if (embedded != null && embedded.isNotEmpty()) {
                        previewBitmap = BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
                    }
                } catch (_: Exception) {
                    previewBitmap = null
                } finally {
                    try {
                        retriever?.release()
                    } catch (_: Exception) {}
                }
            }
        }
    }

    return ResolvedMediaInfo(
        file = file,
        mediaType = mediaType,
        extension = ext,
        fileSizeBytes = fileSize,
        previewBitmap = previewBitmap,
        durationText = durationText
    )
}

private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        var inSampleSize = 1
        val halfHeight = options.outHeight / 2
        val halfWidth = options.outWidth / 2
        while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
            inSampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        BitmapFactory.decodeFile(path, decodeOptions)
    } catch (_: Exception) {
        null
    }
}

private fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).toInt()
    val s = totalSec % 60
    val m = (totalSec / 60) % 60
    val h = totalSec / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun formatSavedFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes Б"
        bytes < 1024 * 1024 -> "%.0f КБ".format(bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> "%.1f МБ".format(bytes / (1024.0 * 1024.0))
        else -> "%.2f ГБ".format(bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

fun findExistingFile(item: DownloadItem): File? {
    val f1 = File(item.filePath)
    if (f1.exists() && f1.isFile) return f1

    val baseName = File(item.filename).nameWithoutExtension
    val parentDir = f1.parentFile
    if (baseName.isNotEmpty() && parentDir != null && parentDir.exists() && parentDir.isDirectory) {
        val sibling = parentDir.listFiles()?.firstOrNull { candidate ->
            candidate.isFile &&
                candidate.nameWithoutExtension == baseName &&
                !candidate.name.endsWith(".part") &&
                !candidate.name.endsWith(".ytdl")
        }
        if (sibling != null) return sibling
    }

    val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val f2 = File(publicDir, item.filename)
    if (f2.exists() && f2.isFile) return f2

    val dlToolDir = File(publicDir, "DL-TOOL/${item.filename}")
    if (dlToolDir.exists() && dlToolDir.isFile) return dlToolDir

    val dlToolFolder = File(publicDir, "DL-TOOL")
    if (baseName.isNotEmpty() && dlToolFolder.exists() && dlToolFolder.isDirectory) {
        val fallbackSibling = dlToolFolder.listFiles()?.firstOrNull { candidate ->
            candidate.isFile &&
                candidate.nameWithoutExtension == baseName &&
                !candidate.name.endsWith(".part") &&
                !candidate.name.endsWith(".ytdl")
        }
        if (fallbackSibling != null) return fallbackSibling
    }

    val dlToolOldDir = File(publicDir, "DL-TOOL/video/${item.filename}")
    if (dlToolOldDir.exists() && dlToolOldDir.isFile) return dlToolOldDir

    return null
}

fun openDownloadedFile(context: Context, item: DownloadItem) {
    try {
        val file = findExistingFile(item)
        if (file == null || !file.exists()) {
            Toast.makeText(context, "Файл не найден на устройстве", Toast.LENGTH_SHORT).show()
            return
        }

        val uri: Uri = try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        } catch (e: Exception) {
            Uri.fromFile(file)
        }

        val ext = file.extension.lowercase()
        val mimeType = when (ext) {
            in IMAGE_EXTENSIONS -> "image/*"
            in AUDIO_EXTENSIONS -> "audio/*"
            else -> "video/*"
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Открыть файл"))
    } catch (e: Exception) {
        Toast.makeText(context, "Не удалось открыть файл: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}
