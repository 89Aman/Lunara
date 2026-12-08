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
    SLEEPY,
    THINKING,
    CONCERNED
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
private val LumiFullMoonCore = Color(0xFFFFFDF7)
private val LumiFullMoonEdge = Color(0xFFF3DEBA)
private val LumiRoseGoldAura = Color(0xFFE898AC)
private val LumiRoseMoonEdge = Color(0xFFF7D6DC)
private val LumiSparkleGold = Color(0xFFEAB95F)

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

/**
 * Living, glowing full-moon Lumi mascot for the Lumi companion screen.
 * All continuous animations are read strictly inside the Canvas draw phase via State<Float>
 * to avoid frame-by-frame recompositions.
 */
@Composable
fun FullMoonLumiMascot(
    mood: MascotMood,
    cycleStage: CycleVisualStage = CycleVisualStage.NEUTRAL,
    size: Dp = 68.dp,
    modifier: Modifier = Modifier
) {
    val isCaring = mood == MascotMood.CONCERNED || mood == MascotMood.PERIOD_CARE

    val targetAuraColor = when {
        isCaring -> LumiRoseGoldAura
        cycleStage == CycleVisualStage.MENSTRUATION -> LumiRoseGoldAura
        cycleStage == CycleVisualStage.PRE_PERIOD -> LumiPrePeriodLavender
        cycleStage == CycleVisualStage.PEAK_GLOW -> LumiPeakGold
        else -> LunaraColors.LunarGold
    }
    val targetEdgeColor = when {
        isCaring -> LumiRoseMoonEdge
        cycleStage == CycleVisualStage.PRE_PERIOD -> Color(0xFFEDE6F9)
        cycleStage == CycleVisualStage.PEAK_GLOW -> LumiPeakGold
        else -> LumiFullMoonEdge
    }
    val targetBlushColor = when {
        isCaring -> LunaraColors.PeriodRose.copy(alpha = 0.42f)
        mood == MascotMood.HAPPY -> LunaraColors.PeriodRose.copy(alpha = 0.30f)
        else -> LunaraColors.PeriodRose.copy(alpha = 0.20f)
    }

    val auraColorState = animateColorAsState(
        targetValue = targetAuraColor,
        animationSpec = tween(durationMillis = 500),
        label = "full_moon_aura_color"
    )
    val edgeColorState = animateColorAsState(
        targetValue = targetEdgeColor,
        animationSpec = tween(durationMillis = 500),
        label = "full_moon_edge_color"
    )
    val blushColorState = animateColorAsState(
        targetValue = targetBlushColor,
        animationSpec = tween(durationMillis = 400),
        label = "full_moon_blush_color"
    )

    val transition = rememberInfiniteTransition(label = "full_moon_lumi_motion")
    val floatPhaseState: State<Float> = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "full_moon_float"
    )
    val breatheState: State<Float> = transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "full_moon_breathe"
    )
    val blinkCycleState: State<Float> = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "full_moon_blink"
    )
    val orbitPhaseState: State<Float> = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "full_moon_orbit"
    )

    val description = when (mood) {
        MascotMood.THINKING -> "Lumi thinking"
        MascotMood.CONCERNED, MascotMood.PERIOD_CARE -> "Lumi caring and listening"
        MascotMood.HAPPY -> "Lumi happy"
        MascotMood.SLEEPY -> "Lumi resting"
        MascotMood.CALM -> "Lumi calm"
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val floatPhase = floatPhaseState.value
        val breathe = breatheState.value
        val blinkPhase = blinkCycleState.value
        val orbitPhase = orbitPhaseState.value
        val auraColor = auraColorState.value
        val edgeColor = edgeColorState.value
        val blushColor = blushColorState.value

        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val bobY = sin(floatPhase) * (h * 0.025f)
        val moonCenter = Offset(cx, cy + bobY)
        val moonRadius = w * 0.34f

        // Soft breathing aura glow
        val auraRadius = w * 0.49f * breathe
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    auraColor.copy(alpha = if (isCaring) 0.50f else 0.44f),
                    auraColor.copy(alpha = if (isCaring) 0.18f else 0.14f),
                    Color.Transparent
                ),
                center = moonCenter,
                radius = auraRadius
            ),
            radius = auraRadius,
            center = moonCenter
        )

        // Luminous full moon body
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LumiFullMoonCore, edgeColor),
                center = Offset(
                    moonCenter.x - moonRadius * 0.22f,
                    moonCenter.y - moonRadius * 0.24f
                ),
                radius = moonRadius * 1.45f
            ),
            radius = moonRadius,
            center = moonCenter
        )

        // Delicate lunar rim glow
        drawCircle(
            color = if (isCaring) LumiRoseGoldAura.copy(alpha = 0.42f) else LunaraColors.LunarGold.copy(alpha = 0.65f),
            radius = moonRadius,
            center = moonCenter,
            style = Stroke(width = (w * 0.018f).coerceAtLeast(1.2f))
        )

        // Subtle soft moon craters for depth
        val craterColor = edgeColor.copy(alpha = 0.45f)
        drawCircle(
            color = craterColor,
            radius = moonRadius * 0.11f,
            center = Offset(moonCenter.x - moonRadius * 0.54f, moonCenter.y - moonRadius * 0.36f)
        )
        drawCircle(
            color = craterColor,
            radius = moonRadius * 0.07f,
            center = Offset(moonCenter.x + moonRadius * 0.50f, moonCenter.y + moonRadius * 0.38f)
        )

        // Face geometry
        val featureColor = LunaraColors.IndigoDeep
        val strokeW = (w * 0.026f).coerceAtLeast(1.6f)
        val eyeStroke = Stroke(width = strokeW, cap = StrokeCap.Round)
        val leftEyeCenter = Offset(moonCenter.x - moonRadius * 0.30f, moonCenter.y - moonRadius * 0.04f)
        val rightEyeCenter = Offset(moonCenter.x + moonRadius * 0.30f, moonCenter.y - moonRadius * 0.04f)
        val eyeRadius = moonRadius * 0.13f

        // Soft cheek blush
        val blushW = moonRadius * (if (isCaring) 0.28f else 0.23f)
        val blushH = moonRadius * (if (isCaring) 0.16f else 0.13f)
        drawOval(
            color = blushColor,
            topLeft = Offset(moonCenter.x - moonRadius * 0.56f, moonCenter.y + moonRadius * 0.09f),
            size = Size(blushW, blushH)
        )
        drawOval(
            color = blushColor,
            topLeft = Offset(moonCenter.x + moonRadius * 0.56f - blushW, moonCenter.y + moonRadius * 0.09f),
            size = Size(blushW, blushH)
        )

        when (mood) {
            MascotMood.THINKING -> {
                // Curious slightly tilted eyes gazing upward-right
                val leftPos = Offset(leftEyeCenter.x + moonRadius * 0.04f, leftEyeCenter.y - moonRadius * 0.04f)
                val rightPos = Offset(rightEyeCenter.x + moonRadius * 0.05f, rightEyeCenter.y - moonRadius * 0.09f)
                drawCircle(color = featureColor, radius = eyeRadius * 0.72f, center = leftPos)
                drawCircle(color = featureColor, radius = eyeRadius * 0.82f, center = rightPos)
                drawCircle(
                    color = LumiFullMoonCore,
                    radius = eyeRadius * 0.24f,
                    center = Offset(leftPos.x + eyeRadius * 0.22f, leftPos.y - eyeRadius * 0.22f)
                )
                drawCircle(
                    color = LumiFullMoonCore,
                    radius = eyeRadius * 0.26f,
                    center = Offset(rightPos.x + eyeRadius * 0.24f, rightPos.y - eyeRadius * 0.24f)
                )
                // Slight curious eyebrow raise on right eye
                drawArc(
                    color = featureColor,
                    startAngle = 205f,
                    sweepAngle = 115f,
                    useCenter = false,
                    topLeft = Offset(rightPos.x - eyeRadius * 1.15f, rightPos.y - eyeRadius * 1.75f),
                    size = Size(eyeRadius * 2.3f, eyeRadius * 1.4f),
                    style = Stroke(width = strokeW * 0.75f, cap = StrokeCap.Round)
                )
                // Thoughtful small curved mouth
                drawArc(
                    color = featureColor,
                    startAngle = 20f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(moonCenter.x - moonRadius * 0.06f, moonCenter.y + moonRadius * 0.14f),
                    size = Size(moonRadius * 0.18f, moonRadius * 0.11f),
                    style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
                )
                // Gentle orbiting golden sparkle dot
                val orbitRx = moonRadius * 1.24f
                val orbitRy = moonRadius * 1.06f
                val dotCenter = Offset(
                    moonCenter.x + cos(orbitPhase) * orbitRx,
                    moonCenter.y + sin(orbitPhase) * orbitRy
                )
                drawCircle(
                    color = LumiSparkleGold.copy(alpha = 0.30f),
                    radius = w * 0.072f,
                    center = dotCenter
                )
                drawCircle(
                    color = LumiSparkleGold,
                    radius = w * 0.036f,
                    center = dotCenter
                )
            }

            MascotMood.CONCERNED, MascotMood.PERIOD_CARE -> {
                // Warm empathetic eyes with gentle caring brows
                drawCircle(color = featureColor, radius = eyeRadius * 0.76f, center = leftEyeCenter)
                drawCircle(color = featureColor, radius = eyeRadius * 0.76f, center = rightEyeCenter)
                drawCircle(
                    color = LumiFullMoonCore,
                    radius = eyeRadius * 0.28f,
                    center = Offset(leftEyeCenter.x - eyeRadius * 0.22f, leftEyeCenter.y - eyeRadius * 0.22f)
                )
                drawCircle(
                    color = LumiFullMoonCore,
                    radius = eyeRadius * 0.28f,
                    center = Offset(rightEyeCenter.x - eyeRadius * 0.22f, rightEyeCenter.y - eyeRadius * 0.22f)
                )
                // Soft inner-tilted empathetic brows
                drawLine(
                    color = featureColor.copy(alpha = 0.82f),
                    start = Offset(leftEyeCenter.x - eyeRadius * 1.05f, leftEyeCenter.y - eyeRadius * 1.05f),
                    end = Offset(leftEyeCenter.x + eyeRadius * 0.65f, leftEyeCenter.y - eyeRadius * 1.45f),
                    strokeWidth = strokeW * 0.72f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = featureColor.copy(alpha = 0.82f),
                    start = Offset(rightEyeCenter.x - eyeRadius * 0.65f, rightEyeCenter.y - eyeRadius * 1.45f),
                    end = Offset(rightEyeCenter.x + eyeRadius * 1.05f, rightEyeCenter.y - eyeRadius * 1.05f),
                    strokeWidth = strokeW * 0.72f,
                    cap = StrokeCap.Round
                )
                // Gentle reassuring small curve
                drawArc(
                    color = featureColor,
                    startAngle = 35f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(moonCenter.x - moonRadius * 0.12f, moonCenter.y + moonRadius * 0.14f),
                    size = Size(moonRadius * 0.24f, moonRadius * 0.12f),
                    style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
                )
            }

            MascotMood.HAPPY -> {
                // Happy curved smiling eyes
                drawMascotEye(leftEyeCenter, eyeRadius * 1.05f, featureColor, eyeStroke, blinking = false)
                drawMascotEye(rightEyeCenter, eyeRadius * 1.05f, featureColor, eyeStroke, blinking = false)
                // Bright cheerful smile
                drawArc(
                    color = featureColor,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(moonCenter.x - moonRadius * 0.17f, moonCenter.y + moonRadius * 0.08f),
                    size = Size(moonRadius * 0.34f, moonRadius * 0.21f),
                    style = Stroke(width = strokeW * 0.90f, cap = StrokeCap.Round)
                )
                // Subtle golden twinkle stars
                val star1Size = w * (0.056f + 0.014f * sin(floatPhase))
                val star2Size = w * (0.040f + 0.011f * cos(floatPhase + 1.4f))
                drawFourPointStar(
                    center = Offset(moonCenter.x + moonRadius * 1.08f, moonCenter.y - moonRadius * 0.78f),
                    radius = star1Size,
                    color = LumiSparkleGold
                )
                drawFourPointStar(
                    center = Offset(moonCenter.x - moonRadius * 1.06f, moonCenter.y - moonRadius * 0.56f),
                    radius = star2Size,
                    color = LumiSparkleGold.copy(alpha = 0.85f)
                )
            }

            MascotMood.CALM, MascotMood.SLEEPY -> {
                val isBlinking = mood == MascotMood.SLEEPY || blinkPhase in 0.90f..0.95f
                if (isBlinking) {
                    drawMascotEye(leftEyeCenter, eyeRadius, featureColor, eyeStroke, blinking = true)
                    drawMascotEye(rightEyeCenter, eyeRadius, featureColor, eyeStroke, blinking = true)
                } else {
                    drawCircle(color = featureColor, radius = eyeRadius * 0.72f, center = leftEyeCenter)
                    drawCircle(color = featureColor, radius = eyeRadius * 0.72f, center = rightEyeCenter)
                    drawCircle(
                        color = LumiFullMoonCore,
                        radius = eyeRadius * 0.24f,
                        center = Offset(leftEyeCenter.x - eyeRadius * 0.22f, leftEyeCenter.y - eyeRadius * 0.22f)
                    )
                    drawCircle(
                        color = LumiFullMoonCore,
                        radius = eyeRadius * 0.24f,
                        center = Offset(rightEyeCenter.x - eyeRadius * 0.22f, rightEyeCenter.y - eyeRadius * 0.22f)
                    )
                }
                // Serene gentle smile
                drawArc(
                    color = featureColor,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(moonCenter.x - moonRadius * 0.14f, moonCenter.y + moonRadius * 0.10f),
                    size = Size(moonRadius * 0.28f, moonRadius * 0.16f),
                    style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
                )
            }
        }
    }
}
