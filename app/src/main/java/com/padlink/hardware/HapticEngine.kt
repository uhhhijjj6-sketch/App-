package com.padlink.hardware

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.padlink.model.HapticPattern
import com.padlink.model.PadSettings

class HapticEngine(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.applicationContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    val hasVibrator: Boolean = vibrator?.hasVibrator() == true
    val hasAmplitudeControl: Boolean =
        hasVibrator && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && vibrator?.hasAmplitudeControl() == true

    fun trigger(settings: PadSettings, strengthMultiplier: Float = 1f) {
        if (!settings.hapticsEnabled || !hasVibrator) return
        val v = vibrator ?: return

        val baseAmp = (settings.hapticIntensity * strengthMultiplier).toInt().coerceIn(1, 255)
        val dur = settings.hapticDurationMs.toLong().coerceIn(8L, 120L)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = buildEffect(settings.hapticPattern, dur, baseAmp)
            try {
                v.vibrate(effect)
            } catch (_: Exception) {
            }
        } else {
            @Suppress("DEPRECATION")
            try {
                v.vibrate(dur)
            } catch (_: Exception) {
            }
        }
    }

    private fun buildEffect(pattern: HapticPattern, dur: Long, amp: Int): VibrationEffect {
        val resolvedAmp = if (hasAmplitudeControl) amp else VibrationEffect.DEFAULT_AMPLITUDE

        return when (pattern) {
            HapticPattern.SMOOTH -> VibrationEffect.createOneShot(dur, resolvedAmp)
            HapticPattern.HEAVY -> {
                val heavyAmp = if (hasAmplitudeControl) (amp * 1.25f).toInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                VibrationEffect.createOneShot((dur * 1.35f).toLong().coerceAtLeast(12L), heavyAmp)
            }
            HapticPattern.PULSE -> {
                val step = (dur / 2L).coerceAtLeast(8L)
                if (hasAmplitudeControl) {
                    VibrationEffect.createWaveform(longArrayOf(0, step, 12, step), intArrayOf(0, amp, 0, (amp * 0.7f).toInt().coerceAtLeast(1)), -1)
                } else {
                    VibrationEffect.createWaveform(longArrayOf(0, step, 12, step), -1)
                }
            }
            HapticPattern.STUTTER -> {
                val slice = (dur / 3L).coerceAtLeast(6L)
                if (hasAmplitudeControl) {
                    VibrationEffect.createWaveform(
                        longArrayOf(0, slice, 8, slice, 8, slice),
                        intArrayOf(0, amp, 0, (amp * 0.8f).toInt().coerceAtLeast(1), 0, (amp * 0.6f).toInt().coerceAtLeast(1)),
                        -1
                    )
                } else {
                    VibrationEffect.createWaveform(longArrayOf(0, slice, 8, slice, 8, slice), -1)
                }
            }
            HapticPattern.WAVE -> {
                val slice = (dur / 4L).coerceAtLeast(6L)
                if (hasAmplitudeControl) {
                    val low = (amp * 0.35f).toInt().coerceAtLeast(1)
                    val mid = (amp * 0.7f).toInt().coerceAtLeast(1)
                    VibrationEffect.createWaveform(
                        longArrayOf(0, slice, slice, slice, slice),
                        intArrayOf(0, low, mid, amp, mid),
                        -1
                    )
                } else {
                    VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE)
                }
            }
        }
    }
}
