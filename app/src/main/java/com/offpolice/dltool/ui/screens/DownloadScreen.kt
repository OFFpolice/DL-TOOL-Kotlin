package com.offpolice.dltool.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offpolice.dltool.ui.DownloadViewModel
import com.offpolice.dltool.ui.theme.*

@Composable
fun DownloadScreen(
    viewModel: DownloadViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val urlVal by viewModel.urlInput.collectAsState()
    val loadingState by viewModel.isLoading.collectAsState()
    val videoInfo by viewModel.videoInfoState.collectAsState()
    val isDownloading by viewModel.isDownloading.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val activeTitle by viewModel.activeDownloadTitle.collectAsState()
    val activeProgressText by viewModel.activeDownloadProgressText.collectAsState()

    val animatedProgress by animateFloatAsState(
        targetValue = downloadProgress,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "smooth_download_progress"
    )

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    if (urlVal.isNotEmpty()) {
        BackHandler {
            viewModel.onUrlChange("")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                })
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 112.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppHeaderTitle()
            GlassStatusPill(
                text = "1200+ сайтов",
                textColor = LightBlue,
                tint = AccentCyan
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally),
            shape = RoundedCornerShape(26.dp),
            contentPadding = PaddingValues(18.dp)
        ) {
            Text(
                text = "Вставьте ссылку на медиа",
                color = TextGray,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
            )

            GlassInsetSurface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x80040A16),
                borderColor = if (urlVal.isNotEmpty()) AccentCyan.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
            ) {
                TextField(
                    value = urlVal,
                    onValueChange = { viewModel.onUrlChange(it) },
                    placeholder = {
                        Text(
                            text = "https://...",
                            color = TextMuted,
                            fontSize = 15.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = null,
                            tint = if (urlVal.isNotEmpty()) AccentCyan else TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = if (urlVal.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { viewModel.onUrlChange("") },
                                modifier = Modifier.testTag("clear_url_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Очистить",
                                    tint = TextGray,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("url_input_field"),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite,
                        cursorColor = AccentCyan
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        viewModel.downloadVideo()
                    })
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassSecondaryButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = clipboard.primaryClip
                        if (clip != null && clip.itemCount > 0) {
                            val text = clip.getItemAt(0).text?.toString()?.trim() ?: ""
                            if (text.startsWith("http://") || text.startsWith("https://") || text.startsWith("HTTP://") || text.startsWith("HTTPS://")) {
                                viewModel.onUrlChange(text)
                                if (viewModel.urlInput.value == text) {
                                    Toast.makeText(context, "Вставлено из буфера", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Ссылка содержит недопустимые символы или эмодзи", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Ссылка должна начинаться с http:// или https://", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "Буфер обмена пуст", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("paste_url_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = "Вставить",
                        tint = TextWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Вставить",
                        color = TextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                GlassPrimaryButton(
                    onClick = {
                        keyboardController?.hide()
                        viewModel.downloadVideo()
                    },
                    enabled = !loadingState && !isDownloading,
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("start_download_button")
                ) {
                    if (loadingState && !isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Скачать",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Скачать",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isDownloading,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    borderAccent = AccentCyan,
                    borderTopAlpha = 0.54f,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            GlassIconBadge(tint = AccentCyan, size = 40.dp, cornerRadius = 12.dp) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = AccentCyan,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    strokeWidth = 2.2.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeTitle.ifEmpty { "Загрузка..." },
                                    color = TextWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = activeProgressText.ifEmpty { "Скачивание видео..." },
                                    color = TextGray,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { viewModel.cancelDownload() },
                            modifier = Modifier.testTag("cancel_active_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Отмена загрузки",
                                tint = TextGray,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (animatedProgress > 0f) {
                        GlassProgressBar(progress = animatedProgress, height = 7.dp)
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(Color.White.copy(alpha = 0.08f), CircleShape),
                            color = AccentCyan,
                            trackColor = Color.Transparent
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Subtle glass capability pills row for balanced visual rhythm
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            GlassStatusPill(text = "Видео 4K", textColor = TextGray, tint = Color.White)
            GlassStatusPill(text = "Аудио M4A", textColor = TextGray, tint = Color.White)
            GlassStatusPill(text = "Обложки", textColor = TextGray, tint = Color.White)
        }

        videoInfo?.let { info ->
            VideoInfoDialog(
                videoInfo = info,
                onDismiss = { viewModel.dismissVideoInfo() },
                onConfirmDownload = { selectedOption ->
                    viewModel.confirmDownload(selectedOption)
                }
            )
        }
    }
}

@Composable
fun AppHeaderTitle() {
    val annotatedTitle = buildAnnotatedString {
        withStyle(
            style = SpanStyle(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF7DD3FC), Color(0xFF38BDF8), Color(0xFF2563EB))
                ),
                fontWeight = FontWeight.Black
            )
        ) {
            append("DL ")
        }
        withStyle(
            style = SpanStyle(
                color = TextWhite,
                fontWeight = FontWeight.Black
            )
        ) {
            append("TOOL")
        }
    }
    Text(
        text = annotatedTitle,
        fontSize = 27.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}
