package com.example.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

enum class AmbientTrack(val id: String, val labelAr: String, val subtitleAr: String, val baseHz: Double) {
    DEEP_FOCUS("focus", "تركيز عميق", "موجة 174Hz هادئة لتصفية الذهن", 174.0),
    EMERALD_DRONE("emerald", "رنين الزمرد", "تردد 216Hz متوازن مع إيقاع خافت", 216.0),
    VIOLET_VOID("violet", "سكون الفضاء", "طبقة صوتية 144Hz عميقة ومريحة", 144.0)
}

class AdiSoundEngine {
    @Volatile
    var soundEnabled: Boolean = true

    private var toneGenerator: ToneGenerator? = null
    private var ambientJob: Job? = null
    private var activeTrack: AudioTrack? = null

    private fun ensureToneGenerator(): ToneGenerator? {
        if (toneGenerator == null) {
            toneGenerator = try {
                ToneGenerator(AudioManager.STREAM_MUSIC, 28)
            } catch (e: Exception) {
                Log.w("AdiSound", "ToneGenerator unavailable: ${e.message}")
                null
            }
        }
        return toneGenerator
    }

    fun playTap() {
        if (!soundEnabled) return
        try {
            ensureToneGenerator()?.startTone(ToneGenerator.TONE_PROP_BEEP, 35)
        } catch (_: Exception) {
        }
    }

    fun playSuccess() {
        if (!soundEnabled) return
        try {
            ensureToneGenerator()?.startTone(ToneGenerator.TONE_PROP_ACK, 85)
        } catch (_: Exception) {
        }
    }

    fun playPulse() {
        if (!soundEnabled) return
        try {
            ensureToneGenerator()?.startTone(ToneGenerator.TONE_SUP_PIP, 55)
        } catch (_: Exception) {
        }
    }

    fun startAmbient(track: AmbientTrack, scope: CoroutineScope) {
        stopAmbient()
        if (!soundEnabled) return
        ambientJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 22050
            val bufferSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val audioTrack = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (e: Exception) {
                Log.w("AdiSound", "AudioTrack init failed: ${e.message}")
                return@launch
            }

            activeTrack = audioTrack
            val samples = ShortArray(1024)
            var phase1 = 0.0
            var phase2 = 0.0
            var lfoPhase = 0.0
            val freq1 = track.baseHz
            val freq2 = track.baseHz * 1.5

            try {
                audioTrack.play()
                while (isActive && soundEnabled) {
                    for (i in samples.indices) {
                        val lfo = 0.55 + 0.45 * sin(lfoPhase)
                        val wave = (sin(phase1) * 0.65 + sin(phase2) * 0.25) * lfo * 0.16
                        samples[i] = (wave * Short.MAX_VALUE).toInt().toShort()
                        phase1 += 2.0 * PI * freq1 / sampleRate
                        phase2 += 2.0 * PI * freq2 / sampleRate
                        lfoPhase += 2.0 * PI * 0.18 / sampleRate
                        if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                        if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                        if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI
                    }
                    audioTrack.write(samples, 0, samples.size)
                }
            } catch (e: Exception) {
                Log.w("AdiSound", "Ambient playback stopped: ${e.message}")
            } finally {
                try {
                    audioTrack.stop()
                    audioTrack.release()
                } catch (_: Exception) {
                }
                if (activeTrack === audioTrack) activeTrack = null
            }
        }
    }

    fun stopAmbient() {
        ambientJob?.cancel()
        ambientJob = null
        try {
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {
        }
        activeTrack = null
    }

    fun release() {
        stopAmbient()
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }
}
