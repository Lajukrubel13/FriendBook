package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.Conversation
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.UserAvatar
import com.example.ui.localization.LocalStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    conversations: List<Conversation>,
    friends: List<UserProfile>,
    onConversationClick: (Conversation) -> Unit,
    onCreateGroup: (String, Uri?, List<String>) -> Unit,
    onDiscoverClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    var filterIndex by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateGroupSheet by remember { mutableStateOf(false) }

    val filtered = conversations.filter { conv ->
        val matchesTab = when (filterIndex) {
            1 -> conv.unreadCount > 0
            2 -> conv.isGroup
            else -> true
        }
        val matchesSearch = searchQuery.isBlank() ||
            conv.displayTitle().contains(searchQuery, ignoreCase = true) ||
            (conv.lastMessageText?.contains(searchQuery, ignoreCase = true) == true)
        matchesTab && matchesSearch
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateGroupSheet = true },
                icon = { Icon(Icons.Rounded.GroupAdd, contentDescription = null) },
                text = { Text(strings.newGroup) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("create_group_fab"),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            Text(
                text = strings.navChats,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("chats_search_input"),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(strings.filterAll, strings.filterUnread, strings.filterGroups).forEachIndexed { idx, label ->
                    FilterChip(
                        selected = filterIndex == idx,
                        onClick = { filterIndex = idx },
                        label = { Text(label) },
                        modifier = Modifier.testTag("chats_filter_$idx"),
                    )
                }
            }

            if (filtered.isEmpty()) {
                EmptyStateView(
                    illustrationRes = R.drawable.img_empty_messages,
                    title = strings.noConversationsTitle,
                    subtitle = strings.noConversationsSubtitle,
                    actionLabel = strings.tabDiscover,
                    onAction = onDiscoverClick,
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    items(filtered, key = { it.id }) { conv ->
                        ConversationListRow(
                            conversation = conv,
                            onClick = { onConversationClick(conv) },
                        )
                    }
                }
            }
        }
    }

    if (showCreateGroupSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var groupName by remember { mutableStateOf("") }
        var groupPhotoUri by remember { mutableStateOf<Uri?>(null) }
        val selectedIds = remember { mutableStateListOf<String>() }

        val photoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri -> if (uri != null) groupPhotoUri = uri }

        ModalBottomSheet(
            onDismissRequest = { showCreateGroupSheet = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(strings.createGroup, style = MaterialTheme.typography.titleLarge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (groupPhotoUri != null) {
                            AsyncImage(
                                model = groupPhotoUri,
                                contentDescription = strings.changePhoto,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AddAPhoto,
                                contentDescription = strings.changePhoto,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text(strings.groupName) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("group_name_input"),
                    )
                }

                Text(strings.selectMembers, style = MaterialTheme.typography.titleSmall)
                if (friends.isEmpty()) {
                    Text(
                        text = strings.noFriendsTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(friends, key = { it.id }) { friend ->
                            val isChecked = friend.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isChecked) selectedIds.remove(friend.id) else selectedIds.add(friend.id)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                UserAvatar(
                                    name = friend.displayName,
                                    photoUrl = friend.avatarUrl,
                                    size = 40.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(friend.displayName, modifier = Modifier.weight(1f))
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = {
                                        if (it) selectedIds.add(friend.id) else selectedIds.remove(friend.id)
                                    },
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onCreateGroup(groupName, groupPhotoUri, selectedIds.toList())
                        showCreateGroupSheet = false
                    },
                    enabled = groupName.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_create_group_button"),
                ) {
                    Text(strings.createGroup)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
