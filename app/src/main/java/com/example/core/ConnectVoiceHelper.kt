package com.example.core

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class RecordedVoiceClip(
    val file: File,
    val durationSec: Int,
    val sizeBytes: Long
)

data class VoicePlaybackState(
    val activeKey: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

class ConnectVoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAtMs: Long = 0L

    fun startRecording(): Result<File> = runCatching {
        cancelRecording()
        val dir = File(context.cacheDir, "voice_recordings").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioSamplingRate(16_000)
        mr.setAudioEncodingBitRate(24_000)
        mr.setAudioChannels(1)
        mr.setMaxDuration(MAX_DURATION_MS)
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()

        recorder = mr
        currentFile = file
        startedAtMs = System.currentTimeMillis()
        file
    }

    fun stopRecording(): Result<RecordedVoiceClip> = runCatching {
        val mr = recorder ?: error("لا يوجد تسجيل نشط.")
        val file = currentFile ?: error("ملف التسجيل مفقود.")
        val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000L)
            .toInt()
            .coerceIn(1, MAX_DURATION_SEC)
        recorder = null
        currentFile = null
        runCatching { mr.stop() }
        runCatching { mr.release() }
        require(file.exists() && file.length() > 100L) { "التسجيل قصير جداً." }
        RecordedVoiceClip(file = file, durationSec = elapsedSec, sizeBytes = file.length())
    }

    fun cancelRecording() {
        val mr = recorder
        val file = currentFile
        recorder = null
        currentFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        if (file != null) {
            runCatching { file.delete() }
        }
    }

    suspend fun encodeClipToBase64(file: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            require(encoded.length <= MAX_BASE64_LEN) {
                "حجم الرسالة الصوتية كبير؛ يرجى التسجيل لمدة أقصر (حتى 25 ثانية)."
            }
            encoded
        }
    }

    companion object {
        const val MAX_DURATION_SEC = 25
        const val MAX_DURATION_MS = MAX_DURATION_SEC * 1000
        const val MAX_BASE64_LEN = 340_000

        fun writeBase64ToCache(context: Context, key: String, base64: String): File {
            val safeKey = key.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
            val dir = File(context.cacheDir, "voice_cache").apply { mkdirs() }
            val out = File(dir, "$safeKey.m4a")
            if (!out.exists() || out.length() < 100L) {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                FileOutputStream(out).use { it.write(bytes) }
            }
            return out
        }

        fun formatDuration(seconds: Int): String {
            val s = seconds.coerceAtLeast(0)
            return "%d:%02d".format(s / 60, s % 60)
        }
    }
}

class ConnectVoicePlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    fun togglePlay(key: String, file: File) {
        val current = _state.value
        if (current.activeKey == key && mediaPlayer != null) {
            val mp = mediaPlayer ?: return
            if (mp.isPlaying) {
                mp.pause()
                _state.value = current.copy(isPlaying = false, positionMs = mp.currentPosition)
            } else {
                mp.start()
                _state.value = current.copy(isPlaying = true)
            }
            return
        }

        stop()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    _state.value = VoicePlaybackState(activeKey = null, isPlaying = false)
                    stop()
                }
                start()
            }
            mediaPlayer = mp
            _state.value = VoicePlaybackState(
                activeKey = key,
                isPlaying = true,
                positionMs = 0,
                durationMs = mp.duration.coerceAtLeast(1)
            )
        }.onFailure {
            stop()
        }
    }

    fun refreshProgress() {
        val mp = mediaPlayer ?: return
        val cur = _state.value
        if (cur.activeKey != null && mp.isPlaying) {
            _state.value = cur.copy(
                positionMs = mp.currentPosition.coerceAtLeast(0),
                durationMs = mp.duration.coerceAtLeast(1)
            )
        }
    }

    fun stop() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        _state.value = VoicePlaybackState()
    }
}
