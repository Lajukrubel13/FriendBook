package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Conversation
import com.example.data.model.PostComment
import com.example.data.model.ReelItem
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendAmberWarning
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.friendBookBrandBrush
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    myUserId: String,
    currentProfile: UserProfile?,
    friends: List<UserProfile>,
    suggestedUsers: List<UserProfile>,
    conversations: List<Conversation>,
    posts: List<SocialPost>,
    reels: List<ReelItem>,
    stories: List<StoryNote>,
    bookmarkedPostIds: Set<String>,
    activePostComments: List<PostComment>,
    unreadNotificationCount: Int,
    unreadChatsCount: Int,
    isRealtimeConnected: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSearchClick: () -> Unit,
    onHashtagClick: (String) -> Unit,
    onMessagesClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onFriendClick: (UserProfile) -> Unit,
    onSendFriendRequest: (UserProfile) -> Unit,
    onConversationClick: (Conversation) -> Unit,
    onCreatePost: (String, String?, String, String?, String, String?, Uri?) -> Unit,
    onDeletePost: (String) -> Unit,
    onTogglePostLike: (SocialPost) -> Unit,
    onTogglePostBookmark: (String) -> Unit,
    onOpenComments: (String?) -> Unit,
    onAddComment: (String, String) -> Unit,
    onDeleteComment: (String, String) -> Unit,
    onMessageUserId: (String) -> Unit,
    onCreateStory: (String, String) -> Unit,
    onStoryViewed: (String) -> Unit,
    onDeleteStory: (String) -> Unit,
    onCreateReelClick: () -> Unit,
    onOpenReelsViewer: (Int) -> Unit,
    onExploreClick: () -> Unit,
    isLoadingMoreReels: Boolean = false,
    onLoadMoreReels: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val onlineFriends = friends.filter { it.isOnline && it.showOnlineStatus }
    val videoPosts = remember(posts) { posts.filter { it.hasVideo } }
    val newPeople = remember(suggestedUsers, friends) {
        suggestedUsers.filter { u -> friends.none { it.effectiveId == u.effectiveId } }.take(12)
    }

    var homeSection by remember { mutableIntStateOf(0) } // 0=Feed, 1=Reels, 2=Videos, 3=Online, 4=Chats
    var showCreatePost by remember { mutableStateOf(false) }
    var createPostInitialMediaType by remember { mutableStateOf("none") }
    var showCreateStory by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<StoryNote?>(null) }
    var commentingPost by remember { mutableStateOf<SocialPost?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(homeSection) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(listState, homeSection) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (homeSection in 0..2 && total > 3 && lastVisible >= total - 3) {
                    onLoadMoreReels()
                }
            }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            state = listState,
            userScrollEnabled = true,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_feed_list"),
            contentPadding = PaddingValues(bottom = 104.dp),
        ) {
            // Editorial Brand Header (wordmark + spark + live dot + Search + Bell + Send)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "FriendBook",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isRealtimeConnected) FriendEmeraldOnline else FriendAmberWarning),
                        )
                    }

                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier.testTag("home_search_bar"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = strings.searchPlaceholder,
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    IconButton(
                        onClick = onNotificationsClick,
                        modifier = Modifier.testTag("home_notifications_button"),
                    ) {
                        BadgedBox(badge = {
                            if (unreadNotificationCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ) { Text(unreadNotificationCount.coerceAtMost(99).toString()) }
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = strings.navNotifications,
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }

                    IconButton(
                        onClick = onMessagesClick,
                        modifier = Modifier.testTag("home_messages_button"),
                    ) {
                        BadgedBox(badge = {
                            if (unreadChatsCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ) { Text(unreadChatsCount.coerceAtMost(99).toString()) }
                            }
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = strings.navChats,
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }

            // Circular Gradient-Ring Stories Strip
            item {
                Spacer(Modifier.height(4.dp))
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
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(10.dp))
            }

            // Scrollable Feed Pill Switcher: All Feed | Reels | Videos | Online | Chats
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        HomeSectionPill(
                            label = "${strings.feedTab} (${posts.size})",
                            selected = homeSection == 0,
                            onClick = { homeSection = 0 },
                            testTag = "home_feed_chip",
                        )
                    }
                    item {
                        HomeSectionPill(
                            label = "${strings.reelsTitle} (${reels.size})",
                            selected = homeSection == 1,
                            onClick = { homeSection = 1 },
                            testTag = "home_reels_chip",
                        )
                    }
                    item {
                        HomeSectionPill(
                            label = "${strings.videosTab} (${videoPosts.size + reels.count { it.hasPlayableVideo }})",
                            selected = homeSection == 2,
                            onClick = { homeSection = 2 },
                            testTag = "home_videos_chip",
                        )
                    }
                    item {
                        HomeSectionPill(
                            label = "${strings.onlineFriends} (${onlineFriends.size})",
                            selected = homeSection == 3,
                            onClick = { homeSection = 3 },
                            testTag = "home_online_chip",
                        )
                    }
                    item {
                        HomeSectionPill(
                            label = "${strings.chatsTab} (${conversations.size})",
                            selected = homeSection == 4,
                            onClick = { homeSection = 4 },
                            testTag = "home_chats_chip",
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            when (homeSection) {
                // 0: AUTO-UPDATING UNIFIED NEWSFEED (like Facebook / Instagram)
                0 -> {
                    item(key = "home_composer") {
                        CreatePostCard(
                            myProfile = currentProfile,
                            onClick = {
                                createPostInitialMediaType = "none"
                                showCreatePost = true
                            },
                            onReelClick = onCreateReelClick,
                            onPhotoClick = {
                                createPostInitialMediaType = "image"
                                showCreatePost = true
                            },
                            onVideoClick = {
                                createPostInitialMediaType = "video"
                                showCreatePost = true
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    // Inline Reels & Short Videos carousel
                    item(key = "home_reels_shelf") {
                        HorizontalReelsShelf(
                            reels = reels,
                            onCreateReelClick = onCreateReelClick,
                            onReelClick = { idx -> onOpenReelsViewer(idx) },
                            onSeeAllClick = { homeSection = 1 },
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    if (posts.isEmpty()) {
                        item(key = "home_empty_posts") {
                            EmptyStateView(
                                illustrationRes = R.drawable.img_empty_messages,
                                title = strings.noPostsTitle,
                                subtitle = strings.noPostsSubtitle,
                                actionLabel = strings.createPost,
                                onAction = { showCreatePost = true },
                            )
                        }
                    } else {
                        posts.forEachIndexed { index, post ->
                            item(key = "post_${post.id}") {
                                SocialPostCard(
                                    post = post,
                                    myUserId = myUserId,
                                    isBookmarked = post.id in bookmarkedPostIds,
                                    onToggleBookmark = { onTogglePostBookmark(post.id) },
                                    onHashtagClick = onHashtagClick,
                                    onToggleLike = { onTogglePostLike(post) },
                                    onOpenComments = {
                                        commentingPost = post
                                        onOpenComments(post.id)
                                    },
                                    onMessageAuthor = { onMessageUserId(post.authorId) },
                                    onDelete = { onDeletePost(post.id) },
                                )
                            }

                            // Interleave Suggested People card rail after 2nd post (like Facebook/Instagram)
                            if (index == 1 && newPeople.isNotEmpty()) {
                                item(key = "home_suggested_people") {
                                    SuggestedPeopleCarousel(
                                        users = newPeople,
                                        onAddFriend = onSendFriendRequest,
                                        onSeeAll = onExploreClick,
                                    )
                                }
                            }
                        }

                        // If fewer than 2 posts exist, show Suggested People right below
                        if (posts.size < 2 && newPeople.isNotEmpty()) {
                            item(key = "home_suggested_people_tail") {
                                SuggestedPeopleCarousel(
                                    users = newPeople,
                                    onAddFriend = onSendFriendRequest,
                                    onSeeAll = onExploreClick,
                                )
                            }
                        }
                    }
                }

                // 1: REELS TAB (2-column grid + launch full vertical swipe viewer)
                1 -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = strings.reelsForYou,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = onCreateReelClick,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("home_create_reel_button"),
                            ) {
                                Text(strings.createReel, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    if (reels.isEmpty()) {
                        item {
                            EmptyStateView(
                                illustrationRes = R.drawable.img_empty_messages,
                                title = strings.noReelsTitle,
                                subtitle = strings.noReelsSubtitle,
                                actionLabel = strings.createReel,
                                onAction = onCreateReelClick,
                            )
                        }
                    } else {
                        val rows = reels.chunked(2)
                        items(rows.size, key = { "reel_row_$it" }) { rowIndex ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rows[rowIndex].forEachIndexed { colIndex, reel ->
                                    val globalIdx = rowIndex * 2 + colIndex
                                    ReelGridCard(
                                        reel = reel,
                                        onClick = { onOpenReelsViewer(globalIdx) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(250.dp),
                                    )
                                }
                                if (rows[rowIndex].size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 2: VIDEOS TAB (all video posts + reels with playable video)
                2 -> {
                    val playableReels = reels.filter { it.hasPlayableVideo }
                    if (videoPosts.isEmpty() && playableReels.isEmpty()) {
                        item {
                            EmptyStateView(
                                illustrationRes = R.drawable.img_empty_messages,
                                title = strings.noVideosTitle,
                                subtitle = strings.noVideosSubtitle,
                                actionLabel = strings.createReel,
                                onAction = onCreateReelClick,
                            )
                        }
                    } else {
                        if (playableReels.isNotEmpty()) {
                            item {
                                HorizontalReelsShelf(
                                    reels = playableReels,
                                    onCreateReelClick = onCreateReelClick,
                                    onReelClick = { idx ->
                                        val target = playableReels[idx]
                                        val fullIdx = reels.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
                                        onOpenReelsViewer(fullIdx)
                                    },
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        items(videoPosts, key = { "vid_${it.id}" }) { post ->
                            SocialPostCard(
                                post = post,
                                myUserId = myUserId,
                                isBookmarked = post.id in bookmarkedPostIds,
                                onToggleBookmark = { onTogglePostBookmark(post.id) },
                                onHashtagClick = onHashtagClick,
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
                }

                // 3: ONLINE FRIENDS
                3 -> {
                    if (onlineFriends.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = strings.noOnlineFriends,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        }
                    } else {
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(onlineFriends, key = { it.id }) { friend ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(72.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onFriendClick(friend) }
                                            .padding(vertical = 6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(62.dp)
                                                .clip(CircleShape)
                                                .border(2.5.dp, friendBookBrandBrush(), CircleShape)
                                                .padding(3.dp),
                                        ) {
                                            UserAvatar(
                                                name = friend.displayName,
                                                photoUrl = friend.avatarUrl,
                                                isOnline = true,
                                                showOnlineBadge = true,
                                                size = 56.dp,
                                            )
                                        }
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
                }

                // 4: CHATS SHORTCUT
                4 -> {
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

            if (homeSection in 0..2) {
                item(key = "home_load_more_footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoadingMoreReels) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Loading live videos...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = onLoadMoreReels,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("home_load_more_reels"),
                            ) {
                                Text("Load More Videos")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePost) {
        CreatePostDialog(
            onDismiss = { showCreatePost = false },
            initialMediaType = createPostInitialMediaType,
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
fun SuggestedPeopleCarousel(
    users: List<UserProfile>,
    onAddFriend: (UserProfile) -> Unit,
    onSeeAll: () -> Unit,
    onUserClick: (UserProfile) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.suggestedPeople,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSeeAll) {
                Text(strings.seeAll, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(users, key = { it.effectiveId }) { user ->
                Surface(
                    onClick = { onUserClick(user) },
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.width(146.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        UserAvatar(
                            name = user.displayName,
                            photoUrl = user.avatarUrl,
                            isOnline = user.isOnline && user.showOnlineStatus,
                            showOnlineBadge = true,
                            size = 58.dp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "@${user.username}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onAddFriend(user) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.addFriend, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSectionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

/**
 * Clean borderless message row matching the middle reference screen:
 * 54dp circular avatar + bold name + single-line preview + time & coral unread count badge.
 */
@Composable
fun ConversationListRow(
    conversation: Conversation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("conversation_row_${conversation.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (conversation.isGroup && conversation.photoUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(friendBookBrandBrush()),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
            } else {
                UserAvatar(
                    name = conversation.displayTitle(),
                    photoUrl = if (conversation.isGroup) conversation.photoUrl else conversation.peerProfile?.avatarUrl,
                    isOnline = !conversation.isGroup && (conversation.peerProfile?.isOnline == true),
                    showOnlineBadge = !conversation.isGroup,
                    size = 54.dp,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = conversation.displayTitle(strings.newGroup),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (conversation.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = conversation.lastMessageText?.ifBlank { "..." } ?: "...",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (conversation.unreadCount > 0)
                        MaterialTheme.colorScheme.onSurface
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatRelativeTimestamp(conversation.lastMessageAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (conversation.unreadCount > 0)
                        MaterialTheme.colorScheme.secondary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (conversation.unreadCount > 0) {
                    Spacer(Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = conversation.unreadCount.coerceAtMost(99).toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = 84.dp, end = 16.dp),
        )
    }
}
