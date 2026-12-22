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
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.Collections

enum class WebRtcConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED,
}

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

    val eglBase: EglBase = EglBase.create()
    val eglBaseContext: EglBase.Context get() = eglBase.eglBaseContext

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null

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

    private var localAudioTrack: AudioTrack? = null
    private var started = false
    private var released = false
    private var remoteDescriptionSet = false
    private var offerApplied = false
    private var answerApplied = false
    private var offerCreated = false

    private val pendingRemoteCandidates = Collections.synchronizedList(mutableListOf<IceCandidate>())
    private val seenCandidateIds = Collections.synchronizedSet(mutableSetOf<String>())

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

    @Synchronized
    fun start(hasAudioPermission: Boolean, hasCameraPermission: Boolean, startAsCaller: Boolean) {
        if (released) return
        if (started) {
            // Re-enable tracks if permissions were just granted mid-call
            if (isVideoCall && hasCameraPermission && _localVideoTrack.value == null) {
                attachLocalVideoTrack()
            }
            if (hasAudioPermission && localAudioTrack == null) {
                attachLocalAudioTrack()
            }
            return
        }
        started = true
        _connectionState.value = WebRtcConnectionState.CONNECTING

        try {
            configureAudioMode(speakerOn = isVideoCall)
            ensureInitialized(appContext)

            val encoderFactory = DefaultVideoEncoderFactory(eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglBaseContext)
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
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WebRTC", e)
            _mediaError.value = e.localizedMessage ?: "Failed to start WebRTC media engine."
            _connectionState.value = WebRtcConnectionState.FAILED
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
            track.setEnabled(true)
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
        try {
            val capturer = createCameraCapturer() ?: run {
                _mediaError.value = "No camera available on this device."
                return
            }
            videoCapturer = capturer
            val textureHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", eglBaseContext)
            surfaceTextureHelper = textureHelper
            val source = pcf.createVideoSource(capturer.isScreencast)
            videoSource = source
            capturer.initialize(textureHelper, appContext, source.capturerObserver)
            capturer.startCapture(640, 480, 30)

            val track = pcf.createVideoTrack("fb_video_track", source)
            track.setEnabled(true)
            _localVideoTrack.value = track
            pc.addTrack(track, listOf("fb_stream"))
            _mediaError.value = null
        } catch (e: Exception) {
            Log.e(TAG, "Could not attach local video track", e)
            _mediaError.value = e.localizedMessage ?: "Unable to start camera capture."
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(appContext)
        val devices = enumerator.deviceNames
        // Prefer front camera for video calls
        devices.firstOrNull { enumerator.isFrontFacing(it) }?.let { name ->
            _isFrontCamera.value = true
            enumerator.createCapturer(name, null)?.let { return it }
        }
        devices.firstOrNull { !enumerator.isFrontFacing(it) }?.let { name ->
            _isFrontCamera.value = false
            enumerator.createCapturer(name, null)?.let { return it }
        }
        return null
    }

    private fun createAndSendOffer() {
        if (offerCreated || released) return
        val pc = peerConnection ?: return
        offerCreated = true
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                if (released) return
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        if (!released) onLocalOffer(desc.description)
                    }
                    override fun onSetFailure(error: String?) {
                        Log.e(TAG, "setLocalDescription (offer) failed: $error")
                    }
                }, desc)
            }
            override fun onCreateFailure(error: String?) {
                Log.e(TAG, "createOffer failed: $error")
                offerCreated = false
                _mediaError.value = error ?: "Failed to create call offer."
            }
        }, constraints)
    }

    @Synchronized
    fun applyRemoteOfferAndSendAnswer(offerSdp: String) {
        if (released || offerApplied || offerSdp.isBlank()) return
        val pc = peerConnection ?: return
        offerApplied = true
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (released) return
                remoteDescriptionSet = true
                flushPendingRemoteCandidates()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription) {
                        if (released) return
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                if (!released) onLocalAnswer(desc.description)
                            }
                            override fun onSetFailure(error: String?) {
                                Log.e(TAG, "setLocalDescription (answer) failed: $error")
                            }
                        }, desc)
                    }
                    override fun onCreateFailure(error: String?) {
                        Log.e(TAG, "createAnswer failed: $error")
                        _mediaError.value = error ?: "Failed to create call answer."
                    }
                }, constraints)
            }
            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription (offer) failed: $error")
                offerApplied = false
            }
        }, remoteDesc)
    }

    @Synchronized
    fun applyRemoteAnswer(answerSdp: String) {
        if (released || answerApplied || answerSdp.isBlank()) return
        val pc = peerConnection ?: return
        answerApplied = true
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (released) return
                remoteDescriptionSet = true
                flushPendingRemoteCandidates()
            }
            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription (answer) failed: $error")
                answerApplied = false
            }
        }, remoteDesc)
    }

    fun addRemoteIceCandidate(id: String, sdpMid: String?, sdpMLineIndex: Int, candidateSdp: String) {
        if (released || candidateSdp.isBlank()) return
        if (!seenCandidateIds.add(id)) return
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
        synchronized(this) {
            if (remoteDescriptionSet) {
                peerConnection?.addIceCandidate(candidate)
            } else {
                pendingRemoteCandidates.add(candidate)
            }
        }
    }

    private fun flushPendingRemoteCandidates() {
        val pc = peerConnection ?: return
        synchronized(pendingRemoteCandidates) {
            pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
            pendingRemoteCandidates.clear()
        }
    }

    fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    fun setCameraEnabled(enabled: Boolean) {
        _localVideoTrack.value?.setEnabled(enabled)
    }

    fun switchCamera() {
        try {
            videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFront: Boolean) {
                    _isFrontCamera.value = isFront
                }
                override fun onCameraSwitchError(error: String?) {
                    Log.w(TAG, "switchCamera error: $error")
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "switchCamera exception", e)
        }
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphoneOn(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        try {
            audioManager?.let { am ->
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                am.isSpeakerphoneOn = enabled
            }
        } catch (e: Exception) {
            Log.w(TAG, "setSpeakerphoneOn failed", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun configureAudioMode(speakerOn: Boolean) {
        _isSpeakerOn.value = speakerOn
        try {
            audioManager?.let { am ->
                previousAudioMode = am.mode
                previousSpeakerOn = am.isSpeakerphoneOn
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                am.isSpeakerphoneOn = speakerOn
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio mode config failed", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreAudioMode() {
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
            if (candidate != null && !released) {
                onLocalIceCandidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

        override fun onAddStream(stream: MediaStream?) {
            val track = stream?.videoTracks?.firstOrNull()
            if (track != null && !released) {
                track.setEnabled(true)
                _remoteVideoTrack.value = track
            }
        }

        override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track()
            if (track is VideoTrack && !released) {
                track.setEnabled(true)
                _remoteVideoTrack.value = track
            }
        }

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track()
            if (track is VideoTrack && !released) {
                track.setEnabled(true)
                _remoteVideoTrack.value = track
            }
        }

        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(dataChannel: DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit
    }

    @Synchronized
    fun release() {
        if (released) return
        released = true
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        localAudioTrack = null
        try { videoCapturer?.stopCapture() } catch (_: Exception) {}
        try { videoCapturer?.dispose() } catch (_: Exception) {}
        videoCapturer = null
        try { videoSource?.dispose() } catch (_: Exception) {}
        videoSource = null
        try { audioSource?.dispose() } catch (_: Exception) {}
        audioSource = null
        try { surfaceTextureHelper?.dispose() } catch (_: Exception) {}
        surfaceTextureHelper = null
        try { peerConnection?.close() } catch (_: Exception) {}
        try { peerConnection?.dispose() } catch (_: Exception) {}
        peerConnection = null
        try { factory?.dispose() } catch (_: Exception) {}
        factory = null
        try { eglBase.release() } catch (_: Exception) {}
        restoreAudioMode()
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
