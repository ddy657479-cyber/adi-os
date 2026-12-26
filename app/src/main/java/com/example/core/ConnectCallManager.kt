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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

data class ActiveCallUiState(
    val call: ConnectCall,
    val micMuted: Boolean = false,
    val speakerOn: Boolean = false,
    val videoEnabled: Boolean = false,
    val usingFrontCamera: Boolean = true,
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTracks: Map<String, VideoTrack> = emptyMap(),
    val eglBaseContext: EglBase.Context? = null,
    val isVideoCall: Boolean = false,
    val cameraError: String? = null,
    val durationSec: Int = 0,
    val connectionLabel: String = "جاري الاتصال..."
)

/**
 * Low-power WebRTC audio + video engine supporting 1:1 calls and small-group mesh calls
 * using Firestore signaling (/connect_calls). Camera, EglBase, and video encoder/decoder
 * are initialized lazily ONLY for video calls so audio-only calls keep zero extra overhead.
 * Video capture uses 480x360 @ 18fps for crisp mobile rendering with minimal battery/data use.
 */
class ConnectCallManager(
    private val appContext: Context,
    private val callRepo: ConnectCallRepository,
    private val currentUserId: String,
    private val scope: CoroutineScope
) {
    private companion object {
        const val TAG = "ConnectCallMgr"
        const val VIDEO_WIDTH = 480
        const val VIDEO_HEIGHT = 360
        const val VIDEO_FPS = 18
    }

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var factory: PeerConnectionFactory? = null
    private var factorySupportsVideo: Boolean = false
    private var eglBase: EglBase? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var isFrontCamera: Boolean = true
    private var videoCaptureRunning: Boolean = false
    private val remoteVideoTracks = mutableMapOf<String, VideoTrack>()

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

    private fun ensureFactory(withVideo: Boolean) {
        if (factory != null && (!withVideo || factorySupportsVideo)) {
            if (withVideo && localVideoTrack == null) initVideoPipeline()
            return
        }
        // Rebuild factory only if upgrading from audio-only to video
        if (factory != null && withVideo && !factorySupportsVideo) {
            runCatching { localAudioTrack?.dispose() }
            runCatching { localAudioSource?.dispose() }
            runCatching { factory?.dispose() }
            localAudioTrack = null
            localAudioSource = null
            factory = null
        }

        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)

        val audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()

        val builder = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)

        if (withVideo) {
            val egl = eglBase ?: EglBase.create().also { eglBase = it }
            builder.setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            builder.setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
        }

        factory = builder.createPeerConnectionFactory()
        factorySupportsVideo = withVideo

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        localAudioSource = factory?.createAudioSource(constraints)
        localAudioTrack = factory?.createAudioTrack("ADI_AUDIO_$currentUserId", localAudioSource)
        localAudioTrack?.setEnabled(true)

        if (withVideo) {
            initVideoPipeline()
        }
    }

    private fun initVideoPipeline() {
        val f = factory ?: return
        val egl = eglBase ?: EglBase.create().also { eglBase = it }
        runCatching {
            val capturer = createCameraCapturer() ?: run {
                Log.w(TAG, "No camera capturer available on device")
                return
            }
            val helper = SurfaceTextureHelper.create("AdiCamThread", egl.eglBaseContext)
            val source = f.createVideoSource(capturer.isScreencast)
            capturer.initialize(helper, appContext, source.capturerObserver)
            val track = f.createVideoTrack("ADI_VIDEO_$currentUserId", source)
            track.setEnabled(true)
            capturer.startCapture(VIDEO_WIDTH, VIDEO_HEIGHT, VIDEO_FPS)

            videoCapturer = capturer
            surfaceTextureHelper = helper
            localVideoSource = source
            localVideoTrack = track
            videoCaptureRunning = true
        }.onFailure { err ->
            Log.w(TAG, "Failed to initialize local video pipeline", err)
            stopAndReleaseVideoPipeline()
        }
    }

    private fun createCameraCapturer(): VideoCapturer? {
        val enumerator = Camera2Enumerator(appContext)
        val devices = enumerator.deviceNames
        val front = devices.firstOrNull { enumerator.isFrontFacing(it) }
        if (front != null) {
            enumerator.createCapturer(front, null)?.let {
                isFrontCamera = true
                return it
            }
        }
        val other = devices.firstOrNull { !enumerator.isFrontFacing(it) } ?: devices.firstOrNull()
        return other?.let { name ->
            enumerator.createCapturer(name, null)?.also { isFrontCamera = enumerator.isFrontFacing(name) }
        }
    }

    private fun stopAndReleaseVideoPipeline() {
        if (videoCaptureRunning) {
            runCatching { videoCapturer?.stopCapture() }
            videoCaptureRunning = false
        }
        runCatching { videoCapturer?.dispose() }
        runCatching { surfaceTextureHelper?.dispose() }
        runCatching { localVideoTrack?.dispose() }
        runCatching { localVideoSource?.dispose() }
        videoCapturer = null
        surfaceTextureHelper = null
        localVideoTrack = null
        localVideoSource = null
    }

    fun attachToCall(call: ConnectCall, enableCamera: Boolean = call.isVideoCall, onEnded: () -> Unit) {
        cleanupInternal()
        currentCall = call
        val useVideo = call.isVideoCall
        var camErr: String? = null

        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = useVideo
            ensureFactory(withVideo = useVideo)
            if (useVideo && !enableCamera) {
                localVideoTrack?.setEnabled(false)
                if (videoCaptureRunning) {
                    runCatching { videoCapturer?.stopCapture() }
                    videoCaptureRunning = false
                }
            } else if (useVideo && localVideoTrack == null) {
                camErr = "تعذر تشغيل الكاميرا على هذا الجهاز."
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to initialize WebRTC call", err)
            if (useVideo) camErr = "تحقق من إذن الكاميرا."
        }

        _activeCallState.value = ActiveCallUiState(
            call = call,
            micMuted = false,
            speakerOn = useVideo,
            videoEnabled = useVideo && enableCamera && localVideoTrack != null,
            usingFrontCamera = isFrontCamera,
            localVideoTrack = localVideoTrack,
            remoteVideoTracks = emptyMap(),
            eglBaseContext = if (useVideo) eglBase?.eglBaseContext else null,
            isVideoCall = useVideo,
            cameraError = camErr,
            durationSec = 0,
            connectionLabel = if (call.status == "RINGING") {
                if (useVideo) "جاري الاتصال بالفيديو..." else "جاري الرنين..."
            } else {
                if (useVideo) "جاري ربط الفيديو..." else "جاري الاتصال..."
            }
        )

        // Observe live call document updates (participants & status)
        callJob = scope.launch {
            callRepo.observeCall(currentUserId, call.id)
                .catch { Log.w(TAG, "observeCall error", it) }
                .collect { latest ->
                    if (latest == null || latest.status == "ENDED" || latest.status == "DECLINED") {
                        cleanupInternal()
                        onEnded()
                        return@collect
                    }
                    currentCall = latest
                    val cur = _activeCallState.value
                    val connected = peerConnections.any {
                        it.value.iceConnectionState() == PeerConnection.IceConnectionState.CONNECTED ||
                            it.value.iceConnectionState() == PeerConnection.IceConnectionState.COMPLETED
                    }
                    val okLabel = if (latest.isVideoCall || cur?.isVideoCall == true) "متصل بالصوت والفيديو" else "متصل بالصوت"
                    _activeCallState.value = (cur ?: ActiveCallUiState(latest, isVideoCall = latest.isVideoCall)).copy(
                        call = latest,
                        isVideoCall = cur?.isVideoCall == true || latest.isVideoCall,
                        connectionLabel = when (latest.status) {
                            "RINGING" -> if (latest.isVideoCall || cur?.isVideoCall == true) "جاري الاتصال بالفيديو..." else "جاري الرنين..."
                            "ACTIVE" -> if (connected) okLabel else "جاري ربط الاتصال..."
                            else -> "تم إنهاء المكالمة"
                        }
                    )

                    if (latest.status == "ACTIVE") {
                        ensureDurationTimerRunning()
                        latest.participantUids
                            .filter { it != currentUserId }
                            .forEach { remoteUid ->
                                if (remoteUid !in peerConnections) {
                                    val shouldOffer = currentUserId < remoteUid
                                    createPeerConnection(latest, remoteUid, shouldOffer)
                                }
                            }
                        val activeRemotes = latest.participantUids.toSet()
                        peerConnections.keys.filter { it !in activeRemotes }.forEach { leftUid ->
                            runCatching { peerConnections.remove(leftUid)?.close() }
                            remoteVideoTracks.remove(leftUid)
                        }
                        _activeCallState.value = _activeCallState.value?.copy(
                            remoteVideoTracks = remoteVideoTracks.toMap()
                        )
                    }
                }
        }

        // Observe incoming SDP signals
        signalsJob = scope.launch {
            callRepo.observeSignals(currentUserId, call.id)
                .catch { Log.w(TAG, "observeSignals error", it) }
                .collect { signals ->
                    signals.forEach { sig ->
                        if (handledSignalIds.add(sig.id)) handleIncomingSignal(sig)
                    }
                }
        }

        // Observe incoming ICE candidates
        candidatesJob = scope.launch {
            callRepo.observeCandidates(currentUserId, call.id)
                .catch { Log.w(TAG, "observeCandidates error", it) }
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
                val isVid = (currentCall ?: call).isVideoCall || _activeCallState.value?.isVideoCall == true
                val okLabel = if (isVid) "متصل بالصوت والفيديو" else "متصل بالصوت"
                if (state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED) {
                    _activeCallState.value = _activeCallState.value?.copy(connectionLabel = okLabel)
                } else if (state == PeerConnection.IceConnectionState.FAILED) {
                    _activeCallState.value = _activeCallState.value?.copy(connectionLabel = "تعذر الاتصال (تحقق من خادم TURN)")
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    remoteVideoTracks[remoteUid] = track
                    _activeCallState.value = _activeCallState.value?.copy(
                        remoteVideoTracks = remoteVideoTracks.toMap()
                    )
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
        }) ?: return null

        val streamIds = listOf("ADI_STREAM_$currentUserId")
        localAudioTrack?.let { track -> pc.addTrack(track, streamIds) }
        val isVid = call.isVideoCall || _activeCallState.value?.isVideoCall == true
        if (isVid) {
            localVideoTrack?.let { vTrack -> pc.addTrack(vTrack, streamIds) }
        }
        peerConnections[remoteUid] = pc

        if (createOfferNow) {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVid) "true" else "false"))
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
                            val isVid = active.isVideoCall || _activeCallState.value?.isVideoCall == true
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVid) "true" else "false"))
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

    fun toggleVideo() {
        val cur = _activeCallState.value ?: return
        val track = localVideoTrack ?: return
        val nextEnabled = !cur.videoEnabled
        track.setEnabled(nextEnabled)
        runCatching {
            if (nextEnabled && !videoCaptureRunning) {
                videoCapturer?.startCapture(VIDEO_WIDTH, VIDEO_HEIGHT, VIDEO_FPS)
                videoCaptureRunning = true
            } else if (!nextEnabled && videoCaptureRunning) {
                videoCapturer?.stopCapture()
                videoCaptureRunning = false
            }
        }
        _activeCallState.value = cur.copy(videoEnabled = nextEnabled)
    }

    fun switchCamera() {
        val cur = _activeCallState.value ?: return
        val cam = videoCapturer as? CameraVideoCapturer ?: return
        if (!cur.videoEnabled) return
        cam.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                isFrontCamera = isFront
                _activeCallState.value = _activeCallState.value?.copy(usingFrontCamera = isFront)
            }

            override fun onCameraSwitchError(error: String?) {
                Log.w(TAG, "Camera switch error: $error")
            }
        })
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
        remoteVideoTracks.clear()
        stopAndReleaseVideoPipeline()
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
        runCatching { eglBase?.release() }
        localAudioTrack = null
        localAudioSource = null
        factory = null
        factorySupportsVideo = false
        eglBase = null
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "SDP create failure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w(TAG, "SDP set failure: $error")
        }
    }
}
