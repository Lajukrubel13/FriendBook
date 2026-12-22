package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Conversation
import com.example.data.model.PostComment
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FriendBookLogoMark
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendAmberWarning
import com.example.ui.theme.FriendEmeraldOnline

@Composable
fun HomeScreen(
    myUserId: String,
    currentProfile: UserProfile?,
    friends: List<UserProfile>,
    conversations: List<Conversation>,
    posts: List<SocialPost>,
    stories: List<StoryNote>,
    activePostComments: List<PostComment>,
    unreadNotificationCount: Int,
    isRealtimeConnected: Boolean,
    onSearchClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onFriendClick: (UserProfile) -> Unit,
    onConversationClick: (Conversation) -> Unit,
    onCreatePost: (String, String?, String) -> Unit,
    onDeletePost: (String) -> Unit,
    onTogglePostLike: (SocialPost) -> Unit,
    onOpenComments: (String?) -> Unit,
    onAddComment: (String, String) -> Unit,
    onDeleteComment: (String, String) -> Unit,
    onMessageUserId: (String) -> Unit,
    onCreateStory: (String, String) -> Unit,
    onStoryViewed: (String) -> Unit,
    onDeleteStory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val onlineFriends = friends.filter { it.isOnline && it.showOnlineStatus }
    var homeSection by remember { mutableIntStateOf(0) } // 0 = Feed, 1 = Chats
    var showCreatePost by remember { mutableStateOf(false) }
    var showCreateStory by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<StoryNote?>(null) }
    var commentingPost by remember { mutableStateOf<SocialPost?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FriendBookLogoMark(size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FriendBook",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isRealtimeConnected) FriendEmeraldOnline else FriendAmberWarning),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isRealtimeConnected) strings.liveConnected else strings.reconnecting,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onNotificationsClick,
                    modifier = Modifier.testTag("home_notifications_button"),
                ) {
                    BadgedBox(badge = {
                        if (unreadNotificationCount > 0) {
                            Badge { Text(unreadNotificationCount.coerceAtMost(99).toString()) }
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = strings.navNotifications,
                        )
                    }
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("home_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = strings.settings,
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .clip(CircleShape)
                        .clickable { onProfileClick() }
                        .testTag("home_profile_avatar"),
                ) {
                    UserAvatar(
                        name = currentProfile?.displayName ?: "Me",
                        photoUrl = currentProfile?.avatarUrl,
                        isOnline = true,
                        showOnlineBadge = true,
                        size = 40.dp,
                    )
                }
            }
        }

        // Rounded Search Bar
        item {
            Surface(
                onClick = onSearchClick,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(50.dp)
                    .testTag("home_search_bar"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = strings.searchPlaceholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Online Friends Section
        item {
            Spacer(Modifier.height(16.dp))
            Text(
                text = strings.onlineFriends,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(10.dp))
            if (onlineFriends.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = strings.noOnlineFriends,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(onlineFriends, key = { it.id }) { friend ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onFriendClick(friend) }
                                .padding(vertical = 4.dp),
                        ) {
                            UserAvatar(
                                name = friend.displayName,
                                photoUrl = friend.avatarUrl,
                                isOnline = true,
                                showOnlineBadge = true,
                                size = 54.dp,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = friend.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Stories Row (24-hour status notes)
        item {
            Spacer(Modifier.height(14.dp))
            StoriesRow(
                myProfile = currentProfile,
                myUserId = myUserId,
                stories = stories,
                onAddStoryClick = { showCreateStory = true },
                onStoryClick = { story ->
                    activeStory = story
                    onStoryViewed(story.id)
                },
            )
        }

        // Feed / Chats Segmented Switcher
        item {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = homeSection == 0,
                    onClick = { homeSection = 0 },
                    label = { Text("${strings.feedTab} (${posts.size})") },
                    modifier = Modifier.testTag("home_feed_chip"),
                )
                FilterChip(
                    selected = homeSection == 1,
                    onClick = { homeSection = 1 },
                    label = { Text("${strings.chatsTab} (${conversations.size})") },
                    modifier = Modifier.testTag("home_chats_chip"),
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        if (homeSection == 0) {
            item {
                CreatePostCard(
                    myProfile = currentProfile,
                    onClick = { showCreatePost = true },
                )
                Spacer(Modifier.height(8.dp))
            }

            if (posts.isEmpty()) {
                item {
                    EmptyStateView(
                        illustrationRes = R.drawable.img_empty_messages,
                        title = strings.noPostsTitle,
                        subtitle = strings.noPostsSubtitle,
                        actionLabel = strings.createPost,
                        onAction = { showCreatePost = true },
                    )
                }
            } else {
                items(posts, key = { it.id }) { post ->
                    SocialPostCard(
                        post = post,
                        myUserId = myUserId,
                        onToggleLike = { onTogglePostLike(post) },
                        onOpenComments = {
                            commentingPost = post
                            onOpenComments(post.id)
                        },
                        onMessageAuthor = { onMessageUserId(post.authorId) },
                        onDelete = { onDeletePost(post.id) },
                    )
                }
            }
        } else {
            // Recent Conversations
            item {
                Text(
                    text = strings.recentConversations,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            if (conversations.isEmpty()) {
                item {
                    EmptyStateView(
                        illustrationRes = R.drawable.img_empty_messages,
                        title = strings.noConversationsTitle,
                        subtitle = strings.noConversationsSubtitle,
                        actionLabel = strings.tabDiscover,
                        onAction = onSearchClick,
                    )
                }
            } else {
                items(conversations, key = { it.id }) { conv ->
                    ConversationListRow(
                        conversation = conv,
                        onClick = { onConversationClick(conv) },
                    )
                }
            }
        }
    }

    if (showCreatePost) {
        CreatePostDialog(
            onDismiss = { showCreatePost = false },
            onSubmit = onCreatePost,
        )
    }

    if (showCreateStory) {
        CreateStoryDialog(
            onDismiss = { showCreateStory = false },
            onSubmit = onCreateStory,
        )
    }

    activeStory?.let { story ->
        StoryViewerOverlay(
            story = story,
            myUserId = myUserId,
            onClose = { activeStory = null },
            onReply = { onMessageUserId(story.authorId) },
            onDelete = { onDeleteStory(story.id) },
        )
    }

    commentingPost?.let { post ->
        CommentsBottomSheet(
            post = post,
            comments = activePostComments,
            myUserId = myUserId,
            onDismiss = {
                commentingPost = null
                onOpenComments(null)
            },
            onAddComment = { text -> onAddComment(post.id, text) },
            onDeleteComment = { commentId -> onDeleteComment(post.id, commentId) },
        )
    }
}

@Composable
fun ConversationListRow(
    conversation: Conversation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("conversation_row_${conversation.id}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (conversation.isGroup && conversation.photoUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                UserAvatar(
                    name = conversation.displayTitle(),
                    photoUrl = if (conversation.isGroup) conversation.photoUrl else conversation.peerProfile?.avatarUrl,
                    isOnline = !conversation.isGroup && (conversation.peerProfile?.isOnline == true),
                    showOnlineBadge = !conversation.isGroup,
                    size = 52.dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = conversation.displayTitle(strings.newGroup),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (conversation.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatRelativeTimestamp(conversation.lastMessageAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (conversation.unreadCount > 0)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = conversation.lastMessageText?.ifBlank { "..." } ?: "...",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (conversation.unreadCount > 0)
                            MaterialTheme.colorScheme.onSurface
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (conversation.unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
    }
}
