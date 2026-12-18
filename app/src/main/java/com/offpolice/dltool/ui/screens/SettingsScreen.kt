package com.offpolice.dltool.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.offpolice.dltool.notifications.NotificationChannels
import com.offpolice.dltool.ui.DownloadViewModel
import com.offpolice.dltool.ui.theme.*
import com.offpolice.dltool.update.GitHubUpdateManager

@Composable
fun SettingsScreen(
    viewModel: DownloadViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val savedFolder by viewModel.downloadFolder.collectAsState()
    var showFolderPickerDialog by remember { mutableStateOf(false) }

    val defaultPath = remember { DownloadViewModel.DEFAULT_DOWNLOAD_PATH }
    val isDefault = savedFolder == defaultPath

    var systemNotificationsAllowed by remember {
        mutableStateOf(NotificationChannels.hasNotificationPermission(context))
    }
    var showPermissionRationaleDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemNotificationsAllowed = NotificationChannels.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }

            val path = uri.path ?: uri.toString()
            val resolvedPath = if (path.contains("primary:")) {
                val relative = path.substringAfter("primary:")
                val root = Environment.getExternalStorageDirectory().absolutePath
                "$root/$relative"
            } else {
                uri.toString()
            }
            viewModel.saveDownloadFolder(resolvedPath)
        }
    }

    val scrollState = rememberScrollState()
    val appVersion = remember(context) { GitHubUpdateManager.getCurrentVersionName(context) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        context.getSharedPreferences(NotificationChannels.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(NotificationChannels.KEY_NOTIF_PERMISSION_ASKED, true)
            .apply()
        systemNotificationsAllowed = NotificationChannels.hasNotificationPermission(context)
        if (granted) {
            viewModel.onNotificationPermissionGranted()
        }
    }

    fun requestNotificationPermissionOrOpenSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationChannels.isRuntimePermissionGranted(context)
        ) {
            val prefs = context.getSharedPreferences(NotificationChannels.PREFS_NAME, Context.MODE_PRIVATE)
            val alreadyAsked = prefs.getBoolean(NotificationChannels.KEY_NOTIF_PERMISSION_ASKED, false)
            if (NotificationChannels.shouldShowRationale(context)) {
                showPermissionRationaleDialog = true
            } else if (!alreadyAsked) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                NotificationChannels.openSystemNotificationSettings(context)
            }
        } else if (!NotificationChannels.hasNotificationPermission(context)) {
            NotificationChannels.openSystemNotificationSettings(context)
        }
    }

    val isAppAutoCheck by viewModel.isAppAutoCheckEnabled.collectAsState()
    val isDownloadNotificationsEnabled by viewModel.isDownloadNotificationsEnabled.collectAsState()
    val appUpdateInfo by viewModel.appUpdateInfo.collectAsState()
    val isCheckingAppUpdate by viewModel.isCheckingAppUpdate.collectAsState()
    val isDownloadingAppUpdate by viewModel.isDownloadingAppUpdate.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(16.dp)
    ) {
        AppHeaderTitle()

        Spacer(modifier = Modifier.height(20.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(AccentBlue.copy(alpha = 0.15f), shape = RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = "App Auto Update",
                            tint = AccentBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Обновление приложения",
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Проверять наличия последней версии приложения при запуске",
                            color = TextGray,
                            fontSize = 12.sp
                        )
                    }

                    Switch(
                        checked = isAppAutoCheck,
                        onCheckedChange = { enabled ->
                            viewModel.setAppAutoCheckEnabled(enabled)
                            if (enabled && !NotificationChannels.hasNotificationPermission(context)) {
                                requestNotificationPermissionOrOpenSettings()
                            }
                        },
                        modifier = Modifier.testTag("app_update_auto_check_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextWhite,
                            checkedTrackColor = AccentBlue,
                            uncheckedThumbColor = TextGray,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hasAppUpdate = appUpdateInfo?.hasUpdate == true
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(
                                if (hasAppUpdate) StatusGreen.copy(alpha = 0.15f) else LightBlue.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (hasAppUpdate) Icons.Default.SystemUpdate else Icons.Default.Verified,
                            contentDescription = "App version",
                            tint = if (hasAppUpdate) StatusGreen else LightBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DL-TOOL",
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        if (hasAppUpdate && appUpdateInfo != null) {
                            Text(
                                text = "Доступно: v${appUpdateInfo!!.latestVersion} (сейчас: v$appVersion)",
                                color = StatusGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                text = "Версия: v$appVersion",
                                color = TextGray,
                                fontSize = 12.sp
                            )
                        }
                        if (!appUpdateInfo?.publishedAt.isNullOrEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Дата релиза: ${appUpdateInfo?.publishedAt}",
                                color = TextGray.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                        }
                        if (!appUpdateInfo?.lastCheckTime.isNullOrEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Проверено: ${appUpdateInfo?.lastCheckTime}",
                                color = TextGray.copy(alpha = 0.7f),
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                if (isCheckingAppUpdate || isDownloadingAppUpdate) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = AccentBlue,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isDownloadingAppUpdate) "Загрузка APK обновления..." else "Проверка наличия новой версии...",
                            fontSize = 12.sp,
                            color = TextWhite
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = { viewModel.checkAppUpdate(isManual = true) },
                    enabled = !isCheckingAppUpdate && !isDownloadingAppUpdate,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextWhite),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("check_app_update_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = TextWhite
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Проверить", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                if (systemNotificationsAllowed) StatusGreen.copy(alpha = 0.15f)
                                else AccentBlue.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (systemNotificationsAllowed) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                            contentDescription = "Статус уведомлений",
                            tint = if (systemNotificationsAllowed) StatusGreen else LightBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Уведомления о загрузках",
                            color = TextWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (systemNotificationsAllowed) {
                                "Прогресс скачивания и готовые файлы в шторке"
                            } else {
                                "Системное разрешение отключено — включите в настройках"
                            },
                            color = if (systemNotificationsAllowed) TextGray else LightBlue,
                            fontSize = 12.sp
                        )
                    }

                    Switch(
                        checked = isDownloadNotificationsEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.setDownloadNotificationsEnabled(enabled)
                            if (enabled && !NotificationChannels.hasNotificationPermission(context)) {
                                requestNotificationPermissionOrOpenSettings()
                            }
                        },
                        modifier = Modifier.testTag("download_notifications_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextWhite,
                            checkedTrackColor = AccentBlue,
                            uncheckedThumbColor = TextGray,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (!systemNotificationsAllowed) {
                    Button(
                        onClick = { requestNotificationPermissionOrOpenSettings() },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("enable_system_notifications_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = TextWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Разрешить уведомления", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedButton(
                    onClick = { NotificationChannels.openSystemNotificationSettings(context) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextWhite),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("system_notification_settings_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = LightBlue
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Каналы и звук в системе", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(AccentBlue.copy(alpha = 0.15f), shape = RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderSpecial,
                                contentDescription = "Folder",
                                tint = AccentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Путь загрузки:",
                                color = TextGray,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val displayPath = savedFolder.removePrefix("/")
                            Text(
                                text = displayPath,
                                color = TextWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showFolderPickerDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("browse_folder_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Browse Folders",
                            tint = TextWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Обзор",
                            color = TextWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = { safLauncher.launch(null) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("system_folder_picker_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextWhite),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = "System Picker",
                            tint = LightBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "С.П.А",
                            color = TextWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (!isDefault) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { viewModel.restoreDefaultFolder() },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .heightIn(min = 48.dp)
                            .testTag("reset_folder_button"),
                        colors = ButtonDefaults.textButtonColors(contentColor = LightBlue)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Сбросить в Download/DL-TOOL",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (showPermissionRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionRationaleDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Разрешение на уведомления",
                    color = TextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Уведомления нужны, чтобы вы видели прогресс скачивания в фоне, могли сразу открыть готовый файл и не пропускали новые версии DL-TOOL.",
                    color = TextGray,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionRationaleDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Продолжить", color = TextWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showPermissionRationaleDialog = false },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Отмена", color = TextGray)
                }
            }
        )
    }

    if (showFolderPickerDialog) {
        FolderPickerDialog(
            initialPath = savedFolder,
            onDismiss = { showFolderPickerDialog = false },
            onFolderSelected = { selectedPath ->
                viewModel.saveDownloadFolder(selectedPath)
                showFolderPickerDialog = false
            }
        )
    }
}
