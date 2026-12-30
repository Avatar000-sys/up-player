package com.example.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.settings.GlassIntensity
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
 * Shared GPU backdrop texture state for pure-glass live blur on Android 12+.
 * Recording the gradient ONCE into [blurredLayer] and slicing it in shared glass containers
 * guarantees crisp ~24dp real backdrop blur at 60fps without blurring individual list rows.
 */
@Stable
class GlassBackdropState(
    val blurredLayer: GraphicsLayer,
) {
    var originInRoot by mutableStateOf(Offset.Zero)
    var hasContent by mutableStateOf(false)
}

val LocalGlassBackdropState = staticCompositionLocalOf<GlassBackdropState?> { null }
val LocalVideoPlaybackActive = staticCompositionLocalOf { false }

/**
 * Returns true only when background gradient animation should run:
 * - app lifecycle is visible (RESUMED)
 * - reduce motion / remove animations is disabled
 * - battery saver is OFF
 * - not playing full-screen video
 */
@Composable
fun rememberGlassAnimationActive(forcePaused: Boolean = false): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduceMotion = LocalReduceMotion.current
    val videoActive = LocalVideoPlaybackActive.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }

    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isPowerSave by remember(powerManager) {
        mutableStateOf(powerManager?.isPowerSaveMode == true)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context, powerManager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    isPowerSave = powerManager?.isPowerSaveMode == true
                }
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching { context.registerReceiver(receiver, filter) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    return !forcePaused && !reduceMotion && !videoActive && isResumed && !isPowerSave
}

/**
 * Wraps a screen's animated gradient [background] and foreground [content], capturing a single
 * shared GPU-blurred texture on Android 12+ so every child [GlassSurface]/[GlassCard]/[GlassButton]
 * can render real ~24dp backdrop blur cleanly and cheaply.
 */
@Composable
fun GlassBackdropHost(
    modifier: Modifier = Modifier,
    blurEnabled: Boolean = true,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val isAmoled = LocalIsAmoledTheme.current
    val reduceTransparency = LocalReduceTransparency.current
    val intensity = LocalGlassIntensity.current
    val density = LocalDensity.current
    val canLiveBlur = blurEnabled &&
        !isAmoled &&
        !reduceTransparency &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val blurredLayer = rememberGraphicsLayer()
    val state = remember(blurredLayer) { GlassBackdropState(blurredLayer) }
    val blurPx = with(density) { intensity.blurDp.dp.toPx() }

    if (canLiveBlur) {
        blurredLayer.renderEffect = remember(blurPx) {
            BlurEffect(blurPx, blurPx, TileMode.Clamp)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                state.originInRoot = coords.positionInRoot()
            },
    ) {
        // Record background once; draw crisp unblurred backdrop behind foreground UI
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (canLiveBlur && size.width > 0f && size.height > 0f) {
                        state.blurredLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        state.hasContent = true
                    } else {
                        state.hasContent = false
                    }
                    drawContent()
                },
        ) {
            background()
        }

        CompositionLocalProvider(
            LocalGlassBackdropState provides if (canLiveBlur) state else null,
        ) {
            content()
        }
    }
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
 * Soft, slowly moving color gradient backdrop (blue & purple by default, or accent-tinted).
 * Pure black (#000000) in AMOLED Black mode without gradient.
 * Automatically pauses when hidden, during video playback, in battery saver, or reduce motion.
 */
@Composable
fun AmbientGlassBackdrop(
    modifier: Modifier = Modifier,
    darkTheme: Boolean = LocalIsDarkTheme.current,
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

    val animate = rememberGlassAnimationActive()
    val accentOverride = LocalAccentOverride.current
    val baseColor = if (darkTheme) Color(0xFF0A0F1D) else Color(0xFFEAF0FC)

    val phase = if (!animate) {
        0.65f
    } else {
        val transition = rememberInfiniteTransition(label = "pure_glass_drift")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pure_glass_phase",
        )
        animated
    }

    val primaryBlue = accentOverride ?: if (darkTheme) Color(0xFF2563EB) else Color(0xFF60A5FA)
    val secondaryPurple = if (accentOverride != null) {
        accentOverride.copy(
            red = (accentOverride.red * 0.72f + 0.28f).coerceIn(0f, 1f),
            blue = (accentOverride.blue * 0.75f + 0.25f).coerceIn(0f, 1f),
        )
    } else {
        if (darkTheme) Color(0xFF7C3AED) else Color(0xFFA78BFA)
    }
    val softIndigo = if (darkTheme) Color(0xFF4F46E5) else Color(0xFF818CF8)
    val cyanHint = if (darkTheme) Color(0xFF0EA5E9) else Color(0xFF67E8F9)
    val orbAlpha = if (darkTheme) 0.44f else 0.46f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val maxDim = maxOf(w, h)

            val c1 = Offset(
                x = w * (0.20f + 0.14f * cos(phase)),
                y = h * (0.16f + 0.08f * sin(phase * 0.8f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryBlue.copy(alpha = orbAlpha), Color.Transparent),
                    center = c1,
                    radius = maxDim * 0.68f,
                ),
                center = c1,
                radius = maxDim * 0.68f,
            )

            val c2 = Offset(
                x = w * (0.84f + 0.10f * sin(phase + 1.2f)),
                y = h * (0.44f + 0.12f * cos(phase + 0.5f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryPurple.copy(alpha = orbAlpha * 0.96f), Color.Transparent),
                    center = c2,
                    radius = maxDim * 0.62f,
                ),
                center = c2,
                radius = maxDim * 0.62f,
            )

            val c3 = Offset(
                x = w * (0.28f + 0.12f * sin(phase * 0.7f + 2.5f)),
                y = h * (0.85f + 0.08f * cos(phase + 2.1f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(cyanHint.copy(alpha = orbAlpha * 0.72f), Color.Transparent),
                    center = c3,
                    radius = maxDim * 0.56f,
                ),
                center = c3,
                radius = maxDim * 0.56f,
            )

            val c4 = Offset(
                x = w * (0.76f + 0.08f * cos(phase + 3.7f)),
                y = h * (0.12f + 0.07f * sin(phase + 3.0f)),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(softIndigo.copy(alpha = orbAlpha * 0.62f), Color.Transparent),
                    center = c4,
                    radius = maxDim * 0.48f,
                ),
                center = c4,
                radius = maxDim * 0.48f,
            )
        }
    }
}

/**
 * Pure-glass building block matching Section 12 specs:
 * - Real ~24dp backdrop blur on Android 12+ shared containers (when [blurEnabled] && !reduceTransparency)
 * - White 8-15% translucent fill in dark theme (with contrast scrim for >=4.5:1 readability)
 * - White 40-60% translucent fill in light theme
 * - 1dp directional border: brighter top-left, fading bottom-right
 * - Subtle top specular highlight and soft outer shadow
 * - Solid surface when [LocalReduceTransparency] is enabled
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    darkTheme: Boolean = LocalIsDarkTheme.current,
    blurEnabled: Boolean = true,
    elevation: Dp = if (darkTheme) 6.dp else 10.dp,
    accentTint: Color = LocalGlassAccent.current,
    highlightAccent: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val isAmoled = LocalIsAmoledTheme.current
    val intensity = LocalGlassIntensity.current
    val reduceTransparency = LocalReduceTransparency.current
    val backdropState = LocalGlassBackdropState.current
    var myOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val canSliceBlur = blurEnabled &&
        backdropState != null &&
        !isAmoled &&
        !reduceTransparency &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val borderBrush = remember(darkTheme, isAmoled, accentTint, highlightAccent, intensity, reduceTransparency) {
        val scale = intensity.borderAlphaScale
        when {
            reduceTransparency -> Brush.linearGradient(
                listOf(
                    if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f),
                    if (darkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
                ),
            )
            highlightAccent -> Brush.linearGradient(
                colors = listOf(
                    accentTint.copy(alpha = 0.85f),
                    Color.White.copy(alpha = (if (darkTheme) 0.36f else 0.72f) * scale),
                    accentTint.copy(alpha = 0.16f),
                ),
            )
            darkTheme || isAmoled -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = (0.34f * scale).coerceAtMost(0.50f)),
                    Color.White.copy(alpha = (0.14f * scale).coerceAtMost(0.28f)),
                    Color.White.copy(alpha = 0.04f),
                ),
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.98f),
                    Color.White.copy(alpha = 0.62f),
                    accentTint.copy(alpha = 0.12f),
                ),
            )
        }
    }

    val solidFill = when {
        isAmoled -> Color(0xFF0E0E11)
        darkTheme -> Color(0xFF1A1E28)
        else -> Color(0xFFF6F8FC)
    }

    val fillBrush = remember(darkTheme, isAmoled, intensity, reduceTransparency) {
        if (reduceTransparency) {
            Brush.verticalGradient(listOf(solidFill, solidFill))
        } else if (isAmoled) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = intensity.darkWhiteAlpha * 0.90f),
                    Color.White.copy(alpha = intensity.darkWhiteAlpha * 0.50f),
                ),
            )
        } else if (darkTheme) {
            // Pure glass white 8-15% plus subtle contrast tint for >=4.5:1 readability
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = intensity.darkWhiteAlpha),
                    Color.White.copy(alpha = intensity.darkWhiteAlpha * 0.62f),
                ),
            )
        } else {
            // Pure glass white 40-60% in light theme
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = intensity.lightWhiteAlpha),
                    Color.White.copy(alpha = (intensity.lightWhiteAlpha - 0.08f).coerceAtLeast(0.32f)),
                ),
            )
        }
    }

    val shadowMod = if (elevation > 0.dp && !isAmoled && !reduceTransparency) {
        Modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = (if (darkTheme) Color.Black else accentTint).copy(alpha = if (darkTheme) 0.42f else 0.14f),
            spotColor = (if (darkTheme) Color.Black else accentTint).copy(alpha = if (darkTheme) 0.42f else 0.18f),
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowMod)
            .clip(shape)
            .onGloballyPositioned { coords ->
                if (canSliceBlur) {
                    myOriginInRoot = coords.positionInRoot()
                }
            },
    ) {
        // 1. Live GPU-blurred backdrop crop (shared single layer, Android 12+ only)
        if (canSliceBlur && backdropState.hasContent) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val dx = backdropState.originInRoot.x - myOriginInRoot.x
                        val dy = backdropState.originInRoot.y - myOriginInRoot.y
                        translate(left = dx, top = dy) {
                            drawLayer(backdropState.blurredLayer)
                        }
                    },
            )
        }

        // 2. Contrast-safe base tint in dark theme so text stays >= 4.5:1
        if (!reduceTransparency && (darkTheme || isAmoled)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        color = if (isAmoled) {
                            Color.Black.copy(alpha = 0.86f)
                        } else {
                            Color(0xFF0B0F1A).copy(alpha = intensity.darkContrastScrimAlpha)
                        },
                    ),
            )
        } else if (!reduceTransparency && !darkTheme && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // Extra milky frost below Android 12 without live blur
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.White.copy(alpha = 0.28f)),
            )
        }

        // 3. Pure-glass translucent white fill
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(brush = fillBrush, shape = shape),
        )

        // 4. Subtle inner specular top highlight rim
        if (!reduceTransparency) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (darkTheme) 0.28f else 0.90f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }

        // 5. Foreground content
        content()

        // 6. 1dp directional border (bright top-left -> fading bottom-right)
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(width = 1.dp, brush = borderBrush, shape = shape),
        )
    }
}

/**
 * Rounded pure-glass card container (20-28dp corners).
 * Pass [blurEnabled] = false on repeating LazyColumn list rows for optimal scroll performance.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    darkTheme: Boolean = LocalIsDarkTheme.current,
    elevation: Dp = if (darkTheme) 4.dp else 10.dp,
    accentTint: Color = LocalGlassAccent.current,
    blurEnabled: Boolean = true,
    highlightAccent: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        shape = shape,
        darkTheme = darkTheme,
        blurEnabled = blurEnabled,
        elevation = elevation,
        accentTint = accentTint,
        highlightAccent = highlightAccent,
        content = content,
    )
}

/**
 * Pill-shaped pure-glass button with press bounce, ripple, and minimum 48dp touch target.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    darkTheme: Boolean = LocalIsDarkTheme.current,
    accentTint: Color = LocalGlassAccent.current,
    secondaryTint: Color = LocalGlassSecondary.current,
    blurEnabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.45f

    val bounceMod = modifier
        .heightIn(min = 48.dp)
        .springBounce(pressed = pressed && enabled, pressedScale = 0.94f, reduceMotion = reduceMotion)
        .graphicsLayer { this.alpha = alpha }

    if (primary) {
        Box(
            modifier = bounceMod
                .shadow(
                    elevation = if (darkTheme) 8.dp else 12.dp,
                    shape = CircleShape,
                    ambientColor = accentTint.copy(alpha = 0.42f),
                    spotColor = secondaryTint.copy(alpha = 0.36f),
                )
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(listOf(accentTint, secondaryTint)),
                    shape = CircleShape,
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.68f), Color.White.copy(alpha = 0.14f)),
                    ),
                    shape = CircleShape,
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = Color.White),
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    } else {
        GlassSurface(
            modifier = bounceMod
                .clip(CircleShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = if (darkTheme) Color.White else accentTint),
                    onClick = onClick,
                ),
            shape = CircleShape,
            darkTheme = darkTheme,
            blurEnabled = blurEnabled,
            elevation = if (darkTheme) 2.dp else 6.dp,
            accentTint = accentTint,
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

/**
 * Pure-glass modal bottom sheet wrapper with translucent frosted fill, specular top edge,
 * and safe navigation bar padding.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    darkTheme: Boolean = LocalIsDarkTheme.current,
    containerTint: Color? = null,
    contentColor: Color = if (darkTheme) Color.White else MaterialTheme.colorScheme.onSurface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isAmoled = LocalIsAmoledTheme.current
    val intensity = LocalGlassIntensity.current
    val reduceTransparency = LocalReduceTransparency.current
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    val containerColor = when {
        reduceTransparency && isAmoled -> Color(0xFF0A0A0C)
        reduceTransparency && darkTheme -> Color(0xFF181C26)
        reduceTransparency -> Color(0xFFF6F8FC)
        containerTint != null -> containerTint
        isAmoled -> Color(0xEE08080A)
        darkTheme -> Color(0xFF131826).copy(alpha = (0.78f + intensity.darkWhiteAlpha).coerceIn(0.84f, 0.94f))
        else -> Color(0xFFF2F5FC).copy(alpha = (0.86f + intensity.lightWhiteAlpha * 0.14f).coerceIn(0.88f, 0.96f))
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (darkTheme) 0.36f else 0.92f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
                BottomSheetDefaults.DragHandle(
                    color = (if (darkTheme) Color.White else Color.Black).copy(alpha = 0.28f),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            content = content,
        )
    }
}

/**
 * Pure-glass modal dialog wrapper with directional border, specular top highlight, and
 * readable contrast-safe fill.
 */
@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = LocalIsDarkTheme.current,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val isAmoled = LocalIsAmoledTheme.current
    val intensity = LocalGlassIntensity.current
    val reduceTransparency = LocalReduceTransparency.current
    val shape = RoundedCornerShape(26.dp)

    val bg = when {
        reduceTransparency && isAmoled -> Color(0xFF0C0C0F)
        reduceTransparency && darkTheme -> Color(0xFF1A1F2B)
        reduceTransparency -> Color(0xFFFFFFFF)
        isAmoled -> Color(0xF00A0A0D)
        darkTheme -> Color(0xFF141A29).copy(alpha = (0.82f + intensity.darkWhiteAlpha * 0.5f).coerceIn(0.85f, 0.94f))
        else -> Color(0xFFF6F9FF).copy(alpha = 0.94f)
    }

    val borderBrush = Brush.linearGradient(
        if (darkTheme || isAmoled) {
            listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.05f))
        } else {
            listOf(Color.White.copy(alpha = 0.98f), Color.White.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.08f))
        },
    )

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .shadow(elevation = 20.dp, shape = shape, ambientColor = Color.Black.copy(alpha = 0.45f))
                .clip(shape)
                .background(bg, shape)
                .border(1.dp, borderBrush, shape),
        ) {
            if (!reduceTransparency) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (darkTheme) 0.40f else 0.95f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
            ) {
                if (title != null) {
                    CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides if (darkTheme) Color.White else MaterialTheme.colorScheme.onSurface,
                        androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.titleLarge,
                    ) {
                        title()
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                if (text != null) {
                    CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides if (darkTheme) Color.White.copy(alpha = 0.84f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                    ) {
                        text()
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    confirmButton()
                }
            }
        }
    }
}

/**
 * Smoked translucent glass panel used on the always-dark Music & Video Player overlays.
 * Uses pure translucent fill + directional border + top highlight (no live blur over video!).
 */
@Composable
fun PlayerGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    accentGlow: Boolean = false,
    accentTint: Color = LocalGlassAccent.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val intensity = LocalGlassIntensity.current
    val reduceTransparency = LocalReduceTransparency.current

    val fillBrush = when {
        reduceTransparency -> Brush.verticalGradient(
            listOf(Color(0xFF141822), Color(0xFF0E1118)),
        )
        strong -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (intensity.darkWhiteAlpha + 0.04f).coerceAtMost(0.18f)),
                Color.White.copy(alpha = intensity.darkWhiteAlpha * 0.65f),
            ),
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = intensity.darkWhiteAlpha),
                Color.White.copy(alpha = intensity.darkWhiteAlpha * 0.45f),
            ),
        )
    }

    val scrimAlpha = when {
        reduceTransparency -> 0f
        strong -> (intensity.darkContrastScrimAlpha + 0.24f).coerceAtMost(0.84f)
        else -> (intensity.darkContrastScrimAlpha + 0.08f).coerceAtMost(0.68f)
    }

    val borderBrush = Brush.linearGradient(
        colors = if (accentGlow) {
            listOf(
                accentTint.copy(alpha = 0.85f),
                Color.White.copy(alpha = 0.26f),
                accentTint.copy(alpha = 0.22f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.05f),
            )
        },
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF090C14).copy(alpha = scrimAlpha), shape)
            .background(brush = fillBrush, shape = shape)
            .border(width = 1.dp, brush = borderBrush, shape = shape),
    ) {
        if (!reduceTransparency) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.32f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }
        content()
    }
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
    val intensity = LocalGlassIntensity.current
    val reduceTransparency = LocalReduceTransparency.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val baseBg = when {
        active -> Brush.linearGradient(
            colors = listOf(
                accentTint.copy(alpha = 0.94f),
                secondaryTint.copy(alpha = 0.86f),
            ),
        )
        reduceTransparency && darkGlass -> Brush.verticalGradient(listOf(Color(0xFF1C212E), Color(0xFF151924)))
        reduceTransparency -> Brush.verticalGradient(listOf(Color(0xFFF3F6FC), Color(0xFFE7ECF6)))
        darkGlass -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (intensity.darkWhiteAlpha + 0.03f).coerceAtMost(0.18f)),
                Color.White.copy(alpha = intensity.darkWhiteAlpha * 0.65f),
            ),
        )
        else -> Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (intensity.lightWhiteAlpha + 0.14f).coerceAtMost(0.76f)),
                Color.White.copy(alpha = intensity.lightWhiteAlpha * 0.90f),
            ),
        )
    }

    val borderStroke = if (active) {
        BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.72f), Color.White.copy(alpha = 0.18f))),
        )
    } else if (darkGlass) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.08f)),
            ),
        )
    } else {
        BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.98f), accentTint.copy(alpha = 0.16f)),
            ),
        )
    }

    Box(
        modifier = modifier
            .springBounce(pressed = pressed, pressedScale = 0.90f, reduceMotion = reduceMotion)
            .clip(CircleShape)
            .then(
                if (!active && darkGlass && !reduceTransparency) {
                    Modifier.background(Color(0xFF0A0E18).copy(alpha = intensity.darkContrastScrimAlpha + 0.08f), CircleShape)
                } else {
                    Modifier
                },
            )
            .background(brush = baseBg, shape = CircleShape)
            .border(border = borderStroke, shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = if (darkGlass || active) Color.White else accentTint),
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
    val animate = rememberGlassAnimationActive()
    val pulse = if (!animate) {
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

/**
 * Consistent frosted pure-glass tint for DropdownMenus respecting AMOLED Black,
 * Reduce Transparency, and the active GlassIntensity setting.
 */
@Composable
fun glassMenuContainerColor(darkTheme: Boolean = LocalIsDarkTheme.current): Color {
    val isAmoled = LocalIsAmoledTheme.current
    val intensity = LocalGlassIntensity.current
    val reduceTransparency = LocalReduceTransparency.current
    return when {
        reduceTransparency && isAmoled -> Color(0xFF0C0C0F)
        reduceTransparency && darkTheme -> Color(0xFF1A1F2B)
        reduceTransparency -> Color(0xFFFFFFFF)
        isAmoled -> Color(0xEC0A0A0D)
        darkTheme -> Color(0xFF141A29).copy(alpha = (0.82f + intensity.darkWhiteAlpha * 0.5f).coerceIn(0.86f, 0.94f))
        else -> Color(0xFFF6F9FF).copy(alpha = 0.92f)
    }
}

