package app.handset.store.ui.theme

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings

class HandsetHaptics(
    private val context: Context,
    private val sounds: HandsetSounds? = null,
) {
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun isReducedMotion(): Boolean {
        return try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale == 0f
        } catch (_: Throwable) {
            false
        }
    }

    fun tick(reducedMotionOverride: Boolean = false) {
        sounds?.tap()
        if (reducedMotionOverride || isReducedMotion()) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            v.vibrate(VibrationEffect.createOneShot(8, 120))
        }
    }

    fun heavyClick(reducedMotionOverride: Boolean = false) {
        sounds?.lock()
        if (reducedMotionOverride || isReducedMotion()) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        } else {
            v.vibrate(VibrationEffect.createOneShot(18, 220))
        }
    }

    fun pulse(ms: Long, amplitude: Int = 140, reducedMotionOverride: Boolean = false) {
        if (ms >= 24L) sounds?.lock() else sounds?.print()
        if (reducedMotionOverride || isReducedMotion()) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createOneShot(ms, amplitude))
    }

    fun celebrate(reducedMotionOverride: Boolean = false) {
        sounds?.chime()
        if (reducedMotionOverride || isReducedMotion()) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 15, 40, 15, 40, 35), intArrayOf(0, 180, 0, 200, 0, 255), -1))
    }
}
