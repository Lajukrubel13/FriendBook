package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.UserProfile
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendBluePrimary
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.FriendRoseDanger

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    conversation: Conversation,
    myUserId: String,
    messages: List<ChatMessage>,
    friends: List<UserProfile>,
    groupMembers: List<ConversationMember>,
    isPeerTyping: Boolean,
    isRecordingVoice: Boolean,
    onBack: () -> Unit,
    onLoadMembers: () -> Unit,
    onSendText: (String, String?) -> Unit,
    onSendAttachment: (Uri, String) -> Unit,
    onToggleVoiceRecord: () -> Unit,
    onEditMessage: (ChatMessage, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onStartCall: (UserProfile, String) -> Unit,
    onAddGroupMember: (String) -> Unit,
    onRemoveGroupMember: (String) -> Unit,
    onLeaveGroup: () -> Unit,
) {
    BackHandler { onBack() }

    val strings = LocalStrings.current
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var composerText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showGroupInfo by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onSendAttachment(uri, "image") }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onSendAttachment(uri, "video") }

    val documentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onSendAttachment(uri, "document") }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleVoiceRecord()
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        // Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                UserAvatar(
                    name = conversation.displayTitle(),
                    photoUrl = if (conversation.isGroup) conversation.photoUrl else conversation.peerProfile?.avatarUrl,
                    isOnline = !conversation.isGroup && conversation.peerProfile?.isOnline == true,
                    showOnlineBadge = !conversation.isGroup,
                    size = 42.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = conversation.displayTitle(strings.newGroup),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            isPeerTyping -> strings.typing
                            conversation.isGroup -> "${conversation.memberCount} ${strings.members}"
                            conversation.peerProfile?.isOnline == true -> strings.onlineStatus
                            else -> strings.offlineStatus
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPeerTyping || (!conversation.isGroup && conversation.peerProfile?.isOnline == true))
                            FriendEmeraldOnline
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!conversation.isGroup && conversation.peerProfile != null) {
                    IconButton(
                        onClick = { onStartCall(conversation.peerProfile, "audio") },
                        modifier = Modifier.testTag("chat_voice_call_button"),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = strings.voiceCall, tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = { onStartCall(conversation.peerProfile, "video") },
                        modifier = Modifier.testTag("chat_video_call_button"),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = strings.videoCall, tint = MaterialTheme.colorScheme.primary)
                    }
                } else if (conversation.isGroup) {
                    IconButton(
                        onClick = {
                            onLoadMembers()
                            showGroupInfo = true
                        },
                        modifier = Modifier.testTag("chat_group_info_button"),
                    ) {
                        Icon(Icons.Rounded.Group, contentDescription = strings.groupInfo, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == myUserId
                val isDeleted = msg.deleted || msg.deletedAt != null
                val replyTarget = msg.replyToId?.let { rid -> messages.firstOrNull { it.id == rid } }
                var menuOpen by remember { mutableStateOf(false) }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
                        Surface(
                            color = if (isMine) FriendBluePrimary else MaterialTheme.colorScheme.surface,
                            contentColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface,
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMine) 18.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 18.dp,
                            ),
                            shadowElevation = if (isMine) 0.dp else 1.dp,
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { if (!isDeleted) menuOpen = true },
                                ),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                if (replyTarget != null && !isDeleted) {
                                    Surface(
                                        color = if (isMine) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    ) {
                                        Text(
                                            text = replyTarget.content.ifBlank { replyTarget.messageType },
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                if (isDeleted) {
                                    Text(
                                        text = strings.messageDeleted,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                        color = if (isMine) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    if (msg.messageType in listOf("image", "video", "audio", "document")) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(bottom = 4.dp),
                                        ) {
                                            Icon(
                                                imageVector = when (msg.messageType) {
                                                    "image" -> Icons.Rounded.Image
                                                    "video" -> Icons.Rounded.Videocam
                                                    "audio" -> Icons.Rounded.GraphicEq
                                                    else -> Icons.Rounded.Description
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = msg.content.ifBlank { msg.messageType.replaceFirstChar { it.uppercase() } },
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = msg.content,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (msg.editedAt != null && !isDeleted) {
                                        Text(
                                            text = strings.editedLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMine) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = formatRelativeTimestamp(msg.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMine) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (isMine && !isDeleted) {
                                        Icon(
                                            imageVector = if (msg.status == "sent") Icons.Rounded.Done else Icons.Rounded.DoneAll,
                                            contentDescription = msg.status,
                                            tint = if (msg.status == "seen") Color(0xFF93E5FF) else Color.White.copy(alpha = 0.8f),
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (msg.reactions.isNotEmpty() && !isDeleted) {
                            val grouped = msg.reactions.values.groupingBy { it }.eachCount()
                            Row(
                                modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                grouped.forEach { (emoji, count) ->
                                    val iReacted = msg.reactions[myUserId] == emoji
                                    Surface(
                                        onClick = { onToggleReaction(msg, emoji) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (iReacted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                        shadowElevation = 1.dp,
                                    ) {
                                        Text(
                                            text = if (count > 1) "$emoji $count" else emoji,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }

                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf("❤️", "👍", "😂", "😮", "😢", "🙏").forEach { emoji ->
                                    Surface(
                                        onClick = {
                                            menuOpen = false
                                            onToggleReaction(msg, emoji)
                                        },
                                        shape = CircleShape,
                                        color = if (msg.reactions[myUserId] == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    ) {
                                        Text(
                                            text = emoji,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                            DropdownMenuItem(
                                text = { Text(strings.reply) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    editingMessage = null
                                    replyingTo = msg
                                },
                            )
                            if (isMine && msg.messageType == "text") {
                                DropdownMenuItem(
                                    text = { Text(strings.edit) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        replyingTo = null
                                        editingMessage = msg
                                        composerText = msg.content
                                    },
                                )
                            }
                            if (isMine) {
                                DropdownMenuItem(
                                    text = { Text(strings.delete, color = FriendRoseDanger) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = FriendRoseDanger) },
                                    onClick = {
                                        menuOpen = false
                                        onDeleteMessage(msg.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Reply / Edit Banner
        if (replyingTo != null || editingMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (editingMessage != null)
                            "${strings.edit}: ${editingMessage?.content.orEmpty()}"
                        else
                            "${strings.reply}: ${replyingTo?.content.orEmpty()}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        replyingTo = null
                        editingMessage = null
                        composerText = ""
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                    }
                }
            }
        }

        // Message Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { showAttachSheet = true },
                    modifier = Modifier.testTag("chat_attach_button"),
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = "Attach", tint = MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(
                    value = composerText,
                    onValueChange = {
                        composerText = it
                        onTypingChanged(it.isNotBlank())
                    },
                    placeholder = { Text(strings.typeMessage) },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input"),
                )
                Spacer(Modifier.width(6.dp))
                if (composerText.isBlank() && editingMessage == null) {
                    Surface(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            if (hasMic) onToggleVoiceRecord()
                            else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = CircleShape,
                        color = if (isRecordingVoice) FriendRoseDanger else MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp).testTag("chat_voice_record_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isRecordingVoice) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isRecordingVoice) strings.stopRecording else strings.recordVoice,
                                tint = if (isRecordingVoice) Color.White else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = {
                            val edit = editingMessage
                            if (edit != null) {
                                onEditMessage(edit, composerText)
                                editingMessage = null
                            } else {
                                onSendText(composerText, replyingTo?.id)
                                replyingTo = null
                            }
                            composerText = ""
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp).testTag("chat_send_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = strings.send,
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachSheet = false }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AttachOption(Icons.Rounded.Image, strings.attachPhoto) {
                    showAttachSheet = false
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                AttachOption(Icons.Rounded.Videocam, strings.attachVideo) {
                    showAttachSheet = false
                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                }
                AttachOption(Icons.Rounded.Description, strings.attachDocument) {
                    showAttachSheet = false
                    documentPicker.launch(arrayOf("*/*"))
                }
            }
        }
    }

    if (showGroupInfo) {
        val myRole = groupMembers.firstOrNull { it.userId == myUserId }?.role ?: "member"
        val nonMemberFriends = friends.filter { f -> groupMembers.none { it.userId == f.id } }
        AlertDialog(
            onDismissRequest = { showGroupInfo = false },
            title = { Text(conversation.displayTitle(strings.groupInfo)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${strings.members} (${groupMembers.size})", style = MaterialTheme.typography.titleSmall)
                    LazyColumn(modifier = Modifier.height(180.dp)) {
                        items(groupMembers, key = { it.id }) { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                UserAvatar(
                                    name = m.profile?.displayName ?: "Member",
                                    photoUrl = m.profile?.avatarUrl,
                                    size = 36.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.profile?.displayName ?: "User", style = MaterialTheme.typography.bodyMedium)
                                    if (m.role == "admin") {
                                        Text(
                                            strings.adminBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                if (myRole == "admin" && m.userId != myUserId) {
                                    TextButton(onClick = { onRemoveGroupMember(m.userId) }) {
                                        Text(strings.removeMember, color = FriendRoseDanger)
                                    }
                                }
                            }
                        }
                    }
                    if (myRole == "admin" && nonMemberFriends.isNotEmpty()) {
                        Text(strings.addMember, style = MaterialTheme.typography.titleSmall)
                        nonMemberFriends.take(3).forEach { f ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(f.displayName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                IconButton(onClick = { onAddGroupMember(f.id) }) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = strings.addMember)
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showGroupInfo = false
                    onLeaveGroup()
                }) {
                    Text(strings.leaveGroup, color = FriendRoseDanger)
                }
            },
            confirmButton = {
                TextButton(onClick = { showGroupInfo = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun AttachOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(58.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
