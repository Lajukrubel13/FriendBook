package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PostComment
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendBluePrimary
import com.example.ui.theme.FriendRoseDanger
import kotlinx.coroutines.delay

fun socialGradientFor(styleKey: String): Brush = when (styleKey) {
    "ocean" -> Brush.linearGradient(listOf(Color(0xFF1565FF), Color(0xFF00B4D8)))
    "sunset" -> Brush.linearGradient(listOf(Color(0xFFFF5F6D), Color(0xFFFFC371)))
    "emerald" -> Brush.linearGradient(listOf(Color(0xFF059669), Color(0xFF34D399)))
    "midnight" -> Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF4338CA)))
    "rose" -> Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFF8B5CF6)))
    else -> Brush.linearGradient(listOf(Color(0xFF1565FF), Color(0xFF1D4ED8)))
}

private val POST_STYLES = listOf("classic", "ocean", "sunset", "emerald", "midnight")
private val STORY_STYLES = listOf("ocean", "sunset", "emerald", "midnight", "rose")
private val POST_MOODS = listOf("Happy", "Feeling Good", "Traveling", "Working", "Celebrating")

@Composable
fun StoriesRow(
    myProfile: UserProfile?,
    myUserId: String,
    stories: List<StoryNote>,
    onAddStoryClick: () -> Unit,
    onStoryClick: (StoryNote) -> Unit,
) {
    val strings = LocalStrings.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "add_story") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onAddStoryClick() }
                    .padding(vertical = 4.dp)
                    .testTag("add_story_button"),
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    UserAvatar(
                        name = myProfile?.displayName ?: "Me",
                        photoUrl = myProfile?.avatarUrl,
                        isOnline = false,
                        showOnlineBadge = false,
                        size = 58.dp,
                    )
                    Surface(
                        shape = CircleShape,
                        color = FriendBluePrimary,
                        modifier = Modifier
                            .size(22.dp)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = strings.addStory,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = strings.yourStory,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        items(stories, key = { it.id }) { story ->
            val seen = myUserId in story.viewerUids
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onStoryClick(story) }
                    .padding(vertical = 4.dp)
                    .testTag("story_item_${story.id}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(
                            if (seen) Brush.linearGradient(listOf(Color.Gray.copy(alpha = 0.45f), Color.Gray.copy(alpha = 0.45f)))
                            else socialGradientFor(story.styleKey)
                        )
                        .padding(2.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    UserAvatar(
                        name = story.authorName.ifBlank { "Friend" },
                        photoUrl = story.authorAvatarUrl,
                        showOnlineBadge = false,
                        size = 55.dp,
                        modifier = Modifier.border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = story.authorName.substringBefore(" ").ifBlank { "Friend" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (seen) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun CreatePostCard(
    myProfile: UserProfile?,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("create_post_card"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(
                name = myProfile?.displayName ?: "Me",
                photoUrl = myProfile?.avatarUrl,
                isOnline = true,
                showOnlineBadge = true,
                size = 42.dp,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = strings.whatsOnYourMind,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = strings.createPost,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SocialPostCard(
    post: SocialPost,
    myUserId: String,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onMessageAuthor: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val isMine = post.authorId == myUserId
    val liked = post.isLikedBy(myUserId)
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .testTag("post_card_${post.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(
                    name = post.authorName.ifBlank { "FriendBook User" },
                    photoUrl = post.authorAvatarUrl,
                    showOnlineBadge = false,
                    size = 42.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = post.authorName.ifBlank { "FriendBook User" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!post.mood.isNullOrBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = post.mood,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            if (post.authorUsername.isNotBlank()) append("@${post.authorUsername} • ")
                            append(formatRelativeTimestamp(post.createdAt))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (!isMine) {
                            DropdownMenuItem(
                                text = { Text(strings.messageBtn) },
                                onClick = {
                                    menuOpen = false
                                    onMessageAuthor()
                                },
                            )
                        }
                        if (isMine) {
                            DropdownMenuItem(
                                text = { Text(strings.delete, color = FriendRoseDanger) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = FriendRoseDanger) },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (post.styleKey == "classic") {
                Text(
                    text = post.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(socialGradientFor(post.styleKey))
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = post.content,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onToggleLike,
                    modifier = Modifier.testTag("post_like_${post.id}"),
                ) {
                    Icon(
                        imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = strings.likePost,
                        tint = if (liked) FriendRoseDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (post.likeUids.isEmpty()) strings.likePost else "${post.likeUids.size}",
                        color = if (liked) FriendRoseDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextButton(
                    onClick = onOpenComments,
                    modifier = Modifier.testTag("post_comment_${post.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = strings.commentPost,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (post.commentCount <= 0L) strings.commentPost else "${post.commentCount}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${post.authorName}: ${post.content}")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, strings.sharePost))
                    },
                    modifier = Modifier.testTag("post_share_${post.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = strings.sharePost,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(strings.sharePost, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun CreatePostDialog(
    onDismiss: () -> Unit,
    onSubmit: (content: String, mood: String?, styleKey: String) -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("classic") }
    var selectedMood by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createPost) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 1500) text = it },
                    placeholder = { Text(strings.whatsOnYourMind) },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("create_post_input"),
                )
                Text(strings.postMood, style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(POST_MOODS) { mood ->
                        FilterChip(
                            selected = selectedMood == mood,
                            onClick = { selectedMood = if (selectedMood == mood) null else mood },
                            label = { Text(mood, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Text(strings.cardStyle, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    POST_STYLES.forEach { key ->
                        val selected = selectedStyle == key
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .then(
                                    if (key == "classic") Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                                    else Modifier.background(socialGradientFor(key))
                                )
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                    shape = CircleShape,
                                )
                                .clickable { selectedStyle = key },
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(text, selectedMood, selectedStyle)
                    onDismiss()
                },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("publish_post_button"),
            ) {
                Text(strings.postNow)
            }
        },
    )
}

@Composable
fun CreateStoryDialog(
    onDismiss: () -> Unit,
    onSubmit: (text: String, styleKey: String) -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("ocean") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addStory) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(socialGradientFor(selectedStyle))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = text.ifBlank { strings.storyPlaceholder },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = if (text.isBlank()) 0.7f else 1f),
                        textAlign = TextAlign.Center,
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 280) text = it },
                    placeholder = { Text(strings.storyPlaceholder) },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("create_story_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    STORY_STYLES.forEach { key ->
                        val selected = selectedStyle == key
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(socialGradientFor(key))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { selectedStyle = key },
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(text, selectedStyle)
                    onDismiss()
                },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("publish_story_button"),
            ) {
                Text(strings.postNow)
            }
        },
    )
}

@Composable
fun StoryViewerOverlay(
    story: StoryNote,
    myUserId: String,
    onClose: () -> Unit,
    onReply: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalStrings.current
    var progress by remember(story.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(story.id) {
        val steps = 50
        for (i in 1..steps) {
            delay(100L)
            progress = i / steps.toFloat()
        }
        onClose()
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(socialGradientFor(story.styleKey))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(
                        name = story.authorName.ifBlank { "Friend" },
                        photoUrl = story.authorAvatarUrl,
                        showOnlineBadge = false,
                        size = 42.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = story.authorName.ifBlank { "Friend" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = formatRelativeTimestamp(story.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                    if (story.authorId == myUserId) {
                        IconButton(onClick = { onDelete(); onClose() }) {
                            Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = Color.White)
                        }
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = Color.White)
                    }
                }
            }

            Text(
                text = story.text,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
            )

            Row(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${story.viewerUids.size}", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium)
                }
                if (story.authorId != myUserId) {
                    Button(onClick = { onClose(); onReply() }) {
                        Text(strings.messageBtn)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsBottomSheet(
    post: SocialPost,
    comments: List<PostComment>,
    myUserId: String,
    onDismiss: () -> Unit,
    onAddComment: (String) -> Unit,
    onDeleteComment: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var draft by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = "${strings.commentsTitle} (${comments.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(10.dp))
            if (comments.isEmpty()) {
                Text(
                    text = strings.noCommentsYet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(comments, key = { it.id }) { comment ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                UserAvatar(
                                    name = comment.authorName.ifBlank { "User" },
                                    photoUrl = comment.authorAvatarUrl,
                                    showOnlineBadge = false,
                                    size = 34.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${comment.authorName} • ${formatRelativeTimestamp(comment.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = comment.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                if (comment.authorId == myUserId) {
                                    IconButton(onClick = { onDeleteComment(comment.id) }) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = strings.delete,
                                            tint = FriendRoseDanger,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 600) draft = it },
                    placeholder = { Text(strings.writeComment) },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.weight(1f).testTag("comment_input_${post.id}"),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onAddComment(draft)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.testTag("send_comment_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = strings.send, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
