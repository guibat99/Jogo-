package com.zonadecapa.game

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile haptic engine tuned for crisp weapon recoil, heavy double-pulse capa (headshot),
 * Gloo Wall placement, and incoming hit alerts. Safe across API 24-37 and emulators.
 */
class HapticEngine(context: Context) {
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Throwable) {
        null
    }

    @Volatile var enabled: Boolean = true

    fun onWeaponShot(weapon: WeaponType) {
        val (ms, amp) = when (weapon) {
            WeaponType.MP40 -> 14L to 95
            WeaponType.SCAR -> 22L to 135
            WeaponType.DESERT -> 30L to 190
            WeaponType.M1887 -> 46L to 240
        }
        vibrateOneShot(ms, amp)
    }

    fun onBodyHit() = vibrateOneShot(18L, 120)

    fun onHeadshotCapa() {
        if (!enabled) return
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && v.hasVibrator()) {
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 28L, 26L, 48L),
                        intArrayOf(0, 220, 0, 255),
                        -1
                    )
                )
            } else if (v.hasVibrator()) {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0L, 28L, 26L, 48L), -1)
            }
        } catch (_: Throwable) {}
    }

    fun onKill() = vibrateOneShot(55L, 235)
    fun onGlooDeploy() = vibrateOneShot(32L, 165)
    fun onDamageTaken() = vibrateOneShot(42L, 210)
    fun onBooyah() {
        if (!enabled) return
        val v = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && v.hasVibrator()) {
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 40L, 35L, 40L, 35L, 90L),
                        intArrayOf(0, 180, 0, 220, 0, 255),
                        -1
                    )
                )
            }
        } catch (_: Throwable) {}
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        if (!enabled) return
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: Throwable) {}
    }
}
