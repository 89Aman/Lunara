package com.lunara.tracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LunaraColors {
    val IndigoDeep = Color(0xFF14153D)
    val IndigoNight = Color(0xFF1F225A)
    val IndigoMid = Color(0xFF333880)
    val IndigoSoft = Color(0xFF565CA8)
    val IndigoTint = Color(0xFFEDEEFA)

    val MoonCream = Color(0xFFFAF8F6)
    val SurfaceWhite = Color(0xFFFFFFFF)
    val SurfaceSubtle = Color(0xFFF3F1F8)
    val OutlineSoft = Color(0xFFE1DFF0)

    val InkPrimary = Color(0xFF181933)
    val InkSecondary = Color(0xFF5A5D7A)
    val InkMuted = Color(0xFF8B8EA8)

    val PeriodRose = Color(0xFFC84B6B)
    val PeriodRoseTint = Color(0xFFFCE9EF)
    val PredictedRose = Color(0xFFE088A0)
    val PredictedRoseTint = Color(0xFFFDF3F6)

    val CareSage = Color(0xFF2F6F5E)
    val CareSageTint = Color(0xFFE7F3EF)

    val LunarGold = Color(0xFFF5E6C8)
    val StarGlow = Color(0xFFDCE1FF)
}

private val LunaraLightColorScheme = lightColorScheme(
    primary = LunaraColors.IndigoNight,
    onPrimary = Color.White,
    primaryContainer = LunaraColors.IndigoTint,
    onPrimaryContainer = LunaraColors.IndigoDeep,
    secondary = LunaraColors.PeriodRose,
    onSecondary = Color.White,
    secondaryContainer = LunaraColors.PeriodRoseTint,
    onSecondaryContainer = Color(0xFF5B1629),
    tertiary = LunaraColors.CareSage,
    onTertiary = Color.White,
    tertiaryContainer = LunaraColors.CareSageTint,
    onTertiaryContainer = Color(0xFF143C32),
    background = LunaraColors.MoonCream,
    onBackground = LunaraColors.InkPrimary,
    surface = LunaraColors.SurfaceWhite,
    onSurface = LunaraColors.InkPrimary,
    surfaceVariant = LunaraColors.SurfaceSubtle,
    onSurfaceVariant = LunaraColors.InkSecondary,
    outline = LunaraColors.OutlineSoft,
    outlineVariant = LunaraColors.OutlineSoft
)

private val LunaraTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = 2.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

@Composable
fun LunaraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LunaraLightColorScheme,
        typography = LunaraTypography,
        content = content
    )
}
