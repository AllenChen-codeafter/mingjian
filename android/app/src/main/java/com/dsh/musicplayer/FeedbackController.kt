package com.dsh.musicplayer

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/** App-wide, intentionally sparse haptic and completion-sound feedback. */
@SuppressLint("StaticFieldLeak")
internal object FeedbackController {
    private const val PREFS = "interaction_feedback"
    private const val KEY_HAPTICS = "haptics_enabled"
    private const val KEY_SOUND = "completion_sound_enabled"
    private const val KEY_BACKGROUND_NOTIFICATION = "background_completion_notifications"

    private var context: Context? = null
    private var soundPool: SoundPool? = null
    private var completionSoundId = 0
    private var mediaActive = false

    fun initialize(context: Context) {
        if (this.context != null) return
        this.context = context.applicationContext
        soundPool = SoundPool.Builder()
            .setMaxStreams(1)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        completionSoundId = soundPool?.load(this.context, R.raw.import_done, 1) ?: 0
    }

    fun setMediaActive(active: Boolean) {
        mediaActive = active
    }

    fun hapticsEnabled(): Boolean = prefs().getBoolean(KEY_HAPTICS, true)

    fun completionSoundEnabled(): Boolean = prefs().getBoolean(KEY_SOUND, false)

    fun backgroundNotificationsEnabled(): Boolean =
        prefs().getBoolean(KEY_BACKGROUND_NOTIFICATION, true)

    fun setHapticsEnabled(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_HAPTICS, enabled).apply()
    }

    fun setCompletionSoundEnabled(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_SOUND, enabled).apply()
    }

    fun setBackgroundNotificationsEnabled(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_BACKGROUND_NOTIFICATION, enabled).apply()
    }

    fun tick() = standardTap()

    fun confirm() = standardTap()

    fun success() = vibratePattern(
        longArrayOf(0L, 70L, 80L, 90L),
        intArrayOf(0, 230, 0, 255),
    )

    fun warning() = vibratePattern(
        longArrayOf(0L, 100L, 100L, 100L),
        intArrayOf(0, 255, 0, 255),
    )

    fun reorderPickup() = standardTap()

    fun reorderDrop() = standardTap()

    fun playPause() = standardTap()

    fun queueAccepted() = standardTap()

    private fun standardTap() = vibrate(100L, 255)

    fun completionSound(force: Boolean = false) {
        if (!force) {
            if (!completionSoundEnabled() || mediaActive) return
            val audioManager = context?.getSystemService(AudioManager::class.java) ?: return
            if (audioManager.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        }
        if (completionSoundId == 0) return
        soundPool?.play(completionSoundId, 0.55f, 0.55f, 1, 0, 1f)
    }

    private fun vibrate(durationMs: Long, amplitude: Int) {
        if (!hapticsEnabled()) return
        val vibrator = context?.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255))
                } else {
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }

    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        if (!hapticsEnabled()) return
        val vibrator = context?.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    val adjusted = LongArray(timings.size) { index ->
                        if (index % 2 == 1) timings[index] else 0L
                    }
                    VibrationEffect.createWaveform(adjusted, -1)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        }
    }

    private fun prefs() = context!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
