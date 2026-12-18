package com.offpolice.dltool

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.offpolice.dltool.ui.DownloadViewModel
import com.offpolice.dltool.ui.screens.*
import com.offpolice.dltool.ui.theme.*
import com.offpolice.dltool.update.GitHubUpdateManager
import com.offpolice.dltool.update.UpdateNotificationHelper

class MainActivity : ComponentActivity() {

    private val viewModel: DownloadViewModel by viewModels()
    private var skipSplashFromNotification = false

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_APP_UPDATE, false) == true) {
            skipSplashFromNotification = true
            intent.removeExtra(UpdateNotificationHelper.EXTRA_OPEN_APP_UPDATE)
            viewModel.openUpdateFromNotification()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)
        setContent {
            val context = LocalContext.current
            val showAppUpdateDialog by viewModel.showAppUpdateDialog.collectAsState()
            val appUpdateInfo by viewModel.appUpdateInfo.collectAsState()
            val isDownloadingAppUpdate by viewModel.isDownloadingAppUpdate.collectAsState()
            val appUpdateDownloadProgress by viewModel.appUpdateDownloadProgress.collectAsState()
            val appUpdateProgressText by viewModel.appUpdateProgressText.collectAsState()
            val needsInstallPermission by viewModel.needsInstallPermission.collectAsState()
            val pendingInstallApkFile by viewModel.pendingInstallApkFile.collectAsState()

            val installPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.retryInstallPendingApk()
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.onNotificationPermissionGranted()
                }
            }

            MyApplicationTheme {
                var showSplash by remember { mutableStateOf(!skipSplashFromNotification) }
                var requestedNotifPermission by remember { mutableStateOf(false) }

                LaunchedEffect(showSplash) {
                    if (!showSplash && !requestedNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        requestedNotifPermission = true
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                Crossfade(
                    targetState = showSplash,
                    animationSpec = tween(durationMillis = 400),
                    label = "splash_crossfade"
                ) { isSplash ->
                    if (isSplash) {
                        SplashScreen(onSplashFinished = { showSplash = false })
                    } else {
                        MainAppLayout(viewModel = viewModel)
                    }
                }

                if (showAppUpdateDialog && appUpdateInfo != null) {
                    val updateInfo = appUpdateInfo!!
                    AppUpdateDialog(
                        updateInfo = updateInfo,
                        isDownloading = isDownloadingAppUpdate,
                        downloadProgress = appUpdateDownloadProgress,
                        progressText = appUpdateProgressText,
                        needsInstallPermission = needsInstallPermission,
                        hasPendingApk = pendingInstallApkFile?.exists() == true,
                        onDismiss = { viewModel.dismissAppUpdateDialog() },
                        onConfirmUpdate = { viewModel.downloadAndInstallAppUpdate() },
                        onOpenInstallPermission = {
                            installPermissionLauncher.launch(
                                GitHubUpdateManager.createInstallUnknownAppsIntent(context)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MainAppLayout(viewModel: DownloadViewModel) {
    val tabStack = remember { mutableStateListOf(0) }
    val selectedTab = tabStack.lastOrNull() ?: 0

    fun selectTab(tab: Int) {
        if (selectedTab != tab) {
            tabStack.add(tab)
        }
    }

    BackHandler(enabled = tabStack.size > 1) {
        tabStack.removeAt(tabStack.size - 1)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            TelegramStyleBottomBar(
                selectedTab = selectedTab,
                onTabSelected = { selectTab(it) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInHorizontally { width -> width / 3 } + fadeIn(animationSpec = tween(250)))
                            .togetherWith(slideOutHorizontally { width -> -width / 3 } + fadeOut(animationSpec = tween(200)))
                    } else {
                        (slideInHorizontally { width -> -width / 3 } + fadeIn(animationSpec = tween(250)))
                            .togetherWith(slideOutHorizontally { width -> width / 3 } + fadeOut(animationSpec = tween(200)))
                    }
                },
                label = "tab_content_transition"
            ) { tab ->
                when (tab) {
                    0 -> DownloadScreen(
                        viewModel = viewModel,
                        onNavigateToHistory = { selectTab(1) }
                    )
                    1 -> HistoryScreen(viewModel = viewModel)
                    2 -> AboutScreen()
                    3 -> SettingsScreen(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun TelegramStyleBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 46.dp, end = 46.dp, bottom = 20.dp, top = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(elevation = 12.dp, shape = CircleShape, clip = false),
            shape = CircleShape,
            color = Color(0xFF1C2229),
            tonalElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelegramNavItem(
                    label = "Скачать",
                    selected = selectedTab == 0,
                    selectedIcon = Icons.Filled.Download,
                    unselectedIcon = Icons.Outlined.Download,
                    onClick = { onTabSelected(0) }
                )
                TelegramNavItem(
                    label = "Сохранено",
                    selected = selectedTab == 1,
                    selectedIcon = Icons.Filled.Bookmark,
                    unselectedIcon = Icons.Outlined.BookmarkBorder,
                    onClick = { onTabSelected(1) }
                )
                TelegramNavItem(
                    label = "О нас",
                    selected = selectedTab == 2,
                    selectedIcon = Icons.Filled.Info,
                    unselectedIcon = Icons.Outlined.Info,
                    onClick = { onTabSelected(2) }
                )
                TelegramNavItem(
                    label = "Настройки",
                    selected = selectedTab == 3,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    onClick = { onTabSelected(3) }
                )
            }
        }
    }
}

@Composable
private fun RowScope.TelegramNavItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    onClick: () -> Unit
) {
    val activeCyanBlue = Color(0xFF33A9EE)
    val activePillBgColor = Color(0xFF243B52)
    val unselectedWhite = Color(0xFFFFFFFF)

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.92f)
                .background(
                    color = if (selected) activePillBgColor else Color.Transparent,
                    shape = CircleShape
                )
                .padding(vertical = 6.dp)
        ) {
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = if (selected) activeCyanBlue else unselectedWhite,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) activeCyanBlue else unselectedWhite,
                maxLines = 1
            )
        }
    }
}
