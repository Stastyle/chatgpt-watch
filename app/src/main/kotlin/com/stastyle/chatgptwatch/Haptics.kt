package com.stastyle.chatgptwatch

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Three distinct haptic cues. The app is usually triggered by a button press without looking at
 * the screen, so the wrist has to tell the story: a click when the request leaves, two ticks when
 * the phone confirmed, one long buzz when it did not.
 */
class Haptics(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    /** The app opened and the request is on its way. */
    fun tap() = play(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))

    /** The phone confirmed. */
    fun success() = play(
        VibrationEffect.createWaveform(longArrayOf(0, 45, 70, 45), intArrayOf(0, 255, 0, 255), -1),
    )

    /** The phone was not reached or refused. */
    fun failure() = play(VibrationEffect.createWaveform(longArrayOf(0, 260), intArrayOf(0, 255), -1))

    private fun play(effect: VibrationEffect) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching { v.vibrate(effect) }
    }
}
