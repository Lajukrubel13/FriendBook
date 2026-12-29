package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.media.resolveImageModel
import com.example.data.model.BlockedUser
import com.example.data.model.FriendRequest
import com.example.data.model.PostComment
import com.example.data.model.ReelItem
import com.example.data.model.SocialPost
import com.example.data.model.UserProfile
import com.example.data.model.extractHashtags
import com.example.ui.components.EmptyStateView
import com.example.ui.components.UserAvatar
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.friendBookBrandBrush
import kotlinx.coroutines.flow.distinctUntilChanged

private sealed interface ExploreGridTile {
    val id: String
    data class PostTile(val post: SocialPost) : ExploreGridTile {
        override val id: String = "post_${post.id}"
    }
    data class ReelTile(val reel: ReelItem, val fullIndex: Int) : ExploreGridTile {
        override val id: String = "reel_${reel.id}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    myUserId: String,
    initialSection: Int, // 0=For You, 1=Reels, 2=Posts, 3=Trending, 4=People/Friends Hub
    initialFriendsTab: Int,
    initialHashtag: String?,
    posts: List<SocialPost>,
    reels: List<ReelItem>,
    trendingHashtags: List<Pair<String, Int>>,
    bookmarkedPostIds: Set<String>,
    activePostComments: List<PostComment>,
    friends: List<UserProfile>,
    incomingRequests: List<FriendRequest>,
    sentRequests: List<FriendRequest>,
    blockedUsers: List<BlockedUser>,
    searchResults: List<UserProfile>,
    suggestedUsers: List<UserProfile>,
    isSearching: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onConsumeHashtag: () -> Unit,
    onSearchUsers: (String) -> Unit,
    onSendRequest: (UserProfile) -> Unit,
    onAcceptRequest: (FriendRequest) -> Unit,
    onRejectRequest: (String) -> Unit,
    onCancelRequest: (String) -> Unit,
    onMessageUser: (UserProfile) -> Unit,
    onMessageUserId: (String) -> Unit,
    onCallUser: (UserProfile, String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onBlockUser: (UserProfile) -> Unit,
    onUnblockUser: (String) -> Unit,
    onReportUser: (String, String, String) -> Unit,
    onTogglePostLike: (SocialPost) -> Unit,
    onTogglePostBookmark: (String) -> Unit,
    onDeletePost: (String) -> Unit,
    onOpenPostComments: (String?) -> Unit,
    onAddPostComment: (String, String) -> Unit,
    onDeletePostComment: (String, String) -> Unit,
    onCreateReelClick: () -> Unit,
    onOpenReelsViewer: (Int) -> Unit,
    isLoadingMoreReels: Boolean = false,
    onLoadMoreReels: () -> Unit = {},
    onOpenUserProfile: (UserProfile) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    var section by remember(initialSection) { mutableIntStateOf(initialSection.coerceIn(0, 4)) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var activeHashtag by remember { mutableStateOf<String?>(null) }
    var previewPost by remember { mutableStateOf<SocialPost?>(null) }
    var commentingPost by remember { mutableStateOf<SocialPost?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(section) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(listState, section) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (section in 0..3 && total > 3 && lastVisible >= total - 3) {
                    onLoadMoreReels()
                }
            }
    }

    LaunchedEffect(initialHashtag) {
        if (!initialHashtag.isNullOrBlank()) {
            activeHashtag = initialHashtag.lowercase()
            searchQuery = "#${initialHashtag.lowercase()}"
            section = 0
            onConsumeHashtag()
        }
    }

    val normalizedQuery = remember(searchQuery) { searchQuery.trim().trimStart('#', '@').lowercase() }
    val isPeopleSearchActive = activeHashtag == null && !searchQuery.trimStart().startsWith("#") && normalizedQuery.length >= 2
    val visibleUserResults = remember(searchResults, blockedUsers) {
        searchResults.filter { u -> blockedUsers.none { it.blockedId == u.effectiveId } }
    }
    val newPeople = remember(suggestedUsers, friends, blockedUsers) {
        suggestedUsers.filter { u ->
            friends.none { it.effectiveId == u.effectiveId } &&
                blockedUsers.none { it.blockedId == u.effectiveId }
        }
    }

    val filteredPosts = remember(posts, normalizedQuery, selectedCategory, activeHashtag) {
        posts.filter { post ->
            val tags = if (post.hashtags.isNotEmpty()) post.hashtags else extractHashtags(post.content)
            val matchCat = selectedCategory == "All" || post.category.equals(selectedCategory, ignoreCase = true)
            val matchTag = activeHashtag == null || tags.any { it.equals(activeHashtag, ignoreCase = true) } ||
                post.content.contains("#$activeHashtag", ignoreCase = true)
            val matchQuery = normalizedQuery.isBlank() ||
                post.content.contains(normalizedQuery, ignoreCase = true) ||
                post.authorName.contains(normalizedQuery, ignoreCase = true) ||
                post.authorUsername.contains(normalizedQuery, ignoreCase = true) ||
                tags.any { it.contains(normalizedQuery, ignoreCase = true) }
            matchCat && matchTag && matchQuery
        }
    }

    val filteredReels = remember(reels, normalizedQuery, selectedCategory, activeHashtag) {
        reels.filter { reel ->
            val tags = if (reel.hashtags.isNotEmpty()) reel.hashtags else extractHashtags(reel.caption)
            val matchCat = selectedCategory == "All" || reel.category.equals(selectedCategory, ignoreCase = true)
            val matchTag = activeHashtag == null || tags.any { it.equals(activeHashtag, ignoreCase = true) } ||
                reel.caption.contains("#$activeHashtag", ignoreCase = true)
            val matchQuery = normalizedQuery.isBlank() ||
                reel.caption.contains(normalizedQuery, ignoreCase = true) ||
                reel.authorName.contains(normalizedQuery, ignoreCase = true) ||
                reel.authorUsername.contains(normalizedQuery, ignoreCase = true) ||
                reel.category.contains(normalizedQuery, ignoreCase = true) ||
                tags.any { it.contains(normalizedQuery, ignoreCase = true) }
            matchCat && matchTag && matchQuery
        }
    }

    val sectionLabels = listOf(
        strings.forYouTab,
        strings.reelsTitle,
        strings.feedTab,
        strings.trendingTab,
        if (incomingRequests.isNotEmpty()) "${strings.peopleTab} (${incomingRequests.size})" else strings.peopleTab,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Bold Explore Header + Create Reel button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.navExplore,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = onCreateReelClick,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.testTag("explore_create_reel_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = strings.createReel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = strings.reelsTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Pill Search Bar (hidden when inside People/Friends Hub which has its own dedicated user search)
        if (section != 4) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { q ->
                    searchQuery = q
                    if (!q.trimStart().startsWith("#")) {
                        activeHashtag = null
                        onSearchUsers(q)
                    } else {
                        onSearchUsers("")
                    }
                },
                placeholder = { Text(strings.searchExploreHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty() || activeHashtag != null) {
                        IconButton(onClick = {
                            searchQuery = ""
                            activeHashtag = null
                            onSearchUsers("")
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (!searchQuery.trimStart().startsWith("#")) {
                            onSearchUsers(searchQuery)
                        }
                    }
                ),
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("explore_search_input"),
            )
        }

        // Section Pills: For You | Reels | Feed | Trending | People & Friends
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sectionLabels.size) { idx ->
                val selected = section == idx
                Surface(
                    onClick = { section = idx },
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.testTag("explore_section_$idx"),
                ) {
                    Text(
                        text = sectionLabels[idx],
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
        }

        if (section == 4) {
            // Full Friends/Requests/Sent/Search/Blocked Hub (preserves 100% of existing features)
            FriendsScreen(
                initialTab = initialFriendsTab,
                friends = friends,
                incomingRequests = incomingRequests,
                sentRequests = sentRequests,
                blockedUsers = blockedUsers,
                searchResults = searchResults,
                suggestedUsers = suggestedUsers,
                isSearching = isSearching,
                onSearchQuery = onSearchUsers,
                onSendRequest = onSendRequest,
                onAcceptRequest = onAcceptRequest,
                onRejectRequest = onRejectRequest,
                onCancelRequest = onCancelRequest,
                onMessageUser = onMessageUser,
                onCallUser = onCallUser,
                onRemoveFriend = onRemoveFriend,
                onBlockUser = onBlockUser,
                onUnblockUser = onUnblockUser,
                onReportUser = onReportUser,
                onOpenUserProfile = onOpenUserProfile,
                modifier = Modifier.weight(1f),
            )
        } else {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f),
            ) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("explore_feed_list"),
                    contentPadding = PaddingValues(bottom = 104.dp),
                ) {
                    // Category Filter Chips (Entertainment, Music, Travel, Sports, Tech, Comedy, Food, Vlog, Lifestyle)
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedCategory == "All",
                                    onClick = { selectedCategory = "All" },
                                    label = { Text(strings.filterAll, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                            items(SOCIAL_CATEGORIES) { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }

                    // Active Hashtag Banner
                    if (activeHashtag != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Tag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "#$activeHashtag",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = {
                                        activeHashtag = null
                                        searchQuery = ""
                                    }) {
                                        Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                                    }
                                }
                            }
                        }
                    }

                    // Live People Search Results directly inside Explore when typing a name/@username/ID
                    if (isPeopleSearchActive) {
                        item(key = "explore_people_search_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (visibleUserResults.isNotEmpty()) {
                                        "${strings.peopleTab} (${visibleUserResults.size})"
                                    } else {
                                        strings.peopleTab
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { section = 4 }) {
                                    Text(strings.seeAll)
                                }
                            }
                        }
                        if (isSearching) {
                            item(key = "explore_people_search_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = strings.searchUsersHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        } else if (visibleUserResults.isEmpty()) {
                            item(key = "explore_people_search_empty") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "No matching profile found for \"${searchQuery.trim()}\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    )
                                }
                            }
                        } else {
                            items(visibleUserResults, key = { "explore_user_${it.effectiveId}" }) { user ->
                                val alreadyFriend = friends.any { it.effectiveId == user.effectiveId }
                                val pendingSent = sentRequests.any { it.receiverId == user.effectiveId }
                                Surface(
                                    onClick = { onOpenUserProfile(user) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .testTag("explore_user_result_${user.effectiveId}"),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        UserAvatar(
                                            name = user.displayName,
                                            photoUrl = user.avatarUrl,
                                            isOnline = user.isOnline && user.showOnlineStatus,
                                            showOnlineBadge = true,
                                            size = 48.dp,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = user.displayName,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "@${user.username} • ${user.uniqueCode}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        when {
                                            alreadyFriend -> FilledTonalButton(
                                                onClick = { onMessageUser(user) },
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Text(strings.messageBtn)
                                            }
                                            pendingSent -> OutlinedButton(
                                                onClick = {},
                                                enabled = false,
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Text(strings.tabSent)
                                            }
                                            else -> Button(
                                                onClick = { onSendRequest(user) },
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PersonAdd,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(strings.addFriend)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    when (section) {
                        // 0: FOR YOU (Trending Tags + Suggested People + Featured Reels + 3-Col Mosaic Grid)
                        0 -> {
                            if (trendingHashtags.isNotEmpty()) {
                                item {
                                    Text(
                                        text = strings.trendingHashtags,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(trendingHashtags) { (tag, count) ->
                                            val isSelected = activeHashtag == tag
                                            Surface(
                                                onClick = {
                                                    if (isSelected) {
                                                        activeHashtag = null
                                                        searchQuery = ""
                                                    } else {
                                                        activeHashtag = tag
                                                        searchQuery = "#$tag"
                                                    }
                                                },
                                                shape = RoundedCornerShape(50),
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                                tonalElevation = 1.dp,
                                            ) {
                                                Text(
                                                    text = "#$tag • $count",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isPeopleSearchActive && newPeople.isNotEmpty()) {
                                item {
                                    SuggestedPeopleCarousel(
                                        users = newPeople.take(12),
                                        onAddFriend = onSendRequest,
                                        onSeeAll = { section = 4 },
                                        onUserClick = onOpenUserProfile,
                                    )
                                }
                            }

                            if (filteredReels.isNotEmpty()) {
                                item {
                                    HorizontalReelsShelf(
                                        reels = filteredReels,
                                        onCreateReelClick = onCreateReelClick,
                                        onReelClick = { idx ->
                                            val target = filteredReels[idx]
                                            val fullIdx = reels.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
                                            onOpenReelsViewer(fullIdx)
                                        },
                                        onSeeAllClick = { section = 1 },
                                    )
                                    Spacer(Modifier.height(10.dp))
                                }
                            }

                            // 3-Column Instagram Explore Mosaic Grid
                            val tiles = buildList<ExploreGridTile> {
                                val maxSize = maxOf(filteredPosts.size, filteredReels.size)
                                for (i in 0 until maxSize) {
                                    filteredPosts.getOrNull(i)?.let { add(ExploreGridTile.PostTile(it)) }
                                    filteredReels.getOrNull(i)?.let { reel ->
                                        val fullIdx = reels.indexOfFirst { it.id == reel.id }.coerceAtLeast(0)
                                        add(ExploreGridTile.ReelTile(reel, fullIdx))
                                    }
                                }
                            }

                            if (tiles.isEmpty()) {
                                if (!isPeopleSearchActive || (!isSearching && visibleUserResults.isEmpty())) {
                                    item {
                                        EmptyStateView(
                                            illustrationRes = R.drawable.img_empty_messages,
                                            title = strings.noPostsTitle,
                                            subtitle = strings.noPostsSubtitle,
                                            actionLabel = strings.createReel,
                                            onAction = onCreateReelClick,
                                        )
                                    }
                                }
                            } else {
                                item {
                                    Text(
                                        text = strings.navExplore,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                }
                                val rows = tiles.chunked(3)
                                items(rows.size, key = { "mosaic_row_$it" }) { rowIdx ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        rows[rowIdx].forEach { tile ->
                                            ExploreMosaicTile(
                                                tile = tile,
                                                onClick = {
                                                    when (tile) {
                                                        is ExploreGridTile.PostTile -> previewPost = tile.post
                                                        is ExploreGridTile.ReelTile -> onOpenReelsViewer(tile.fullIndex)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        repeat(3 - rows[rowIdx].size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        // 1: REELS 2-COLUMN GRID
                        1 -> {
                            if (filteredReels.isEmpty()) {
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
                                val rows = filteredReels.chunked(2)
                                items(rows.size, key = { "explore_reel_row_$it" }) { rowIdx ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rows[rowIdx].forEach { reel ->
                                            val fullIdx = reels.indexOfFirst { it.id == reel.id }.coerceAtLeast(0)
                                            ReelGridCard(
                                                reel = reel,
                                                onClick = { onOpenReelsViewer(fullIdx) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(250.dp),
                                            )
                                        }
                                        if (rows[rowIdx].size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        // 2: POSTS LIST
                        2 -> {
                            if (filteredPosts.isEmpty()) {
                                item {
                                    EmptyStateView(
                                        illustrationRes = R.drawable.img_empty_messages,
                                        title = strings.noPostsTitle,
                                        subtitle = strings.noPostsSubtitle,
                                    )
                                }
                            } else {
                                items(filteredPosts, key = { "exp_post_${it.id}" }) { post ->
                                    SocialPostCard(
                                        post = post,
                                        myUserId = myUserId,
                                        isBookmarked = post.id in bookmarkedPostIds,
                                        onToggleBookmark = { onTogglePostBookmark(post.id) },
                                        onHashtagClick = { tag ->
                                            activeHashtag = tag
                                            searchQuery = "#$tag"
                                        },
                                        onToggleLike = { onTogglePostLike(post) },
                                        onOpenComments = {
                                            commentingPost = post
                                            onOpenPostComments(post.id)
                                        },
                                        onMessageAuthor = { onMessageUserId(post.authorId) },
                                        onDelete = { onDeletePost(post.id) },
                                    )
                                }
                            }
                        }

                        // 3: TRENDING (Ranked by live likes/comments/views)
                        3 -> {
                            val topReels = filteredReels.sortedByDescending { it.engagementScore }
                            val topPosts = filteredPosts.sortedByDescending { it.engagementScore }
                            if (topReels.isEmpty() && topPosts.isEmpty()) {
                                item {
                                    EmptyStateView(
                                        illustrationRes = R.drawable.img_empty_messages,
                                        title = strings.trendingTab,
                                        subtitle = strings.noPostsSubtitle,
                                    )
                                }
                            } else {
                                if (topReels.isNotEmpty()) {
                                    item {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Trending ${strings.reelsTitle}",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            )
                                        }
                                        HorizontalReelsShelf(
                                            reels = topReels,
                                            onCreateReelClick = onCreateReelClick,
                                            onReelClick = { idx ->
                                                val target = topReels[idx]
                                                val fullIdx = reels.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
                                                onOpenReelsViewer(fullIdx)
                                            },
                                        )
                                        Spacer(Modifier.height(10.dp))
                                    }
                                }
                                items(topPosts, key = { "trend_post_${it.id}" }) { post ->
                                    SocialPostCard(
                                        post = post,
                                        myUserId = myUserId,
                                        isBookmarked = post.id in bookmarkedPostIds,
                                        onToggleBookmark = { onTogglePostBookmark(post.id) },
                                        onHashtagClick = { tag ->
                                            activeHashtag = tag
                                            searchQuery = "#$tag"
                                        },
                                        onToggleLike = { onTogglePostLike(post) },
                                        onOpenComments = {
                                            commentingPost = post
                                            onOpenPostComments(post.id)
                                        },
                                        onMessageAuthor = { onMessageUserId(post.authorId) },
                                        onDelete = { onDeletePost(post.id) },
                                    )
                                }
                            }
                        }
                    }

                    item(key = "explore_load_more_footer") {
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
                                    modifier = Modifier.testTag("explore_load_more_reels"),
                                ) {
                                    Text("Load More Videos")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Post Detail Preview Dialog from Mosaic Grid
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
                    onHashtagClick = { tag ->
                        previewPost = null
                        activeHashtag = tag
                        searchQuery = "#$tag"
                    },
                    onToggleLike = { onTogglePostLike(freshPost) },
                    onOpenComments = {
                        previewPost = null
                        commentingPost = freshPost
                        onOpenPostComments(freshPost.id)
                    },
                    onMessageAuthor = {
                        previewPost = null
                        onMessageUserId(freshPost.authorId)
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
}

@Composable
private fun ExploreMosaicTile(
    tile: ExploreGridTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when (tile) {
                    is ExploreGridTile.PostTile -> if (tile.post.styleKey == "classic") friendBookBrandBrush() else socialGradientFor(tile.post.styleKey)
                    is ExploreGridTile.ReelTile -> socialGradientFor(tile.reel.styleKey)
                }
            )
            .clickable(onClick = onClick)
            .testTag("explore_tile_${tile.id}"),
    ) {
        when (tile) {
            is ExploreGridTile.PostTile -> {
                if (tile.post.hasImage) {
                    AsyncImage(
                        model = resolveImageModel(tile.post.mediaUrl),
                        contentDescription = tile.post.content,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = tile.post.content,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = Color.White,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(8.dp),
                    )
                }
                if (tile.post.hasVideo) {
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
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = formatCompactCount(tile.post.likeUids.size.toLong()),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
            }

            is ExploreGridTile.ReelTile -> {
                if (!tile.reel.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = resolveImageModel(tile.reel.thumbnailUrl),
                        contentDescription = tile.reel.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = tile.reel.caption,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(8.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Text(
                        text = formatCompactCount(tile.reel.viewCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
            }
        }
    }
}
