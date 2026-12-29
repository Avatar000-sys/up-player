package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

object GlassMotion {
    val PressSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )
    val DpSpring = spring<Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )
    val SlideSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    const val CONTROL_FADE_MS = 220
    const val NAV_TRANSITION_MS = 260
}

/**
 * Adds a silky spring scale-down feedback on touch without disrupting accessibility or ripples.
 */
fun Modifier.springBounce(
    pressed: Boolean,
    pressedScale: Float = 0.93f,
    reduceMotion: Boolean = false,
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = GlassMotion.PressSpring,
        label = "spring_bounce",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Ambient luminous aurora mesh backdrop for light and dark system themes.
 * Uses hardware blur on API 31+ and wide soft radial gradients on API 26-30.
 */
@Composable
fun AmbientGlassBackdrop(
    modifier: Modifier = Modifier,
    darkTheme: Boolean = LocalIsDarkTheme.current,
) {
    val reduceMotion = LocalReduceMotion.current
    val baseColor = if (darkTheme) Color(0xFF0C1018) else Color(0xFFEEF3FA)

    val phase = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "aurora_drift")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "aurora_phase",
        )
        animated
    }

    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(56.dp)
    } else {
        Modifier
    }

    val orbAlpha = if (darkTheme) 0.34f else 0.42f
    val orbBlue = if (darkTheme) Color(0xFF3584E4) else Color(0xFF60A5FA)
    val orbIndigo = if (darkTheme) Color(0xFF6D5DF6) else Color(0xFFA78BFA)
    val orbCyan = if (darkTheme) Color(0xFF1FA2B8) else Color(0xFF67E8F9)
    val orbRose = if (darkTheme) Color(0xFF8B5CF6) else Color(0xFFC4B5FD)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier),
        ) {
            val w = size.width
            val h = size.height
            val maxDim = maxOf(w, h)

            // Orb 1 — luminous cerulean top-left drift
            val c1 = Offset(
                x = w * (0.22f + 0.14f * cos(phase)),
                y = h * (0.16f + 0.08f * sin(phase * 0.8f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbBlue.copy(alpha = orbAlpha), Color.Transparent),
                    center = c1,
                    radius = maxDim * 0.58f,
                ),
                center = c1,
                radius = maxDim * 0.58f,
            )

            // Orb 2 — indigo-violet mid-right drift
            val c2 = Offset(
                x = w * (0.82f + 0.10f * sin(phase + 1.2f)),
                y = h * (0.42f + 0.12f * cos(phase + 0.5f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbIndigo.copy(alpha = orbAlpha * 0.9f), Color.Transparent),
                    center = c2,
                    radius = maxDim * 0.52f,
                ),
                center = c2,
                radius = maxDim * 0.52f,
            )

            // Orb 3 — cool cyan bottom-left drift
            val c3 = Offset(
                x = w * (0.26f + 0.12f * sin(phase * 0.7f + 2.5f)),
                y = h * (0.84f + 0.08f * cos(phase + 2.1f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbCyan.copy(alpha = orbAlpha * 0.78f), Color.Transparent),
                    center = c3,
                    radius = maxDim * 0.50f,
                ),
                center = c3,
                radius = maxDim * 0.50f,
            )

            // Orb 4 — soft violet sheen upper-right
            val c4 = Offset(
                x = w * (0.72f + 0.08f * cos(phase + 3.7f)),
                y = h * (0.14f + 0.07f * sin(phase + 3.0f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(orbRose.copy(alpha = orbAlpha * 0.5f), Color.Transparent),
                    center = c4,
                    radius = maxDim * 0.40f,
                ),
                center = c4,
                radius = maxDim * 0.40f,
            )
        }
    }
}

/**
 * Luminous frosted glass card container with specular top-edge border and layered translucency.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    darkTheme: Boolean = LocalIsDarkTheme.current,
    elevation: Dp = if (darkTheme) 0.dp else 10.dp,
    accentTint: Color = LocalGlassAccent.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val fillBrush = if (darkTheme) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF283040).copy(alpha = 0.56f),
                Color(0xFF1A1F2B).copy(alpha = 0.42f),
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.72f),
                Color(0xFFF3F6FC).copy(alpha = 0.50f),
            )
        )
    }

    val borderBrush = if (darkTheme) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.28f),
                accentTint.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.05f),
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                Color.White.copy(alpha = 0.58f),
                accentTint.copy(alpha = 0.20f),
            )
        )
    }

    val shadowModifier = if (elevation > 0.dp) {
        Modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = accentTint.copy(alpha = 0.14f),
            spotColor = accentTint.copy(alpha = 0.16f),
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowModifier)
            .clip(shape)
            .background(brush = fillBrush, shape = shape)
            .border(width = 1.dp, brush = borderBrush, shape = shape),
        content = content,
    )
}

/**
 * Smoked translucent glass panel used strictly on the always-dark Player overlay.
 */
@Composable
fun PlayerGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    strong: Boolean = false,
    accentGlow: Boolean = false,
    accentTint: Color = LocalGlassAccent.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val fillBrush = Brush.verticalGradient(
        colors = if (strong) {
            listOf(
                Color(0xFF202530).copy(alpha = 0.84f),
                Color(0xFF12151C).copy(alpha = 0.78f),
            )
        } else {
            listOf(
                Color(0xFF1F242E).copy(alpha = 0.62f),
                Color(0xFF101319).copy(alpha = 0.48f),
            )
        }
    )

    val borderBrush = Brush.verticalGradient(
        colors = if (accentGlow) {
            listOf(
                accentTint.copy(alpha = 0.76f),
                Color.White.copy(alpha = 0.22f),
                accentTint.copy(alpha = 0.30f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.30f),
                accentTint.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.06f),
            )
        }
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush = fillBrush, shape = shape)
            .border(width = 1.dp, brush = borderBrush, shape = shape),
        content = content,
    )
}

/**
 * Interactive circular glass button with spring press bounce and specular highlight rim.
 */
@Composable
fun GlassCircleSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    darkGlass: Boolean = true,
    accentTint: Color = LocalGlassAccent.current,
    secondaryTint: Color = LocalGlassSecondary.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val fillBrush = when {
        active -> Brush.linearGradient(
            colors = listOf(
                accentTint.copy(alpha = 0.94f),
                secondaryTint.copy(alpha = 0.84f),
            )
        )
        darkGlass -> Brush.verticalGradient(
            colors = listOf(
                Color(0xFF252A36).copy(alpha = 0.66f),
                Color(0xFF12151C).copy(alpha = 0.50f),
            )
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.78f),
                Color(0xFFEEF2F8).copy(alpha = 0.54f),
            )
        )
    }

    val borderStroke = if (active) {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.50f))
    } else if (darkGlass) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.34f), accentTint.copy(alpha = 0.14f))
            ),
        )
    } else {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.95f), accentTint.copy(alpha = 0.18f))
            ),
        )
    }

    Box(
        modifier = modifier
            .springBounce(pressed = pressed, pressedScale = 0.90f, reduceMotion = reduceMotion)
            .clip(CircleShape)
            .background(brush = fillBrush, shape = CircleShape)
            .border(border = borderStroke, shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Subtle breathing radial halo behind the app emblem.
 */
@Composable
fun BreathingLogoHalo(
    modifier: Modifier = Modifier,
    color: Color = MarqueeAccent,
) {
    val reduceMotion = LocalReduceMotion.current
    val pulse = if (reduceMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "logo_halo")
        val value by transition.animateFloat(
            initialValue = 0.90f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "halo_scale",
        )
        value
    }

    Box(
        modifier = modifier.drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        color.copy(alpha = 0.38f),
                        color.copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    radius = (size.minDimension * 0.72f) * pulse,
                ),
                radius = (size.minDimension * 0.72f) * pulse,
            )
        },
    )
}
