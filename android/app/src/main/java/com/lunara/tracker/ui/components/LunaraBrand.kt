package com.lunara.tracker.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lunara.tracker.ui.theme.LunaraColors

@Composable
fun LunaraCrescentMark(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    crescentColor: Color = LunaraColors.LunarGold,
    starColor: Color = LunaraColors.StarGlow,
    showGlow: Boolean = true
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val center = Offset(w * 0.5f, h * 0.5f)
        val radius = minOf(w, h) * 0.38f

        if (showGlow) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        crescentColor.copy(alpha = 0.22f),
                        crescentColor.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minOf(w, h) * 0.5f
                ),
                radius = minOf(w, h) * 0.5f,
                center = center
            )
        }

        val outerCircle = Path().apply {
            addOval(
                Rect(
                    left = center.x - radius,
                    top = center.y - radius,
                    right = center.x + radius,
                    bottom = center.y + radius
                )
            )
        }
        val cutoutCenter = Offset(center.x + radius * 0.42f, center.y - radius * 0.16f)
        val cutoutRadius = radius * 0.84f
        val innerCutout = Path().apply {
            addOval(
                Rect(
                    left = cutoutCenter.x - cutoutRadius,
                    top = cutoutCenter.y - cutoutRadius,
                    right = cutoutCenter.x + cutoutRadius,
                    bottom = cutoutCenter.y + cutoutRadius
                )
            )
        }
        val crescentPath = Path().apply {
            op(outerCircle, innerCutout, PathOperation.Difference)
        }
        drawPath(path = crescentPath, color = crescentColor)

        val starCenter = Offset(center.x + radius * 0.56f, center.y - radius * 0.28f)
        val starOuter = radius * 0.17f
        val starInner = starOuter * 0.36f
        val starPath = Path().apply {
            moveTo(starCenter.x, starCenter.y - starOuter)
            lineTo(starCenter.x + starInner, starCenter.y - starInner)
            lineTo(starCenter.x + starOuter, starCenter.y)
            lineTo(starCenter.x + starInner, starCenter.y + starInner)
            lineTo(starCenter.x, starCenter.y + starOuter)
            lineTo(starCenter.x - starInner, starCenter.y + starInner)
            lineTo(starCenter.x - starOuter, starCenter.y)
            lineTo(starCenter.x - starInner, starCenter.y - starInner)
            close()
        }
        drawPath(path = starPath, color = starColor)
    }
}

@Composable
fun LunaraWordmark(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    large: Boolean = false
) {
    Text(
        text = "LUNARA",
        modifier = modifier,
        color = color,
        style = if (large) {
            MaterialTheme.typography.displayLarge.copy(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Normal,
                fontSize = 36.sp,
                letterSpacing = 7.sp
            )
        } else {
            MaterialTheme.typography.titleLarge.copy(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                letterSpacing = 3.5.sp
            )
        }
    )
}

@Composable
fun LunaraBrandHeader(
    modifier: Modifier = Modifier,
    tint: Color = LunaraColors.IndigoDeep
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LunaraCrescentMark(
            size = 26.dp,
            crescentColor = tint,
            starColor = LunaraColors.PeriodRose,
            showGlow = false
        )
        LunaraWordmark(color = tint, large = false)
    }
}

/**
 * Circular indigo badge with a LunarGold border, crescent + accent stars,
 * and a subtle animated glow/pulse for Auth and startup splash screens.
 */
@Composable
fun LunaraRoundLogo(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    crescentColor: Color = LunaraColors.LunarGold,
    starColor: Color = LunaraColors.StarGlow,
    borderColor: Color = LunaraColors.LunarGold,
    animateGlow: Boolean = true
) {
    val pulseTransition = rememberInfiniteTransition(label = "lunara_round_logo_pulse")
    val animatedGlowAlpha by pulseTransition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )
    val animatedScale by pulseTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val glowAlpha = if (animateGlow) animatedGlowAlpha else 0.25f
    val badgeScale = if (animateGlow) animatedScale else 1f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        borderColor.copy(alpha = glowAlpha),
                        starColor.copy(alpha = glowAlpha * 0.45f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = this.size.minDimension * 0.5f
                ),
                radius = this.size.minDimension * 0.5f,
                center = center
            )
        }

        Box(
            modifier = Modifier
                .size(size * 0.84f)
                .scale(badgeScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            LunaraColors.IndigoMid,
                            LunaraColors.IndigoNight,
                            LunaraColors.IndigoDeep
                        )
                    )
                )
                .border(
                    width = 1.75.dp,
                    color = borderColor.copy(alpha = 0.85f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            LunaraCrescentMark(
                size = size * 0.56f,
                crescentColor = crescentColor,
                starColor = starColor,
                showGlow = false
            )
            Canvas(modifier = Modifier.size(size * 0.84f)) {
                val w = this.size.width
                val h = this.size.height
                drawCircle(
                    color = starColor.copy(alpha = 0.85f),
                    radius = (w * 0.022f).coerceAtLeast(1.5f),
                    center = Offset(w * 0.24f, h * 0.28f)
                )
                drawCircle(
                    color = crescentColor.copy(alpha = 0.75f),
                    radius = (w * 0.018f).coerceAtLeast(1.2f),
                    center = Offset(w * 0.76f, h * 0.72f)
                )
                drawCircle(
                    color = starColor.copy(alpha = 0.65f),
                    radius = (w * 0.015f).coerceAtLeast(1.0f),
                    center = Offset(w * 0.28f, h * 0.74f)
                )
            }
        }
    }
}
