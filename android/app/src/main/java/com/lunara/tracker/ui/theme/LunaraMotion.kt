package com.lunara.tracker.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * Shared motion timings, curves, and minimal surface tokens for Lunara.
 */
object LunaraMotion {
    const val QuickMs = 180
    const val StandardMs = 220
    const val GentleMs = 260
    const val SplashHoldMs = 650L

    val StandardEasing: Easing = FastOutSlowInEasing

    fun <T> standardTween(durationMillis: Int = StandardMs) =
        tween<T>(durationMillis = durationMillis, easing = StandardEasing)

    fun offsetTween(durationMillis: Int = StandardMs) =
        tween<IntOffset>(durationMillis = durationMillis, easing = StandardEasing)

    val CardBorder = BorderStroke(1.dp, LunaraColors.OutlineSoft)
    val CardRadius = 18.dp
    val HeroRadius = 22.dp
    val ScreenHorizontalPadding = 20.dp
    val SectionSpacing = 16.dp
}
