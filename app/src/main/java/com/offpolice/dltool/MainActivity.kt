package com.offpolice.dltool

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offpolice.dltool.ui.DownloadViewModel
import com.offpolice.dltool.ui.screens.*
import com.offpolice.dltool.ui.theme.*
import com.offpolice.dltool.update.GitHubUpdateManager

class MainActivity : ComponentActivity() {

    private val viewModel: DownloadViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val showAppUpdateDialog by viewModel.showAppUpdateDialog.collectAsState()
            val appUpdateInfo by viewModel.appUpdateInfo.collectAsState()
            val isDownloadingAppUpdate by viewModel.isDownloadingAppUpdate.collectAsState()
            val appUpdateDownloadProgress by viewModel.appUpdateDownloadProgress.collectAsState()
            val appUpdateProgressText by viewModel.appUpdateProgressText.collectAsState()
            val needsInstallPermission by viewModel.needsInstallPermission.collectAsState()
            val pendingInstallApkFile by viewModel.pendingInstallApkFile.collectAsState()

            val showYtDlpUpdateDialog by viewModel.showYtDlpUpdateDialog.collectAsState()
            val ytDlpUpdateInfo by viewModel.ytDlpUpdateInfo.collectAsState()
            val isUpdatingYtDlp by viewModel.isUpdatingYtDlp.collectAsState()
            val ytDlpUpdateProgress by viewModel.ytDlpUpdateProgress.collectAsState()
            val ytDlpUpdateProgressText by viewModel.ytDlpUpdateProgressText.collectAsState()

            val installPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.retryInstallPendingApk()
            }

            MyApplicationTheme {
                LiquidGlassBackground {
                    var showSplash by remember { mutableStateOf(true) }

                    Crossfade(
                        targetState = showSplash,
                        animationSpec = tween(durationMillis = 420),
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

                    if (showYtDlpUpdateDialog && ytDlpUpdateInfo != null) {
                        val info = ytDlpUpdateInfo!!
                        YtDlpUpdateDialog(
                            updateInfo = info,
                            isUpdating = isUpdatingYtDlp,
                            updateProgress = ytDlpUpdateProgress,
                            progressText = ytDlpUpdateProgressText,
                            onDismiss = { viewModel.dismissYtDlpUpdateDialog() },
                            onConfirmUpdate = { viewModel.installYtDlpUpdate() }
                        )
                    }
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

    Box(modifier = Modifier.fillMaxSize()) {
        // Screen content extends edge-to-edge behind the floating Liquid Glass dock
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally { width -> width / 4 } + fadeIn(animationSpec = tween(260)))
                        .togetherWith(slideOutHorizontally { width -> -width / 4 } + fadeOut(animationSpec = tween(200)))
                } else {
                    (slideInHorizontally { width -> -width / 4 } + fadeIn(animationSpec = tween(260)))
                        .togetherWith(slideOutHorizontally { width -> width / 4 } + fadeOut(animationSpec = tween(200)))
                }
            },
            label = "tab_content_transition"
        ) { tab ->
            when (tab) {
                0 -> DownloadScreen(viewModel = viewModel)
                1 -> HistoryScreen(viewModel = viewModel)
                2 -> AboutScreen()
                3 -> SettingsScreen(viewModel = viewModel)
            }
        }

        // Subtle atmospheric fade mask under floating glass dock for effortless legibility
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(110.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            DarkBgDeep.copy(alpha = 0.55f),
                            DarkBgDeep.copy(alpha = 0.78f)
                        )
                    )
                )
        )

        LiquidGlassBottomBar(
            selectedTab = selectedTab,
            onTabSelected = { selectTab(it) },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

private data class NavDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@Composable
fun LiquidGlassBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val destinations = remember {
        listOf(
            NavDestination("Скачать", Icons.Filled.Download, Icons.Outlined.Download, "nav_download"),
            NavDestination("Сохранено", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "nav_saved"),
            NavDestination("О нас", Icons.Filled.Info, Icons.Outlined.Info, "nav_about"),
            NavDestination("Настройки", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 14.dp, top = 6.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .height(66.dp)
                .shadow(
                    elevation = 22.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.65f),
                    spotColor = OrbCyan.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xB8182742),
                            Color(0xCC0A1324)
                        )
                    )
                )
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.04f),
                            GlassCyanHighlight.copy(alpha = 0.09f)
                        )
                    )
                )
                .border(
                    width = 1.1.dp,
                    brush = liquidGlassBorderBrush(
                        topAlpha = 0.56f,
                        midAlpha = 0.14f,
                        bottomAlpha = 0.28f,
                        accentTint = GlassCyanHighlight
                    ),
                    shape = CircleShape
                )
                .padding(5.dp)
        ) {
            val itemWidth = maxWidth / destinations.size
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedTab,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "liquid_nav_indicator"
            )

            // Sliding luminous liquid glass pill indicator
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF38BDF8).copy(alpha = 0.34f),
                                Color(0xFF2563EB).copy(alpha = 0.28f)
                            )
                        )
                    )
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        )
                    )
                    .border(
                        width = 0.9.dp,
                        brush = liquidGlassBorderBrush(
                            topAlpha = 0.60f,
                            midAlpha = 0.16f,
                            bottomAlpha = 0.30f,
                            accentTint = GlassCyanHighlight
                        ),
                        shape = CircleShape
                    )
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEachIndexed { index, dest ->
                    val isSelected = selectedTab == index
                    val iconColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White else TextGray.copy(alpha = 0.85f),
                        animationSpec = tween(200),
                        label = "nav_icon_tint"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .testTag(dest.tag)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onTabSelected(index) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label,
                                tint = iconColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dest.label,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = iconColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
