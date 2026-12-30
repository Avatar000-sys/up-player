package com.example.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

data class DecodedArtworkBackdrop(
    val path: String? = null,
    val bitmap: Bitmap? = null,
    val palette: ArtworkPalette,
)

/**
 * Loads and extracts the color palette off the main thread for any song banner or video poster.
 */
@Composable
fun rememberArtworkBackdrop(
    artworkPath: String?,
    darkTheme: Boolean = LocalIsDarkTheme.current,
): DecodedArtworkBackdrop {
    val fallback = ArtworkPalette.defaultFor(darkTheme)
    val loaded by produceState(
        initialValue = DecodedArtworkBackdrop(path = null, bitmap = null, palette = fallback),
        key1 = artworkPath,
        key2 = darkTheme,
    ) {
        if (artworkPath.isNullOrBlank()) {
            value = DecodedArtworkBackdrop(path = null, bitmap = null, palette = fallback)
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val decoded = ArtworkPaletteExtractor.decodeBackdropBitmap(artworkPath, maxDim = 240)
            if (decoded == null) {
                DecodedArtworkBackdrop(path = null, bitmap = null, palette = fallback)
            } else {
                val palette = ArtworkPaletteExtractor.extractFromBitmap(decoded, fallback)
                val renderBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    decoded
                } else {
                    ArtworkPaletteExtractor.createSoftBackdropBitmap(decoded, targetSize = 30)
                }
                DecodedArtworkBackdrop(path = artworkPath, bitmap = renderBitmap, palette = palette)
            }
        }
    }
    return loaded
}

/**
 * Smoothly animates an extracted artwork palette so transitions between songs or posters melt seamlessly.
 */
@Composable
fun rememberAnimatedArtworkPalette(
    palette: ArtworkPalette,
): ArtworkPalette {
    val reduceMotion = LocalReduceMotion.current
    val durationMs = if (reduceMotion) 0 else 650

    val primary by animateColorAsState(
        targetValue = palette.primary,
        animationSpec = tween(durationMs),
        label = "artwork_primary",
    )
    val secondary by animateColorAsState(
        targetValue = palette.secondary,
        animationSpec = tween(durationMs),
        label = "artwork_secondary",
    )
    val deepBase by animateColorAsState(
        targetValue = palette.deepBase,
        animationSpec = tween(durationMs),
        label = "artwork_deep_base",
    )
    val lightTint by animateColorAsState(
        targetValue = palette.lightTint,
        animationSpec = tween(durationMs),
        label = "artwork_light_tint",
    )
    return ArtworkPalette(
        primary = primary,
        secondary = secondary,
        deepBase = deepBase,
        lightTint = lightTint,
        hasArtwork = palette.hasArtwork,
    )
}

/**
 * Full-screen frosted glassmorphic backdrop that reflects the active song banner or video poster.
 * Uses RenderEffect blur on Android 12+ and bilinear downscaled canvas softening + tinted glow orbs on API 26-30.
 */
@Composable
fun ArtworkGlassBackdrop(
    backdrop: DecodedArtworkBackdrop,
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = LocalIsDarkTheme.current,
    intensity: Float = 1f,
) {
    val isAmoled = LocalIsAmoledTheme.current
    if (isAmoled) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
        )
        return
    }
    val reduceMotion = LocalReduceMotion.current
    val animate = rememberGlassAnimationActive()
    val clampedIntensity = intensity.coerceIn(0f, 1f)
    val baseColor = if (darkTheme) palette.deepBase else palette.lightTint

    val phase = if (!animate) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "artwork_aura_drift")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "artwork_aura_phase",
        )
        animated
    }

    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = 58.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor),
    ) {
        // Layer 1: Full-bleed crossfading blurred song banner / video poster
        AnimatedContent(
            targetState = backdrop,
            transitionSpec = {
                fadeIn(tween(if (reduceMotion) 0 else 520)) togetherWith
                    fadeOut(tween(if (reduceMotion) 0 else 480))
            },
            contentKey = { it.path ?: "none" },
            label = "artwork_bg_crossfade",
            modifier = Modifier.fillMaxSize(),
        ) { active ->
            val bmp = active.bitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Slight overscan prevents blur edge bleed & adds gentle living motion
                            val breath = if (reduceMotion) 0f else sin(phase) * 0.03f
                            scaleX = 1.18f + breath
                            scaleY = 1.18f + breath
                            alpha = if (darkTheme) {
                                0.88f * clampedIntensity
                            } else {
                                0.56f * clampedIntensity
                            }
                        }
                        .then(blurModifier),
                )
            }
        }

        // Layer 2: Drifting luminous color aura orbs derived from the artwork palette
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(48.dp)
                    } else {
                        Modifier
                    }
                ),
        ) {
            val w = size.width
            val h = size.height
            val maxDim = maxOf(w, h)
            val orbAlpha = if (darkTheme) {
                (if (palette.hasArtwork) 0.42f else 0.34f) * clampedIntensity
            } else {
                (if (palette.hasArtwork) 0.36f else 0.40f) * clampedIntensity
            }

            val c1 = Offset(
                x = w * (0.20f + 0.14f * cos(phase)),
                y = h * (0.18f + 0.08f * sin(phase * 0.8f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.primary.copy(alpha = orbAlpha), Color.Transparent),
                    center = c1,
                    radius = maxDim * 0.62f,
                ),
                center = c1,
                radius = maxDim * 0.62f,
            )

            val c2 = Offset(
                x = w * (0.82f + 0.10f * sin(phase + 1.3f)),
                y = h * (0.46f + 0.12f * cos(phase + 0.6f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.secondary.copy(alpha = orbAlpha * 0.92f), Color.Transparent),
                    center = c2,
                    radius = maxDim * 0.56f,
                ),
                center = c2,
                radius = maxDim * 0.56f,
            )

            val c3 = Offset(
                x = w * (0.30f + 0.12f * sin(phase * 0.7f + 2.4f)),
                y = h * (0.86f + 0.07f * cos(phase + 2.0f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.primary.copy(alpha = orbAlpha * 0.65f), Color.Transparent),
                    center = c3,
                    radius = maxDim * 0.50f,
                ),
                center = c3,
                radius = maxDim * 0.50f,
            )
        }

        // Layer 3: Theme-safe frosted glass veil so foreground text stays crystal clear over any bright or dark poster
        val veilBrush = if (darkTheme) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to palette.deepBase.copy(alpha = 0.50f),
                    0.38f to palette.deepBase.copy(alpha = 0.36f),
                    0.70f to palette.deepBase.copy(alpha = 0.58f),
                    1.0f to palette.deepBase.copy(alpha = 0.80f),
                ),
            )
        } else {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to palette.lightTint.copy(alpha = 0.68f),
                    0.45f to Color.White.copy(alpha = 0.58f),
                    1.0f to palette.lightTint.copy(alpha = 0.78f),
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(veilBrush),
        )

        // Layer 4: Delicate diagonal specular frost sheen across the glass surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (darkTheme) 0.08f else 0.24f),
                            Color.Transparent,
                            palette.primary.copy(alpha = if (darkTheme) 0.06f else 0.08f),
                        ),
                    ),
                ),
        )
    }
}
