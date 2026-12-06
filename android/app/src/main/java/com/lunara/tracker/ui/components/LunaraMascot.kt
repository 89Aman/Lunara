package com.lunara.tracker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lunara.tracker.ui.theme.LunaraColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class MascotMood {
    CALM,
    PERIOD_CARE,
    HAPPY,
    SLEEPY
}

private val LumiPeriodRed = Color(0xFFD9485F)
private val LumiPeriodSparkle = Color(0xFFF9D6DC)

/**
 * Lumi — Lunara's animated Crescent Moon Spirit mascot.
 * Turns warm red during active periods (MascotMood.PERIOD_CARE) and Lunar Gold otherwise.
 * Drop into any screen with one line: `LunaraMascot(mood = MascotMood.CALM, size = 56.dp)`.
 */
@Composable
fun LunaraMascot(
    mood: MascotMood = MascotMood.CALM,
    size: Dp = 64.dp,
    showBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isPeriod = mood == MascotMood.PERIOD_CARE

    val bodyColor by animateColorAsState(
        targetValue = if (isPeriod) LumiPeriodRed else LunaraColors.LunarGold,
        animationSpec = tween(durationMillis = 450),
        label = "lumi_body_color"
    )
    val featureColor by animateColorAsState(
        targetValue = if (isPeriod) LunaraColors.MoonCream else LunaraColors.IndigoDeep,
        animationSpec = tween(durationMillis = 450),
        label = "lumi_feature_color"
    )
    val blushColor by animateColorAsState(
        targetValue = if (isPeriod) LunaraColors.MoonCream.copy(alpha = 0.35f) else LunaraColors.PeriodRose.copy(alpha = 0.65f),
        animationSpec = tween(durationMillis = 450),
        label = "lumi_blush_color"
    )
    val sparkleColor by animateColorAsState(
        targetValue = if (isPeriod) LumiPeriodSparkle else LunaraColors.StarGlow,
        animationSpec = tween(durationMillis = 450),
        label = "lumi_sparkle_color"
    )

    val transition = rememberInfiniteTransition(label = "lumi_motion")
    val floatPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "lumi_float"
    )
    val blinkCycle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "lumi_blink"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lumi_glow"
    )

    val isBlinking = mood == MascotMood.SLEEPY || blinkCycle in 0.90f..0.95f
    val description = if (isPeriod) "Lumi mascot in red period care mode" else "Lumi mascot"

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val bobY = sin(floatPhase) * (h * 0.032f)

        if (showBadge) {
            drawCircle(
                color = LunaraColors.IndigoDeep,
                radius = w * 0.48f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = bodyColor.copy(alpha = 0.55f),
                radius = w * 0.48f,
                center = Offset(cx, cy),
                style = Stroke(width = w * 0.024f)
            )
        }

        // Soft aura glow behind Lumi
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(bodyColor.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(cx, cy + bobY),
                radius = w * 0.40f * glowPulse
            ),
            radius = w * 0.40f * glowPulse,
            center = Offset(cx, cy + bobY)
        )

        // Crescent body drawn cleanly by subtracting offset cutout in badge color
        val moonCenter = Offset(cx - w * 0.02f, cy + bobY)
        val moonRadius = w * 0.27f
        drawCircle(
            color = bodyColor,
            radius = moonRadius,
            center = moonCenter
        )
        drawCircle(
            color = if (showBadge) LunaraColors.IndigoDeep else LunaraColors.MoonCream,
            radius = moonRadius * 0.78f,
            center = Offset(moonCenter.x + moonRadius * 0.46f, moonCenter.y - moonRadius * 0.20f)
        )

        // Cute face on Lumi's cheek
        val fx = moonCenter.x - moonRadius * 0.34f
        val fy = moonCenter.y + moonRadius * 0.14f
        val eyeStroke = Stroke(width = (w * 0.028f).coerceAtLeast(1.8f), cap = StrokeCap.Round)
        val eyeR = moonRadius * 0.14f

        drawMascotEye(Offset(fx - moonRadius * 0.18f, fy - moonRadius * 0.04f), eyeR, featureColor, eyeStroke, isBlinking)
        drawMascotEye(Offset(fx + moonRadius * 0.20f, fy + moonRadius * 0.03f), eyeR, featureColor, eyeStroke, isBlinking)

        // Soft blush ovals
        drawOval(
            color = blushColor,
            topLeft = Offset(fx - moonRadius * 0.36f, fy + moonRadius * 0.07f),
            size = Size(moonRadius * 0.20f, moonRadius * 0.12f)
        )
        drawOval(
            color = blushColor,
            topLeft = Offset(fx + moonRadius * 0.22f, fy + moonRadius * 0.14f),
            size = Size(moonRadius * 0.20f, moonRadius * 0.12f)
        )

        // Gentle smile
        drawArc(
            color = featureColor,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(fx - moonRadius * 0.06f, fy + moonRadius * 0.05f),
            size = Size(moonRadius * 0.22f, moonRadius * 0.16f),
            style = Stroke(width = (w * 0.022f).coerceAtLeast(1.4f), cap = StrokeCap.Round)
        )

        // Twinkling starlight sparkles
        val s1 = w * (0.055f + 0.014f * sin(floatPhase))
        val s2 = w * (0.036f + 0.010f * cos(floatPhase + 1.2f))
        drawFourPointStar(Offset(cx + w * 0.18f, cy - h * 0.13f - bobY * 0.4f), s1, sparkleColor)
        drawFourPointStar(Offset(cx + w * 0.25f, cy + h * 0.07f - bobY * 0.3f), s2, bodyColor)
    }
}

private fun DrawScope.drawMascotEye(
    center: Offset,
    radius: Float,
    color: Color,
    stroke: Stroke,
    blinking: Boolean
) {
    if (blinking) {
        drawLine(
            color = color,
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    } else {
        drawArc(
            color = color,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = stroke
        )
    }
}

private fun DrawScope.drawFourPointStar(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 8) {
        val angle = i * PI / 4.0
        val r = if (i % 2 == 0) radius else radius * 0.34f
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}
