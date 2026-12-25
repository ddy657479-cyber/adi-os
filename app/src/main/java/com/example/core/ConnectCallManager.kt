package com.example.core

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.BuildConfig
import com.example.data.CallCandidate
import com.example.data.CallSignal
import com.example.data.ConnectCall
import com.example.data.ConnectCallRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

data class ActiveCallUiState(
    val call: ConnectCall,
    val micMuted: Boolean = false,
    val speakerOn: Boolean = false,
    val durationSec: Int = 0,
    val connectionLabel: String = "جاري الاتصال..."
)

/**
 * Real WebRTC audio-only engine supporting 1:1 calls and small-group mesh calls
 * using Firestore signaling (/connect_calls). Configures free Google STUN servers
 * plus optional TURN credentials injected via BuildConfig (from Secrets panel).
 */
class ConnectCallManager(
    private val appContext: Context,
    private val callRepo: ConnectCallRepository,
    private val currentUserId: String,
    private val scope: CoroutineScope
) {
    private val tag = "ConnectCallMgr"
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var factory: PeerConnectionFactory? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private val peerConnections = mutableMapOf<String, PeerConnection>()
    private val handledSignalIds = mutableSetOf<String>()
    private val handledCandidateIds = mutableSetOf<String>()

    private var callJob: Job? = null
    private var signalsJob: Job? = null
    private var candidatesJob: Job? = null
    private var timerJob: Job? = null
    private var currentCall: ConnectCall? = null

    private val _activeCallState = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCallState: StateFlow<ActiveCallUiState?> = _activeCallState.asStateFlow()

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        val servers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val turnUrl = runCatching { BuildConfig::class.java.getField("TURN_SERVER_URL").get(null) as? String }.getOrNull().orEmpty()
        val turnUser = runCatching { BuildConfig::class.java.getField("TURN_USERNAME").get(null) as? String }.getOrNull().orEmpty()
        val turnCred = runCatching { BuildConfig::class.java.getField("TURN_CREDENTIAL").get(null) as? String }.getOrNull().orEmpty()
        if (turnUrl.isNotBlank()) {
            val builder = PeerConnection.IceServer.builder(turnUrl)
            if (turnUser.isNotBlank()) builder.setUsername(turnUser)
            if (turnCred.isNotBlank()) builder.setPassword(turnCred)
            servers.add(builder.createIceServer())
        }
        return servers
    }

    private fun ensureFactory() {
        if (factory != null) return
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)

        val audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .createPeerConnectionFactory()

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        localAudioSource = factory?.createAudioSource(constraints)
        localAudioTrack = factory?.createAudioTrack("ADI_AUDIO_$currentUserId", localAudioSource)
        localAudioTrack?.setEnabled(true)
    }

    fun attachToCall(call: ConnectCall, onEnded: () -> Unit) {
        cleanupInternal()
        currentCall = call
        _activeCallState.value = ActiveCallUiState(
            call = call,
            micMuted = false,
            speakerOn = false,
            durationSec = 0,
            connectionLabel = if (call.status == "RINGING") "جاري الرنين..." else "جاري الاتصال..."
        )

        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            ensureFactory()
        }.onFailure { err ->
            Log.e(tag, "Failed to initialize WebRTC audio", err)
            _activeCallState.value = _activeCallState.value?.copy(
                connectionLabel = "تعذر تهيئة الصوت: ${err.localizedMessage ?: "خطأ"}"
            )
        }

        // Observe live call document updates (participants & status)
        callJob = scope.launch {
            callRepo.observeCall(currentUserId, call.id)
                .catch { Log.w(tag, "observeCall error", it) }
                .collect { latest ->
                    if (latest == null || latest.status == "ENDED" || latest.status == "DECLINED") {
                        cleanupInternal()
                        onEnded()
                        return@collect
                    }
                    currentCall = latest
                    val cur = _activeCallState.value
                    _activeCallState.value = (cur ?: ActiveCallUiState(latest)).copy(
                        call = latest,
                        connectionLabel = when (latest.status) {
                            "RINGING" -> "جاري الرنين..."
                            "ACTIVE" -> if (peerConnections.any { it.value.iceConnectionState() == PeerConnection.IceConnectionState.CONNECTED }) "متصل بالصوت" else "جاري ربط الصوت..."
                            else -> "تم إنهاء المكالمة"
                        }
                    )

                    if (latest.status == "ACTIVE") {
                        ensureDurationTimerRunning()
                        // Connect mesh peers using deterministic offerer tie-breaker (lower UID sends offer)
                        latest.participantUids
                            .filter { it != currentUserId }
                            .forEach { remoteUid ->
                                if (remoteUid !in peerConnections) {
                                    val shouldOffer = currentUserId < remoteUid
                                    createPeerConnection(latest, remoteUid, shouldOffer)
                                }
                            }
                        // Close disconnected peers who left
                        val activeRemotes = latest.participantUids.toSet()
                        peerConnections.keys.filter { it !in activeRemotes }.forEach { leftUid ->
                            runCatching { peerConnections.remove(leftUid)?.close() }
                        }
                    }
                }
        }

        // Observe incoming SDP signals
        signalsJob = scope.launch {
            callRepo.observeSignals(currentUserId, call.id)
                .catch { Log.w(tag, "observeSignals error", it) }
                .collect { signals ->
                    signals.forEach { sig ->
                        if (handledSignalIds.add(sig.id)) handleIncomingSignal(sig)
                    }
                }
        }

        // Observe incoming ICE candidates
        candidatesJob = scope.launch {
            callRepo.observeCandidates(currentUserId, call.id)
                .catch { Log.w(tag, "observeCandidates error", it) }
                .collect { candidates ->
                    candidates.forEach { cand ->
                        if (handledCandidateIds.add(cand.id)) handleIncomingCandidate(cand)
                    }
                }
        }
    }

    private fun ensureDurationTimerRunning() {
        if (timerJob != null) return
        timerJob = scope.launch {
            while (true) {
                delay(1000L)
                val cur = _activeCallState.value ?: break
                _activeCallState.value = cur.copy(durationSec = cur.durationSec + 1)
            }
        }
    }

    private fun createPeerConnection(call: ConnectCall, remoteUid: String, createOfferNow: Boolean): PeerConnection? {
        val f = factory ?: return null
        val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                val active = currentCall ?: call
                scope.launch {
                    callRepo.sendCandidate(
                        userId = currentUserId,
                        call = active,
                        toUid = remoteUid,
                        sdpMid = candidate.sdpMid.orEmpty(),
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp
                    )
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                if (state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED) {
                    _activeCallState.value = _activeCallState.value?.copy(connectionLabel = "متصل بالصوت")
                } else if (state == PeerConnection.IceConnectionState.FAILED) {
                    _activeCallState.value = _activeCallState.value?.copy(connectionLabel = "تعذر الاتصال الصوتي (تحقق من خادم TURN)")
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(p0: Boolean) = Unit
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) = Unit
            override fun onAddStream(p0: MediaStream?) = Unit
            override fun onRemoveStream(p0: MediaStream?) = Unit
            override fun onDataChannel(p0: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit
        }) ?: return null

        localAudioTrack?.let { track ->
            pc.addTrack(track, listOf("ADI_STREAM_$currentUserId"))
        }
        peerConnections[remoteUid] = pc

        if (createOfferNow) {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            }
            pc.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    desc ?: return
                    pc.setLocalDescription(SimpleSdpObserver(), desc)
                    val active = currentCall ?: call
                    scope.launch {
                        callRepo.sendSignal(currentUserId, active, remoteUid, "OFFER", desc.description)
                    }
                }
            }, constraints)
        }
        return pc
    }

    private fun handleIncomingSignal(sig: CallSignal) {
        val active = currentCall ?: return
        val pc = peerConnections[sig.fromUid] ?: createPeerConnection(active, sig.fromUid, createOfferNow = false) ?: return
        when (sig.signalType) {
            "OFFER" -> {
                val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sig.sdp)
                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                        }
                        pc.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(answer: SessionDescription?) {
                                answer ?: return
                                pc.setLocalDescription(SimpleSdpObserver(), answer)
                                scope.launch {
                                    callRepo.sendSignal(currentUserId, active, sig.fromUid, "ANSWER", answer.description)
                                }
                            }
                        }, constraints)
                    }
                }, remoteDesc)
            }
            "ANSWER" -> {
                val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sig.sdp)
                pc.setRemoteDescription(SimpleSdpObserver(), remoteDesc)
            }
        }
    }

    private fun handleIncomingCandidate(cand: CallCandidate) {
        val pc = peerConnections[cand.fromUid] ?: return
        val ice = IceCandidate(cand.sdpMid, cand.sdpMLineIndex, cand.candidate)
        runCatching { pc.addIceCandidate(ice) }
    }

    fun toggleMute() {
        val cur = _activeCallState.value ?: return
        val nextMuted = !cur.micMuted
        localAudioTrack?.setEnabled(!nextMuted)
        runCatching { audioManager.isMicrophoneMute = nextMuted }
        _activeCallState.value = cur.copy(micMuted = nextMuted)
    }

    fun toggleSpeaker() {
        val cur = _activeCallState.value ?: return
        val nextSpeaker = !cur.speakerOn
        runCatching {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = nextSpeaker
        }
        _activeCallState.value = cur.copy(speakerOn = nextSpeaker)
    }

    fun detach() {
        cleanupInternal()
    }

    private fun cleanupInternal() {
        callJob?.cancel()
        signalsJob?.cancel()
        candidatesJob?.cancel()
        timerJob?.cancel()
        callJob = null
        signalsJob = null
        candidatesJob = null
        timerJob = null
        handledSignalIds.clear()
        handledCandidateIds.clear()

        peerConnections.values.forEach { runCatching { it.close() } }
        peerConnections.clear()
        currentCall = null
        _activeCallState.value = null

        runCatching {
            audioManager.isMicrophoneMute = false
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }

    fun release() {
        cleanupInternal()
        runCatching { localAudioTrack?.dispose() }
        runCatching { localAudioSource?.dispose() }
        runCatching { factory?.dispose() }
        localAudioTrack = null
        localAudioSource = null
        factory = null
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            Log.w("ConnectCallMgr", "SDP create failure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w("ConnectCallMgr", "SDP set failure: $error")
        }
    }
}
