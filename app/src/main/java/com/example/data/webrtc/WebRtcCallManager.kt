package com.example.data.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.config.AppBackendConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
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
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class WebRtcConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED,
}

/**
 * Fully non-blocking WebRTC engine. All heavy native initialization, Camera2 capture,
 * EGL lifecycle, audio mode binder calls, SDP/ICE signaling, and teardown execute on a
 * dedicated single background thread so the Android UI thread can never ANR.
 */
class WebRtcCallManager(
    context: Context,
    private val isVideoCall: Boolean,
    private val onLocalOffer: (String) -> Unit,
    private val onLocalAnswer: (String) -> Unit,
    private val onLocalIceCandidate: (sdpMid: String?, sdpMLineIndex: Int, candidate: String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerOn: Boolean = false
    private var audioModeConfigured = false

    private val rtcExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "FriendBookRtc").apply { isDaemon = true }
    }

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private val _eglBaseContext = MutableStateFlow<EglBase.Context?>(null)
    val eglBaseContext: StateFlow<EglBase.Context?> = _eglBaseContext.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _connectionState = MutableStateFlow(WebRtcConnectionState.IDLE)
    val connectionState: StateFlow<WebRtcConnectionState> = _connectionState.asStateFlow()

    private val _mediaError = MutableStateFlow<String?>(null)
    val mediaError: StateFlow<String?> = _mediaError.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(isVideoCall)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val started = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val offerCreated = AtomicBoolean(false)
    private val offerApplied = AtomicBoolean(false)
    private val answerApplied = AtomicBoolean(false)
    private val remoteDescriptionSet = AtomicBoolean(false)

    private val desiredMuted = AtomicBoolean(false)
    private val desiredCameraEnabled = AtomicBoolean(isVideoCall)
    private val desiredSpeakerOn = AtomicBoolean(isVideoCall)

    // Accessed strictly on rtcExecutor
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val seenCandidateIds = mutableSetOf<String>()
    private val activeVideoSinks = mutableMapOf<VideoTrack, MutableSet<VideoSink>>()

    companion object {
        private const val TAG = "WebRtcCall"

        @Volatile
        private var factoryInitialized = false

        private fun ensureInitialized(context: Context) {
            if (!factoryInitialized) {
                synchronized(this) {
                    if (!factoryInitialized) {
                        PeerConnectionFactory.initialize(
                            PeerConnectionFactory.InitializationOptions.builder(context)
                                .setEnableInternalTracer(false)
                                .createInitializationOptions()
                        )
                        factoryInitialized = true
                    }
                }
            }
        }
    }

    private fun runOnRtc(action: () -> Unit) {
        if (released.get() || rtcExecutor.isShutdown) return
        try {
            rtcExecutor.execute {
                if (released.get()) return@execute
                try {
                    action()
                } catch (e: Throwable) {
                    Log.e(TAG, "WebRTC executor task failed", e)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not schedule WebRTC task", e)
        }
    }

    fun start(hasAudioPermission: Boolean, hasCameraPermission: Boolean, startAsCaller: Boolean) {
        if (released.get()) return
        runOnRtc {
            if (started.get()) {
                // Re-enable tracks if permissions were just granted mid-call
                if (isVideoCall && hasCameraPermission && _localVideoTrack.value == null) {
                    attachLocalVideoTrack()
                }
                if (hasAudioPermission && localAudioTrack == null) {
                    attachLocalAudioTrack()
                }
                return@runOnRtc
            }
            started.set(true)
            _connectionState.value = WebRtcConnectionState.CONNECTING

            try {
                configureAudioMode(speakerOn = desiredSpeakerOn.get())
                ensureInitialized(appContext)

                val createdEgl = EglBase.create()
                eglBase = createdEgl
                _eglBaseContext.value = createdEgl.eglBaseContext

                val encoderFactory = DefaultVideoEncoderFactory(createdEgl.eglBaseContext, true, false)
                val decoderFactory = DefaultVideoDecoderFactory(createdEgl.eglBaseContext)
                factory = PeerConnectionFactory.builder()
                    .setVideoEncoderFactory(encoderFactory)
                    .setVideoDecoderFactory(decoderFactory)
                    .createPeerConnectionFactory()

                val iceServers = AppBackendConfig.iceServers().map { cfg ->
                    val builder = PeerConnection.IceServer.builder(cfg.urls)
                    if (!cfg.username.isNullOrBlank()) builder.setUsername(cfg.username)
                    if (!cfg.credential.isNullOrBlank()) builder.setPassword(cfg.credential)
                    builder.createIceServer()
                }

                val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                    sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                    continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
                    iceTransportsType = PeerConnection.IceTransportsType.ALL
                }

                peerConnection = factory?.createPeerConnection(rtcConfig, peerObserver)

                if (hasAudioPermission) {
                    attachLocalAudioTrack()
                }
                if (isVideoCall && hasCameraPermission) {
                    attachLocalVideoTrack()
                }

                if (startAsCaller) {
                    createAndSendOffer()
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to initialize WebRTC", e)
                _mediaError.value = e.localizedMessage ?: "Failed to start WebRTC media engine."
                _connectionState.value = WebRtcConnectionState.FAILED
            }
        }
    }

    private fun attachLocalAudioTrack() {
        val pcf = factory ?: return
        val pc = peerConnection ?: return
        try {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            }
            val source = pcf.createAudioSource(audioConstraints)
            audioSource = source
            val track = pcf.createAudioTrack("fb_audio_track", source)
            track.setEnabled(!desiredMuted.get())
            localAudioTrack = track
            pc.addTrack(track, listOf("fb_stream"))
        } catch (e: Exception) {
            Log.w(TAG, "Could not attach local audio track", e)
            _mediaError.value = e.localizedMessage ?: "Microphone unavailable."
        }
    }

    private fun attachLocalVideoTrack() {
        val pcf = factory ?: return
        val pc = peerConnection ?: return
        val egl = eglBase ?: return
        try {
            val capturer = createCameraCapturer() ?: run {
                _mediaError.value = "No camera available on this device."
                return
            }
            videoCapturer = capturer
            val textureHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", egl.eglBaseContext)
            surfaceTextureHelper = textureHelper
            val source = pcf.createVideoSource(capturer.isScreencast)
            videoSource = source
            capturer.initialize(textureHelper, appContext, source.capturerObserver)
            capturer.startCapture(640, 480, 30)

            val track = pcf.createVideoTrack("fb_video_track", source)
            track.setEnabled(desiredCameraEnabled.get())
            _localVideoTrack.value = track
            pc.addTrack(track, listOf("fb_stream"))
            _mediaError.value = null
        } catch (e: Exception) {
            Log.e(TAG, "Could not attach local video track", e)
            _mediaError.value = e.localizedMessage ?: "Unable to start camera capture."
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        try {
            val enumerator = Camera2Enumerator(appContext)
            val devices = enumerator.deviceNames
            devices.firstOrNull { enumerator.isFrontFacing(it) }?.let { name ->
                _isFrontCamera.value = true
                enumerator.createCapturer(name, null)?.let { return it }
            }
            devices.firstOrNull { !enumerator.isFrontFacing(it) }?.let { name ->
                _isFrontCamera.value = false
                enumerator.createCapturer(name, null)?.let { return it }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Camera2 capturer failed, trying Camera1 fallback", e)
        }
        return try {
            val enumerator = Camera1Enumerator(true)
            val devices = enumerator.deviceNames
            devices.firstOrNull { enumerator.isFrontFacing(it) }?.let { name ->
                _isFrontCamera.value = true
                enumerator.createCapturer(name, null)?.let { return it }
            }
            devices.firstOrNull { !enumerator.isFrontFacing(it) }?.let { name ->
                _isFrontCamera.value = false
                enumerator.createCapturer(name, null)?.let { return it }
            }
            null
        } catch (e: Throwable) {
            Log.w(TAG, "Camera1 capturer fallback failed", e)
            null
        }
    }

    fun attachVideoSink(track: VideoTrack, sink: VideoSink) {
        runOnRtc {
            try {
                val sinks = activeVideoSinks.getOrPut(track) { mutableSetOf() }
                if (sinks.add(sink)) {
                    track.addSink(sink)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "attachVideoSink failed", e)
            }
        }
    }

    fun detachVideoSink(track: VideoTrack, sink: VideoSink) {
        runOnRtc {
            try {
                activeVideoSinks[track]?.remove(sink)
                track.removeSink(sink)
            } catch (e: Throwable) {
                Log.w(TAG, "detachVideoSink failed", e)
            }
        }
    }

    private fun createAndSendOffer() {
        if (released.get() || !offerCreated.compareAndSet(false, true)) return
        val pc = peerConnection ?: run {
            offerCreated.set(false)
            return
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                runOnRtc {
                    val activePc = peerConnection ?: return@runOnRtc
                    activePc.setLocalDescription(object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            if (!released.get()) onLocalOffer(desc.description)
                        }

                        override fun onSetFailure(error: String?) {
                            Log.e(TAG, "setLocalDescription (offer) failed: $error")
                        }
                    }, desc)
                }
            }

            override fun onCreateFailure(error: String?) {
                Log.e(TAG, "createOffer failed: $error")
                offerCreated.set(false)
                _mediaError.value = error ?: "Failed to create call offer."
            }
        }, constraints)
    }

    fun applyRemoteOfferAndSendAnswer(offerSdp: String) {
        if (released.get() || offerSdp.isBlank()) return
        runOnRtc {
            val pc = peerConnection ?: return@runOnRtc
            if (!offerApplied.compareAndSet(false, true)) return@runOnRtc
            val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
            pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    runOnRtc {
                        remoteDescriptionSet.set(true)
                        flushPendingRemoteCandidates()
                        val activePc = peerConnection ?: return@runOnRtc
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
                        }
                        activePc.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(desc: SessionDescription) {
                                runOnRtc {
                                    val answerPc = peerConnection ?: return@runOnRtc
                                    answerPc.setLocalDescription(object : SimpleSdpObserver() {
                                        override fun onSetSuccess() {
                                            if (!released.get()) onLocalAnswer(desc.description)
                                        }

                                        override fun onSetFailure(error: String?) {
                                            Log.e(TAG, "setLocalDescription (answer) failed: $error")
                                        }
                                    }, desc)
                                }
                            }

                            override fun onCreateFailure(error: String?) {
                                Log.e(TAG, "createAnswer failed: $error")
                                _mediaError.value = error ?: "Failed to create call answer."
                            }
                        }, constraints)
                    }
                }

                override fun onSetFailure(error: String?) {
                    Log.e(TAG, "setRemoteDescription (offer) failed: $error")
                    offerApplied.set(false)
                }
            }, remoteDesc)
        }
    }

    fun applyRemoteAnswer(answerSdp: String) {
        if (released.get() || answerSdp.isBlank()) return
        runOnRtc {
            val pc = peerConnection ?: return@runOnRtc
            if (!answerApplied.compareAndSet(false, true)) return@runOnRtc
            val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
            pc.setRemoteDescription(object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    runOnRtc {
                        remoteDescriptionSet.set(true)
                        flushPendingRemoteCandidates()
                    }
                }

                override fun onSetFailure(error: String?) {
                    Log.e(TAG, "setRemoteDescription (answer) failed: $error")
                    answerApplied.set(false)
                }
            }, remoteDesc)
        }
    }

    fun addRemoteIceCandidate(id: String, sdpMid: String?, sdpMLineIndex: Int, candidateSdp: String) {
        if (released.get() || candidateSdp.isBlank()) return
        runOnRtc {
            if (!seenCandidateIds.add(id)) return@runOnRtc
            val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
            if (remoteDescriptionSet.get()) {
                peerConnection?.addIceCandidate(candidate)
            } else {
                pendingRemoteCandidates.add(candidate)
            }
        }
    }

    private fun flushPendingRemoteCandidates() {
        val pc = peerConnection ?: return
        pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
        pendingRemoteCandidates.clear()
    }

    fun setMuted(muted: Boolean) {
        desiredMuted.set(muted)
        runOnRtc {
            localAudioTrack?.setEnabled(!muted)
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        desiredCameraEnabled.set(enabled)
        runOnRtc {
            _localVideoTrack.value?.setEnabled(enabled)
        }
    }

    fun switchCamera() {
        runOnRtc {
            videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFront: Boolean) {
                    _isFrontCamera.value = isFront
                }

                override fun onCameraSwitchError(error: String?) {
                    Log.w(TAG, "switchCamera error: $error")
                }
            })
        }
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphoneOn(enabled: Boolean) {
        desiredSpeakerOn.set(enabled)
        _isSpeakerOn.value = enabled
        runOnRtc {
            try {
                audioManager?.let { am ->
                    am.mode = AudioManager.MODE_IN_COMMUNICATION
                    am.isSpeakerphoneOn = enabled
                }
            } catch (e: Exception) {
                Log.w(TAG, "setSpeakerphoneOn failed", e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureAudioMode(speakerOn: Boolean) {
        _isSpeakerOn.value = speakerOn
        try {
            audioManager?.let { am ->
                if (!audioModeConfigured) {
                    previousAudioMode = am.mode
                    previousSpeakerOn = am.isSpeakerphoneOn
                    audioModeConfigured = true
                }
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                am.isSpeakerphoneOn = speakerOn
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio mode config failed", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreAudioMode() {
        if (!audioModeConfigured) return
        audioModeConfigured = false
        try {
            audioManager?.let { am ->
                am.isSpeakerphoneOn = previousSpeakerOn
                am.mode = previousAudioMode
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio mode restore failed", e)
        }
    }

    private val peerObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            if (released.get()) return
            Log.d(TAG, "ICE state: $state")
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED -> _connectionState.value = WebRtcConnectionState.CONNECTED
                PeerConnection.IceConnectionState.DISCONNECTED -> _connectionState.value = WebRtcConnectionState.RECONNECTING
                PeerConnection.IceConnectionState.FAILED -> _connectionState.value = WebRtcConnectionState.FAILED
                PeerConnection.IceConnectionState.CHECKING -> _connectionState.value = WebRtcConnectionState.CONNECTING
                else -> Unit
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit

        override fun onIceCandidate(candidate: IceCandidate?) {
            if (candidate != null && !released.get()) {
                onLocalIceCandidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

        override fun onAddStream(stream: MediaStream?) {
            if (released.get()) return
            val track = stream?.videoTracks?.firstOrNull()
            if (track != null) {
                try { track.setEnabled(true) } catch (_: Exception) {}
                _remoteVideoTrack.value = track
            }
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            if (released.get()) return
            val track = transceiver?.receiver?.track()
            if (track is VideoTrack) {
                try { track.setEnabled(true) } catch (_: Exception) {}
                _remoteVideoTrack.value = track
            }
        }

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            if (released.get()) return
            val track = receiver?.track()
            if (track is VideoTrack) {
                try { track.setEnabled(true) } catch (_: Exception) {}
                _remoteVideoTrack.value = track
            }
        }

        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(dataChannel: DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit
    }

    /**
     * Non-blocking teardown: immediately detaches video tracks/EGL context from Compose UI,
     * then disposes Camera2, PeerConnection, Factory, and EGL off the main thread after a
     * brief grace window so SurfaceViewRenderer finishes releasing cleanly.
     */
    fun release() {
        if (!released.compareAndSet(false, true)) return
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        _eglBaseContext.value = null

        try {
            rtcExecutor.execute {
                // First detach every registered sink while native VideoTracks are still alive
                activeVideoSinks.forEach { (track, sinks) ->
                    sinks.forEach { sink ->
                        try { track.removeSink(sink) } catch (_: Throwable) {}
                    }
                }
                activeVideoSinks.clear()

                // Allow Compose SurfaceViewRenderers to release before EGL teardown
                try {
                    Thread.sleep(250L)
                } catch (_: InterruptedException) {
                }

                localAudioTrack = null
                try { videoCapturer?.stopCapture() } catch (_: Throwable) {}
                try { videoCapturer?.dispose() } catch (_: Throwable) {}
                videoCapturer = null
                try { videoSource?.dispose() } catch (_: Throwable) {}
                videoSource = null
                try { audioSource?.dispose() } catch (_: Throwable) {}
                audioSource = null
                try { surfaceTextureHelper?.dispose() } catch (_: Throwable) {}
                surfaceTextureHelper = null
                try { peerConnection?.close() } catch (_: Throwable) {}
                try { peerConnection?.dispose() } catch (_: Throwable) {}
                peerConnection = null
                try { factory?.dispose() } catch (_: Throwable) {}
                factory = null
                try { eglBase?.release() } catch (_: Throwable) {}
                eglBase = null
                restoreAudioMode()
                rtcExecutor.shutdown()
            }
        } catch (_: Exception) {
            rtcExecutor.shutdown()
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
