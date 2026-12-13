package com.example.service.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.BuildConfig
import com.example.data.repository.CallsRepository
import com.example.service.ChimexBackendClient
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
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
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

data class WebRtcRuntimeState(
    val connectionState: String = "IDLE",
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val hasRemoteVideo: Boolean = false,
    val errorMessage: String? = null
)

class ChimexWebRtcManager(
    private val appContext: Context,
    private val callsRepository: CallsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(WebRtcRuntimeState())
    val state: StateFlow<WebRtcRuntimeState> = _state.asStateFlow()

    val eglBase: EglBase by lazy { EglBase.create() }
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private var activeCallId: String? = null
    private val appliedRemoteCandidates = mutableSetOf<String>()

    private fun ensureFactory() {
        if (peerConnectionFactory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val audioModule = JavaAudioDeviceModule.builder(appContext).createAudioDeviceModule()
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun attachRenderers(local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) {
        localRenderer = local
        remoteRenderer = remote
        runCatching {
            local?.let {
                it.init(eglBase.eglBaseContext, null)
                it.setMirror(true)
                it.setZOrderMediaOverlay(true)
                localVideoTrack?.addSink(it)
            }
        }
        runCatching {
            remote?.let {
                it.init(eglBase.eglBaseContext, null)
                it.setMirror(false)
                remoteVideoTrack?.addSink(it)
            }
        }
    }

    suspend fun startPeerConnection(
        callId: String,
        isCaller: Boolean,
        isVideoCall: Boolean
    ) {
        activeCallId = callId
        appliedRemoteCandidates.clear()
        ensureFactory()
        val factory = peerConnectionFactory ?: return

        val iceServers = resolveIceServers()
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection?.close()
        peerConnection = factory.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    _state.value = _state.value.copy(connectionState = newState?.name ?: "CONNECTING")
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) {}

                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null) return
                    scope.launch {
                        callsRepository.sendIceCandidate(
                            callId = callId,
                            sdpMid = candidate.sdpMid ?: "0",
                            sdpMLineIndex = candidate.sdpMLineIndex,
                            candidate = candidate.sdp
                        )
                    }
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

                override fun onAddStream(stream: MediaStream?) {
                    val track = stream?.videoTracks?.firstOrNull() ?: return
                    remoteVideoTrack = track
                    remoteRenderer?.let { track.addSink(it) }
                    _state.value = _state.value.copy(hasRemoteVideo = true)
                }

                override fun onRemoveStream(stream: MediaStream?) {}

                override fun onDataChannel(channel: DataChannel?) {}

                override fun onRenegotiationNeeded() {}

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        remoteVideoTrack = track
                        remoteRenderer?.let { track.addSink(it) }
                        _state.value = _state.value.copy(hasRemoteVideo = true)
                    }
                }

                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        remoteVideoTrack = track
                        remoteRenderer?.let { track.addSink(it) }
                        _state.value = _state.value.copy(hasRemoteVideo = true)
                    }
                }
            }
        )

        // Attach Audio Track
        audioSource = factory.createAudioSource(MediaConstraints())
        localAudioTrack = factory.createAudioTrack("chimex_audio_0", audioSource).apply {
            setEnabled(true)
        }
        peerConnection?.addTrack(localAudioTrack, listOf("chimex_stream"))

        // Attach Video Track if video call
        if (isVideoCall) {
            setupLocalVideo(factory)
            setSpeakerphone(true)
        } else {
            setSpeakerphone(false)
        }

        _state.value = WebRtcRuntimeState(
            connectionState = "SIGNALING",
            isMuted = false,
            isSpeakerOn = isVideoCall,
            isCameraEnabled = isVideoCall
        )

        if (isCaller) {
            createAndPublishOffer(callId, isVideoCall)
        }
    }

    private fun setupLocalVideo(factory: PeerConnectionFactory) {
        val enumerator = Camera2Enumerator(appContext)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
        if (deviceName == null) {
            _state.value = _state.value.copy(errorMessage = "No camera hardware available; continuing audio-only.")
            return
        }
        val capturer = enumerator.createCapturer(deviceName, null) ?: return
        videoCapturer = capturer
        surfaceTextureHelper = SurfaceTextureHelper.create("ChimexCaptureThread", eglBase.eglBaseContext)
        val vSource = factory.createVideoSource(capturer.isScreencast)
        videoSource = vSource
        capturer.initialize(surfaceTextureHelper, appContext, vSource.capturerObserver)
        runCatching { capturer.startCapture(640, 480, 24) }
        val vTrack = factory.createVideoTrack("chimex_video_0", vSource).apply { setEnabled(true) }
        localVideoTrack = vTrack
        localRenderer?.let { vTrack.addSink(it) }
        peerConnection?.addTrack(vTrack, listOf("chimex_stream"))
    }

    private fun createAndPublishOffer(callId: String, isVideo: Boolean) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
        }
        peerConnection?.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                peerConnection?.setLocalDescription(SimpleSdpObserver(), desc)
                scope.launch {
                    callsRepository.publishOfferSdp(callId, desc.description)
                }
            }

            override fun onCreateFailure(error: String?) {
                _state.value = _state.value.copy(errorMessage = error ?: "Failed to create WebRTC offer.")
            }
        }, constraints)
    }

    fun handleIncomingOfferAndCreateAnswer(callId: String, offerSdp: String, isVideo: Boolean) {
        val pc = peerConnection ?: return
        if (pc.localDescription != null) return
        val remote = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer == null) return
                        pc.setLocalDescription(SimpleSdpObserver(), answer)
                        scope.launch {
                            callsRepository.publishAnswerSdp(callId, answer.description)
                        }
                    }
                }, constraints)
            }
        }, remote)
    }

    fun applyRemoteAnswer(answerSdp: String) {
        val pc = peerConnection ?: return
        if (pc.remoteDescription != null || answerSdp.isBlank()) return
        val remote = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(SimpleSdpObserver(), remote)
    }

    fun addRemoteIceCandidate(docId: String, sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        if (!appliedRemoteCandidates.add(docId)) return
        peerConnection?.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candidate))
    }

    fun toggleMute(): Boolean {
        val nextMuted = !_state.value.isMuted
        localAudioTrack?.setEnabled(!nextMuted)
        _state.value = _state.value.copy(isMuted = nextMuted)
        return nextMuted
    }

    fun toggleSpeakerphone(): Boolean {
        val next = !_state.value.isSpeakerOn
        setSpeakerphone(next)
        return next
    }

    private fun setSpeakerphone(enabled: Boolean) {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        am.isSpeakerphoneOn = enabled
        _state.value = _state.value.copy(isSpeakerOn = enabled)
    }

    fun toggleCamera(): Boolean {
        val next = !_state.value.isCameraEnabled
        localVideoTrack?.setEnabled(next)
        _state.value = _state.value.copy(isCameraEnabled = next)
        return next
    }

    fun switchCamera() {
        (videoCapturer as? CameraVideoCapturer)?.switchCamera(null)
    }

    fun endCall() {
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        runCatching { localRenderer?.release() }
        localRenderer = null
        runCatching { remoteRenderer?.release() }
        remoteRenderer = null
        remoteVideoTrack = null
        activeCallId = null
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        am?.mode = AudioManager.MODE_NORMAL
        _state.value = WebRtcRuntimeState()
    }

    private suspend fun resolveIceServers(): List<PeerConnection.IceServer> {
        val servers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )

        val api = ChimexBackendClient.createAuthApiOrNull()
        val token = runCatching { Firebase.auth.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()
        if (api != null && !token.isNullOrBlank()) {
            val remoteConfig = runCatching { api.fetchIceConfig("Bearer $token") }.getOrNull()
            val body = remoteConfig?.body()
            if (remoteConfig?.isSuccessful == true && body?.ok == true) {
                body.iceServers.forEach { dto ->
                    dto.urls.forEach { url ->
                        val builder = PeerConnection.IceServer.builder(url)
                        if (!dto.username.isNullOrBlank()) builder.setUsername(dto.username)
                        if (!dto.credential.isNullOrBlank()) builder.setPassword(dto.credential)
                        servers.add(builder.createIceServer())
                    }
                }
            }
        }

        if (BuildConfig.CHIMEX_TURN_URL.isNotBlank()) {
            val builder = PeerConnection.IceServer.builder(BuildConfig.CHIMEX_TURN_URL)
            if (BuildConfig.CHIMEX_TURN_USERNAME.isNotBlank()) builder.setUsername(BuildConfig.CHIMEX_TURN_USERNAME)
            if (BuildConfig.CHIMEX_TURN_CREDENTIAL.isNotBlank()) builder.setPassword(BuildConfig.CHIMEX_TURN_CREDENTIAL)
            servers.add(builder.createIceServer())
        }
        return servers
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(p0: String?) {
            Log.w("ChimexWebRTC", "SDP create error: $p0")
        }
        override fun onSetFailure(p0: String?) {
            Log.w("ChimexWebRTC", "SDP set error: $p0")
        }
    }
}
