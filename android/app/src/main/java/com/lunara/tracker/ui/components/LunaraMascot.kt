package com.lunara.tracker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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
import com.lunara.tracker.domain.CyclePhase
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

/**
 * Purely aesthetic moon-inspired visual stages for Lumi.
 * Symbolic visual metaphor only — lunar phases do not determine menstrual cycles.
 */
enum class CycleVisualStage {
    MENSTRUATION,
    EARLY_FOLLICULAR,
    PEAK_GLOW,
    PRE_PERIOD,
    NEUTRAL;

    companion object {
        fun fromPhase(phase: CyclePhase): CycleVisualStage = when (phase) {
            CyclePhase.CONFIRMED_PERIOD, CyclePhase.PREDICTED_PERIOD -> MENSTRUATION
            CyclePhase.FOLLICULAR -> EARLY_FOLLICULAR
            CyclePhase.HIGH_PREGNANCY_CHANCE -> PEAK_GLOW
            CyclePhase.LUTEAL -> PRE_PERIOD
            CyclePhase.NONE -> NEUTRAL
        }
    }
}

private val LumiPeriodRed = Color(0xFFD9485F)
private val LumiPeriodSparkle = Color(0xFFF9D6DC)
private val LumiPeakGold = Color(0xFFFFF1D6)
private val LumiPrePeriodLavender = Color(0xFFE7DEF8)

/**
 * Lumi — Lunara's animated Crescent Moon Spirit mascot.
 * Turns warm red during active periods (MascotMood.PERIOD_CARE or CycleVisualStage.MENSTRUATION)
 * and transitions smoothly across moon-inspired visual stages when [cycleStage] is provided.
 */
@Composable
fun LunaraMascot(
    mood: MascotMood = MascotMood.CALM,
    size: Dp = 64.dp,
    showBadge: Boolean = true,
    modifier: Modifier = Modifier,
    cycleStage: CycleVisualStage? = null,
    animated: Boolean = true
) {
    val effectiveStage = cycleStage ?: if (mood == MascotMood.PERIOD_CARE) {
        CycleVisualStage.MENSTRUATION
    } else {
        CycleVisualStage.NEUTRAL
    }
    val isPeriod = effectiveStage == CycleVisualStage.MENSTRUATION || mood == MascotMood.PERIOD_CARE

    val targetBodyColor = when (effectiveStage) {
        CycleVisualStage.MENSTRUATION -> LumiPeriodRed
        CycleVisualStage.EARLY_FOLLICULAR -> LunaraColors.LunarGold
        CycleVisualStage.PEAK_GLOW -> LumiPeakGold
        CycleVisualStage.PRE_PERIOD -> LumiPrePeriodLavender
        CycleVisualStage.NEUTRAL -> LunaraColors.LunarGold
    }
    val targetCutoutOffset = when (effectiveStage) {
        CycleVisualStage.MENSTRUATION -> 0.46f
        CycleVisualStage.EARLY_FOLLICULAR -> 0.64f
        CycleVisualStage.PEAK_GLOW -> 1.65f
        CycleVisualStage.PRE_PERIOD -> 0.52f
        CycleVisualStage.NEUTRAL -> 0.46f
    }
    val targetCutoutRadius = when (effectiveStage) {
        CycleVisualStage.MENSTRUATION -> 0.78f
        CycleVisualStage.EARLY_FOLLICULAR -> 0.72f
        CycleVisualStage.PEAK_GLOW -> 0.55f
        CycleVisualStage.PRE_PERIOD -> 0.76f
        CycleVisualStage.NEUTRAL -> 0.78f
    }
    val targetFaceOffsetX = when (effectiveStage) {
        CycleVisualStage.PEAK_GLOW -> 0f
        CycleVisualStage.EARLY_FOLLICULAR -> -0.22f
        else -> -0.34f
    }
    val targetAuraAlpha = when (effectiveStage) {
        CycleVisualStage.PEAK_GLOW -> 0.42f
        CycleVisualStage.EARLY_FOLLICULAR -> 0.32f
        else -> 0.28f
    }

    val bodyColor by animateColorAsState(
        targetValue = targetBodyColor,
        animationSpec = tween(durationMillis = 550),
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
    val cutoutOffsetFactor by animateFloatAsState(
        targetValue = targetCutoutOffset,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "lumi_cutout_offset"
    )
    val cutoutRadiusFactor by animateFloatAsState(
        targetValue = targetCutoutRadius,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "lumi_cutout_radius"
    )
    val faceOffsetFactor by animateFloatAsState(
        targetValue = targetFaceOffsetX,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "lumi_face_offset"
    )
    val auraAlpha by animateFloatAsState(
        targetValue = targetAuraAlpha,
        animationSpec = tween(durationMillis = 600),
        label = "lumi_aura_alpha"
    )

    val floatPhaseState: State<Float>
    val blinkCycleState: State<Float>
    val glowPulseState: State<Float>
    if (animated) {
        val transition = rememberInfiniteTransition(label = "lumi_motion")
        floatPhaseState = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "lumi_float"
        )
        blinkCycleState = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "lumi_blink"
        )
        glowPulseState = transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "lumi_glow"
        )
    } else {
        floatPhaseState = remember { mutableFloatStateOf(0f) }
        blinkCycleState = remember { mutableFloatStateOf(0f) }
        glowPulseState = remember { mutableFloatStateOf(1f) }
    }

    val description = if (isPeriod) "Lumi mascot in red period care mode" else "Lumi mascot"

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val floatPhase = floatPhaseState.value
        val glowPulse = glowPulseState.value
        val isBlinking = mood == MascotMood.SLEEPY || blinkCycleState.value in 0.90f..0.95f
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
                colors = listOf(bodyColor.copy(alpha = auraAlpha), Color.Transparent),
                center = Offset(cx, cy + bobY),
                radius = w * 0.40f * glowPulse
            ),
            radius = w * 0.40f * glowPulse,
            center = Offset(cx, cy + bobY)
        )

        // Moon body with smooth animated cutout progression
        val moonCenter = Offset(cx - w * 0.02f, cy + bobY)
        val moonRadius = w * 0.27f
        drawCircle(
            color = bodyColor,
            radius = moonRadius,
            center = moonCenter
        )
        if (cutoutOffsetFactor < 1.5f) {
            drawCircle(
                color = if (showBadge) LunaraColors.IndigoDeep else LunaraColors.MoonCream,
                radius = moonRadius * cutoutRadiusFactor,
                center = Offset(
                    moonCenter.x + moonRadius * cutoutOffsetFactor,
                    moonCenter.y - moonRadius * 0.20f
                )
            )
        }

        // Cute face on Lumi
        val fx = moonCenter.x + moonRadius * faceOffsetFactor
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
