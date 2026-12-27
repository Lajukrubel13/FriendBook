package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.R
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
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.media.resolveImageModel
import com.example.data.model.ReelComment
import com.example.data.model.ReelItem
import com.example.data.model.StarterMediaCatalog
import com.example.data.model.isValidHttpsUrl
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendRoseDanger
import com.example.ui.theme.friendBookBrandBrush
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val SOCIAL_CATEGORIES = listOf(
    "Entertainment",
    "Music",
    "Travel",
    "Sports",
    "Tech",
    "Comedy",
    "Food",
    "Vlog",
    "Lifestyle",
)

private val REEL_STYLE_KEYS = listOf("ocean", "sunset", "emerald", "midnight", "rose")

fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0).removeSuffix(".0M").let {
        if (it.endsWith("M")) it else "${it}M"
    }
    count >= 1_000L -> String.format("%.1fK", count / 1_000.0).removeSuffix(".0K").let {
        if (it.endsWith("K")) it else "${it}K"
    }
    else -> count.coerceAtLeast(0L).toString()
}

/**
 * Reliable lifecycle-aware Jetpack Media3 ExoPlayer supporting HTTPS MP4/WebM streams
 * and local content:// URIs using a TextureView-backed PlayerView (avoids legacy
 * MediaPlayerNative error (1, -2147483648) and SurfaceView z-order issues in Compose).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun InlineVideoPlayer(
    videoUrl: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
) {
    val context = LocalContext.current
    val resolvedUrl = remember(videoUrl) { StarterMediaCatalog.resolvePlayableVideoUrl(videoUrl) }
    var isBuffering by remember(resolvedUrl) { mutableStateOf(true) }
    var hasRenderedFrame by remember(resolvedUrl) { mutableStateOf(false) }
    var hasError by remember(resolvedUrl) { mutableStateOf(false) }

    val exoPlayer = remember(context, resolvedUrl) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)

        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (isMuted) 0f else 1f
                setMediaItem(MediaItem.fromUri(Uri.parse(resolvedUrl)))
                playWhenReady = isPlaying
                prepare()
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_READY -> {
                        isBuffering = false
                        hasError = false
                    }
                    Player.STATE_ENDED -> isBuffering = false
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFrame = true
                isBuffering = false
                hasError = false
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                hasError = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            try {
                exoPlayer.stop()
                exoPlayer.release()
            } catch (_: Throwable) {
            }
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        exoPlayer.playWhenReady = isPlaying
    }

    Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.view_exo_player_texture, null, false) as PlayerView).apply {
                    player = exoPlayer
                    keepScreenOn = true
                    isClickable = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setOnTouchListener { _, _ -> false }
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            onRelease = { view ->
                view.player = null
            },
        )

        // Smooth thumbnail backdrop until first video frame renders or on error
        if ((!hasRenderedFrame || hasError) && !thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = resolveImageModel(thumbnailUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (hasError) 0.45f else 0.25f)),
            )
        }

        if (isBuffering && !hasError) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(34.dp),
            )
        }

        if (hasError) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VideoLibrary,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = "Video stream unavailable",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.9f),
                )
                Surface(
                    onClick = {
                        hasError = false
                        isBuffering = true
                        hasRenderedFrame = false
                        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(resolvedUrl)))
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = isPlaying
                    },
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.22f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            }
        }
    }
}

/**
 * Instagram/Facebook-style horizontal Reels carousel embedded directly inside the Newsfeed & Explore.
 */
@Composable
fun HorizontalReelsShelf(
    reels: List<ReelItem>,
    onCreateReelClick: () -> Unit,
    onReelClick: (Int) -> Unit,
    onSeeAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(friendBookBrandBrush()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = strings.reelsForYou,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (onSeeAllClick != null) {
                TextButton(
                    onClick = onSeeAllClick,
                    modifier = Modifier.testTag("reels_see_all_button"),
                ) {
                    Text(
                        text = strings.seeAll,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "create_reel_shelf_card") {
                Surface(
                    onClick = onCreateReelClick,
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .width(126.dp)
                        .height(198.dp)
                        .testTag("create_reel_shelf_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(friendBookBrandBrush()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = strings.createReel,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = strings.createReel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }

            items(reels.size, key = { reels[it].id }) { index ->
                val reel = reels[index]
                ReelGridCard(
                    reel = reel,
                    onClick = { onReelClick(index) },
                    modifier = Modifier
                        .width(126.dp)
                        .height(198.dp),
                )
            }
        }
    }
}

@Composable
fun ReelGridCard(
    reel: ReelItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDeleteClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(socialGradientFor(reel.styleKey))
            .clickable(onClick = onClick)
            .testTag("reel_card_${reel.id}"),
    ) {
        if (!reel.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = resolveImageModel(reel.thumbnailUrl),
                contentDescription = reel.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Crisp typographic preview for gradient reels
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 34.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = reel.caption,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp,
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Dark readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                        )
                    )
                )
        )

        // Top-right action: delete button on user's own profile grid, else play indicator
        if (onDeleteClick != null) {
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .testTag("delete_profile_reel_${reel.id}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete reel",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Category pill top-left
        Surface(
            color = Color.Black.copy(alpha = 0.42f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
        ) {
            Text(
                text = if (!reel.sourceLabel.isNullOrBlank()) "${reel.category} • ${reel.sourceLabel}" else reel.category,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }

        // Bottom author + stats
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = reel.authorUsername.ifBlank { reel.authorName.substringBefore(" ") },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (reel.isStarter) {
                    Spacer(Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verified channel",
                        tint = Color(0xFF4FC3F7),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF6B8B),
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = formatCompactCount(reel.likeUids.size.toLong()),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = formatCompactCount(reel.viewCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }
    }
}

/**
 * Full-screen Instagram Reels / TikTok style vertical swipe viewer.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReelsViewerDialog(
    reels: List<ReelItem>,
    initialIndex: Int,
    myUserId: String,
    bookmarkedReelIds: Set<String>,
    activeReelComments: List<ReelComment>,
    onClose: () -> Unit,
    onToggleLike: (ReelItem) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onOpenComments: (String?) -> Unit,
    onAddComment: (String, String) -> Unit,
    onDeleteComment: (String, String) -> Unit,
    onMessageAuthor: (String) -> Unit,
    onDeleteReel: (String) -> Unit,
    onReelViewed: (String) -> Unit,
    onCreateReelClick: () -> Unit,
    isLoadingMoreReels: Boolean = false,
    onLoadMoreReels: () -> Unit = {},
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, (reels.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { reels.size })
    var isMuted by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var commentingReel by remember { mutableStateOf<ReelItem?>(null) }
    val viewedIds = remember { mutableSetOf<String>() }

    BackHandler {
        if (commentingReel != null) {
            commentingReel = null
            onOpenComments(null)
        } else {
            onOpenComments(null)
            onClose()
        }
    }

    LaunchedEffect(pagerState.currentPage, reels.size) {
        isPaused = false
        val current = reels.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        if (viewedIds.add(current.id)) {
            onReelViewed(current.id)
        }
        if (reels.isNotEmpty() && pagerState.currentPage >= reels.size - 3) {
            onLoadMoreReels()
        }
    }

    // In-window full-screen overlay avoids separate Dialog window gesture swallowing
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (reels.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = strings.noReelsTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onCreateReelClick) {
                    Text(strings.createReel)
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                userScrollEnabled = true,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reels_vertical_pager"),
            ) { page ->
                val reel = reels[page]
                val isCurrentPage = page == pagerState.currentPage
                val isMine = reel.authorId == myUserId
                val liked = reel.isLikedBy(myUserId)
                val saved = reel.id in bookmarkedReelIds
                var showHeartBurst by remember { mutableStateOf(false) }
                val heartScale by animateFloatAsState(
                    targetValue = if (showHeartBurst) 1.25f else 0.5f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "reel_heart_scale",
                )

                LaunchedEffect(showHeartBurst) {
                    if (showHeartBurst) {
                        delay(650L)
                        showHeartBurst = false
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(socialGradientFor(reel.styleKey))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (reel.hasPlayableVideo) {
                                    isPaused = !isPaused
                                }
                            },
                            onDoubleClick = {
                                if (!liked) onToggleLike(reel)
                                showHeartBurst = true
                            },
                        ),
                ) {
                    if (reel.hasPlayableVideo) {
                        InlineVideoPlayer(
                            videoUrl = reel.videoUrl!!,
                            isPlaying = isCurrentPage && !isPaused,
                            isMuted = isMuted,
                            thumbnailUrl = reel.thumbnailUrl,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        if (!reel.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = resolveImageModel(reel.thumbnailUrl),
                                contentDescription = reel.caption,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = reel.caption,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 36.sp,
                                ),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    // Top & bottom contrast scrims
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Transparent,
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.78f),
                                    )
                                )
                            )
                    )

                    // Pause icon indicator
                    AnimatedVisibility(
                        visible = isPaused && reel.hasPlayableVideo,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = "Paused",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }

                    // Double-tap floating heart burst
                    AnimatedVisibility(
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
                                .size(104.dp)
                                .scale(heartScale),
                        )
                    }

                    // Right-side vertical action rail (+ quick Up/Down nav buttons)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 10.dp, bottom = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (reels.size > 1) {
                            IconButton(
                                onClick = {
                                    if (pagerState.currentPage > 0) {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                        }
                                    }
                                },
                                enabled = pagerState.currentPage > 0,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.36f))
                                    .testTag("reel_prev_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Previous reel",
                                    tint = if (pagerState.currentPage > 0) Color.White else Color.White.copy(alpha = 0.35f),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (pagerState.currentPage < reels.lastIndex) {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    } else {
                                        onLoadMoreReels()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.36f))
                                    .testTag("reel_next_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Next reel",
                                    tint = Color.White,
                                )
                            }
                        }
                        ReelRailButton(
                            icon = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            label = formatCompactCount(reel.likeUids.size.toLong()),
                            tint = if (liked) Color(0xFFFF4D79) else Color.White,
                            tag = "reel_like_${reel.id}",
                            onClick = { onToggleLike(reel) },
                        )
                        ReelRailButton(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            label = formatCompactCount(reel.commentCount),
                            tint = Color.White,
                            tag = "reel_comment_${reel.id}",
                            onClick = {
                                commentingReel = reel
                                onOpenComments(reel.id)
                            },
                        )
                        ReelRailButton(
                            icon = if (saved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            label = strings.savedTab,
                            tint = if (saved) Color(0xFFFFB74D) else Color.White,
                            tag = "reel_save_${reel.id}",
                            onClick = { onToggleBookmark(reel.id) },
                        )
                        ReelRailButton(
                            icon = Icons.Outlined.Share,
                            label = strings.sharePost,
                            tint = Color.White,
                            tag = "reel_share_${reel.id}",
                            onClick = {
                                val shareText = buildString {
                                    append("${reel.authorName}: ${reel.caption}")
                                    val shareableUrl = reel.videoUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
                                    if (shareableUrl != null) append("\n$shareableUrl")
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, strings.sharePost))
                            },
                        )
                        if (!isMine && !reel.isStarter) {
                            ReelRailButton(
                                icon = Icons.AutoMirrored.Rounded.Send,
                                label = strings.messageBtn,
                                tint = Color.White,
                                tag = "reel_message_${reel.id}",
                                onClick = {
                                    onClose()
                                    onMessageAuthor(reel.authorId)
                                },
                            )
                        }
                        if (reel.hasPlayableVideo) {
                            ReelRailButton(
                                icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                label = if (isMuted) "Muted" else "Sound",
                                tint = Color.White,
                                tag = "reel_mute_${reel.id}",
                                onClick = { isMuted = !isMuted },
                            )
                        }
                        if (isMine) {
                            ReelRailButton(
                                icon = Icons.Rounded.Delete,
                                label = strings.delete,
                                tint = FriendRoseDanger,
                                tag = "reel_delete_${reel.id}",
                                onClick = {
                                    onDeleteReel(reel.id)
                                    if (reels.size <= 1) onClose()
                                },
                            )
                        }
                    }

                    // Bottom-left creator metadata + caption + audio pill
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 82.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatar(
                                name = reel.authorName.ifBlank { "Creator" },
                                photoUrl = reel.authorAvatarUrl,
                                showOnlineBadge = false,
                                size = 38.dp,
                                modifier = Modifier.border(1.5.dp, Color.White, CircleShape),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "@${reel.authorUsername.ifBlank { reel.authorName.substringBefore(" ") }}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                    if (reel.isStarter) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = "Verified channel",
                                            tint = Color(0xFF4FC3F7),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    if (!reel.sourceLabel.isNullOrBlank()) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            color = Color.White.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(50),
                                        ) {
                                            Text(
                                                text = reel.sourceLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${reel.category} • ${formatRelativeTimestamp(reel.createdAt)} • ${formatCompactCount(reel.viewCount)} views",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            }
                        }
                        if (reel.hasPlayableVideo) {
                            Text(
                                text = reel.caption,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = reel.audioTitle?.ifBlank { "Original Audio" } ?: "Original Audio • ${reel.authorName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Loading indicator when fetching the next batch of live reels
        AnimatedVisibility(
            visible = isLoadingMoreReels && reels.isNotEmpty() && pagerState.currentPage >= (reels.size - 2).coerceAtLeast(0),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(50),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Loading more live reels...",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }

        // Top overlay bar: Title + Index + Create + Close
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.reelsTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                modifier = Modifier.padding(start = 8.dp),
            )
            if (reels.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = Color.Black.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1}/${reels.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onCreateReelClick,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f)),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = strings.createReel, tint = Color.White)
            }
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    onOpenComments(null)
                    onClose()
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .testTag("close_reels_viewer"),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = Color.White)
            }
        }
    }

    commentingReel?.let { reel ->
        ReelCommentsBottomSheet(
            reel = reel,
            comments = activeReelComments,
            myUserId = myUserId,
            onDismiss = {
                commentingReel = null
                onOpenComments(null)
            },
            onAddComment = { text -> onAddComment(reel.id, text) },
            onDeleteComment = { commentId -> onDeleteComment(reel.id, commentId) },
        )
    }
}

@Composable
private fun ReelRailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.36f))
                .testTag(tag),
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
        )
    }
}

@Composable
fun CreateReelDialog(
    onDismiss: () -> Unit,
    onSubmit: (
        caption: String,
        videoUrl: String?,
        thumbnailUrl: String?,
        audioTitle: String?,
        category: String,
        styleKey: String,
        localVideoUri: Uri?,
        onResult: (Result<Unit>) -> Unit,
    ) -> Unit,
) {
    val strings = LocalStrings.current
    var caption by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf("") }
    var thumbnailUrl by remember { mutableStateOf("") }
    var audioTitle by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(SOCIAL_CATEGORIES.first()) }
    var selectedStyle by remember { mutableStateOf("ocean") }
    var pickedLocalVideoUri by remember { mutableStateOf<Uri?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }

    val fallbackVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            pickedLocalVideoUri = uri
            videoUrl = ""
            uploadError = null
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedLocalVideoUri = uri
            videoUrl = ""
            uploadError = null
        }
    }

    val urlIsValid = pickedLocalVideoUri != null || videoUrl.isBlank() || isValidHttpsUrl(videoUrl)
    val canPublish = !isUploading && (caption.isNotBlank() || pickedLocalVideoUri != null || isValidHttpsUrl(videoUrl)) && urlIsValid

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        title = { Text(strings.createReel, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (pickedLocalVideoUri != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    ) {
                        InlineVideoPlayer(
                            videoUrl = pickedLocalVideoUri.toString(),
                            isPlaying = true,
                            isMuted = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text(
                        text = strings.localVideoStorageNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(socialGradientFor(selectedStyle))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = caption.ifBlank { strings.reelCaptionHint },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White.copy(alpha = if (caption.isBlank()) 0.78f else 1f),
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        try {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        } catch (_: Exception) {
                            fallbackVideoPicker.launch("video/*")
                        }
                    },
                    enabled = !isUploading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("pick_reel_video_button"),
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (pickedLocalVideoUri != null) "Change Video from Gallery" else "Choose Video from Gallery")
                }

                if (isUploading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = "Uploading reel to your profile…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                uploadError?.let { errText ->
                    Text(
                        text = errText,
                        style = MaterialTheme.typography.labelSmall,
                        color = FriendRoseDanger,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 600) caption = it },
                    placeholder = { Text(strings.reelCaptionHint) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("create_reel_caption_input"),
                )

                OutlinedTextField(
                    value = videoUrl,
                    onValueChange = { videoUrl = it },
                    placeholder = { Text(strings.videoUrlHint) },
                    singleLine = true,
                    isError = !urlIsValid,
                    supportingText = if (!urlIsValid) {
                        { Text("Use an https:// direct video URL") }
                    } else null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("create_reel_url_input"),
                )

                OutlinedTextField(
                    value = audioTitle,
                    onValueChange = { if (it.length <= 120) audioTitle = it },
                    placeholder = { Text(strings.audioTitleHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = thumbnailUrl,
                    onValueChange = { thumbnailUrl = it },
                    placeholder = { Text("Thumbnail image URL (optional https://...)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(strings.categoryLabel, style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SOCIAL_CATEGORIES) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Text(strings.cardStyle, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    REEL_STYLE_KEYS.forEach { key ->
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
            TextButton(onClick = onDismiss, enabled = !isUploading) { Text(strings.cancel) }
        },
        confirmButton = {
            Button(
                onClick = {
                    val localUri = pickedLocalVideoUri
                    isUploading = true
                    uploadError = null
                    onSubmit(
                        caption,
                        if (localUri == null) videoUrl.trim().takeIf { isValidHttpsUrl(it) } else null,
                        thumbnailUrl.trim().takeIf { isValidHttpsUrl(it) },
                        audioTitle.trim().ifBlank { null },
                        selectedCategory,
                        selectedStyle,
                        localUri,
                    ) { result ->
                        isUploading = false
                        result.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { err ->
                                uploadError = err.localizedMessage ?: "Could not publish reel. Please try again."
                            },
                        )
                    }
                },
                enabled = canPublish,
                modifier = Modifier.testTag("publish_reel_button"),
            ) {
                Text(if (isUploading) "Uploading…" else strings.postNow)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelCommentsBottomSheet(
    reel: ReelItem,
    comments: List<ReelComment>,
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
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            if (comments.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(strings.noCommentsYet, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                ) {
                    items(comments, key = { it.id }) { comment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                    text = comment.authorName.ifBlank { "FriendBook User" },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(text = comment.content, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = formatRelativeTimestamp(comment.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 600) draft = it },
                    placeholder = { Text(strings.writeComment) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).testTag("reel_comment_input"),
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
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("send_reel_comment_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = strings.commentPost,
                        tint = Color.White,
                    )
                }
            }
        }
    }
}
