package com.example.ridealert.platform.alerting

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import com.example.ridealert.BuildConfig

class AlertController(private val context: Context) {

    private val lock = Any()
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var previousAlarmVolume: Int? = null

    fun startCriticalAlarm() {
        synchronized(lock) {
            if (mediaPlayer?.isPlaying == true || toneGenerator != null) return@synchronized

        stopAlarmLocked()
        acquireWakeLock()
        requestAudioFocus()
        ensureAlarmVolume()

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val candidates = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            Settings.System.DEFAULT_ALARM_ALERT_URI,
            Settings.System.DEFAULT_NOTIFICATION_URI
        )

        var started = false
        for (uri in candidates) {
            var player: MediaPlayer? = null
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(context, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                started = true
                break
            } catch (e: Exception) {
                try {
                    player?.release()
                } catch (_: Exception) {
                }
                if (BuildConfig.DEBUG) Log.w("AlertController", "Failed alarm URI: $uri", e)
            }
        }

        if (!started) {
            try {
                toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 90).also {
                    it.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK)
                }
            } catch (_: Exception) {
            }
        }

        startVibration(attributes)
        }
    }

    fun stopAlarm() {
        synchronized(lock) {
            stopAlarmLocked()
        }
    }

    private fun stopAlarmLocked() {
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }

        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) {
        } finally {
            toneGenerator = null
        }

        vibrator()?.cancel()
        restoreAlarmVolume()
        abandonAudioFocus()
        releaseWakeLock()
    }

    private fun startVibration(audioAttributes: AudioAttributes) {
        val pattern = longArrayOf(0, 500, 200, 500, 200, 500)
        val vib = vibrator() ?: return
        try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    val vibAttrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_ALARM)
                        .build()
                    vib.vibrate(VibrationEffect.createWaveform(pattern, 0), vibAttrs)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    @Suppress("DEPRECATION")
                    vib.vibrate(VibrationEffect.createWaveform(pattern, 0), audioAttributes)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vib.vibrate(pattern, 0)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun ensureAlarmVolume() {
        val am = audioManager ?: return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val dndBlocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                nm != null &&
                nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                !nm.isNotificationPolicyAccessGranted
            if (dndBlocked) return

            val current = am.getStreamVolume(AudioManager.STREAM_ALARM)
            if (current == 0) {
                previousAlarmVolume = current
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                am.setStreamVolume(AudioManager.STREAM_ALARM, (max * 0.7f).toInt().coerceAtLeast(1), 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun restoreAlarmVolume() {
        val prev = previousAlarmVolume ?: return
        previousAlarmVolume = null
        try {
            audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
        } catch (_: Exception) {
        }
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            }
        } catch (_: Exception) {
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RideAlert:CriticalAlarm").apply {
                setReferenceCounted(false)
                acquire(5 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        } finally {
            wakeLock = null
        }
    }

    private fun vibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
