package com.example.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.OrientationEventListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class DeviceOrientation {
    PORTRAIT,
    LANDSCAPE,
    REVERSE_PORTRAIT,
    REVERSE_LANDSCAPE;

    val isLandscape: Boolean
        get() = this == LANDSCAPE || this == REVERSE_LANDSCAPE

    fun toActivityOrientation(): Int = when (this) {
        PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        REVERSE_PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        REVERSE_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
    }
}

/**
 * Pure-Kotlin orientation resolver with hysteresis around the 4 cardinal angles.
 * Matches Android OrientationEventListener conventions:
 *  - 0°   = Portrait (top edge up)
 *  - 90°  = Reverse Landscape (left edge up / rotated clockwise)
 *  - 180° = Reverse Portrait (upside down)
 *  - 270° = Landscape (right edge up / rotated counter-clockwise)
 */
object DeviceOrientationResolver {
    const val ORIENTATION_UNKNOWN = -1
    const val DEFAULT_HALF_WINDOW_DEG = 25

    fun resolve(
        degrees: Int,
        current: DeviceOrientation?,
        halfWindowDeg: Int = DEFAULT_HALF_WINDOW_DEG,
    ): DeviceOrientation? {
        if (degrees == ORIENTATION_UNKNOWN || degrees !in 0..359) return null
        val window = halfWindowDeg.coerceIn(5, 44)
        return when {
            degrees >= 360 - window || degrees <= window -> DeviceOrientation.PORTRAIT
            degrees in (90 - window)..(90 + window) -> DeviceOrientation.REVERSE_LANDSCAPE
            degrees in (180 - window)..(180 + window) -> DeviceOrientation.REVERSE_PORTRAIT
            degrees in (270 - window)..(270 + window) -> DeviceOrientation.LANDSCAPE
            else -> current
        }
    }

    /**
     * Resolves manual rotate-button override clearing:
     * returns null once the physical device matches the manually forced orientation axis,
     * allowing seamless return to automatic rotation.
     */
    fun nextManualOverride(
        sensorOrientation: DeviceOrientation,
        manualOverrideLandscape: Boolean?,
    ): Boolean? {
        if (manualOverrideLandscape == null) return null
        return if (sensorOrientation.isLandscape == manualOverrideLandscape) {
            null
        } else {
            manualOverrideLandscape
        }
    }
}

/**
 * Listens to the device orientation sensor while the video player is resumed and applies
 * smooth, debounced activity orientation updates even when system auto-rotate is off.
 * Automatically pauses during PiP, control lock, or backgrounding.
 */
@Composable
fun DeviceAutoRotateEffect(
    activity: Activity?,
    enabled: Boolean,
    isLocked: Boolean,
    isInPipMode: Boolean,
    manualOverrideLandscape: Boolean?,
    onClearManualOverride: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentLocked by rememberUpdatedState(isLocked)
    val currentPip by rememberUpdatedState(isInPipMode)
    val currentManualOverride by rememberUpdatedState(manualOverrideLandscape)
    val currentOnClearOverride by rememberUpdatedState(onClearManualOverride)

    DisposableEffect(activity, lifecycleOwner) {
        if (activity == null) return@DisposableEffect onDispose {}

        val mainHandler = Handler(Looper.getMainLooper())
        var lastOrientation: DeviceOrientation? = null
        var pendingOrientation: DeviceOrientation? = null
        var pendingRunnable: Runnable? = null

        val cancelPending = {
            pendingRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingRunnable = null
            pendingOrientation = null
        }

        val listener = object : OrientationEventListener(activity.applicationContext) {
            override fun onOrientationChanged(degrees: Int) {
                if (!currentEnabled || currentLocked || currentPip) {
                    cancelPending()
                    return
                }

                val resolved = DeviceOrientationResolver.resolve(
                    degrees = degrees,
                    current = lastOrientation,
                ) ?: return

                if (resolved == lastOrientation) {
                    cancelPending()
                    return
                }

                if (resolved == pendingOrientation) {
                    return
                }

                cancelPending()
                pendingOrientation = resolved
                val task = Runnable {
                    pendingRunnable = null
                    pendingOrientation = null
                    if (!currentEnabled || currentLocked || currentPip) return@Runnable

                    lastOrientation = resolved
                    val nextOverride = DeviceOrientationResolver.nextManualOverride(
                        sensorOrientation = resolved,
                        manualOverrideLandscape = currentManualOverride,
                    )
                    if (currentManualOverride != null && nextOverride != null) {
                        // Still holding user's manual orientation override until phone matches it.
                        return@Runnable
                    }
                    if (currentManualOverride != null && nextOverride == null) {
                        currentOnClearOverride()
                    }
                    val target = resolved.toActivityOrientation()
                    if (activity.requestedOrientation != target) {
                        activity.requestedOrientation = target
                    }
                }
                pendingRunnable = task
                mainHandler.postDelayed(task, ORIENTATION_DEBOUNCE_MS)
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (listener.canDetectOrientation()) {
                        listener.enable()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    cancelPending()
                    listener.disable()
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            listener.canDetectOrientation()
        ) {
            listener.enable()
        }

        onDispose {
            cancelPending()
            listener.disable()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

private const val ORIENTATION_DEBOUNCE_MS = 300L
