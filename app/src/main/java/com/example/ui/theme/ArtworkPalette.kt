package com.example.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Color palette extracted from a song banner or video poster to tint the entire
 * frosted glass UI smoothly.
 */
data class ArtworkPalette(
    val primary: Color,
    val secondary: Color,
    val deepBase: Color,
    val lightTint: Color,
    val hasArtwork: Boolean = false,
) {
    companion object {
        val DefaultDark = ArtworkPalette(
            primary = MarqueeAccent,
            secondary = Color(0xFF6D5DF6),
            deepBase = Color(0xFF0C1018),
            lightTint = Color(0xFFEEF3FA),
            hasArtwork = false,
        )

        val DefaultLight = ArtworkPalette(
            primary = MarqueeAccent,
            secondary = Color(0xFF7C6CF6),
            deepBase = Color(0xFF101828),
            lightTint = Color(0xFFEEF3FA),
            hasArtwork = false,
        )

        fun defaultFor(darkTheme: Boolean): ArtworkPalette =
            if (darkTheme) DefaultDark else DefaultLight
    }
}

/**
 * Pure-Kotlin, zero-dependency artwork palette extractor.
 * Safe for both runtime Android bitmaps and JVM unit tests.
 */
object ArtworkPaletteExtractor {
    private const val HUE_BINS = 24
    private const val MIN_SAMPLE_SIZE = 24

    fun extractFromPixels(
        pixels: IntArray,
        fallback: ArtworkPalette = ArtworkPalette.DefaultDark,
    ): ArtworkPalette {
        if (pixels.isEmpty()) return fallback

        val weights = FloatArray(HUE_BINS)
        val sumR = FloatArray(HUE_BINS)
        val sumG = FloatArray(HUE_BINS)
        val sumB = FloatArray(HUE_BINS)
        var colorfulCount = 0

        var neutralR = 0f
        var neutralG = 0f
        var neutralB = 0f
        var neutralCount = 0

        val hsv = FloatArray(3)
        for (argb in pixels) {
            val a = (argb ushr 24) and 0xFF
            if (a < 128) continue
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF

            rgbToHsv(r, g, b, hsv)
            val h = hsv[0]
            val s = hsv[1]
            val v = hsv[2]

            // Skip extreme shadows/highlights for colorful bucketing
            if (v >= 0.14f && v <= 0.96f && s >= 0.18f) {
                val bin = (((h / 360f) * HUE_BINS).toInt()).coerceIn(0, HUE_BINS - 1)
                val satBoost = 0.4f + s * 2.2f
                val valWeight = 1f - abs(v - 0.58f) * 0.7f
                val w = (satBoost * valWeight).coerceAtLeast(0.1f)
                weights[bin] += w
                sumR[bin] += r * w
                sumG[bin] += g * w
                sumB[bin] += b * w
                colorfulCount++
            } else if (v in 0.12f..0.90f) {
                neutralR += r
                neutralG += g
                neutralB += b
                neutralCount++
            }
        }

        if (colorfulCount == 0) {
            if (neutralCount == 0) return fallback
            val avgR = (neutralR / neutralCount).roundToInt().coerceIn(0, 255)
            val avgG = (neutralG / neutralCount).roundToInt().coerceIn(0, 255)
            val avgB = (neutralB / neutralCount).roundToInt().coerceIn(0, 255)
            rgbToHsv(avgR, avgG, avgB, hsv)
            return if (hsv[1] < 0.08f) {
                fallback
            } else {
                buildPaletteFromHsv(hsv[0], hsv[1], hsv[2], (hsv[0] + 38f) % 360f, hsv[1], hsv[2])
            }
        }

        var primaryBin = -1
        var bestWeight = -1f
        for (i in 0 until HUE_BINS) {
            if (weights[i] > bestWeight) {
                bestWeight = weights[i]
                primaryBin = i
            }
        }
        if (primaryBin < 0 || bestWeight <= 0f) return fallback

        // Find a distinct secondary hue (>= 2 bins / ~30 degrees away)
        var secondaryBin = -1
        var secondWeight = -1f
        for (i in 0 until HUE_BINS) {
            val rawDist = abs(i - primaryBin)
            val circularDist = min(rawDist, HUE_BINS - rawDist)
            if (circularDist >= 2 && weights[i] > secondWeight) {
                secondWeight = weights[i]
                secondaryBin = i
            }
        }

        val pR = (sumR[primaryBin] / weights[primaryBin]).roundToInt().coerceIn(0, 255)
        val pG = (sumG[primaryBin] / weights[primaryBin]).roundToInt().coerceIn(0, 255)
        val pB = (sumB[primaryBin] / weights[primaryBin]).roundToInt().coerceIn(0, 255)
        val primaryHsv = FloatArray(3)
        rgbToHsv(pR, pG, pB, primaryHsv)

        val secondaryHsv = FloatArray(3)
        if (secondaryBin >= 0 && secondWeight > bestWeight * 0.14f) {
            val sR = (sumR[secondaryBin] / weights[secondaryBin]).roundToInt().coerceIn(0, 255)
            val sG = (sumG[secondaryBin] / weights[secondaryBin]).roundToInt().coerceIn(0, 255)
            val sB = (sumB[secondaryBin] / weights[secondaryBin]).roundToInt().coerceIn(0, 255)
            rgbToHsv(sR, sG, sB, secondaryHsv)
        } else {
            secondaryHsv[0] = (primaryHsv[0] + 42f) % 360f
            secondaryHsv[1] = (primaryHsv[1] * 0.92f).coerceIn(0.35f, 0.85f)
            secondaryHsv[2] = (primaryHsv[2] * 0.96f).coerceIn(0.55f, 0.90f)
        }

        return buildPaletteFromHsv(
            pH = primaryHsv[0],
            pS = primaryHsv[1],
            pV = primaryHsv[2],
            sH = secondaryHsv[0],
            sS = secondaryHsv[1],
            sV = secondaryHsv[2],
        )
    }

    private fun buildPaletteFromHsv(
        pH: Float,
        pS: Float,
        pV: Float,
        sH: Float,
        sS: Float,
        sV: Float,
    ): ArtworkPalette {
        val primaryColor = Color(hsvToArgb(pH, pS.coerceIn(0.42f, 0.82f), pV.coerceIn(0.62f, 0.92f)))
        val secondaryColor = Color(hsvToArgb(sH, sS.coerceIn(0.38f, 0.80f), sV.coerceIn(0.55f, 0.90f)))
        val deepBaseColor = Color(hsvToArgb(pH, pS.coerceIn(0.28f, 0.52f), 0.12f))
        val lightTintColor = Color(hsvToArgb(pH, (pS * 0.24f).coerceIn(0.06f, 0.20f), 0.96f))
        return ArtworkPalette(
            primary = primaryColor,
            secondary = secondaryColor,
            deepBase = deepBaseColor,
            lightTint = lightTintColor,
            hasArtwork = true,
        )
    }

    fun extractFromBitmap(
        bitmap: Bitmap?,
        fallback: ArtworkPalette = ArtworkPalette.DefaultDark,
    ): ArtworkPalette {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return fallback
        }
        return runCatching {
            val aspect = bitmap.width.toFloat() / bitmap.height.toFloat()
            val targetW = if (aspect >= 1f) MIN_SAMPLE_SIZE else (MIN_SAMPLE_SIZE * aspect).roundToInt().coerceAtLeast(8)
            val targetH = if (aspect >= 1f) (MIN_SAMPLE_SIZE / aspect).roundToInt().coerceAtLeast(8) else MIN_SAMPLE_SIZE
            val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            val pixels = IntArray(scaled.width * scaled.height)
            scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
            if (scaled !== bitmap) scaled.recycle()
            extractFromPixels(pixels, fallback)
        }.getOrDefault(fallback)
    }

    /**
     * Decodes a memory-friendly poster/banner bitmap for full-screen frosted backdrop rendering.
     */
    fun decodeBackdropBitmap(path: String?, maxDim: Int = 256): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(path, options) ?: return@runCatching null
            val scale = min(1f, maxDim.toFloat() / max(decoded.width, decoded.height).coerceAtLeast(1))
            if (scale < 0.99f) {
                val w = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val h = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                val resized = Bitmap.createScaledBitmap(decoded, w, h, true)
                if (resized !== decoded) decoded.recycle()
                resized
            } else {
                decoded
            }
        }.getOrNull()
    }

    /**
     * Creates a tiny bilinearly softened bitmap for silky blurred glass fallbacks on API 26-30.
     */
    fun createSoftBackdropBitmap(source: Bitmap, targetSize: Int = 28): Bitmap {
        return runCatching {
            val aspect = source.width.toFloat() / source.height.toFloat().coerceAtLeast(1f)
            val w = if (aspect >= 1f) targetSize else (targetSize * aspect).roundToInt().coerceAtLeast(6)
            val h = if (aspect >= 1f) (targetSize / aspect).roundToInt().coerceAtLeast(6) else targetSize
            val tiny = Bitmap.createScaledBitmap(source, w, h, true)
            // Soft second pass slightly larger for smoother gradients without RenderEffect
            val softened = Bitmap.createScaledBitmap(tiny, w * 2, h * 2, true)
            if (tiny !== source && tiny !== softened) tiny.recycle()
            softened
        }.getOrDefault(source)
    }

    internal fun rgbToHsv(r: Int, g: Int, b: Int, out: FloatArray) {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val cMax = max(rf, max(gf, bf))
        val cMin = min(rf, min(gf, bf))
        val delta = cMax - cMin

        val h = when {
            delta <= 0.0001f -> 0f
            cMax == rf -> 60f * (((gf - bf) / delta) % 6f)
            cMax == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val s = if (cMax <= 0.0001f) 0f else delta / cMax
        out[0] = h
        out[1] = s
        out[2] = cMax
    }

    internal fun hsvToArgb(h: Float, s: Float, v: Float): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val valC = v.coerceIn(0f, 1f)

        val c = valC * sat
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = valC - c

        val (rf, gf, bf) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((rf + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gf + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bf + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
