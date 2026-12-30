package com.example.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.settings.GlassIntensity

val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalGlassAccent = staticCompositionLocalOf { MarqueeAccent }
val LocalGlassSecondary = staticCompositionLocalOf { Color(0xFF7C3AED) }
val LocalIsAmoledTheme = staticCompositionLocalOf { false }
val LocalAccentOverride = staticCompositionLocalOf<Color?> { null }
val LocalGlassIntensity = staticCompositionLocalOf { GlassIntensity.BALANCED }
val LocalReduceTransparency = staticCompositionLocalOf { false }

private val MarqueeLightColorScheme = lightColorScheme(
    primary = MarqueeAccent,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightOnSurfaceVariant,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightOnSurface,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = MarqueeError,
    onError = Color.White,
    errorContainer = MarqueeErrorContainerLight,
    onErrorContainer = Color(0xFF5A0B0E),
)

private val MarqueeDarkColorScheme = darkColorScheme(
    primary = MarqueeAccent,
    onPrimary = Color.White,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkOnSurfaceVariant,
    onSecondary = Color(0xFF1E1E1E),
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurface,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = MarqueeError,
    onError = Color.White,
    errorContainer = MarqueeErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD6),
)

private val MarqueeAmoledColorScheme = darkColorScheme(
    primary = MarqueeAccent,
    onPrimary = Color.White,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkOnSurfaceVariant,
    onSecondary = Color(0xFF1E1E1E),
    secondaryContainer = Color(0xFF161618),
    onSecondaryContainer = DarkOnSurface,
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF09090B),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF151518),
    onSurfaceVariant = Color(0xFFB8B8C0),
    outline = Color(0xFF323238),
    outlineVariant = Color(0xFF222226),
    error = MarqueeError,
    onError = Color.White,
    errorContainer = MarqueeErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD6),
)

val MarqueeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

fun isSystemReduceMotionEnabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    } catch (_: Exception) {
        false
    }
}

@Composable
fun MarqueeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledTheme: Boolean = false,
    accentOverride: Color? = null,
    glassIntensity: GlassIntensity = GlassIntensity.BALANCED,
    reduceTransparency: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isSystemReduceMotionEnabled(context) }
    val baseScheme = when {
        amoledTheme && darkTheme -> MarqueeAmoledColorScheme
        darkTheme -> MarqueeDarkColorScheme
        else -> MarqueeLightColorScheme
    }
    val colorScheme = if (accentOverride != null) {
        baseScheme.copy(
            primary = accentOverride,
            primaryContainer = accentOverride.copy(alpha = if (darkTheme) 0.28f else 0.16f),
            onPrimaryContainer = if (darkTheme) Color.White else accentOverride,
        )
    } else {
        baseScheme
    }

    CompositionLocalProvider(
        LocalReduceMotion provides reduceMotion,
        LocalIsDarkTheme provides darkTheme,
        LocalIsAmoledTheme provides (amoledTheme && darkTheme),
        LocalAccentOverride provides accentOverride,
        LocalGlassIntensity provides glassIntensity,
        LocalReduceTransparency provides reduceTransparency,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MarqueeTypography,
            shapes = MarqueeShapes,
            content = content,
        )
    }
}
