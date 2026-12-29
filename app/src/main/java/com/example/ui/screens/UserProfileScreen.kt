package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.media.resolveImageModel
import com.example.data.model.FriendRequest
import com.example.data.model.PostComment
import com.example.data.model.ReelItem
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.localization.BengaliStrings
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.FriendRoseDanger
import com.example.ui.theme.friendBookBrandBrush

@Composable
fun UserProfileScreen(
    myUserId: String,
    profile: UserProfile,
    isLoadingProfile: Boolean,
    isFriend: Boolean,
    isBlocked: Boolean,
    incomingRequest: FriendRequest?,
    sentRequest: FriendRequest?,
    posts: List<SocialPost>,
    reels: List<ReelItem>,
    stories: List<StoryNote>,
    bookmarkedPostIds: Set<String>,
    activePostComments: List<PostComment>,
    onBack: () -> Unit,
    onSendRequest: (UserProfile) -> Unit,
    onAcceptRequest: (FriendRequest) -> Unit,
    onRejectRequest: (String) -> Unit,
    onCancelRequest: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onBlockUser: (UserProfile) -> Unit,
    onUnblockUser: (String) -> Unit,
    onReportUser: (String, String, String) -> Unit,
    onMessageUser: (UserProfile) -> Unit,
    onCallUser: (UserProfile, String) -> Unit,
    onTogglePostLike: (SocialPost) -> Unit,
    onTogglePostBookmark: (String) -> Unit,
    onDeletePost: (String) -> Unit,
    onOpenPostComments: (String?) -> Unit,
    onAddPostComment: (String, String) -> Unit,
    onDeletePostComment: (String, String) -> Unit,
    onOpenReel: (ReelItem) -> Unit,
    onStoryViewed: (String) -> Unit,
    onDeleteStory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    val strings = LocalStrings.current
    val isBn = strings == BengaliStrings
    val clipboard = LocalClipboardManager.current
    val targetUid = profile.effectiveId
    val isSelf = targetUid == myUserId
    val isLocked = !profile.allowFriendRequests
    val canViewContent = isSelf || isFriend || !isLocked

    var selectedTab by remember(targetUid) { mutableIntStateOf(0) } // 0=Posts, 1=Reels, 2=Stories
    var menuOpen by remember { mutableStateOf(false) }
    var copiedId by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var previewPost by remember { mutableStateOf<SocialPost?>(null) }
    var commentingPost by remember { mutableStateOf<SocialPost?>(null) }
    var selectedStory by remember { mutableStateOf<StoryNote?>(null) }

    val statusText = when {
        isFriend -> strings.tabFriends
        incomingRequest != null -> strings.tabIncoming
        sentRequest != null -> if (isBn) "পাঠানো হয়েছে" else "Requested"
        isLocked -> if (isBn) "লকড" else "Locked"
        else -> if (isBn) "পাবলিক" else "Public"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        // Cover Header + Avatar
        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(188.dp)
                        .background(
                            Brush.linearGradient(
                                colors = if (isLocked && !isFriend && !isSelf) {
                                    listOf(Color(0xFF455A64), Color(0xFF37474F), Color(0xFF263238))
                                } else {
                                    listOf(Color(0xFFFF6E40), Color(0xFFEC2F6E), Color(0xFF8E3BFA))
                                }
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.28f),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("user_profile_back_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = if (isBn) "ফিরে যান" else "Back",
                                    tint = Color.White,
                                )
                            }
                        }

                        if (!isSelf) {
                            Box {
                                Surface(
                                    onClick = { menuOpen = true },
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.28f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("user_profile_menu_button"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreHoriz,
                                            contentDescription = if (isBn) "আরও অপশন" else "More options",
                                            tint = Color.White,
                                        )
                                    }
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(strings.messageBtn) },
                                        leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            onMessageUser(profile)
                                        },
                                    )
                                    if (isFriend) {
                                        DropdownMenuItem(
                                            text = { Text(strings.removeFriend) },
                                            leadingIcon = { Icon(Icons.Rounded.PersonRemove, contentDescription = null) },
                                            onClick = {
                                                menuOpen = false
                                                onRemoveFriend(targetUid)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isBlocked) strings.unblockUser else strings.blockUser,
                                                color = if (isBlocked) MaterialTheme.colorScheme.onSurface else FriendRoseDanger,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Block,
                                                contentDescription = null,
                                                tint = if (isBlocked) MaterialTheme.colorScheme.onSurface else FriendRoseDanger,
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            if (isBlocked) onUnblockUser(targetUid) else onBlockUser(profile)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.reportUser) },
                                        leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            showReportDialog = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Rounded top sheet overlapping bottom of cover
                Surface(
                    shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 150.dp),
                ) {
                    Spacer(Modifier.height(56.dp))
                }

                // Overlapping Avatar
                Box(
                    modifier = Modifier
                        .padding(start = 20.dp, top = 98.dp)
                        .size(106.dp),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .border(3.dp, friendBookBrandBrush(), CircleShape)
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        UserAvatar(
                            name = profile.displayName,
                            photoUrl = profile.avatarUrl,
                            isOnline = profile.isOnline && profile.showOnlineStatus,
                            showOnlineBadge = profile.showOnlineStatus,
                            size = 90.dp,
                        )
                    }
                    if (isLocked) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.background),
                            modifier = Modifier.size(30.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = if (isBn) "লকড প্রোফাইল" else "Locked profile",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                // Privacy badge on top-right of sheet header
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isLocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.Public,
                            contentDescription = null,
                            tint = if (isLocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isLocked) {
                                if (isBn) "লকড প্রোফাইল" else "Locked Profile"
                            } else {
                                if (isBn) "পাবলিক প্রোফাইল" else "Public Profile"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isLocked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        // Identity Info: Name, Username, Unique ID, Bio, Presence
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isLoadingProfile) {
                        Spacer(Modifier.width(10.dp))
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    }
                }

                if (profile.username.isNotBlank()) {
                    Text(
                        text = "@${profile.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Online / Last seen row (respecting privacy flags)
                if (profile.showOnlineStatus && profile.isOnline) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(FriendEmeraldOnline)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.onlineStatus,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = FriendEmeraldOnline,
                        )
                    }
                } else if (profile.showLastSeen && profile.lastSeen != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "${if (isBn) "শেষ সক্রিয়" else "Last seen"}: ${formatRelativeTimestamp(profile.lastSeen)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (profile.uniqueCode.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        onClick = {
                            clipboard.setText(AnnotatedString(profile.uniqueCode))
                            copiedId = true
                        },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.testTag("user_profile_copy_id"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ID: ${profile.uniqueCode}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = if (copiedId) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = if (isBn) "কপি করুন" else "Copy ID",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

                if (profile.bio.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = profile.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Stats Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    UserStatColumn(value = "${posts.size}", label = strings.feedTab)
                    UserStatColumn(value = "${reels.size}", label = strings.reelsTitle)
                    UserStatColumn(value = statusText, label = if (isBn) "অবস্থা" else "Status")
                }

                Spacer(Modifier.height(16.dp))

                // Relationship Action Buttons
                if (!isSelf) {
                    when {
                        isBlocked -> {
                            OutlinedButton(
                                onClick = { onUnblockUser(targetUid) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("user_profile_unblock_button"),
                            ) {
                                Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.unblockUser, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        isFriend -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { onMessageUser(profile) },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .height(48.dp)
                                        .testTag("user_profile_message_button"),
                                ) {
                                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.messageBtn, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = { onCallUser(profile, "audio") },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(0.6f)
                                        .height(48.dp)
                                        .testTag("user_profile_audio_call_button"),
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = strings.voiceCall, modifier = Modifier.size(20.dp))
                                }
                                FilledTonalButton(
                                    onClick = { onCallUser(profile, "video") },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(0.6f)
                                        .height(48.dp)
                                        .testTag("user_profile_video_call_button"),
                                ) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = strings.videoCall, modifier = Modifier.size(20.dp))
                                }
                            }
                        }

                        incomingRequest != null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { onAcceptRequest(incomingRequest) },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("user_profile_accept_button"),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.accept, fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(
                                    onClick = { onRejectRequest(incomingRequest.id) },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = FriendRoseDanger),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("user_profile_reject_button"),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.reject, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        sentRequest != null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = {},
                                    enabled = false,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("user_profile_request_sent_badge"),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isBn) "রিকোয়েস্ট পাঠানো হয়েছে" else "Request Sent",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onCancelRequest(sentRequest.id) },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("user_profile_cancel_request_button"),
                                ) {
                                    Text(strings.cancel, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        else -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { onSendRequest(profile) },
                                    enabled = !isLocked,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("user_profile_add_friend_button"),
                                ) {
                                    Icon(
                                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isLocked) {
                                            if (isBn) "রিকোয়েস্ট বন্ধ" else "Requests Off"
                                        } else {
                                            strings.addFriend
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onMessageUser(profile) },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("user_profile_message_nonfriend_button"),
                                ) {
                                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.messageBtn, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Content Section: Locked Notice OR Posts / Reels / Stories Tabs
        if (!canViewContent) {
            item {
                Spacer(Modifier.height(24.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("user_profile_locked_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (isBn) "এই প্রোফাইলটি লক করা আছে" else "This Profile Is Locked",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isBn) {
                                "শুধুমাত্র বন্ধুরা এই প্রোফাইলের পোস্ট, রিলস ও স্টোরি দেখতে পারবেন।"
                            } else {
                                "Only friends can view this user's posts, reels, and stories."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            item {
                Spacer(Modifier.height(20.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        "${strings.feedTab} (${posts.size})",
                        "${strings.reelsTitle} (${reels.size})",
                        "${strings.storiesTitle} (${stories.size})",
                    ).forEachIndexed { idx, label ->
                        val selected = selectedTab == idx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedTab = idx }
                                .padding(top = 10.dp)
                                .testTag("user_profile_tab_$idx"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .background(
                                        if (selected) friendBookBrandBrush()
                                        else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                                    )
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(12.dp))
            }

            when (selectedTab) {
                0 -> {
                    if (posts.isEmpty()) {
                        item {
                            EmptyProfileTabNotice(
                                text = if (isBn) "এখনো কোনো পোস্ট করা হয়নি।" else "No posts yet.",
                            )
                        }
                    } else {
                        val rows = posts.chunked(3)
                        items(rows.size, key = { "user_post_row_$it" }) { rowIdx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rows[rowIdx].forEach { post ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(socialGradientFor(post.styleKey))
                                            .clickable { previewPost = post },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (post.hasImage) {
                                            AsyncImage(
                                                model = resolveImageModel(post.mediaUrl),
                                                contentDescription = post.content,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Text(
                                                text = post.content,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                textAlign = TextAlign.Center,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(10.dp),
                                            )
                                        }
                                        if (post.hasVideo) {
                                            Icon(
                                                imageVector = Icons.Rounded.Videocam,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(18.dp),
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rows[rowIdx].size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (reels.isEmpty()) {
                        item {
                            EmptyProfileTabNotice(
                                text = if (isBn) "এখনো কোনো রিলস আপলোড করা হয়নি।" else "No reels yet.",
                            )
                        }
                    } else {
                        val rows = reels.chunked(2)
                        items(rows.size, key = { "user_reel_row_$it" }) { rowIdx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rows[rowIdx].forEach { reel ->
                                    ReelGridCard(
                                        reel = reel,
                                        onClick = { onOpenReel(reel) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(230.dp),
                                    )
                                }
                                if (rows[rowIdx].size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (stories.isEmpty()) {
                        item {
                            EmptyProfileTabNotice(
                                text = if (isBn) "বর্তমানে কোনো স্টোরি নেই।" else "No active stories.",
                            )
                        }
                    } else {
                        val rows = stories.chunked(2)
                        items(rows.size, key = { "user_story_row_$it" }) { rowIdx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rows[rowIdx].forEach { story ->
                                    Surface(
                                        onClick = {
                                            selectedStory = story
                                            onStoryViewed(story.id)
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        color = Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(170.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(socialGradientFor(story.styleKey))
                                                .padding(14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = story.text,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                textAlign = TextAlign.Center,
                                                maxLines = 5,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                if (rows[rowIdx].size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewPost?.let { post ->
        val freshPost = posts.firstOrNull { it.id == post.id } ?: post
        AlertDialog(
            onDismissRequest = { previewPost = null },
            confirmButton = {
                TextButton(onClick = { previewPost = null }) { Text(strings.cancel) }
            },
            text = {
                SocialPostCard(
                    post = freshPost,
                    myUserId = myUserId,
                    isBookmarked = freshPost.id in bookmarkedPostIds,
                    onToggleBookmark = { onTogglePostBookmark(freshPost.id) },
                    onToggleLike = { onTogglePostLike(freshPost) },
                    onOpenComments = {
                        previewPost = null
                        commentingPost = freshPost
                        onOpenPostComments(freshPost.id)
                    },
                    onMessageAuthor = {
                        previewPost = null
                        onMessageUser(profile)
                    },
                    onDelete = {
                        onDeletePost(freshPost.id)
                        previewPost = null
                    },
                )
            },
        )
    }

    commentingPost?.let { post ->
        CommentsBottomSheet(
            post = post,
            comments = activePostComments,
            myUserId = myUserId,
            onDismiss = {
                commentingPost = null
                onOpenPostComments(null)
            },
            onAddComment = { text -> onAddPostComment(post.id, text) },
            onDeleteComment = { commentId -> onDeletePostComment(post.id, commentId) },
        )
    }

    selectedStory?.let { story ->
        StoryViewerOverlay(
            story = story,
            myUserId = myUserId,
            onClose = { selectedStory = null },
            onReply = {
                selectedStory = null
                onMessageUser(profile)
            },
            onDelete = {
                onDeleteStory(story.id)
                selectedStory = null
            },
        )
    }

    if (showReportDialog) {
        var reason by remember { mutableStateOf("") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("${strings.reportUser}: ${profile.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(strings.reportReason) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text(strings.reportDetails) },
                        minLines = 2,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text(strings.cancel) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReportUser(targetUid, reason, details)
                        showReportDialog = false
                    },
                    enabled = reason.isNotBlank(),
                ) {
                    Text(strings.submitReport)
                }
            },
        )
    }
}

@Composable
private fun UserStatColumn(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 19.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyProfileTabNotice(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
