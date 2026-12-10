package com.rishav.glassui.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AppleColors {
    val Background = Color(0xFF000000)
    val SurfaceGrouped = Color(0xFF1C1C1E)
    val SurfaceElevated = Color(0xFF2C2C2E)
    val Separator = Color(0xFF38383A)
    val SwitchOff = Color(0xFF39393D)
    val LabelPrimary = Color(0xFFFFFFFF)
    val LabelSecondary = Color(0xFF8E8E93)
    val LabelTertiary = Color(0xFF636366)

    val Blue = Color(0xFF0A84FF)
    val Green = Color(0xFF30D158)
    val Orange = Color(0xFFFF9F0A)
    val Red = Color(0xFFFF453A)
    val Purple = Color(0xFFBF5AF2)
    val Indigo = Color(0xFF5E5CE6)
    val Teal = Color(0xFF64D2FF)
    val Gray = Color(0xFF636366)
}

private val AppleDarkColorScheme = darkColorScheme(
    primary = AppleColors.Blue,
    onPrimary = AppleColors.LabelPrimary,
    secondary = AppleColors.Green,
    onSecondary = AppleColors.LabelPrimary,
    background = AppleColors.Background,
    onBackground = AppleColors.LabelPrimary,
    surface = AppleColors.SurfaceGrouped,
    onSurface = AppleColors.LabelPrimary,
    surfaceVariant = AppleColors.SurfaceElevated,
    onSurfaceVariant = AppleColors.LabelSecondary,
    outline = AppleColors.Separator,
    error = AppleColors.Red,
)

private val AppleTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        color = AppleColors.LabelPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        color = AppleColors.LabelPrimary,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        color = AppleColors.LabelPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        color = AppleColors.LabelPrimary,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        color = AppleColors.LabelSecondary,
    ),
    labelMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.4.sp,
        color = AppleColors.LabelSecondary,
    ),
)

@Composable
fun GlassUITheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppleDarkColorScheme,
        typography = AppleTypography,
        content = content,
    )
}
