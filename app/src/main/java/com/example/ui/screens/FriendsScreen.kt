package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BlockedUser
import com.example.data.model.FriendRequest
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.UserAvatar
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.FriendRoseDanger

@Composable
fun FriendsScreen(
    initialTab: Int,
    friends: List<UserProfile>,
    incomingRequests: List<FriendRequest>,
    sentRequests: List<FriendRequest>,
    blockedUsers: List<BlockedUser>,
    searchResults: List<UserProfile>,
    suggestedUsers: List<UserProfile>,
    isSearching: Boolean,
    onSearchQuery: (String) -> Unit,
    onSendRequest: (UserProfile) -> Unit,
    onAcceptRequest: (FriendRequest) -> Unit,
    onRejectRequest: (String) -> Unit,
    onCancelRequest: (String) -> Unit,
    onMessageUser: (UserProfile) -> Unit,
    onCallUser: (UserProfile, String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onBlockUser: (UserProfile) -> Unit,
    onUnblockUser: (String) -> Unit,
    onReportUser: (String, String, String) -> Unit,
    onOpenUserProfile: (UserProfile) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 4)) }
    var searchText by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<UserProfile?>(null) }

    val tabs = listOf(
        "${strings.tabFriends} (${friends.size})",
        "${strings.tabIncoming} (${incomingRequests.size})",
        "${strings.tabSent} (${sentRequests.size})",
        strings.tabDiscover,
        "${strings.tabBlocked} (${blockedUsers.size})",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Text(
            text = strings.navFriends,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("friends_tab_$idx"),
                )
            }
        }

        when (selectedTab) {
            0 -> {
                if (friends.isEmpty()) {
                    EmptyStateView(
                        illustrationRes = R.drawable.img_empty_messages,
                        title = strings.noFriendsTitle,
                        subtitle = strings.noFriendsSubtitle,
                        actionLabel = strings.tabDiscover,
                        onAction = { selectedTab = 3 },
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(friends, key = { it.id }) { friend ->
                            var menuOpen by remember { mutableStateOf(false) }
                            Surface(
                                onClick = { onOpenUserProfile(friend) },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(
                                        name = friend.displayName,
                                        photoUrl = friend.avatarUrl,
                                        isOnline = friend.isOnline && friend.showOnlineStatus,
                                        showOnlineBadge = true,
                                        size = 48.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(friend.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "@${friend.username} • ${if (friend.isOnline && friend.showOnlineStatus) strings.onlineStatus else friend.uniqueCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (friend.isOnline && friend.showOnlineStatus) FriendEmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onMessageUser(friend) }) {
                                        Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = strings.messageBtn, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { onCallUser(friend, "audio") }) {
                                        Icon(Icons.Rounded.Call, contentDescription = strings.voiceCall, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text(strings.removeFriend) },
                                            leadingIcon = { Icon(Icons.Rounded.PersonRemove, contentDescription = null) },
                                            onClick = { menuOpen = false; onRemoveFriend(friend.id) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.blockUser, color = FriendRoseDanger) },
                                            leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null, tint = FriendRoseDanger) },
                                            onClick = { menuOpen = false; onBlockUser(friend) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.reportUser) },
                                            leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                                            onClick = { menuOpen = false; reportTarget = friend },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (incomingRequests.isEmpty()) {
                    EmptyStateView(
                        illustrationRes = R.drawable.img_empty_notifications,
                        title = strings.noRequests,
                        subtitle = strings.noFriendsSubtitle,
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(incomingRequests, key = { it.id }) { req ->
                            val user = req.otherProfile
                            Surface(
                                onClick = { if (user != null) onOpenUserProfile(user) },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(name = user?.displayName ?: "User", photoUrl = user?.avatarUrl, size = 48.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user?.displayName ?: "FriendBook User", style = MaterialTheme.typography.titleSmall)
                                        Text("@${user?.username.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    FilledTonalButton(onClick = { onAcceptRequest(req) }, shape = RoundedCornerShape(12.dp)) {
                                        Icon(Icons.Rounded.Check, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.accept)
                                    }
                                    IconButton(onClick = { onRejectRequest(req.id) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = strings.reject, tint = FriendRoseDanger)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (sentRequests.isEmpty()) {
                    EmptyStateView(
                        illustrationRes = R.drawable.img_empty_notifications,
                        title = strings.noRequests,
                        subtitle = strings.noFriendsSubtitle,
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sentRequests, key = { it.id }) { req ->
                            val user = req.otherProfile
                            Surface(
                                onClick = { if (user != null) onOpenUserProfile(user) },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(name = user?.displayName ?: "User", photoUrl = user?.avatarUrl, size = 48.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user?.displayName ?: "FriendBook User", style = MaterialTheme.typography.titleSmall)
                                        Text("@${user?.username.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    OutlinedButton(onClick = { onCancelRequest(req.id) }, shape = RoundedCornerShape(12.dp)) {
                                        Text(strings.cancel)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = {
                            searchText = it
                            onSearchQuery(it)
                        },
                        placeholder = { Text(strings.searchUsersHint) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchText.isNotEmpty()) {
                                IconButton(onClick = {
                                    searchText = ""
                                    onSearchQuery("")
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchQuery(searchText) }),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("friends_search_input"),
                    )
                    Spacer(Modifier.height(12.dp))
                    if (isSearching) {
                        Row(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (searchResults.isEmpty()) {
                        val cleanedQuery = searchText.trim().trimStart('@').trim()
                        val suggestions = suggestedUsers.filter { u ->
                            friends.none { it.effectiveId == u.effectiveId } &&
                                blockedUsers.none { it.blockedId == u.effectiveId }
                        }
                        if (cleanedQuery.length < 2 && suggestions.isNotEmpty()) {
                            Text(
                                text = strings.suggestedPeople,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(suggestions, key = { it.id }) { user ->
                                    val pendingSent = sentRequests.any { it.receiverId == user.effectiveId }
                                    Surface(
                                        onClick = { onOpenUserProfile(user) },
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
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
                                                Text(user.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("@${user.username} • ${user.uniqueCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (pendingSent) {
                                                OutlinedButton(onClick = {}, enabled = false) { Text(strings.tabSent) }
                                            } else {
                                                Button(onClick = { onSendRequest(user) }, shape = RoundedCornerShape(12.dp)) {
                                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.addFriend)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            EmptyStateView(
                                illustrationRes = R.drawable.img_empty_messages,
                                title = if (cleanedQuery.length >= 2) "No users found" else strings.tabDiscover,
                                subtitle = if (cleanedQuery.length >= 2) {
                                    "No matching profile for \"${searchText.trim()}\". Note: you can't find your own account or users with friend requests turned off."
                                } else {
                                    strings.searchUsersHint
                                },
                            )
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(searchResults, key = { it.id }) { user ->
                                val alreadyFriend = friends.any { it.id == user.id }
                                val pendingSent = sentRequests.any { it.receiverId == user.id }
                                Surface(
                                    onClick = { onOpenUserProfile(user) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        UserAvatar(name = user.displayName, photoUrl = user.avatarUrl, size = 48.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text("@${user.username} • ${user.uniqueCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        when {
                                            alreadyFriend -> FilledTonalButton(onClick = { onMessageUser(user) }) {
                                                Text(strings.messageBtn)
                                            }
                                            pendingSent -> OutlinedButton(onClick = {}, enabled = false) {
                                                Text(strings.tabSent)
                                            }
                                            else -> Button(onClick = { onSendRequest(user) }, shape = RoundedCornerShape(12.dp)) {
                                                Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text(strings.addFriend)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            4 -> {
                if (blockedUsers.isEmpty()) {
                    EmptyStateView(
                        illustrationRes = R.drawable.img_empty_notifications,
                        title = strings.blockedUsersTitle,
                        subtitle = "Blocked accounts will appear here.",
                    )
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(blockedUsers, key = { it.id }) { blocked ->
                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(
                                        name = blocked.displayName.ifBlank { "Blocked User" },
                                        photoUrl = blocked.avatarUrl,
                                        size = 44.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = blocked.displayName.ifBlank { blocked.blockedId },
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(onClick = { onUnblockUser(blocked.blockedId) }) {
                                        Text(strings.unblockUser)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    reportTarget?.let { target ->
        var reason by remember { mutableStateOf("") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text("${strings.reportUser}: ${target.displayName}") },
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
                TextButton(onClick = { reportTarget = null }) { Text(strings.cancel) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReportUser(target.id, reason, details)
                        reportTarget = null
                    },
                    enabled = reason.isNotBlank(),
                ) {
                    Text(strings.submitReport)
                }
            },
        )
    }
}
