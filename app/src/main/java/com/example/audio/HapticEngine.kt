package com.example.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile feedback engine aligned with Omni shape tension and interaction events.
 */
object HapticEngine {
    @Volatile
    var enabled: Boolean = true

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    fun tapLight(context: Context) = vibrateOneShot(context, 14L, 90)

    fun edgeSnapDetent(context: Context) = vibrateOneShot(context, 24L, 185)

    fun lassoTick(context: Context) = vibrateOneShot(context, 8L, 70)

    fun lassoSnap(context: Context) = vibrateOneShot(context, 28L, 210)

    fun morphExpand(context: Context) = vibratePattern(
        context,
        timings = longArrayOf(0, 12, 22, 16),
        amps = intArrayOf(0, 85, 0, 130),
    )

    fun taskDoneDualThrum(context: Context) = vibratePattern(
        context,
        timings = longArrayOf(0, 26, 65, 38),
        amps = intArrayOf(0, 145, 0, 210),
    )

    fun errorAlert(context: Context) = vibratePattern(
        context,
        timings = longArrayOf(0, 40, 45, 40),
        amps = intArrayOf(0, 200, 0, 170),
    )

    private fun vibrateOneShot(context: Context, durationMs: Long, amplitude: Int) {
        if (!enabled) return
        val service = vibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                service.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                service.vibrate(durationMs)
            }
        }
    }

    private fun vibratePattern(context: Context, timings: LongArray, amps: IntArray) {
        if (!enabled) return
        val service = vibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                service.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
            } else {
                @Suppress("DEPRECATION")
                service.vibrate(timings, -1)
            }
        }
    }
}
