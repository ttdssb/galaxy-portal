package com.galaxyportal.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object OneUiColors {
    val BlueLight = Color(0xFF0381FE)
    val BlueDark = Color(0xFF3E9BFF)
    val TealLight = Color(0xFF00A88F)
    val TealDark = Color(0xFF2BD1B5)
    val LightCanvas = Color(0xFFF6F6F8)
    val LightCard = Color(0xFFFFFFFF)
    val LightSurfaceAlt = Color(0xFFECEEF3)
    val DarkCanvas = Color(0xFF010101)
    val DarkCard = Color(0xFF1C1C1F)
    val DarkSurfaceAlt = Color(0xFF28282D)
}

private val OneUiLightScheme = lightColorScheme(
    primary = OneUiColors.BlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF00326B),
    secondary = OneUiColors.TealLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F5EE),
    onSecondaryContainer = Color(0xFF00382F),
    background = OneUiColors.LightCanvas,
    onBackground = Color(0xFF141416),
    surface = OneUiColors.LightCard,
    onSurface = Color(0xFF141416),
    surfaceVariant = OneUiColors.LightSurfaceAlt,
    onSurfaceVariant = Color(0xFF5F636B),
    outline = Color(0xFFD8DCE3),
    outlineVariant = Color(0xFFE8EBF0)
)

private val OneUiDarkScheme = darkColorScheme(
    primary = OneUiColors.BlueDark,
    onPrimary = Color(0xFF00295A),
    primaryContainer = Color(0xFF133A6B),
    onPrimaryContainer = Color(0xFFD7E9FF),
    secondary = OneUiColors.TealDark,
    onSecondary = Color(0xFF00372E),
    secondaryContainer = Color(0xFF0E443B),
    onSecondaryContainer = Color(0xFFC3F7EC),
    background = OneUiColors.DarkCanvas,
    onBackground = Color(0xFFF4F4F7),
    surface = OneUiColors.DarkCard,
    onSurface = Color(0xFFF4F4F7),
    surfaceVariant = OneUiColors.DarkSurfaceAlt,
    onSurfaceVariant = Color(0xFFA0A3AD),
    outline = Color(0xFF3A3A42),
    outlineVariant = Color(0xFF2B2B31)
)

private val OneUiShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

private val OneUiTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun GalaxyPortalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) OneUiDarkScheme else OneUiLightScheme
    MaterialTheme(
        colorScheme = colors,
        shapes = OneUiShapes,
        typography = OneUiTypography,
        content = content
    )
}
