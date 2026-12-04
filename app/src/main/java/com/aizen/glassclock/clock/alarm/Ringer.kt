package com.aizen.glassclock.clock.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager

/**
 * Plays the alarm sound on the alarm stream (so it rings in silent mode and Do Not Disturb, like the
 * system clock), looping, with the volume rising over [gradualSeconds]; and vibrates in a pattern.
 */
class Ringer(private val context: Context) {

    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var ramp: Runnable? = null

    fun start(sound: String, gradualSeconds: Int, vibrate: Boolean) {
        stop()
        val uri = soundUri(sound)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                setVolume(if (gradualSeconds > 0) 0.05f else 1f, if (gradualSeconds > 0) 0.05f else 1f)
                start()
            }
        }.getOrNull()
        if (gradualSeconds > 0) rampVolume(gradualSeconds)
        if (vibrate) vibrate()
    }

    fun stop() {
        ramp?.let(handler::removeCallbacks)
        ramp = null
        player?.runCatching { stop(); release() }
        player = null
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.cancel()
    }

    /** Volume follows a gentle curve (quadratic) from 5 % to 100 %, updated every 250 ms. */
    private fun rampVolume(seconds: Int) {
        val start = System.currentTimeMillis()
        val r = object : Runnable {
            override fun run() {
                val p = ((System.currentTimeMillis() - start) / (seconds * 1000f)).coerceIn(0f, 1f)
                val v = 0.05f + 0.95f * p * p
                player?.setVolume(v, v)
                if (p < 1f) handler.postDelayed(this, 250)
            }
        }
        ramp = r
        handler.post(r)
    }

    private fun vibrate() {
        val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 1200), 0)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    companion object {
        /** The chosen sound, else the system alarm sound, else any ringtone. */
        fun soundUri(sound: String): Uri = sound.takeIf { it.isNotEmpty() }?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }
}
