package com.example.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Plays a looping system ringtone + vibration pattern for incoming calls,
 * respecting the device ringer mode and auto-stopping after a safety timeout.
 */
object AdiCallRingtoneManager {
    private const val TAG = "AdiCallRingtone"
    private const val MAX_RING_DURATION_MS = 40_000L
    private val VIBRATION_PATTERN = longArrayOf(0L, 800L, 500L, 800L, 500L)

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentCallId: String? = null
    private var autoStopRunnable: Runnable? = null

    @Synchronized
    fun isRingingFor(callId: String): Boolean =
        callId.isNotBlank() && currentCallId == callId

    @Synchronized
    fun start(context: Context, callId: String) {
        if (callId.isNotBlank() && currentCallId == callId) return
        stopInternal()

        val appContext = context.applicationContext
        currentCallId = callId.ifBlank { "default" }

        // Keep CPU awake briefly so ringing & vibration play reliably when screen is off
        runCatching {
            val pm = appContext.getSystemService(PowerManager::class.java)
            if (pm != null) {
                @Suppress("DEPRECATION")
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "adios:incoming_call_ring"
                ).apply {
                    setReferenceCounted(false)
                    acquire(MAX_RING_DURATION_MS + 5_000L)
                }
            }
        }

        val audioManager = appContext.getSystemService(AudioManager::class.java)
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

        if (ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (ringtoneUri != null) {
                val startedPlayer = runCatching {
                    MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(appContext, ringtoneUri)
                        isLooping = true
                        prepare()
                        start()
                    }.also { mediaPlayer = it }
                }.isSuccess

                if (!startedPlayer) {
                    runCatching {
                        val rt = RingtoneManager.getRingtone(appContext, ringtoneUri)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            rt?.isLooping = true
                        }
                        rt?.play()
                        fallbackRingtone = rt
                    }.onFailure {
                        Log.w(TAG, "Unable to play ringtone: ${it.message}")
                    }
                }
            }
        }

        if (ringerMode != AudioManager.RINGER_MODE_SILENT) {
            runCatching {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    appContext.getSystemService(Vibrator::class.java)
                }
                if (vib != null && vib.hasVibrator()) {
                    vibrator = vib
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vib.vibrate(VibrationEffect.createWaveform(VIBRATION_PATTERN, 0))
                    } else {
                        @Suppress("DEPRECATION")
                        vib.vibrate(VIBRATION_PATTERN, 0)
                    }
                }
            }.onFailure {
                Log.w(TAG, "Unable to start vibration: ${it.message}")
            }
        }

        val runnable = Runnable { stop(callId) }
        autoStopRunnable = runnable
        mainHandler.postDelayed(runnable, MAX_RING_DURATION_MS)
    }

    @Synchronized
    fun stop(callId: String? = null) {
        if (!callId.isNullOrBlank() && currentCallId != null && currentCallId != callId) return
        stopInternal()
    }

    private fun stopInternal() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        currentCallId = null

        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null

        runCatching { fallbackRingtone?.stop() }
        fallbackRingtone = null

        runCatching { vibrator?.cancel() }
        vibrator = null

        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }
}
