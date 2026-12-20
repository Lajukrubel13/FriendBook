package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.config.SupabaseConfig
import com.example.ui.components.UserAvatar
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.FriendRoseDanger
import com.example.ui.viewmodel.ActiveCallUiState

@Composable
fun CallOverlayScreen(
    call: ActiveCallUiState,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
) {
    BackHandler { onEnd() }

    val strings = LocalStrings.current
    val context = LocalContext.current
    val isVideo = call.record.callType == "video"

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
    }

    val mm = "%02d".format(call.durationSeconds / 60)
    val ss = "%02d".format(call.durationSeconds % 60)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A2463), Color(0xFF1565FF), Color(0xFF0B132B))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = if (isVideo) strings.videoCall else strings.voiceCall,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(20.dp))
                UserAvatar(
                    name = call.peer.displayName,
                    photoUrl = call.peer.avatarUrl,
                    size = 112.dp,
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = call.peer.displayName,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when {
                        call.isAccepted -> "${strings.callAccepted} • $mm:$ss"
                        call.isIncoming -> strings.incomingCall
                        else -> strings.calling
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                )

                Spacer(Modifier.height(20.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = buildString {
                                append(strings.callSignalingNotice)
                                append("\nICE: Google STUN")
                                if (SupabaseConfig.isTurnConfigured) append(" + Custom TURN") else append(" (TURN not configured)")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Start,
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallControlButton(
                        icon = if (call.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (call.isMuted) strings.unmute else strings.mute,
                        containerColor = if (call.isMuted) Color.White else Color.White.copy(alpha = 0.2f),
                        iconColor = if (call.isMuted) Color(0xFF0A2463) else Color.White,
                        onClick = onToggleMute,
                    )
                    if (isVideo) {
                        CallControlButton(
                            icon = if (call.isCameraOn) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = if (call.isCameraOn) strings.cameraOn else strings.cameraOff,
                            containerColor = if (!call.isCameraOn) Color.White else Color.White.copy(alpha = 0.2f),
                            iconColor = if (!call.isCameraOn) Color(0xFF0A2463) else Color.White,
                            onClick = onToggleCamera,
                        )
                        CallControlButton(
                            icon = Icons.Rounded.Cameraswitch,
                            label = strings.switchCamera,
                            containerColor = Color.White.copy(alpha = 0.2f),
                            iconColor = Color.White,
                            onClick = onSwitchCamera,
                        )
                    }
                }
                Spacer(Modifier.height(26.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    if (call.isIncoming && !call.isAccepted) {
                        CallControlButton(
                            icon = Icons.Rounded.Call,
                            label = strings.accept,
                            containerColor = FriendEmeraldOnline,
                            iconColor = Color.White,
                            size = 64.dp,
                            onClick = onAccept,
                        )
                    }
                    CallControlButton(
                        icon = Icons.Rounded.CallEnd,
                        label = strings.endCall,
                        containerColor = FriendRoseDanger,
                        iconColor = Color.White,
                        size = 64.dp,
                        onClick = { if (call.isIncoming && !call.isAccepted) onReject() else onEnd() },
                    )
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconColor: Color,
    size: androidx.compose.ui.unit.Dp = 56.dp,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier.size(size),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = iconColor)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.88f))
    }
}
