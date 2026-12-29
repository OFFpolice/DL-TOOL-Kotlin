package com.offpolice.dltool.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.offpolice.dltool.R
import com.offpolice.dltool.ui.theme.*
import com.offpolice.dltool.update.AppUpdateInfo
import com.offpolice.dltool.update.GitHubUpdateManager

@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    isDownloading: Boolean,
    downloadProgress: Float,
    progressText: String,
    needsInstallPermission: Boolean,
    hasPendingApk: Boolean,
    onDismiss: () -> Unit,
    onConfirmUpdate: () -> Unit,
    onOpenInstallPermission: () -> Unit
) {
    val currentVer = remember(updateInfo.currentVersion) {
        GitHubUpdateManager.normalizeVersion(updateInfo.currentVersion)
    }
    val latestVer = remember(updateInfo.latestVersion) {
        GitHubUpdateManager.normalizeVersion(updateInfo.latestVersion)
    }
    val sizeText = remember(updateInfo.apkSizeBytes) {
        if (updateInfo.apkSizeBytes > 0L) GitHubUpdateManager.formatMb(updateInfo.apkSizeBytes) else ""
    }
    val cleanedNotes = remember(updateInfo.releaseNotes) {
        GitHubUpdateManager.sanitizeReleaseNotes(updateInfo.releaseNotes)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = downloadProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 200),
        label = "update_apk_progress"
    )

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassModalCard(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 500.dp)
                .wrapContentHeight(),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = 1.dp,
                                brush = liquidGlassBorderBrush(
                                    topAlpha = 0.56f,
                                    midAlpha = 0.14f,
                                    bottomAlpha = 0.28f
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_background),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Image(
                            painter = painterResource(id = R.drawable.ic_download_foreground_vector),
                            contentDescription = "Иконка DL-TOOL",
                            modifier = Modifier.requiredSize(76.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (updateInfo.hasUpdate) "Доступно обновление" else "Версия DL-TOOL",
                            color = TextWhite,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (updateInfo.hasUpdate) {
                                "DL-TOOL • Новая версия"
                            } else {
                                "Переустановить версию v$latestVer?"
                            },
                            color = TextGray,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isDownloading) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_app_update_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Закрыть",
                                tint = TextGray,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                GlassDivider()
                Spacer(modifier = Modifier.height(14.dp))

                // Version Comparison Inset Card
                GlassInsetSurface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.055f),
                    borderColor = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "ТЕКУЩАЯ",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp,
                                color = TextGray
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "v$currentVer",
                                fontSize = 15.sp,
                                color = TextWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(AccentCyan.copy(alpha = 0.18f))
                                .border(0.8.dp, AccentCyan.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = LightBlue,
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "НОВАЯ",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = LightBlue
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            GlassStatusPill(
                                text = "v$latestVer",
                                textColor = LightBlue,
                                tint = AccentCyan
                            )
                        }
                    }
                }

                // Release Metadata Chips
                if (updateInfo.publishedAt.isNotEmpty() || sizeText.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (updateInfo.publishedAt.isNotEmpty()) {
                            GlassInsetSurface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.055f),
                                borderColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        tint = LightBlue,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = updateInfo.publishedAt,
                                        fontSize = 11.sp,
                                        color = TextWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (sizeText.isNotEmpty()) {
                            GlassInsetSurface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.055f),
                                borderColor = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SdStorage,
                                        contentDescription = null,
                                        tint = LightBlue,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "APK • $sizeText",
                                        fontSize = 11.sp,
                                        color = TextWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Release Notes (Link-free)
                if (cleanedNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassInsetSurface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x66040A16),
                        borderColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlassIconBadge(tint = AccentCyan, size = 26.dp, cornerRadius = 8.dp) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = LightBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Что нового",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextWhite
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 155.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = cleanedNotes,
                                    fontSize = 12.5.sp,
                                    color = TextGray,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }

                // Download Progress
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassInsetSurface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        borderColor = AccentCyan.copy(alpha = 0.36f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (progressText.isNotEmpty()) "Загрузка: $progressText" else "Подготовка загрузки...",
                                    fontSize = 12.sp,
                                    color = TextWhite,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${(animatedProgress * 100).toInt()}%",
                                    fontSize = 12.sp,
                                    color = LightBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            GlassProgressBar(progress = animatedProgress, height = 7.dp)
                        }
                    }
                }

                // Install Permission Notice
                if (needsInstallPermission) {
                    Spacer(modifier = Modifier.height(12.dp))
                    GlassInsetSurface(
                        shape = RoundedCornerShape(16.dp),
                        color = AccentBlue.copy(alpha = 0.16f),
                        borderColor = AccentCyan.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = LightBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Разрешите установку приложений из этого источника в настройках Android, чтобы установить APK.",
                                fontSize = 12.sp,
                                color = TextWhite,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isDownloading) {
                        GlassSecondaryButton(
                            onClick = onDismiss,
                            contentColor = TextGray,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dismiss_app_update_button")
                        ) {
                            Text("Позже", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (needsInstallPermission) {
                        GlassPrimaryButton(
                            onClick = onOpenInstallPermission,
                            modifier = Modifier
                                .weight(1.45f)
                                .testTag("grant_install_permission_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Разрешить", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        GlassPrimaryButton(
                            onClick = onConfirmUpdate,
                            enabled = !isDownloading && updateInfo.apkUrl.isNotBlank(),
                            modifier = Modifier
                                .weight(1.45f)
                                .testTag("confirm_app_update_button")
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Загрузка...", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasPendingApk) "Установить APK" else "Обновить",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
