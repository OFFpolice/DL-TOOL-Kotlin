package com.offpolice.dltool.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offpolice.dltool.R
import com.offpolice.dltool.ui.theme.*
import com.offpolice.dltool.update.GitHubUpdateManager

@Composable
fun AboutScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appVersion = remember(context) { GitHubUpdateManager.getCurrentVersionName(context) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 112.dp)
    ) {
        AppHeaderTitle()

        Spacer(modifier = Modifier.height(16.dp))

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally),
            shape = RoundedCornerShape(26.dp),
            contentPadding = PaddingValues(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            width = 1.2.dp,
                            brush = liquidGlassBorderBrush(
                                topAlpha = 0.60f,
                                midAlpha = 0.16f,
                                bottomAlpha = 0.32f,
                                accentTint = GlassCyanHighlight
                            ),
                            shape = RoundedCornerShape(20.dp)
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
                        contentDescription = "Иконка приложения DL-TOOL",
                        modifier = Modifier.requiredSize(114.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = "DL-TOOL",
                        color = TextWhite,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassStatusPill(
                        text = "v$appVersion • by OFFpolice",
                        textColor = LightBlue,
                        tint = AccentCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            GlassDivider()
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "DL-TOOL приложение для загрузки медиафайлов с популярных платформ. Поддерживает более 1200 сайтов и платформ.",
                color = TextWhite.copy(alpha = 0.92f),
                fontSize = 14.sp,
                lineHeight = 22.sp
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(18.dp)
        ) {
            Text(
                text = "Связь с разработчиком",
                color = TextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 14.dp, start = 4.dp)
            )

            SocialLinkItem(
                label = "Telegram",
                url = "https://telegram.me/BroadcastOFF",
                iconRes = R.drawable.ic_telegram,
                iconTint = Color(0xFF38BDF8),
                context = context
            )

            Spacer(modifier = Modifier.height(10.dp))

            SocialLinkItem(
                label = "X (Twitter)",
                url = "https://x.com/OFFpolice2077",
                iconRes = R.drawable.ic_x_twitter,
                iconTint = Color.White,
                context = context
            )

            Spacer(modifier = Modifier.height(10.dp))

            SocialLinkItem(
                label = "Instagram",
                url = "https://www.instagram.com/offpolice2077",
                iconRes = R.drawable.ic_instagram,
                iconTint = Color(0xFFFB7185),
                context = context
            )
        }
    }
}

@Composable
fun SocialLinkItem(
    label: String,
    url: String,
    iconRes: Int,
    iconTint: Color,
    context: Context
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconBadge(tint = iconTint, size = 38.dp, cornerRadius = 11.dp) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = label,
                color = TextWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Icon(
            imageVector = Icons.Default.Launch,
            contentDescription = "Открыть $label",
            tint = TextGray,
            modifier = Modifier.size(16.dp)
        )
    }
}
