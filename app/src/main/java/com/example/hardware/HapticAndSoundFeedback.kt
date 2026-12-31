package com.example.hardware

import android.content.Context
import android.media.MediaActionSound
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Provides subtle DSLR-inspired native haptic feedback and optional shutter/recording sounds.
 */
class HapticAndSoundFeedback(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val mediaActionSound: MediaActionSound? = runCatching {
        MediaActionSound().apply {
            load(MediaActionSound.SHUTTER_CLICK)
            load(MediaActionSound.START_VIDEO_RECORDING)
            load(MediaActionSound.STOP_VIDEO_RECORDING)
            load(MediaActionSound.FOCUS_COMPLETE)
        }
    }.getOrNull()

    fun tick(enabled: Boolean) = vibrate(enabled, 10L, 90)
    fun shutter(enabled: Boolean, soundEnabled: Boolean) {
        vibrate(enabled, 22L, 180)
        if (soundEnabled) runCatching { mediaActionSound?.play(MediaActionSound.SHUTTER_CLICK) }
    }
    fun focusLock(enabled: Boolean, soundEnabled: Boolean) {
        vibrate(enabled, 14L, 120)
        if (soundEnabled) runCatching { mediaActionSound?.play(MediaActionSound.FOCUS_COMPLETE) }
    }
    fun recordStart(enabled: Boolean, soundEnabled: Boolean) {
        vibrate(enabled, 28L, 200)
        if (soundEnabled) runCatching { mediaActionSound?.play(MediaActionSound.START_VIDEO_RECORDING) }
    }
    fun recordStop(enabled: Boolean, soundEnabled: Boolean) {
        vibrate(enabled, 20L, 160)
        if (soundEnabled) runCatching { mediaActionSound?.play(MediaActionSound.STOP_VIDEO_RECORDING) }
    }
    fun countdownTick(enabled: Boolean) = vibrate(enabled, 12L, 110)

    private fun vibrate(enabled: Boolean, durationMs: Long, amplitude: Int) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        }
    }

    fun release() {
        runCatching { mediaActionSound?.release() }
    }
}
