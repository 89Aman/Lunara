package com.lunara.tracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
