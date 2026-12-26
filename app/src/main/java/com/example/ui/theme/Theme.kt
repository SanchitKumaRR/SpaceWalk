package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Crisp ease-out / low-overshoot motion tokens matching SpaceWalk feel.
 */
object AuroraSprings {
    fun <T> expand() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = 380f,
    )

    fun <T> collapse() = spring<T>(
        dampingRatio = 0.90f,
        stiffness = 460f,
    )

    fun <T> snap() = spring<T>(
        dampingRatio = 0.82f,
        stiffness = 440f,
    )

    fun <T> detent() = spring<T>(
        dampingRatio = 0.72f,
        stiffness = 480f,
    )

    fun <T> gentleFloat() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 220f,
    )
}

@Immutable
data class AuroraExtendedColors(
    val glassDark: Color = GlassDarkFill,
    val glassMid: Color = GlassMidFill,
    val glassSoft: Color = GlassSoftFill,
    val rimSpecular: Color = SkyRim,
    val rimSubtle: Color = SkyRimSubtle,
    val cyan: Color = SkyBlue,
    val violet: Color = SkyViolet,
    val emerald: Color = SkyOk,
    val rose: Color = AuroraRose,
    val amber: Color = SkyWarn,
    val textMuted: Color = SkyText3,
    val rimWidth: Dp = 1.dp,
)

val LocalAuroraColors = staticCompositionLocalOf { AuroraExtendedColors() }

private val SpaceWalkDarkColorScheme = darkColorScheme(
    primary = SkyPrimary,
    onPrimary = SkyOnLight,
    primaryContainer = SkyAccent,
    onPrimaryContainer = SkyPrimary,
    secondary = SkyBlue,
    onSecondary = SkyOnLight,
    secondaryContainer = SkyFill,
    onSecondaryContainer = SkyText,
    tertiary = SkyViolet,
    onTertiary = SkyPrimary,
    tertiaryContainer = Color(0xFF28204B),
    onTertiaryContainer = Color(0xFFDED4FF),
    background = SkyBackdropDeep,
    onBackground = SkyText,
    surface = SkySurfaceSolid,
    onSurface = SkyText,
    surfaceVariant = SkySurfaceTop,
    onSurfaceVariant = SkyText2,
    surfaceContainerLowest = SkyBackdropDeep,
    surfaceContainerLow = SkyBackdrop,
    surfaceContainer = SkySurfaceSolid,
    surfaceContainerHigh = SkySurfaceTop,
    surfaceContainerHighest = SkyFill,
    outline = SkyRim,
    outlineVariant = SkyRimSubtle,
    error = SkyStop,
    onError = SkyPrimary,
    errorContainer = Color(0xFF381625),
    onErrorContainer = Color(0xFFFFC1CE),
)

val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun AuroraSpaceWalkTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalAuroraColors provides AuroraExtendedColors(),
    ) {
        MaterialTheme(
            colorScheme = SpaceWalkDarkColorScheme,
            typography = AuroraTypography,
            shapes = AuroraShapes,
            content = content,
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    AuroraSpaceWalkTheme(content = content)
}
