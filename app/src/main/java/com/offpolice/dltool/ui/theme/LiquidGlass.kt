package com.offpolice.dltool.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ambient luminous deep-ocean mesh background with slowly drifting refractive light orbs.
 * Pure Canvas implementation keeps rendering at 60/120fps across API 24-36 with zero extra APK bloat.
 */
@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "liquid_orbs")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Rich deep oceanic gradient backdrop
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(DarkBgMid, DarkBg, DarkBgDeep)
                )
            )

            // Orb 1: Electric Sapphire (top-left)
            val o1Center = Offset(
                x = w * (0.18f + 0.08f * sin(phase)),
                y = h * (0.14f + 0.05f * cos(phase))
            )
            val o1Radius = w * 0.72f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OrbSapphire.copy(alpha = 0.52f),
                        OrbSapphire.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = o1Center,
                    radius = o1Radius
                ),
                radius = o1Radius,
                center = o1Center
            )

            // Orb 2: Luminous Cyan-Aqua (top-right / upper mid)
            val o2Center = Offset(
                x = w * (0.86f + 0.07f * cos(phase + 1.2f)),
                y = h * (0.28f + 0.08f * sin(phase + 0.7f))
            )
            val o2Radius = w * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OrbCyan.copy(alpha = 0.42f),
                        OrbAqua.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = o2Center,
                    radius = o2Radius
                ),
                radius = o2Radius,
                center = o2Center
            )

            // Orb 3: Soft Indigo-Violet depth orb (bottom-left)
            val o3Center = Offset(
                x = w * (0.22f + 0.10f * cos(phase + 2.5f)),
                y = h * (0.76f + 0.06f * sin(phase + 1.9f))
            )
            val o3Radius = w * 0.70f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OrbIndigo.copy(alpha = 0.40f),
                        OrbSapphire.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = o3Center,
                    radius = o3Radius
                ),
                radius = o3Radius,
                center = o3Center
            )

            // Orb 4: Liquid Aqua highlight behind floating bottom dock
            val o4Center = Offset(
                x = w * (0.74f + 0.09f * sin(phase + 3.4f)),
                y = h * (0.90f + 0.04f * cos(phase + 2.2f))
            )
            val o4Radius = w * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OrbAqua.copy(alpha = 0.28f),
                        OrbCyan.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = o4Center,
                    radius = o4Radius
                ),
                radius = o4Radius,
                center = o4Center
            )
        }

        content()
    }
}

/**
 * Generates the signature specular refractive rim border brush for Liquid Glass panels.
 */
fun liquidGlassBorderBrush(
    topAlpha: Float = 0.44f,
    midAlpha: Float = 0.10f,
    bottomAlpha: Float = 0.24f,
    accentTint: Color = GlassCyanHighlight
): Brush {
    return Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = topAlpha),
            accentTint.copy(alpha = (topAlpha * 0.55f).coerceAtMost(1f)),
            Color.White.copy(alpha = midAlpha),
            accentTint.copy(alpha = bottomAlpha)
        )
    )
}

/**
 * Multi-layered translucent Liquid Glass surface modifier with top specular sheen.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    baseTint: Color = GlassBaseDark,
    sheenAlpha: Float = 0.14f,
    bottomTintAlpha: Float = 0.07f,
    borderWidth: Dp = 1.dp,
    borderTopAlpha: Float = 0.42f,
    borderAccent: Color = GlassCyanHighlight,
    shadowElevation: Dp = 14.dp
): Modifier = this
    .shadow(
        elevation = shadowElevation,
        shape = shape,
        ambientColor = Color.Black.copy(alpha = 0.55f),
        spotColor = Color(0xFF0A2A55).copy(alpha = 0.45f)
    )
    .clip(shape)
    .background(baseTint)
    .background(
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = sheenAlpha),
                Color.White.copy(alpha = sheenAlpha * 0.30f),
                Color.Transparent,
                borderAccent.copy(alpha = bottomTintAlpha)
            )
        )
    )
    .drawWithContent {
        drawContent()
        // Subtle top inner glass specular highlight
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = sheenAlpha * 0.65f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = size.height * 0.22f
            )
        )
    }
    .border(
        width = borderWidth,
        brush = liquidGlassBorderBrush(
            topAlpha = borderTopAlpha,
            midAlpha = 0.08f,
            bottomAlpha = 0.22f,
            accentTint = borderAccent
        ),
        shape = shape
    )

/**
 * Primary Liquid Glass container card.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    baseTint: Color = GlassBaseDark,
    borderAccent: Color = GlassCyanHighlight,
    borderTopAlpha: Float = 0.42f,
    shadowElevation: Dp = 14.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .liquidGlass(
                shape = shape,
                baseTint = baseTint,
                borderAccent = borderAccent,
                borderTopAlpha = borderTopAlpha,
                shadowElevation = shadowElevation
            )
            .padding(contentPadding),
        content = content
    )
}

/**
 * Recessed nested translucent surface for inputs, metadata chips, version boxes, and release notes.
 */
@Composable
fun GlassInsetSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = GlassBaseInset,
    borderColor: Color = GlassBorderSoft,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.05f),
                        Color.Transparent
                    )
                )
            )
            .border(width = 1.dp, color = borderColor, shape = shape),
        content = content
    )
}

/**
 * Translucent modal glass shell with elevated tint and crisp specular rim.
 */
@Composable
fun GlassModalCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .liquidGlass(
                shape = shape,
                baseTint = Color(0xD90A1426),
                sheenAlpha = 0.16f,
                bottomTintAlpha = 0.09f,
                borderWidth = 1.2.dp,
                borderTopAlpha = 0.50f,
                borderAccent = GlassCyanHighlight,
                shadowElevation = 24.dp
            ),
        content = content
    )
}

/**
 * Luminous Liquid Glass primary CTA pill button.
 */
@Composable
fun GlassPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(28.dp),
    accentStart: Color = Color(0xFF38BDF8),
    accentEnd: Color = Color(0xFF1D4ED8),
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val bgBrush = if (enabled) {
        Brush.linearGradient(
            colors = listOf(
                accentStart.copy(alpha = 0.94f),
                AccentBlue.copy(alpha = 0.95f),
                accentEnd.copy(alpha = 0.96f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.06f)
            )
        )
    }

    val borderBrush = if (enabled) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.65f),
                GlassCyanHighlight.copy(alpha = 0.35f),
                Color.White.copy(alpha = 0.18f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.06f)
            )
        )
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .shadow(
                elevation = if (enabled) 10.dp else 0.dp,
                shape = shape,
                ambientColor = OrbCyan.copy(alpha = 0.45f),
                spotColor = OrbSapphire.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(bgBrush)
            .drawWithContent {
                drawContent()
                if (enabled) {
                    // Glossy top capsule reflection
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.48f
                        )
                    )
                }
            }
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.35f)),
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) Color.White else TextGray.copy(alpha = 0.65f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

/**
 * Frosted translucent secondary pill button.
 */
@Composable
fun GlassSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(28.dp),
    contentColor: Color = TextWhite,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (enabled) 0.14f else 0.06f),
                        Color.White.copy(alpha = if (enabled) 0.06f else 0.03f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = liquidGlassBorderBrush(
                    topAlpha = if (enabled) 0.34f else 0.14f,
                    midAlpha = 0.08f,
                    bottomAlpha = if (enabled) 0.16f else 0.06f
                ),
                shape = shape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = GlassCyanHighlight.copy(alpha = 0.25f)),
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) contentColor else TextMuted.copy(alpha = 0.6f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

/**
 * Frosted glass icon tile with soft radial tint glow and crisp rim.
 */
@Composable
fun GlassIconBadge(
    tint: Color = LightBlue,
    size: Dp = 42.dp,
    cornerRadius: Dp = 13.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        tint.copy(alpha = 0.28f),
                        tint.copy(alpha = 0.10f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = liquidGlassBorderBrush(
                    topAlpha = 0.40f,
                    midAlpha = 0.12f,
                    bottomAlpha = 0.20f,
                    accentTint = tint
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Delicate fading horizontal hairline divider for glass panels.
 */
@Composable
fun GlassDivider(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.20f),
                        GlassCyanHighlight.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.20f),
                        Color.Transparent
                    )
                )
            )
    )
}

/**
 * Luminous liquid progress indicator with specular cyan-to-blue gradient fill.
 */
@Composable
fun GlassProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 7.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    val trackShape = CircleShape

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(trackShape)
            .background(Color.White.copy(alpha = 0.09f))
            .border(0.6.dp, Color.White.copy(alpha = 0.14f), trackShape)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(trackShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF2563EB),
                                Color(0xFF38BDF8),
                                Color(0xFF7DD3FC)
                            )
                        )
                    )
                    .drawWithContent {
                        drawContent()
                        drawLine(
                            color = Color.White.copy(alpha = 0.55f),
                            start = Offset(0f, size.height * 0.25f),
                            end = Offset(size.width, size.height * 0.25f),
                            strokeWidth = size.height * 0.22f
                        )
                    }
            )
        }
    }
}

/**
 * Compact frosted status capsule pill.
 */
@Composable
fun GlassStatusPill(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = LightBlue,
    tint: Color = AccentCyan
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(
            width = 0.8.dp,
            brush = liquidGlassBorderBrush(
                topAlpha = 0.36f,
                midAlpha = 0.10f,
                bottomAlpha = 0.18f,
                accentTint = tint
            )
        )
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * Subtle decorative specular arc drawn around an icon or badge (optional liquid accent).
 */
@Composable
fun GlassLensRing(
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 1.dp,
    tint: Color = GlassCyanHighlight
) {
    Canvas(modifier = modifier) {
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.48f),
                    tint.copy(alpha = 0.16f),
                    Color.Transparent,
                    tint.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.48f)
                )
            ),
            style = Stroke(width = strokeWidth.toPx())
        )
    }
}
