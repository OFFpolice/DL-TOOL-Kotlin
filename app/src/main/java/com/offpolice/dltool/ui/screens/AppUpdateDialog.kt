package com.offpolice.dltool.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offpolice.dltool.ui.theme.AccentBlue
import com.offpolice.dltool.ui.theme.StatusGreen
import com.offpolice.dltool.ui.theme.TextGray
import com.offpolice.dltool.ui.theme.TextWhite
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
    val sizeText = if (updateInfo.apkSizeBytes > 0L) {
        GitHubUpdateManager.formatMb(updateInfo.apkSizeBytes)
    } else {
        ""
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = TextWhite,
        textContentColor = TextGray,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = "Обновление приложения",
                    tint = StatusGreen,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Обновление приложения",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (updateInfo.hasUpdate) {
                        "Доступна новая версия DL-TOOL!"
                    } else {
                        "Переустановить версию v${GitHubUpdateManager.normalizeVersion(updateInfo.latestVersion)}?"
                    },
                    color = TextWhite,
                    fontSize = 14.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Установлена:", fontSize = 11.sp, color = TextGray)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "v${GitHubUpdateManager.normalizeVersion(updateInfo.currentVersion)}",
                            fontSize = 14.sp,
                            color = TextWhite,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ArrowForward,
                        contentDescription = null,
                        tint = StatusGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Новая версия:", fontSize = 11.sp, color = TextGray)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "v${GitHubUpdateManager.normalizeVersion(updateInfo.latestVersion)}",
                            fontSize = 14.sp,
                            color = StatusGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (updateInfo.publishedAt.isNotEmpty() || sizeText.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (updateInfo.publishedAt.isNotEmpty()) {
                            Text(
                                text = "Дата релиза: ${updateInfo.publishedAt}",
                                fontSize = 11.sp,
                                color = TextGray
                            )
                        }
                        if (sizeText.isNotEmpty()) {
                            Text(
                                text = "APK: $sizeText",
                                fontSize = 11.sp,
                                color = TextGray
                            )
                        }
                    }
                }

                if (updateInfo.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Что нового:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextWhite
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 130.dp)
                            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = updateInfo.releaseNotes,
                            fontSize = 12.sp,
                            color = TextGray,
                            lineHeight = 17.sp
                        )
                    }
                }

                if (isDownloading) {
                    Spacer(modifier = Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = StatusGreen,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (progressText.isNotEmpty()) "Загрузка APK: $progressText" else "Подготовка загрузки APK...",
                        fontSize = 11.sp,
                        color = TextWhite
                    )
                }

                if (needsInstallPermission) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AccentBlue.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = AccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Разрешите установку приложений из этого источника в настройках Android, чтобы установить скачанный APK.",
                            fontSize = 11.sp,
                            color = TextWhite,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (needsInstallPermission) {
                Button(
                    onClick = onOpenInstallPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("grant_install_permission_button")
                ) {
                    Icon(imageVector = Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Разрешить", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onConfirmUpdate,
                    enabled = !isDownloading && updateInfo.apkUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_app_update_button")
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = TextWhite,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Загрузка...", color = TextWhite, fontSize = 13.sp)
                    } else {
                        Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasPendingApk) "Установить APK" else "Обновить",
                            color = TextWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_app_update_button")
                ) {
                    Text("Позже", color = TextGray, fontSize = 13.sp)
                }
            }
        }
    )
}
