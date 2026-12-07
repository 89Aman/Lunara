package com.lunara.tracker.ui.theme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class LunaraWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

data class LunaraLayoutSpec(
    val widthClass: LunaraWidthClass,
    val horizontalPadding: Dp,
    val sectionSpacing: Dp,
    val maxContentWidth: Dp,
    val maxBottomBarWidth: Dp
) {
    val isCompact: Boolean get() = widthClass == LunaraWidthClass.COMPACT
    val isExpanded: Boolean get() = widthClass == LunaraWidthClass.EXPANDED
}

@Composable
fun rememberLunaraLayout(): LunaraLayoutSpec {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return remember(widthDp) {
        when {
            widthDp < 360 -> LunaraLayoutSpec(
                widthClass = LunaraWidthClass.COMPACT,
                horizontalPadding = 18.dp,
                sectionSpacing = 16.dp,
                maxContentWidth = 600.dp,
                maxBottomBarWidth = 480.dp
            )
            widthDp < 600 -> LunaraLayoutSpec(
                widthClass = LunaraWidthClass.MEDIUM,
                horizontalPadding = 22.dp,
                sectionSpacing = 20.dp,
                maxContentWidth = 600.dp,
                maxBottomBarWidth = 480.dp
            )
            else -> LunaraLayoutSpec(
                widthClass = LunaraWidthClass.EXPANDED,
                horizontalPadding = 28.dp,
                sectionSpacing = 24.dp,
                maxContentWidth = 600.dp,
                maxBottomBarWidth = 520.dp
            )
        }
    }
}

fun Modifier.lunaraResponsiveWidth(maxWidth: Dp = 600.dp): Modifier =
    this.fillMaxWidth().widthIn(max = maxWidth)

fun Modifier.lunaraCenteredBoxWidth(alignment: Alignment = Alignment.TopCenter): Modifier =
    this.fillMaxWidth()
