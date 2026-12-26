package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.webrtc.WebRtcConnectionState
import com.example.ui.components.UserAvatar
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.FriendRoseDanger
import com.example.ui.viewmodel.ActiveCallUiState
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSink
import org.webrtc.VideoTrack

@Composable
fun CallOverlayScreen(
    call: ActiveCallUiState,
    onPermissionsReady: (callId: String, hasAudio: Boolean, hasCamera: Boolean) -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onAttachSink: (VideoTrack, VideoSink) -> Unit,
    onDetachSink: (VideoTrack, VideoSink) -> Unit,
) {
    BackHandler { onEnd() }

    val strings = LocalStrings.current
    val context = LocalContext.current
    val isVideo = call.record.callType == "video"

    var hasAudioPermission by remember(call.record.id) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPermission by remember(call.record.id) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionsResolved by remember(call.record.id) {
        mutableStateOf(hasAudioPermission && (!isVideo || hasCameraPermission))
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        hasCameraPermission = grants[Manifest.permission.CAMERA]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        permissionsResolved = true
    }

    LaunchedEffect(call.record.id, call.isAccepted, isVideo) {
        val audioGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = audioGranted
        hasCameraPermission = cameraGranted
        val needed = buildList {
            if (!audioGranted) add(Manifest.permission.RECORD_AUDIO)
            if (isVideo && !cameraGranted) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) {
            permissionsResolved = false
            permLauncher.launch(needed.toTypedArray())
        } else {
            permissionsResolved = true
        }
    }

    LaunchedEffect(call.record.id, call.isAccepted, permissionsResolved, hasAudioPermission, hasCameraPermission) {
        if (permissionsResolved) {
            onPermissionsReady(call.record.id, hasAudioPermission, hasCameraPermission)
        }
    }

    val mm = "%02d".format(call.durationSeconds / 60)
    val ss = "%02d".format(call.durationSeconds % 60)
    val eglContext = call.eglBaseContext
    val remoteTrack = call.remoteVideoTrack?.takeIf { it !== call.localVideoTrack }
    val showRemoteVideo = isVideo && remoteTrack != null && eglContext != null
    val showLocalVideo = isVideo && call.isCameraOn && hasCameraPermission && call.localVideoTrack != null && eglContext != null
    val hasAnyVideo = showRemoteVideo || showLocalVideo

    var hasRemoteFirstFrame by remember(call.record.id, remoteTrack) { mutableStateOf(false) }
    var swapMainAndPip by remember(call.record.id) { mutableStateOf(false) }
    LaunchedEffect(showRemoteVideo, showLocalVideo) {
        if (!showRemoteVideo || !showLocalVideo) {
            swapMainAndPip = false
        }
    }

    val showRemoteMain = showRemoteVideo && !swapMainAndPip
    val showLocalMain = showLocalVideo && (!showRemoteVideo || swapMainAndPip)
    val showPip = showRemoteVideo && showLocalVideo
    val showRemoteInPip = showPip && swapMainAndPip
    val isHeaderCompact = showRemoteVideo

    val statusText = when {
        call.connectionState == WebRtcConnectionState.FAILED -> "Connection failed"
        call.connectionState == WebRtcConnectionState.RECONNECTING -> strings.reconnecting
        call.isAccepted && isVideo && !showRemoteVideo -> "Waiting for ${call.peer.displayName}'s video… • $mm:$ss"
        call.isAccepted && isVideo && showRemoteVideo && !hasRemoteFirstFrame -> "Connecting video… • $mm:$ss"
        call.isAccepted && call.connectionState == WebRtcConnectionState.CONNECTED -> "${strings.callAccepted} • $mm:$ss"
        call.isAccepted -> "Connecting… • $mm:$ss"
        call.isIncoming -> strings.incomingCall
        else -> strings.calling
    }

    val badgeText = when {
        showRemoteVideo && hasRemoteFirstFrame -> "Live HD"
        showRemoteVideo && !hasRemoteFirstFrame -> "Connecting video…"
        call.connectionState == WebRtcConnectionState.CONNECTED -> "Connected"
        call.connectionState == WebRtcConnectionState.RECONNECTING -> "Reconnecting"
        call.connectionState == WebRtcConnectionState.FAILED -> "Failed"
        showLocalVideo -> "Your Camera"
        else -> null
    }

    val badgeColor = when {
        showRemoteVideo && hasRemoteFirstFrame -> FriendEmeraldOnline
        call.connectionState == WebRtcConnectionState.CONNECTED -> FriendEmeraldOnline
        call.connectionState == WebRtcConnectionState.FAILED -> FriendRoseDanger
        showRemoteVideo && !hasRemoteFirstFrame -> Color(0xFFF59E0B)
        call.connectionState == WebRtcConnectionState.RECONNECTING -> Color(0xFFF59E0B)
        else -> Color.White.copy(alpha = 0.25f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF2E1065), Color(0xFFEC2F6E), Color(0xFF140E1F))
                )
            ),
    ) {
        // Primary full-screen video: keyed strictly so remote/local never reuse the same SurfaceViewRenderer
        if (showRemoteMain && remoteTrack != null && eglContext != null) {
            key("remote_main_${System.identityHashCode(remoteTrack)}") {
                WebRtcVideoSurface(
                    track = remoteTrack,
                    eglContext = eglContext,
                    mirror = false,
                    isOverlay = false,
                    onAttachSink = onAttachSink,
                    onDetachSink = onDetachSink,
                    onFirstFrameRendered = { hasRemoteFirstFrame = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!hasRemoteFirstFrame) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF2E1065).copy(alpha = 0.85f),
                                    Color(0xFF140E1F).copy(alpha = 0.92f),
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        UserAvatar(
                            name = call.peer.displayName,
                            photoUrl = call.peer.avatarUrl,
                            size = 96.dp,
                            modifier = Modifier.border(2.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Connecting video…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        } else if (showLocalMain && call.localVideoTrack != null && eglContext != null) {
            key("local_main_${System.identityHashCode(call.localVideoTrack)}") {
                WebRtcVideoSurface(
                    track = call.localVideoTrack,
                    eglContext = eglContext,
                    mirror = call.isFrontCamera,
                    isOverlay = false,
                    onAttachSink = onAttachSink,
                    onDetachSink = onDetachSink,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Top & bottom scrims keep text and controls legible over live video
        if (hasAnyVideo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f),
                            )
                        )
                    )
            )
        }

        // Floating Picture-in-Picture window: tap to swap local & remote video feeds
        if (showPip && eglContext != null && remoteTrack != null && call.localVideoTrack != null) {
            val pipTrack = if (showRemoteInPip) remoteTrack else call.localVideoTrack
            val pipKey = if (showRemoteInPip) {
                "remote_pip_${System.identityHashCode(remoteTrack)}"
            } else {
                "local_pip_${System.identityHashCode(call.localVideoTrack)}"
            }
            val pipLabel = if (showRemoteInPip) call.peer.displayName else "You"
            Surface(
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 10.dp,
                color = Color.Black,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 18.dp, end = 16.dp)
                    .size(width = 112.dp, height = 156.dp)
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { swapMainAndPip = !swapMainAndPip }
                    .testTag("call_pip_swap_surface"),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    key(pipKey) {
                        WebRtcVideoSurface(
                            track = pipTrack,
                            eglContext = eglContext,
                            mirror = if (showRemoteInPip) false else call.isFrontCamera,
                            isOverlay = true,
                            onAttachSink = onAttachSink,
                            onDetachSink = onDetachSink,
                            onFirstFrameRendered = if (showRemoteInPip) {
                                { hasRemoteFirstFrame = true }
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp)),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp),
                    ) {
                        Text(
                            text = pipLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = if (isHeaderCompact) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = if (isHeaderCompact) Alignment.Start else Alignment.CenterHorizontally,
                modifier = if (isHeaderCompact) Modifier.padding(end = 128.dp) else Modifier.fillMaxWidth(),
            ) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (isVideo) strings.videoCall else strings.voiceCall,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    if (badgeText != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = badgeColor.copy(alpha = 0.9f),
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (showLocalMain && showRemoteVideo) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                        ) {
                            Text(
                                text = "You",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                if (!showRemoteVideo) {
                    Spacer(Modifier.height(20.dp))
                    UserAvatar(
                        name = call.peer.displayName,
                        photoUrl = call.peer.avatarUrl,
                        size = if (showLocalVideo) 72.dp else 112.dp,
                        modifier = if (showLocalVideo) {
                            Modifier.border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                } else {
                    Spacer(Modifier.height(6.dp))
                }

                Text(
                    text = call.peer.displayName,
                    style = if (showRemoteVideo) {
                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                    },
                    color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                )

                if (isVideo && permissionsResolved && !hasCameraPermission) {
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF2E1065),
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("grant_camera_permission_button"),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Allow Camera")
                    }
                }

                val err = call.mediaError
                if (!err.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FriendRoseDanger.copy(alpha = 0.85f),
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallControlButton(
                        icon = if (call.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (call.isMuted) strings.unmute else strings.mute,
                        containerColor = if (call.isMuted) Color.White else Color.White.copy(alpha = 0.22f),
                        iconColor = if (call.isMuted) Color(0xFF2E1065) else Color.White,
                        testTag = "call_mute_button",
                        onClick = onToggleMute,
                    )
                    CallControlButton(
                        icon = if (call.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        label = if (call.isSpeakerOn) strings.speakerOn else strings.speakerOff,
                        containerColor = if (call.isSpeakerOn) Color.White else Color.White.copy(alpha = 0.22f),
                        iconColor = if (call.isSpeakerOn) Color(0xFF2E1065) else Color.White,
                        testTag = "call_speaker_button",
                        onClick = onToggleSpeaker,
                    )
                    if (isVideo) {
                        CallControlButton(
                            icon = if (call.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = if (call.isCameraOn) strings.cameraOn else strings.cameraOff,
                            containerColor = if (!call.isCameraOn) Color.White else Color.White.copy(alpha = 0.22f),
                            iconColor = if (!call.isCameraOn) Color(0xFF2E1065) else Color.White,
                            testTag = "call_camera_toggle_button",
                            onClick = {
                                if (!hasCameraPermission) {
                                    permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                                } else {
                                    onToggleCamera()
                                }
                            },
                        )
                        CallControlButton(
                            icon = Icons.Rounded.Cameraswitch,
                            label = strings.switchCamera,
                            containerColor = Color.White.copy(alpha = 0.22f),
                            iconColor = Color.White,
                            testTag = "call_switch_camera_button",
                            onClick = onSwitchCamera,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    if (call.isIncoming && !call.isAccepted) {
                        CallControlButton(
                            icon = Icons.Rounded.Call,
                            label = strings.accept,
                            containerColor = FriendEmeraldOnline,
                            iconColor = Color.White,
                            size = 64.dp,
                            testTag = "call_accept_button",
                            onClick = onAccept,
                        )
                    }
                    CallControlButton(
                        icon = Icons.Rounded.CallEnd,
                        label = strings.endCall,
                        containerColor = FriendRoseDanger,
                        iconColor = Color.White,
                        size = 64.dp,
                        testTag = "call_end_button",
                        onClick = { if (call.isIncoming && !call.isAccepted) onReject() else onEnd() },
                    )
                }
            }
        }
    }
}

private class SafeVideoSink(
    private val delegate: SurfaceViewRenderer,
) : VideoSink {
    @Volatile
    var active: Boolean = true

    override fun onFrame(frame: org.webrtc.VideoFrame?) {
        if (!active || frame == null) return
        try {
            delegate.onFrame(frame)
        } catch (e: Throwable) {
            Log.w("WebRtcVideoSurface", "Dropping frame on inactive/released renderer", e)
        }
    }
}

@Composable
private fun WebRtcVideoSurface(
    track: VideoTrack?,
    eglContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean,
    onAttachSink: (VideoTrack, VideoSink) -> Unit,
    onDetachSink: (VideoTrack, VideoSink) -> Unit,
    modifier: Modifier = Modifier,
    onFirstFrameRendered: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val currentTrack by rememberUpdatedState(track)
    val currentOnFirstFrame by rememberUpdatedState(onFirstFrameRendered)
    val renderer = remember(eglContext, isOverlay) {
        SurfaceViewRenderer(context).apply {
            id = if (isOverlay) R.id.webrtc_local_surface else R.id.webrtc_remote_surface
            setZOrderMediaOverlay(isOverlay)
        }
    }
    val safeSink = remember(renderer) { SafeVideoSink(renderer) }
    var isReleased by remember(renderer) { mutableStateOf(false) }
    var isInitialized by remember(renderer) { mutableStateOf(false) }

    DisposableEffect(renderer, eglContext) {
        isReleased = false
        safeSink.active = true
        val events = object : RendererCommon.RendererEvents {
            override fun onFirstFrameRendered() {
                mainHandler.post {
                    if (!isReleased) {
                        currentOnFirstFrame?.invoke()
                    }
                }
            }

            override fun onFrameResolutionChanged(videoWidth: Int, videoHeight: Int, rotation: Int) {
            }
        }
        try {
            renderer.init(eglContext, events)
            isInitialized = true
            // Keep SurfaceView buffer size aligned with the actual layout size to avoid BLASTBufferQueue rejections
            renderer.setEnableHardwareScaler(false)
            renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            renderer.setMirror(mirror)
        } catch (e: Throwable) {
            isInitialized = false
            Log.e("WebRtcVideoSurface", "Failed to initialize SurfaceViewRenderer", e)
        }
        onDispose {
            // Stop delivering frames synchronously before tearing down EGL/SurfaceView
            safeSink.active = false
            isReleased = true
            val latestTrack = currentTrack
            if (latestTrack != null) {
                onDetachSink(latestTrack, safeSink)
            }
            if (isInitialized) {
                try {
                    renderer.clearImage()
                } catch (_: Throwable) {
                }
                try {
                    renderer.release()
                } catch (e: Throwable) {
                    Log.w("WebRtcVideoSurface", "Failed to release SurfaceViewRenderer", e)
                }
                isInitialized = false
            }
        }
    }

    LaunchedEffect(renderer, mirror, isReleased, isInitialized) {
        if (isReleased || !isInitialized) return@LaunchedEffect
        try {
            renderer.setMirror(mirror)
        } catch (_: Throwable) {
        }
    }

    DisposableEffect(renderer, track, isInitialized) {
        if (!isReleased && isInitialized && track != null) {
            safeSink.active = true
            onAttachSink(track, safeSink)
        }
        onDispose {
            if (track != null) {
                onDetachSink(track, safeSink)
            }
            if (!isReleased && isInitialized) {
                try {
                    renderer.clearImage()
                } catch (_: Throwable) {
                }
            }
        }
    }

    AndroidView(
        factory = { renderer },
        modifier = modifier,
    )
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconColor: Color,
    size: Dp = 56.dp,
    testTag: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier
                .size(size)
                .testTag(testTag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = iconColor)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f))
    }
}
