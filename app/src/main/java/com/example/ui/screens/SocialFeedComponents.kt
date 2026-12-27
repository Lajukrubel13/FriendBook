package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.media.resolveImageModel
import com.example.data.model.PostComment
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.data.model.extractHashtags
import com.example.data.model.isValidHttpsUrl
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendBluePrimary
import com.example.ui.theme.FriendRoseDanger
import com.example.ui.theme.friendBookBrandBrush
import kotlinx.coroutines.delay

fun socialGradientFor(styleKey: String): Brush = when (styleKey) {
    "ocean" -> Brush.linearGradient(listOf(Color(0xFF8E3BFA), Color(0xFFEC2F6E)))
    "sunset" -> Brush.linearGradient(listOf(Color(0xFFEC2F6E), Color(0xFFFF6E40)))
    "emerald" -> Brush.linearGradient(listOf(Color(0xFF059669), Color(0xFF34D399)))
    "midnight" -> Brush.linearGradient(listOf(Color(0xFF1E1B2E), Color(0xFF8E3BFA)))
    "rose" -> Brush.linearGradient(listOf(Color(0xFFFF6E40), Color(0xFFEC2F6E)))
    else -> friendBookBrandBrush()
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
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(friendBookBrandBrush())
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = strings.addStory,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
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

/**
 * Tall vertical story cards matching the middle reference screen ("Stories" strip).
 */
@Composable
fun VerticalStoriesRow(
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
        item(key = "add_vertical_story") {
            Surface(
                onClick = onAddStoryClick,
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .width(96.dp)
                    .height(142.dp)
                    .testTag("add_vertical_story_card"),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        UserAvatar(
                            name = myProfile?.displayName ?: "Me",
                            photoUrl = myProfile?.avatarUrl,
                            showOnlineBadge = false,
                            size = 54.dp,
                        )
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(friendBookBrandBrush())
                                .border(2.dp, MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = strings.addStory,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = strings.addStory,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        items(stories, key = { it.id }) { story ->
            val seen = myUserId in story.viewerUids
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(142.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(socialGradientFor(story.styleKey))
                    .clickable { onStoryClick(story) }
                    .testTag("vertical_story_${story.id}"),
            ) {
                // Soft dark gradient scrim at bottom for crisp white label readability
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.08f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.62f),
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (seen) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.55f)))
                                else friendBookBrandBrush()
                            )
                            .padding(2.5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        UserAvatar(
                            name = story.authorName.ifBlank { "Friend" },
                            photoUrl = story.authorAvatarUrl,
                            showOnlineBadge = false,
                            size = 42.dp,
                            modifier = Modifier.border(1.5.dp, Color.White, CircleShape),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = story.authorName.substringBefore(" ").ifBlank { "Friend" },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatRelativeTimestamp(story.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePostCard(
    myProfile: UserProfile?,
    onClick: () -> Unit,
    onReelClick: (() -> Unit)? = null,
    onPhotoClick: (() -> Unit)? = null,
    onVideoClick: (() -> Unit)? = null,
) {
    val strings = LocalStrings.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("create_post_card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = strings.whatsOnYourMind,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
            if (onReelClick != null || onPhotoClick != null || onVideoClick != null) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComposerQuickAction(
                        icon = Icons.Rounded.VideoLibrary,
                        label = strings.reelsTitle,
                        tint = Color(0xFFE91E63),
                        onClick = onReelClick ?: onClick,
                        tag = "composer_reel_button",
                        modifier = Modifier.weight(1f),
                    )
                    ComposerQuickAction(
                        icon = Icons.Rounded.Image,
                        label = "Photo",
                        tint = Color(0xFF2E7D32),
                        onClick = onPhotoClick ?: onClick,
                        tag = "composer_photo_button",
                        modifier = Modifier.weight(1f),
                    )
                    ComposerQuickAction(
                        icon = Icons.Rounded.Videocam,
                        label = strings.videosTab,
                        tint = Color(0xFF5E35B1),
                        onClick = onVideoClick ?: onClick,
                        tag = "composer_video_button",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SocialPostCard(
    post: SocialPost,
    myUserId: String,
    isBookmarked: Boolean = false,
    onToggleBookmark: (() -> Unit)? = null,
    onHashtagClick: ((String) -> Unit)? = null,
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
    var showHeartBurst by remember { mutableStateOf(false) }
    var isVideoPlaying by remember(post.id) { mutableStateOf(false) }
    var isVideoMuted by remember(post.id) { mutableStateOf(true) }

    val heartScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.25f else 0.5f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "post_heart_burst",
    )

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650L)
            showHeartBurst = false
        }
    }

    val tags = remember(post.hashtags, post.content) {
        if (post.hashtags.isNotEmpty()) post.hashtags else extractHashtags(post.content)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("post_card_${post.id}"),
    ) {
        Column(modifier = Modifier.padding(bottom = 14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(
                    name = post.authorName.ifBlank { "FriendBook User" },
                    photoUrl = post.authorAvatarUrl,
                    showOnlineBadge = false,
                    size = 40.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (post.authorUsername.isNotBlank()) post.authorUsername else post.authorName.ifBlank { "FriendBook User" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (post.isStarter) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Verified channel",
                                tint = Color(0xFF1E88E5),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        if (!post.category.isNullOrBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            ) {
                                Text(
                                    text = post.category,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(formatRelativeTimestamp(post.createdAt))
                            if (!post.mood.isNullOrBlank()) {
                                append(" • ")
                                append(post.mood)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (!isMine && !post.isStarter) {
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

            // Media / Content Box with Double-Tap to Like (combinedClickable avoids vertical scroll interception)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (post.hasVideo) {
                                isVideoPlaying = !isVideoPlaying
                            }
                        },
                        onDoubleClick = {
                            if (!liked) onToggleLike()
                            showHeartBurst = true
                        },
                    ),
            ) {
                when {
                    post.hasImage -> {
                        AsyncImage(
                            model = resolveImageModel(post.mediaUrl),
                            contentDescription = post.content,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .height(260.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }

                    post.hasVideo -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .height(260.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isVideoPlaying) {
                                InlineVideoPlayer(
                                    videoUrl = post.mediaUrl!!,
                                    isPlaying = true,
                                    isMuted = isVideoMuted,
                                    thumbnailUrl = post.thumbnailUrl,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                IconButton(
                                    onClick = { isVideoMuted = !isVideoMuted },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(48.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.6f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isVideoMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Audio",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(socialGradientFor("midnight")),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!post.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = resolveImageModel(post.thumbnailUrl),
                                            contentDescription = post.content,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.34f)),
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(CircleShape)
                                                .background(friendBookBrandBrush())
                                                .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play video",
                                                tint = Color.White,
                                                modifier = Modifier.size(36.dp),
                                            )
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color.Black.copy(alpha = 0.45f),
                                        ) {
                                            Text(
                                                text = "Tap to play video",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Video",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }

                    post.styleKey == "classic" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                        ) {
                            Text(
                                text = post.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .height(220.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(socialGradientFor(post.styleKey))
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = post.content,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                // Double-tap heart burst overlay
                androidx.compose.animation.AnimatedVisibility(
                    visible = showHeartBurst,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF4D79),
                        modifier = Modifier
                            .size(92.dp)
                            .scale(heartScale),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Action row: blush-pink Like pill, Comment count, Send DM, Share, Bookmark
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onToggleLike,
                    shape = RoundedCornerShape(50),
                    color = if (liked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.testTag("post_like_${post.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = strings.likePost,
                            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${post.likeUids.size}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (liked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                Surface(
                    onClick = onOpenComments,
                    shape = RoundedCornerShape(50),
                    color = Color.Transparent,
                    modifier = Modifier.testTag("post_comment_${post.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = strings.commentPost,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${post.commentCount.coerceAtLeast(0L)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                if (!isMine) {
                    IconButton(onClick = onMessageAuthor) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = strings.messageBtn,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = {
                        val shareText = buildString {
                            append("${post.authorName}: ${post.content}")
                            val shareableUrl = post.mediaUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
                            if (shareableUrl != null) append("\n$shareableUrl")
                        }
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, strings.sharePost))
                    },
                    modifier = Modifier.testTag("post_share_${post.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = strings.sharePost,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (onToggleBookmark != null) {
                    IconButton(
                        onClick = onToggleBookmark,
                        modifier = Modifier.testTag("post_save_${post.id}"),
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = strings.savedTab,
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }

            if (post.hasImage || post.hasVideo || post.styleKey != "classic") {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                        append(post.authorUsername.ifBlank { post.authorName })
                        pop()
                        append("  ")
                        append(post.content)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(tags) { tag ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { onHashtagClick?.invoke(tag) },
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePostDialog(
    onDismiss: () -> Unit,
    initialMediaType: String = "none",
    onSubmit: (
        content: String,
        mood: String?,
        styleKey: String,
        mediaUrl: String?,
        mediaType: String,
        category: String?,
        localMediaUri: Uri?,
    ) -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("classic") }
    var selectedMood by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var mediaType by remember(initialMediaType) { mutableStateOf(initialMediaType) } // "none", "image", "video"
    var mediaUrl by remember { mutableStateOf("") }
    var pickedMediaUri by remember { mutableStateOf<Uri?>(null) }

    val fallbackPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaUrl = ""
            mediaType = "image"
        }
    }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaUrl = ""
            mediaType = "image"
        }
    }

    val fallbackVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaUrl = ""
            mediaType = "video"
        }
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            mediaUrl = ""
            mediaType = "video"
        }
    }

    val openGalleryPicker: () -> Unit = {
        if (mediaType == "video") {
            try {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            } catch (_: Exception) {
                fallbackVideoPicker.launch("video/*")
            }
        } else {
            try {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: Exception) {
                fallbackPhotoPicker.launch("image/*")
            }
        }
    }

    val hasValidRemoteUrl = mediaType != "none" && isValidHttpsUrl(mediaUrl)
    val mediaUrlValid = mediaType == "none" || pickedMediaUri != null || mediaUrl.isBlank() || isValidHttpsUrl(mediaUrl)
    val canPublish = (text.isNotBlank() || pickedMediaUri != null || hasValidRemoteUrl) && mediaUrlValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createPost, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 1500) text = it },
                    placeholder = { Text(strings.whatsOnYourMind) },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("create_post_input"),
                )

                // Media type toggle: Text / Photo / Video
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = mediaType == "none",
                        onClick = {
                            mediaType = "none"
                            mediaUrl = ""
                            pickedMediaUri = null
                        },
                        label = { Text("Text", style = MaterialTheme.typography.labelSmall) },
                    )
                    FilterChip(
                        selected = mediaType == "image",
                        onClick = {
                            if (mediaType != "image") pickedMediaUri = null
                            mediaType = "image"
                        },
                        leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Photo", style = MaterialTheme.typography.labelSmall) },
                    )
                    FilterChip(
                        selected = mediaType == "video",
                        onClick = {
                            if (mediaType != "video") pickedMediaUri = null
                            mediaType = "video"
                        },
                        leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Video", style = MaterialTheme.typography.labelSmall) },
                    )
                }

                if (mediaType != "none") {
                    OutlinedButton(
                        onClick = openGalleryPicker,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(if (mediaType == "video") "pick_post_video_button" else "pick_post_photo_button"),
                    ) {
                        Icon(
                            imageVector = if (mediaType == "video") Icons.Rounded.VideoLibrary else Icons.Rounded.Image,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (pickedMediaUri != null) {
                                if (mediaType == "video") "Change Video from Gallery" else "Change Photo from Gallery"
                            } else {
                                if (mediaType == "video") "Choose Video from Gallery" else "Choose Photo from Gallery"
                            },
                        )
                    }

                    pickedMediaUri?.let { uri ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (mediaType == "video") {
                                InlineVideoPlayer(
                                    videoUrl = uri.toString(),
                                    isPlaying = true,
                                    isMuted = true,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Selected photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            IconButton(
                                onClick = { pickedMediaUri = null },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(48.dp)
                                    .testTag("clear_picked_post_media"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.cancel,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        if (mediaType == "video") {
                            Text(
                                text = strings.localVideoStorageNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = mediaUrl,
                        onValueChange = {
                            mediaUrl = it
                            if (it.isNotBlank()) pickedMediaUri = null
                        },
                        placeholder = {
                            Text(if (mediaType == "image") strings.photoUrlHint else strings.videoUrlHint)
                        },
                        singleLine = true,
                        isError = !mediaUrlValid,
                        supportingText = if (!mediaUrlValid) {
                            { Text("Enter a direct https:// link or pick from Gallery") }
                        } else null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("create_post_media_url"),
                    )
                }

                Text(strings.categoryLabel, style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SOCIAL_CATEGORIES) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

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

                if (mediaType == "none") {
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
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
        confirmButton = {
            Button(
                onClick = {
                    val localUri = pickedMediaUri.takeIf { mediaType != "none" }
                    val cleanUrl = if (localUri == null) {
                        mediaUrl.trim().takeIf { mediaType != "none" && isValidHttpsUrl(it) }
                    } else null
                    val finalType = if (localUri != null || cleanUrl != null) mediaType else "none"
                    onSubmit(text, selectedMood, selectedStyle, cleanUrl, finalType, selectedCategory, localUri)
                    onDismiss()
                },
                enabled = canPublish,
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
