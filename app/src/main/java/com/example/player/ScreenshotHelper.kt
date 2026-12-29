package com.example.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

object ScreenshotHelper {

    suspend fun captureAndSave(
        context: Context,
        playerView: PlayerView?,
        videoTitle: String,
    ): Boolean {
        val surfaceView = playerView?.videoSurfaceView as? SurfaceView ?: return false
        if (!surfaceView.holder.surface.isValid || surfaceView.width <= 0 || surfaceView.height <= 0) {
            return false
        }

        val bitmap = copySurfaceBitmap(surfaceView) ?: return false
        return try {
            withContext(Dispatchers.IO) {
                saveBitmapToPictures(context, bitmap, videoTitle)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun copySurfaceBitmap(surfaceView: SurfaceView): Bitmap? =
        suspendCancellableCoroutine { cont ->
            val width = surfaceView.width
            val height = surfaceView.height
            if (width <= 0 || height <= 0) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }

            val bitmap = try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            } catch (_: OutOfMemoryError) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }

            val handler = Handler(Looper.getMainLooper())
            try {
                PixelCopy.request(
                    surfaceView,
                    bitmap,
                    { result ->
                        if (cont.isActive) {
                            if (result == PixelCopy.SUCCESS) {
                                cont.resume(bitmap)
                            } else {
                                bitmap.recycle()
                                cont.resume(null)
                            }
                        } else {
                            bitmap.recycle()
                        }
                    },
                    handler,
                )
            } catch (_: IllegalArgumentException) {
                bitmap.recycle()
                if (cont.isActive) cont.resume(null)
            }
        }

    private fun saveBitmapToPictures(
        context: Context,
        bitmap: Bitmap,
        rawTitle: String,
    ): Boolean {
        val sanitizedTitle = rawTitle
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(40)
            .ifBlank { "video" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "PU_Player_${sanitizedTitle}_${stamp}.png"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/P.U Player")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        resolver.delete(itemUri, null, null)
                        return false
                    }
                } ?: run {
                    resolver.delete(itemUri, null, null)
                    return false
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                true
            } catch (_: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                false
            }
        } else {
            @Suppress("DEPRECATION")
            val picturesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "P.U Player",
            )
            if (!picturesDir.exists() && !picturesDir.mkdirs()) return false
            val target = File(picturesDir, fileName)
            try {
                FileOutputStream(target).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) return false
                }
                @Suppress("DEPRECATION")
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.DATA, target.absolutePath)
                }
                context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                true
            } catch (_: Exception) {
                runCatching { target.delete() }
                false
            }
        }
    }

    fun findSurfaceView(playerView: PlayerView?): View? = playerView?.videoSurfaceView
}
