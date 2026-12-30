package com.example.ui.music

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.player.VisualizerBandMath
import com.example.settings.MusicPlayerTheme
import com.example.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Returns true only while the screen is interactive (not turned off) AND the host
 * lifecycle is at least RESUMED (not backgrounded). Used to pause all theme animations.
 */
@Composable
fun rememberScreenAndLifecycleActive(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }

    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isScreenOn by remember(powerManager) {
        mutableStateOf(powerManager?.isInteractive ?: true)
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

    DisposableEffect(context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> isScreenOn = false
                    Intent.ACTION_SCREEN_ON -> isScreenOn = true
                }
            }
        }
        runCatching { context.registerReceiver(receiver, filter) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    return isResumed && isScreenOn
}

/**
 * Accumulates rotation angle frame-by-frame while [shouldAnimate] is true.
 * Pausing freezes the disc/reel at its exact current angle, and resuming continues from it.
 */
@Composable
fun rememberContinuousRotationAngle(
    shouldAnimate: Boolean,
    degreesPerSecond: Float,
): State<Float> {
    val angle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shouldAnimate, degreesPerSecond) {
        if (!shouldAnimate || degreesPerSecond == 0f) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val deltaSec = ((frameNanos - lastNanos).coerceIn(0L, 100_000_000L)) / 1_000_000_000f
                    angle.floatValue = (angle.floatValue + deltaSec * degreesPerSecond) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }
    return angle
}

/**
 * Shared Compose Canvas stage for all 6 Now Playing themes.
 * Works both full-size in [MusicPlayerScreen] and scaled down as a live preview
 * in Settings and the Theme Picker sheet.
 */
@Composable
fun NowPlayingThemeStage(
    theme: MusicPlayerTheme,
    title: String,
    artist: String,
    album: String? = null,
    formatBadge: String? = null,
    artworkBitmap: ImageBitmap?,
    isPlaying: Boolean,
    progressFraction: Float,
    audioBands: FloatArray,
    accentColor: Color,
    secondaryColor: Color,
    deepBaseColor: Color,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    val reduceMotion = LocalReduceMotion.current
    val isActive = rememberScreenAndLifecycleActive()
    val shouldAnimate = isPlaying && !reduceMotion && isActive

    when (theme) {
        MusicPlayerTheme.CLASSIC -> ClassicArtworkTheme(
            artworkBitmap = artworkBitmap,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            deepBaseColor = deepBaseColor,
            isPlaying = isPlaying,
            isPreview = isPreview,
            modifier = modifier,
        )
        MusicPlayerTheme.CD -> CdDiscTheme(
            artworkBitmap = artworkBitmap,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            deepBaseColor = deepBaseColor,
            shouldAnimate = shouldAnimate,
            isPreview = isPreview,
            modifier = modifier,
        )
        MusicPlayerTheme.VINYL -> VinylRecordTheme(
            artworkBitmap = artworkBitmap,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            isPlaying = isPlaying,
            shouldAnimate = shouldAnimate,
            reduceMotion = reduceMotion,
            isPreview = isPreview,
            modifier = modifier,
        )
        MusicPlayerTheme.CASSETTE -> CassetteTapeTheme(
            title = title,
            artist = artist,
            progressFraction = progressFraction.coerceIn(0f, 1f),
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            shouldAnimate = shouldAnimate,
            isPreview = isPreview,
            modifier = modifier,
        )
        MusicPlayerTheme.VISUALIZER -> VisualizerTheme(
            audioBands = audioBands,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            deepBaseColor = deepBaseColor,
            shouldAnimate = shouldAnimate,
            isPreview = isPreview,
            modifier = modifier,
        )
        MusicPlayerTheme.MINIMAL -> MinimalTypographyTheme(
            title = title,
            artist = artist,
            album = album,
            formatBadge = formatBadge,
            accentColor = accentColor,
            secondaryColor = secondaryColor,
            isPreview = isPreview,
            modifier = modifier,
        )
    }
}

@Composable
private fun ClassicArtworkTheme(
    artworkBitmap: ImageBitmap?,
    accentColor: Color,
    secondaryColor: Color,
    deepBaseColor: Color,
    isPlaying: Boolean,
    isPreview: Boolean,
    modifier: Modifier,
) {
    val corner = if (isPreview) 14.dp else 30.dp
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .shadow(
                elevation = when {
                    isPreview -> 4.dp
                    isPlaying -> 28.dp
                    else -> 12.dp
                },
                shape = shape,
                ambientColor = accentColor.copy(alpha = 0.55f),
                spotColor = secondaryColor.copy(alpha = 0.45f),
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        secondaryColor.copy(alpha = 0.55f),
                        deepBaseColor,
                        accentColor.copy(alpha = 0.45f),
                    )
                )
            )
            .border(
                width = if (isPreview) 1.dp else 1.5.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.46f),
                        accentColor.copy(alpha = 0.25f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (artworkBitmap != null) {
            Image(
                bitmap = artworkBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawDefaultMusicEmblem(accentColor, secondaryColor)
            }
        }
    }
}

@Composable
private fun CdDiscTheme(
    artworkBitmap: ImageBitmap?,
    accentColor: Color,
    secondaryColor: Color,
    deepBaseColor: Color,
    shouldAnimate: Boolean,
    isPreview: Boolean,
    modifier: Modifier,
) {
    val angle by rememberContinuousRotationAngle(
        shouldAnimate = shouldAnimate,
        degreesPerSecond = if (isPreview) 40f else 28f,
    )

    Box(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.47f

            // Subtle outer shadow ring
            drawCircle(
                color = Color.Black.copy(alpha = 0.36f),
                radius = radius + 2.dp.toPx(),
                center = center.copy(y = center.y + if (isPreview) 2.dp.toPx() else 5.dp.toPx()),
            )

            // Brushed metallic silver disc base
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF9EA6B2),
                        0.32f to Color(0xFFDCE1E9),
                        0.68f to Color(0xFFBFC6D1),
                        0.92f to Color(0xFFE7ECF2),
                        1.0f to Color(0xFF8C94A0),
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )

            // Iridescent sweep rainbow reflections (two opposite spectral fans)
            drawCircle(
                brush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to Color.White.copy(alpha = 0.38f),
                        0.08f to Color(0xFFFF7AA2).copy(alpha = 0.42f),
                        0.15f to Color(0xFFFFE066).copy(alpha = 0.36f),
                        0.22f to Color(0xFF56F0B5).copy(alpha = 0.40f),
                        0.30f to Color(0xFF4DABF7).copy(alpha = 0.42f),
                        0.38f to Color.Transparent,
                        0.50f to Color.White.copy(alpha = 0.30f),
                        0.58f to Color(0xFFB197FC).copy(alpha = 0.38f),
                        0.66f to Color(0xFF66D9E8).copy(alpha = 0.36f),
                        0.74f to Color(0xFF8CE99A).copy(alpha = 0.32f),
                        0.82f to Color(0xFFFFD43B).copy(alpha = 0.28f),
                        0.90f to Color.Transparent,
                        1.00f to Color.White.copy(alpha = 0.38f),
                    ),
                    center = center,
                ),
                radius = radius * 0.96f,
                center = center,
            )

            // Fine track grooves
            for (r in listOf(0.88f, 0.80f, 0.72f, 0.64f, 0.56f)) {
                drawCircle(
                    color = Color.Black.copy(alpha = 0.08f),
                    radius = radius * r,
                    center = center,
                    style = Stroke(width = if (isPreview) 0.5.dp.toPx() else 0.8.dp.toPx()),
                )
            }

            // Center clear rim
            drawCircle(
                color = Color(0xFFE9EEF5).copy(alpha = 0.82f),
                radius = radius * 0.44f,
                center = center,
            )
            // Outer polished rim
            drawCircle(
                color = Color.White.copy(alpha = 0.75f),
                radius = radius,
                center = center,
                style = Stroke(width = if (isPreview) 1.dp.toPx() else 1.8.dp.toPx()),
            )
        }

        // Center circular artwork label rotating with the disc
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize(0.39f)
                .graphicsLayer { rotationZ = angle }
                .clip(CircleShape)
                .background(deepBaseColor)
                .border(
                    width = if (isPreview) 1.dp else 1.5.dp,
                    color = Color.White.copy(alpha = 0.68f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (artworkBitmap != null) {
                Image(
                    bitmap = artworkBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawDefaultMusicEmblem(accentColor, secondaryColor, compact = true)
                }
            }
            // Translucent polycarbonate hub + spindle hole
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension / 2f
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = r * 0.34f,
                    center = c,
                    style = Stroke(width = if (isPreview) 1.dp.toPx() else 2.dp.toPx()),
                )
                drawCircle(
                    color = Color(0xFF0B0E14),
                    radius = r * 0.23f,
                    center = c,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.40f),
                    radius = r * 0.23f,
                    center = c,
                    style = Stroke(width = if (isPreview) 0.7.dp.toPx() else 1.2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun VinylRecordTheme(
    artworkBitmap: ImageBitmap?,
    accentColor: Color,
    secondaryColor: Color,
    isPlaying: Boolean,
    shouldAnimate: Boolean,
    reduceMotion: Boolean,
    isPreview: Boolean,
    modifier: Modifier,
) {
    val angle by rememberContinuousRotationAngle(
        shouldAnimate = shouldAnimate,
        degreesPerSecond = if (isPreview) 36f else 24f,
    )
    // Tonearm smoothly moves onto the record when playing and lifts off when paused
    val tonearmProgress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (reduceMotion) spring(stiffness = Spring.StiffnessHigh) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "tonearm_angle",
    )

    Box(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        // Spinning black grooved vinyl disc
        Box(
            modifier = Modifier
                .fillMaxSize(0.92f)
                .align(Alignment.CenterStart)
                .graphicsLayer { rotationZ = angle },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerR = size.minDimension * 0.49f

                // Drop shadow
                drawCircle(
                    color = Color.Black.copy(alpha = 0.50f),
                    radius = outerR,
                    center = center.copy(y = center.y + if (isPreview) 2.dp.toPx() else 5.dp.toPx()),
                )
                // Black record body
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xFF141417),
                            0.35f to Color(0xFF0A0A0C),
                            0.85f to Color(0xFF151519),
                            1.0f to Color(0xFF232329),
                        ),
                        center = center,
                        radius = outerR,
                    ),
                    radius = outerR,
                    center = center,
                )

                // Concentric micro-grooves
                val grooveCount = if (isPreview) 7 else 14
                for (i in 0 until grooveCount) {
                    val t = i.toFloat() / grooveCount
                    val r = outerR * (0.43f + t * 0.53f)
                    drawCircle(
                        color = if (i % 2 == 0) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.45f),
                        radius = r,
                        center = center,
                        style = Stroke(width = if (isPreview) 0.5.dp.toPx() else 0.9.dp.toPx()),
                    )
                }

                // Dual specular vinyl sheen wedges
                drawCircle(
                    brush = Brush.sweepGradient(
                        colorStops = arrayOf(
                            0.00f to Color.White.copy(alpha = 0.16f),
                            0.12f to Color.Transparent,
                            0.46f to Color.Transparent,
                            0.50f to Color.White.copy(alpha = 0.13f),
                            0.62f to Color.Transparent,
                            1.00f to Color.White.copy(alpha = 0.16f),
                        ),
                        center = center,
                    ),
                    radius = outerR * 0.72f,
                    center = center,
                    style = Stroke(width = outerR * 0.46f),
                )

                // Subtle rim highlight
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = outerR,
                    center = center,
                    style = Stroke(width = if (isPreview) 0.8.dp.toPx() else 1.4.dp.toPx()),
                )
            }

            // Circular center artwork label
            Box(
                modifier = Modifier
                    .fillMaxSize(0.36f)
                    .clip(CircleShape)
                    .background(Color(0xFF1F1C18))
                    .border(
                        width = if (isPreview) 1.dp else 1.5.dp,
                        color = accentColor.copy(alpha = 0.82f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkBitmap != null) {
                    Image(
                        bitmap = artworkBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawDefaultMusicEmblem(accentColor, secondaryColor, compact = true)
                    }
                }
                // Center metallic spindle
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension * 0.10f
                    drawCircle(color = Color(0xFF111114), radius = r * 1.4f, center = c)
                    drawCircle(color = accentColor, radius = r * 0.85f, center = c)
                    drawCircle(color = Color.White.copy(alpha = 0.75f), radius = r * 0.35f, center = c)
                }
            }
        }

        // Pivoting turntable tonearm (lifts off at -26°, rests on groove at +18°)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.88f, size.height * 0.16f)
            val armDegrees = -26f + tonearmProgress * 44f
            val baseR = size.minDimension * 0.085f

            // Pivot mount base
            drawCircle(
                color = Color(0xFF1D1F26),
                radius = baseR * 1.15f,
                center = pivot,
            )
            drawCircle(
                color = Color(0xFF9EA4B0),
                radius = baseR,
                center = pivot,
                style = Stroke(width = if (isPreview) 1.dp.toPx() else 2.dp.toPx()),
            )

            rotate(degrees = armDegrees, pivot = pivot) {
                val armLength = size.minDimension * 0.56f
                val strokeW = if (isPreview) 2.2.dp.toPx() else 4.5.dp.toPx()

                val elbow = Offset(pivot.x - armLength * 0.06f, pivot.y + armLength * 0.68f)
                val tip = Offset(pivot.x - armLength * 0.25f, pivot.y + armLength * 0.90f)

                val armPath = Path().apply {
                    moveTo(pivot.x, pivot.y - baseR * 0.7f)
                    lineTo(pivot.x, pivot.y)
                    lineTo(elbow.x, elbow.y)
                    lineTo(tip.x, tip.y)
                }

                // Soft arm shadow
                drawPath(
                    path = armPath,
                    color = Color.Black.copy(alpha = 0.45f),
                    style = Stroke(width = strokeW * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                // Metallic tube
                drawPath(
                    path = armPath,
                    color = Color(0xFFE2E6EC),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                // Counterweight block behind pivot
                drawRoundRect(
                    color = Color(0xFF424752),
                    topLeft = Offset(pivot.x - baseR * 0.58f, pivot.y - baseR * 1.35f),
                    size = Size(baseR * 1.16f, baseR * 0.85f),
                    cornerRadius = CornerRadius(baseR * 0.25f, baseR * 0.25f),
                )

                // Headshell cartridge
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(tip.x - strokeW * 1.5f, tip.y - strokeW * 0.8f),
                    size = Size(strokeW * 3.0f, strokeW * 4.4f),
                    cornerRadius = CornerRadius(strokeW * 0.6f, strokeW * 0.6f),
                )
            }

            // Center pivot cap
            drawCircle(color = Color(0xFFDCE1E9), radius = baseR * 0.45f, center = pivot)
        }
    }
}

@Composable
private fun CassetteTapeTheme(
    title: String,
    artist: String,
    progressFraction: Float,
    accentColor: Color,
    secondaryColor: Color,
    shouldAnimate: Boolean,
    isPreview: Boolean,
    modifier: Modifier,
) {
    val reelAngle by rememberContinuousRotationAngle(
        shouldAnimate = shouldAnimate,
        degreesPerSecond = if (isPreview) 60f else 48f,
    )

    BoxWithConstraints(
        modifier = modifier.aspectRatio(1.48f),
        contentAlignment = Alignment.Center,
    ) {
        val containerWidth = maxWidth
        val containerHeight = maxHeight
        val shellCorner = if (isPreview) 8.dp else 18.dp
        val displayTitle = title.ifBlank { "Untitled Track" }
        val displayArtist = artist.ifBlank { "P.U Player" }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = if (isPreview) 4.dp else 22.dp,
                    shape = RoundedCornerShape(shellCorner),
                    ambientColor = accentColor.copy(alpha = 0.4f),
                )
                .clip(RoundedCornerShape(shellCorner))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF282B34), Color(0xFF17191F), Color(0xFF101216))
                    )
                )
                .border(
                    width = if (isPreview) 1.dp else 1.5.dp,
                    color = Color.White.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(shellCorner),
                ),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Outer corner screws
                val screwR = min(w, h) * 0.032f
                val inset = min(w, h) * 0.075f
                val screws = listOf(
                    Offset(inset, inset),
                    Offset(w - inset, inset),
                    Offset(inset, h - inset),
                    Offset(w - inset, h - inset),
                )
                screws.forEach { s ->
                    drawCircle(color = Color(0xFF5D6472), radius = screwR, center = s)
                    drawLine(
                        color = Color(0xFF1C1F26),
                        start = Offset(s.x - screwR * 0.6f, s.y - screwR * 0.25f),
                        end = Offset(s.x + screwR * 0.6f, s.y + screwR * 0.25f),
                        strokeWidth = screwR * 0.35f,
                    )
                }

                // Bottom trapezoid head cutout
                val cutTopY = h * 0.80f
                val cutPath = Path().apply {
                    moveTo(w * 0.22f, h)
                    lineTo(w * 0.27f, cutTopY)
                    lineTo(w * 0.73f, cutTopY)
                    lineTo(w * 0.78f, h)
                    close()
                }
                drawPath(path = cutPath, color = Color(0xFF0A0B0E))
                drawPath(
                    path = cutPath,
                    color = Color.White.copy(alpha = 0.12f),
                    style = Stroke(width = 1.dp.toPx()),
                )
                // Capstan holes inside cutout
                drawCircle(Color(0xFF282B34), radius = h * 0.042f, center = Offset(w * 0.35f, h * 0.90f))
                drawCircle(Color(0xFF282B34), radius = h * 0.042f, center = Offset(w * 0.65f, h * 0.90f))
                drawCircle(Color(0xFF1E2027), radius = h * 0.032f, center = Offset(w * 0.50f, h * 0.90f))

                // Cream paper label background
                val labelLeft = w * 0.09f
                val labelTop = h * 0.11f
                val labelW = w * 0.82f
                val labelH = h * 0.62f
                drawRoundRect(
                    color = Color(0xFFF3EFE6),
                    topLeft = Offset(labelLeft, labelTop),
                    size = Size(labelW, labelH),
                    cornerRadius = CornerRadius(h * 0.04f, h * 0.04f),
                )
                // Colored retro accent stripes across label
                drawRect(
                    color = accentColor,
                    topLeft = Offset(labelLeft, labelTop + labelH * 0.36f),
                    size = Size(labelW, labelH * 0.08f),
                )
                drawRect(
                    color = secondaryColor,
                    topLeft = Offset(labelLeft, labelTop + labelH * 0.44f),
                    size = Size(labelW, labelH * 0.055f),
                )
                // Subtle ruled lines on label
                drawLine(
                    color = Color(0xFF1A1B20).copy(alpha = 0.16f),
                    start = Offset(labelLeft + labelW * 0.06f, labelTop + labelH * 0.28f),
                    end = Offset(labelLeft + labelW * 0.94f, labelTop + labelH * 0.28f),
                    strokeWidth = 1.dp.toPx(),
                )

                // Dark translucent tape window
                val winLeft = w * 0.21f
                val winTop = h * 0.44f
                val winW = w * 0.58f
                val winH = h * 0.24f
                drawRoundRect(
                    color = Color(0xFF14161B),
                    topLeft = Offset(winLeft, winTop),
                    size = Size(winW, winH),
                    cornerRadius = CornerRadius(winH * 0.48f, winH * 0.48f),
                )

                // Magnetic tape packs behind reels (scale subtly with progress)
                val leftCenter = Offset(w * 0.33f, winTop + winH / 2f)
                val rightCenter = Offset(w * 0.67f, winTop + winH / 2f)
                val hubR = winH * 0.32f
                val leftPackR = hubR * (1.58f - 0.38f * progressFraction)
                val rightPackR = hubR * (1.20f + 0.38f * progressFraction)

                drawCircle(color = Color(0xFF3E2723), radius = leftPackR, center = leftCenter)
                drawCircle(color = Color(0xFF3E2723), radius = rightPackR, center = rightCenter)

                // Tape bridge ribbon between spools
                drawLine(
                    color = Color(0xFF5D4037),
                    start = Offset(leftCenter.x, leftCenter.y + hubR * 0.9f),
                    end = Offset(rightCenter.x, rightCenter.y + hubR * 0.9f),
                    strokeWidth = 1.8.dp.toPx(),
                )

                // Turning spoked cassette reels
                drawCassetteReel(leftCenter, hubR, reelAngle)
                drawCassetteReel(rightCenter, hubR, reelAngle)

                // Gloss glass line across tape window
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(winLeft + 2.dp.toPx(), winTop + 2.dp.toPx()),
                    size = Size(winW - 4.dp.toPx(), winH * 0.42f),
                    cornerRadius = CornerRadius(winH * 0.30f, winH * 0.30f),
                )
            }

            // Song title & artist printed directly on the upper paper label
            if (!isPreview) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = containerWidth * 0.13f,
                            end = containerWidth * 0.13f,
                            top = containerHeight * 0.13f,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = displayTitle,
                        color = Color(0xFF1A1B20),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = displayArtist,
                        color = Color(0xFF4B4E57),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCassetteReel(
    center: Offset,
    hubRadius: Float,
    angleDeg: Float,
) {
    rotate(degrees = angleDeg, pivot = center) {
        drawCircle(color = Color(0xFFF3EFE6), radius = hubRadius, center = center)
        drawCircle(color = Color(0xFF17191F), radius = hubRadius * 0.56f, center = center)
        // 6 gear teeth spokes
        for (i in 0 until 6) {
            val rad = (i * 60.0) * PI / 180.0
            val p1 = Offset(
                center.x + (hubRadius * 0.35f * cos(rad)).toFloat(),
                center.y + (hubRadius * 0.35f * sin(rad)).toFloat(),
            )
            val p2 = Offset(
                center.x + (hubRadius * 0.72f * cos(rad)).toFloat(),
                center.y + (hubRadius * 0.72f * sin(rad)).toFloat(),
            )
            drawLine(
                color = Color(0xFFF3EFE6),
                start = p1,
                end = p2,
                strokeWidth = hubRadius * 0.24f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun VisualizerTheme(
    audioBands: FloatArray,
    accentColor: Color,
    secondaryColor: Color,
    deepBaseColor: Color,
    shouldAnimate: Boolean,
    isPreview: Boolean,
    modifier: Modifier,
) {
    // Preview phase creates a smooth synthetic wave inside Settings/Picker previews only
    val previewPhase by rememberContinuousRotationAngle(
        shouldAnimate = isPreview && shouldAnimate,
        degreesPerSecond = 140f,
    )

    val corner = if (isPreview) 14.dp else 30.dp
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.verticalGradient(
                    listOf(
                        deepBaseColor.copy(alpha = 0.85f),
                        Color.Black.copy(alpha = 0.65f),
                    )
                )
            )
            .border(
                width = if (isPreview) 1.dp else 1.5.dp,
                brush = Brush.verticalGradient(
                    listOf(accentColor.copy(alpha = 0.55f), Color.White.copy(alpha = 0.14f))
                ),
                shape = RoundedCornerShape(corner),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isPreview) 6.dp else 18.dp, vertical = if (isPreview) 8.dp else 22.dp),
        ) {
            val count = if (isPreview) 12 else VisualizerBandMath.BAND_COUNT
            val gap = size.width * (if (isPreview) 0.032f else 0.015f)
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
            val baselineY = size.height * 0.68f
            val maxUpH = size.height * 0.58f
            val maxReflH = size.height * 0.22f
            val barRadius = CornerRadius(barWidth / 2f, barWidth / 2f)

            // Center baseline glow
            drawLine(
                color = Color.White.copy(alpha = 0.16f),
                start = Offset(0f, baselineY),
                end = Offset(size.width, baselineY),
                strokeWidth = 1.dp.toPx(),
            )

            for (i in 0 until count) {
                val frac = if (count > 1) i.toFloat() / (count - 1) else 0f
                val level = when {
                    isPreview -> {
                        val wave = sin((previewPhase * PI / 180.0) + i * 0.55)
                        val wave2 = cos((previewPhase * PI / 180.0) * 0.7 - i * 0.4)
                        (0.32f + 0.52f * ((wave * 0.6 + wave2 * 0.4).toFloat() * 0.5f + 0.5f))
                    }
                    audioBands.isNotEmpty() -> {
                        val idx = (frac * (audioBands.size - 1)).roundToInt().coerceIn(0, audioBands.lastIndex)
                        audioBands[idx].coerceIn(0.06f, 1f)
                    }
                    else -> 0.08f
                }

                val barColor = lerpColor(secondaryColor, accentColor, frac)
                val upH = (maxUpH * level).coerceAtLeast(barWidth)
                val reflH = (maxReflH * level).coerceAtLeast(barWidth * 0.5f)
                val x = i * (barWidth + gap)

                // Primary reactive bar
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.92f), barColor, secondaryColor.copy(alpha = 0.72f)),
                        startY = baselineY - upH,
                        endY = baselineY,
                    ),
                    topLeft = Offset(x, baselineY - upH),
                    size = Size(barWidth, upH),
                    cornerRadius = barRadius,
                )

                // Soft reflection below baseline
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(barColor.copy(alpha = 0.34f), Color.Transparent),
                        startY = baselineY + 2.dp.toPx(),
                        endY = baselineY + 2.dp.toPx() + reflH,
                    ),
                    topLeft = Offset(x, baselineY + 2.dp.toPx()),
                    size = Size(barWidth, reflH),
                    cornerRadius = barRadius,
                )
            }
        }
    }
}

@Composable
private fun MinimalTypographyTheme(
    title: String,
    artist: String,
    album: String?,
    formatBadge: String?,
    accentColor: Color,
    secondaryColor: Color,
    isPreview: Boolean,
    modifier: Modifier,
) {
    val corner = if (isPreview) 14.dp else 30.dp
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(corner))
            .background(Color.Black.copy(alpha = if (isPreview) 0.55f else 0.18f))
            .border(
                width = if (isPreview) 1.dp else 1.2.dp,
                color = Color.White.copy(alpha = if (isPreview) 0.22f else 0.12f),
                shape = RoundedCornerShape(corner),
            )
            .padding(if (isPreview) 8.dp else 24.dp),
        contentAlignment = if (isPreview) Alignment.CenterStart else Alignment.CenterStart,
    ) {
        if (isPreview) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 18.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Text(
                    text = "Aa",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Minimal",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 8.sp,
                    maxLines = 1,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(accentColor, secondaryColor))),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title.ifBlank { "Now Playing" },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 40.sp,
                    ),
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist.ifBlank { "Unknown artist" },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                    color = accentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!album.isNullOrBlank()) {
                    Text(
                        text = album,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!formatBadge.isNullOrBlank()) {
                    Text(
                        text = formatBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.56f),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawDefaultMusicEmblem(
    accentColor: Color,
    secondaryColor: Color,
    compact: Boolean = false,
) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val r = size.minDimension * 0.42f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accentColor.copy(alpha = 0.48f), secondaryColor.copy(alpha = 0.16f), Color.Transparent),
            center = c,
            radius = r * 1.4f,
        ),
        radius = r * 1.4f,
        center = c,
    )
    if (!compact) {
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = r * 0.85f,
            center = c,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
    // Stylized geometric musical eighth note
    val noteHeadR = r * 0.20f
    val headCenter = Offset(c.x - noteHeadR * 0.45f, c.y + noteHeadR * 1.15f)
    val stemTop = Offset(headCenter.x + noteHeadR * 0.82f, c.y - noteHeadR * 1.65f)
    drawLine(
        color = Color.White.copy(alpha = 0.90f),
        start = Offset(stemTop.x, headCenter.y),
        end = stemTop,
        strokeWidth = (if (compact) 2.2.dp else 4.5.dp).toPx(),
        cap = StrokeCap.Round,
    )
    val flagPath = Path().apply {
        moveTo(stemTop.x, stemTop.y)
        quadraticTo(
            stemTop.x + noteHeadR * 1.5f,
            stemTop.y + noteHeadR * 0.55f,
            stemTop.x + noteHeadR * 1.25f,
            stemTop.y + noteHeadR * 1.65f,
        )
    }
    drawPath(
        path = flagPath,
        color = Color.White.copy(alpha = 0.90f),
        style = Stroke(width = (if (compact) 2.2.dp else 4.5.dp).toPx(), cap = StrokeCap.Round),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = noteHeadR,
        center = headCenter,
    )
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t,
    )
}
