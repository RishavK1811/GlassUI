package com.rishav.glassui.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AppleColors {
    // Pitch-Black OLED & Layered Glass Palette
    val Background = Color(0xFF060709)
    val CardSurface = Color(0xFF111318)
    val ElevatedSurface = Color(0xFF181B22)
    val PillSurface = Color(0xFF1F232D)

    // Specular Glass Border Tokens
    val GlassBorderTop = Color(0x29FFFFFF) // Color.White.copy(alpha = 0.16f)
    val GlassBorderBottom = Color(0x08FFFFFF) // Color.White.copy(alpha = 0.03f)

    // Legacy Aliases for Full Backward Compatibility
    val SurfaceGrouped = CardSurface
    val SurfaceElevated = ElevatedSurface
    val Separator = Color(0xFF2B2F3A)
    val SwitchOff = Color(0xFF262A36)

    // Refined Labels & Accents
    val IceWhite = Color(0xFFF5F7FA)
    val MutedSlate = Color(0xFF8A92A3)
    val LabelPrimary = IceWhite
    val LabelSecondary = MutedSlate
    val LabelTertiary = Color(0xFF5A6273)

    val NothingRed = Color(0xFFD71921)
    val MatrixGreen = Color(0xFF00E676)

    val Blue = Color(0xFF0A84FF)
    val Green = MatrixGreen
    val Orange = Color(0xFFFF9F0A)
    val Red = NothingRed
    val Purple = Color(0xFFBF5AF2)
    val Indigo = Color(0xFF5E5CE6)
    val Teal = Color(0xFF64D2FF)
    val Gray = MutedSlate
}

private val AppleDarkColorScheme = darkColorScheme(
    primary = AppleColors.Blue,
    onPrimary = AppleColors.LabelPrimary,
    secondary = AppleColors.MatrixGreen,
    onSecondary = AppleColors.LabelPrimary,
    background = AppleColors.Background,
    onBackground = AppleColors.LabelPrimary,
    surface = AppleColors.CardSurface,
    onSurface = AppleColors.LabelPrimary,
    surfaceVariant = AppleColors.ElevatedSurface,
    onSurfaceVariant = AppleColors.LabelSecondary,
    outline = AppleColors.Separator,
    error = AppleColors.NothingRed,
)

private val AppleTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 32.sp,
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
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.2.sp,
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
