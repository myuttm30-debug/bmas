package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SomitiLightColorScheme = lightColorScheme(
    primary = SomitiBluePrimary,
    onPrimary = Color.White,
    primaryContainer = SomitiBlueContainer,
    onPrimaryContainer = SomitiOnBlueContainer,
    secondary = SomitiSkyBlue,
    onSecondary = Color.White,
    secondaryContainer = SomitiSkyContainer,
    onSecondaryContainer = SomitiOnSkyContainer,
    tertiary = SomitiAmberPrimary,
    onTertiary = Color.White,
    tertiaryContainer = SomitiAmberContainer,
    onTertiaryContainer = SomitiOnAmberContainer,
    error = SomitiRedError,
    onError = Color.White,
    errorContainer = SomitiRedContainer,
    onErrorContainer = SomitiOnRedContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline
)

private val SomitiDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF422006),
    tertiaryContainer = Color(0xFF5C340A),
    onTertiaryContainer = Color(0xFFFEF3C7),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline
)

val SomitiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val SomitiRoyalHeaderBrush: Brush
    get() = Brush.linearGradient(
        colors = listOf(SomitiBlueDeep, SomitiBluePrimary, SomitiSkyBlue)
    )

val SomitiBlueButtonBrush: Brush
    get() = Brush.horizontalGradient(
        colors = listOf(SomitiBluePrimary, SomitiSkyBlue)
    )

@Composable
fun SomitiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SomitiDarkColorScheme else SomitiLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = SomitiShapes,
        content = content
    )
}
