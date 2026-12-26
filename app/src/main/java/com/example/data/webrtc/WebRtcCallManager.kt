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
import org.webrtc.MediaStreamTrack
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
import java.util.UUID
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

    private val localInstanceTag = UUID.randomUUID().toString().take(8)
    private val localStreamId = "fb_stream_$localInstanceTag"
    private val localAudioTrackId = "fb_audio_$localInstanceTag"
    private val localVideoTrackId = "fb_video_$localInstanceTag"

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
            val track = pcf.createAudioTrack(localAudioTrackId, source)
            track.setEnabled(!desiredMuted.get())
            localAudioTrack = track
            val existingSender = pc.transceivers
                .firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO }
                ?.sender
            if (existingSender != null && existingSender.track() == null) {
                existingSender.setTrack(track, false)
            } else {
                pc.addTrack(track, listOf(localStreamId))
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not attach local audio track", e)
            _mediaError.value = e.localizedMessage ?: "Microphone unavailable."
        }
    }

    private fun attachLocalVideoTrack() {
        val pcf = factory ?: return
        val pc = peerConnection ?: return
        val egl = eglBase ?: return
        try {
            val textureHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", egl.eglBaseContext)
            val source = pcf.createVideoSource(false)
            val capturer = startBestCameraCapturer(textureHelper, source)
            if (capturer == null) {
                try { source.dispose() } catch (_: Throwable) {}
                try { textureHelper.dispose() } catch (_: Throwable) {}
                _mediaError.value = "No camera available on this device."
                return
            }

            surfaceTextureHelper = textureHelper
            videoSource = source
            videoCapturer = capturer

            val track = pcf.createVideoTrack(localVideoTrackId, source)
            track.setEnabled(desiredCameraEnabled.get())
            _localVideoTrack.value = track

            val existingVideoTransceiver = pc.transceivers
                .firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO && !it.isStopped }
            if (existingVideoTransceiver != null) {
                try {
                    existingVideoTransceiver.sender.setTrack(track, false)
                    existingVideoTransceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                } catch (e: Throwable) {
                    Log.w(TAG, "Could not update video transceiver direction", e)
                }
            } else {
                pc.addTrack(track, listOf(localStreamId))
            }
            _mediaError.value = null
            Log.d(TAG, "Local video track attached: id=$localVideoTrackId front=${_isFrontCamera.value}")
        } catch (e: Throwable) {
            Log.e(TAG, "Could not attach local video track", e)
            _mediaError.value = e.localizedMessage ?: "Unable to start camera capture."
        }
    }

    private fun startBestCameraCapturer(
        textureHelper: SurfaceTextureHelper,
        source: VideoSource,
    ): CameraVideoCapturer? {
        val candidates = buildList {
            try {
                val c2 = Camera2Enumerator(appContext)
                c2.deviceNames.firstOrNull { c2.isFrontFacing(it) }?.let { add(Triple(c2, it, true)) }
                c2.deviceNames.firstOrNull { !c2.isFrontFacing(it) }?.let { add(Triple(c2, it, false)) }
            } catch (e: Throwable) {
                Log.w(TAG, "Camera2 enumeration failed", e)
            }
            try {
                val c1 = Camera1Enumerator(true)
                c1.deviceNames.firstOrNull { c1.isFrontFacing(it) }?.let { add(Triple(c1, it, true)) }
                c1.deviceNames.firstOrNull { !c1.isFrontFacing(it) }?.let { add(Triple(c1, it, false)) }
            } catch (e: Throwable) {
                Log.w(TAG, "Camera1 enumeration failed", e)
            }
        }

        val profiles = listOf(
            Triple(640, 480, 30),
            Triple(640, 480, 15),
            Triple(480, 360, 24),
        )

        for ((enumerator, deviceName, isFront) in candidates) {
            val capturer = try {
                enumerator.createCapturer(deviceName, null)
            } catch (e: Throwable) {
                Log.w(TAG, "createCapturer failed for $deviceName", e)
                null
            } ?: continue

            val initialized = try {
                capturer.initialize(textureHelper, appContext, source.capturerObserver)
                true
            } catch (e: Throwable) {
                Log.w(TAG, "capturer.initialize failed for $deviceName", e)
                false
            }
            if (!initialized) {
                try { capturer.dispose() } catch (_: Throwable) {}
                continue
            }

            for ((w, h, fps) in profiles) {
                try {
                    capturer.startCapture(w, h, fps)
                    _isFrontCamera.value = isFront
                    Log.d(TAG, "Started camera $deviceName ($w x $h @ $fps, front=$isFront)")
                    return capturer
                } catch (e: Throwable) {
                    Log.w(TAG, "startCapture failed on $deviceName ($w x $h @ $fps)", e)
                    try { capturer.stopCapture() } catch (_: Throwable) {}
                }
            }
            try { capturer.dispose() } catch (_: Throwable) {}
        }
        return null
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
                        syncRemoteVideoTrack()
                        flushPendingRemoteCandidates()
                        val activePc = peerConnection ?: return@runOnRtc
                        // Ensure local video track (if already captured) is bound to the video transceiver as SEND_RECV
                        val localVideo = _localVideoTrack.value
                        if (isVideoCall && localVideo != null) {
                            activePc.transceivers
                                .firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO && !it.isStopped }
                                ?.let { tx ->
                                    try {
                                        if (tx.sender.track() == null) {
                                            tx.sender.setTrack(localVideo, false)
                                        }
                                        tx.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                                    } catch (e: Throwable) {
                                        Log.w(TAG, "Could not bind local video transceiver for answer", e)
                                    }
                                }
                        }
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
                                            syncRemoteVideoTrack()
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
                        syncRemoteVideoTrack()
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

    private fun setRemoteVideoTrackSafely(track: VideoTrack?) {
        if (released.get() || track == null) return
        val local = _localVideoTrack.value
        val trackId = try {
            track.id()
        } catch (e: Throwable) {
            Log.w(TAG, "Ignoring disposed remote video track", e)
            return
        }
        if (track === local || trackId == localVideoTrackId) return
        try {
            track.setEnabled(true)
        } catch (e: Throwable) {
            Log.w(TAG, "Could not enable remote video track", e)
            return
        }
        if (_remoteVideoTrack.value !== track) {
            _remoteVideoTrack.value = track
            Log.d(TAG, "Remote video track active: id=$trackId")
        }
    }

    private fun syncRemoteVideoTrack() {
        val pc = peerConnection ?: return
        val local = _localVideoTrack.value
        val candidate = try {
            pc.transceivers
                .asSequence()
                .filter { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO && !it.isStopped }
                .mapNotNull { it.receiver?.track() as? VideoTrack }
                .firstOrNull { it !== local && runCatching { it.id() }.getOrNull() != localVideoTrackId }
                ?: pc.receivers
                    .asSequence()
                    .mapNotNull { it.track() as? VideoTrack }
                    .firstOrNull { it !== local && runCatching { it.id() }.getOrNull() != localVideoTrackId }
        } catch (e: Throwable) {
            Log.w(TAG, "syncRemoteVideoTrack failed", e)
            null
        }
        if (candidate != null) {
            setRemoteVideoTrackSafely(candidate)
        }
    }

    private val peerObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            if (released.get()) return
            Log.d(TAG, "ICE state: $state")
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED -> {
                    _connectionState.value = WebRtcConnectionState.CONNECTED
                    runOnRtc { syncRemoteVideoTrack() }
                }
                PeerConnection.IceConnectionState.DISCONNECTED -> _connectionState.value = WebRtcConnectionState.RECONNECTING
                PeerConnection.IceConnectionState.FAILED -> _connectionState.value = WebRtcConnectionState.FAILED
                PeerConnection.IceConnectionState.CHECKING -> _connectionState.value = WebRtcConnectionState.CONNECTING
                else -> Unit
            }
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            if (released.get()) return
            Log.d(TAG, "PC state: $newState")
            when (newState) {
                PeerConnection.PeerConnectionState.CONNECTED -> {
                    _connectionState.value = WebRtcConnectionState.CONNECTED
                    runOnRtc { syncRemoteVideoTrack() }
                }
                PeerConnection.PeerConnectionState.DISCONNECTED -> _connectionState.value = WebRtcConnectionState.RECONNECTING
                PeerConnection.PeerConnectionState.FAILED -> _connectionState.value = WebRtcConnectionState.FAILED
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
            runOnRtc {
                try {
                    stream?.videoTracks?.firstOrNull()?.let { setRemoteVideoTrackSafely(it) }
                } catch (e: Throwable) {
                    Log.w(TAG, "onAddStream video track lookup failed", e)
                }
            }
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            if (released.get()) return
            runOnRtc {
                try {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        setRemoteVideoTrackSafely(track)
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "onTrack video track lookup failed", e)
                }
            }
        }

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            if (released.get()) return
            runOnRtc {
                try {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        setRemoteVideoTrackSafely(track)
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "onAddTrack video track lookup failed", e)
                }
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
