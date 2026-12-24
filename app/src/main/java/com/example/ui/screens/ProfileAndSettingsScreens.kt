package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.config.AppBackendConfig
import com.example.data.media.resolveImageModel
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.ConnectionCheckResult
import com.example.data.model.ReelItem
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.ui.components.BackendSetupBanner
import com.example.ui.components.UserAvatar
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendBookBrandGradientColors
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.FriendRoseDanger
import com.example.ui.theme.friendBookBrandBrush

@Composable
fun ProfileScreen(
    myUserId: String,
    profile: UserProfile?,
    email: String?,
    friendsCount: Int,
    myPosts: List<SocialPost>,
    myReels: List<ReelItem>,
    myStories: List<StoryNote>,
    savedPosts: List<SocialPost>,
    savedReels: List<ReelItem>,
    onUploadPhoto: (Uri) -> Unit,
    onSaveProfile: (String, String, String, Boolean, Boolean, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onCreateStory: (String, String) -> Unit,
    onDeleteStory: (String) -> Unit,
    onDeletePost: (String) -> Unit,
    onCreateReelClick: () -> Unit,
    onOpenReel: (ReelItem) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current

    var profileTab by remember { mutableIntStateOf(0) } // 0=Posts, 1=Reels, 2=Stories, 3=Saved, 4=Account/Edit
    var fullName by remember(profile?.id, profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var username by remember(profile?.id, profile?.username) { mutableStateOf(profile?.username.orEmpty()) }
    var bio by remember(profile?.id, profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var showOnline by remember(profile?.id, profile?.showOnlineStatus) { mutableStateOf(profile?.showOnlineStatus ?: true) }
    var showLastSeen by remember(profile?.id, profile?.showLastSeen) { mutableStateOf(profile?.showLastSeen ?: true) }
    var allowRequests by remember(profile?.id, profile?.allowFriendRequests) { mutableStateOf(profile?.allowFriendRequests ?: true) }
    var copiedId by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var selectedPost by remember { mutableStateOf<SocialPost?>(null) }
    var selectedStory by remember { mutableStateOf<StoryNote?>(null) }
    var showCreateStory by remember { mutableStateOf(false) }

    val fallbackPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) onUploadPhoto(uri) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onUploadPhoto(uri) }

    val launchPhotoPicker: () -> Unit = {
        try {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: Exception) {
            fallbackPhotoPicker.launch("image/*")
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 104.dp),
    ) {
        // Full-bleed gradient cover header with overlapping avatar & verified check (matches right reference screen)
        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Vibrant gradient cover
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFF6E40),
                                    Color(0xFFEC2F6E),
                                    Color(0xFF8E3BFA),
                                )
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onOpenSettings,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.25f),
                            modifier = Modifier.size(48.dp).testTag("profile_settings_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = strings.settings,
                                    tint = Color.White,
                                )
                            }
                        }

                        Box {
                            Surface(
                                onClick = { menuOpen = true },
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.25f),
                                modifier = Modifier.size(48.dp).testTag("profile_menu_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = "Menu",
                                        tint = Color.White,
                                    )
                                }
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(strings.settings) },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenSettings()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.logout, color = FriendRoseDanger) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = FriendRoseDanger) },
                                    onClick = {
                                        menuOpen = false
                                        onLogout()
                                    },
                                )
                            }
                        }
                    }
                }

                // Curved sheet surface sweeping up over the bottom of the cover
                Surface(
                    shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 156.dp),
                ) {
                    Spacer(Modifier.height(58.dp))
                }

                // Overlapping circular avatar with white ring + gradient inner ring + verified badge
                Box(
                    modifier = Modifier
                        .padding(start = 20.dp, top = 104.dp)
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
                            name = profile?.displayName ?: email ?: "Me",
                            photoUrl = profile?.avatarUrl,
                            showOnlineBadge = false,
                            size = 90.dp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .offset(x = 6.dp, y = 6.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = launchPhotoPicker)
                            .testTag("profile_change_photo_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddAPhoto,
                                contentDescription = strings.changePhoto,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }

        // Identity & Bio Block
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile?.displayName ?: "FriendBook User",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "@${profile?.username.orEmpty()} • ${email.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!profile?.bio.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = profile!!.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                if (!profile?.uniqueCode.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        onClick = {
                            clipboard.setText(AnnotatedString(profile!!.uniqueCode))
                            copiedId = true
                        },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${strings.friendBookId}: ${profile!!.uniqueCode}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = if (copiedId) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                contentDescription = strings.copyId,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }

        // Bold Stats Row (real Firestore counts!)
        item {
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ProfileStatColumn(value = myPosts.size.toString(), label = strings.feedTab)
                ProfileStatColumn(value = friendsCount.toString(), label = strings.tabFriends)
                ProfileStatColumn(value = myReels.size.toString(), label = strings.reelsTitle)
            }
        }

        // Dual Action Pills (Gradient Edit Profile + Outlined Settings — matches Follow + Message pills)
        item {
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(friendBookBrandBrush())
                        .clickable { profileTab = 4 }
                        .testTag("profile_edit_pill"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.editProfile,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }

                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("profile_settings_pill"),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.settings, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Underline 5-Tab Switcher (Posts | Reels | Stories | Saved | Edit)
        item {
            Spacer(Modifier.height(18.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf(
                    strings.feedTab,
                    strings.reelsTitle,
                    strings.storiesTitle,
                    strings.savedTab,
                    strings.editProfile.substringBefore(" "),
                ).forEachIndexed { idx, label ->
                    val selected = profileTab == idx
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { profileTab = idx }
                            .padding(top = 10.dp)
                            .testTag("profile_tab_$idx"),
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
            Spacer(Modifier.height(10.dp))
        }

        when (profileTab) {
            0 -> {
                if (myPosts.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.noPostsTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    val rows = myPosts.chunked(3)
                    items(rows.size) { rowIdx ->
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
                                        .clickable { selectedPost = post },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (post.hasImage) {
                                        AsyncImage(
                                            model = resolveImageModel(post.mediaUrl),
                                            contentDescription = post.content,
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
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
                                }
                            }
                            repeat(3 - rows[rowIdx].size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 1: REELS
            1 -> {
                item {
                    val itemsList = listOf<ReelItem?>(null) + myReels
                    val rows = itemsList.chunked(2)
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { reel ->
                                    if (reel == null) {
                                        Surface(
                                            onClick = onCreateReelClick,
                                            shape = RoundedCornerShape(18.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.weight(1f).height(210.dp),
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(friendBookBrandBrush()),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = strings.createReel, tint = Color.White)
                                                }
                                                Spacer(Modifier.height(8.dp))
                                                Text(strings.createReel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    } else {
                                        ReelGridCard(
                                            reel = reel,
                                            onClick = { onOpenReel(reel) },
                                            modifier = Modifier.weight(1f).height(210.dp),
                                        )
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 2: STORIES
            2 -> {
                item {
                    val itemsList = listOf<StoryNote?>(null) + myStories
                    val rows = itemsList.chunked(3)
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                row.forEach { story ->
                                    if (story == null) {
                                        Surface(
                                            onClick = { showCreateStory = true },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.weight(1f).aspectRatio(0.75f),
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(friendBookBrandBrush()),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = strings.addStory, tint = Color.White)
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(strings.addStory, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(0.75f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(socialGradientFor(story.styleKey))
                                                .clickable { selectedStory = story }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = story.text,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                textAlign = TextAlign.Center,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                repeat(3 - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 3: SAVED BOOKMARKS (POSTS & REELS)
            3 -> {
                if (savedPosts.isEmpty() && savedReels.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = strings.noSavedTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = strings.noSavedSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    if (savedReels.isNotEmpty()) {
                        item {
                            Text(
                                text = strings.reelsTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                            HorizontalReelsShelf(
                                reels = savedReels,
                                onCreateReelClick = onCreateReelClick,
                                onReelClick = { idx -> onOpenReel(savedReels[idx]) },
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    if (savedPosts.isNotEmpty()) {
                        item {
                            Text(
                                text = strings.feedTab,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        val rows = savedPosts.chunked(3)
                        items(rows.size) { rowIdx ->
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
                                            .clickable { selectedPost = post },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (post.hasImage) {
                                            AsyncImage(
                                                model = resolveImageModel(post.mediaUrl),
                                                contentDescription = post.content,
                                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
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
                                    }
                                }
                                repeat(3 - rows[rowIdx].size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            // 4: EDIT PROFILE & PRIVACY
            4 -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text(strings.fullName) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' || c == '.' } },
                            label = { Text(strings.username) },
                            prefix = { Text("@") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            label = { Text(strings.bio) },
                            minLines = 2,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.privacySettings, style = MaterialTheme.typography.titleSmall)
                        }
                        ToggleRow(strings.showOnlineToggle, showOnline) { showOnline = it }
                        ToggleRow(strings.showLastSeenToggle, showLastSeen) { showLastSeen = it }
                        ToggleRow(strings.allowRequestsToggle, allowRequests) { allowRequests = it }

                        Button(
                            onClick = { onSaveProfile(fullName, username, bio, showOnline, showLastSeen, allowRequests) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_profile_button"),
                        ) {
                            Text(strings.save)
                        }

                        OutlinedButton(
                            onClick = onLogout,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_logout_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.logout)
                        }
                    }
                }
            }
        }
    }

    selectedPost?.let { post ->
        AlertDialog(
            onDismissRequest = { selectedPost = null },
            title = { Text(post.authorName.ifBlank { "Post" }) },
            text = { Text(post.content) },
            dismissButton = {
                if (post.authorId == myUserId) {
                    TextButton(
                        onClick = {
                            onDeletePost(post.id)
                            selectedPost = null
                        }
                    ) {
                        Text(strings.delete, color = FriendRoseDanger)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedPost = null }) { Text(strings.cancel) }
            },
        )
    }

    selectedStory?.let { story ->
        StoryViewerOverlay(
            story = story,
            myUserId = myUserId,
            onClose = { selectedStory = null },
            onReply = {},
            onDelete = {
                onDeleteStory(story.id)
                selectedStory = null
            },
        )
    }

    if (showCreateStory) {
        CreateStoryDialog(
            onDismiss = { showCreateStory = false },
            onSubmit = onCreateStory,
        )
    }
}

@Composable
private fun ProfileStatColumn(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    checkingConnection: Boolean,
    connectionCheck: ConnectionCheckResult?,
    onBack: () -> Unit,
    onSetTheme: (AppThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onUpdateNotifications: (Boolean?, Boolean?, Boolean?, Boolean?) -> Unit,
    onTestConnection: () -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    BackHandler { onBack() }
    val strings = LocalStrings.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(strings.settings, style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SettingsCard(icon = Icons.Rounded.Language, title = strings.languageSettings) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = preferences.language == lang,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.displayLabel) },
                                modifier = Modifier.testTag("lang_chip_${lang.code}"),
                            )
                        }
                    }
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.Palette, title = strings.themeSettings) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.themeMode == AppThemeMode.SYSTEM,
                            onClick = { onSetTheme(AppThemeMode.SYSTEM) },
                            label = { Text(strings.themeSystem) },
                            modifier = Modifier.testTag("theme_system_chip"),
                        )
                        FilterChip(
                            selected = preferences.themeMode == AppThemeMode.LIGHT,
                            onClick = { onSetTheme(AppThemeMode.LIGHT) },
                            label = { Text(strings.themeLight) },
                            modifier = Modifier.testTag("theme_light_chip"),
                        )
                        FilterChip(
                            selected = preferences.themeMode == AppThemeMode.DARK,
                            onClick = { onSetTheme(AppThemeMode.DARK) },
                            label = { Text(strings.themeDark) },
                            modifier = Modifier.testTag("theme_dark_chip"),
                        )
                    }
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.Notifications, title = strings.notificationSettings) {
                    ToggleRow(strings.msgAlerts, preferences.pushMessagesEnabled) {
                        onUpdateNotifications(it, null, null, null)
                    }
                    ToggleRow(strings.friendAlerts, preferences.pushFriendsEnabled) {
                        onUpdateNotifications(null, it, null, null)
                    }
                    ToggleRow(strings.callAlerts, preferences.pushCallsEnabled) {
                        onUpdateNotifications(null, null, it, null)
                    }
                    ToggleRow(strings.groupAlerts, preferences.pushGroupsEnabled) {
                        onUpdateNotifications(null, null, null, it)
                    }
                }
            }

            item {
                Surface(
                    onClick = onOpenBlockedUsers,
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(strings.blockedUsersTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    }
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.Info, title = strings.backendStatusTitle) {
                    StatusLine("Firebase Firestore", true)
                    StatusLine("Google Sign-In", true)
                    StatusLine("Custom TURN Relay", AppBackendConfig.isTurnConfigured)
                    Spacer(Modifier.height(6.dp))
                    BackendSetupBanner(
                        isConfigured = false,
                        checking = checkingConnection,
                        checkResult = connectionCheck,
                        onTestConnection = onTestConnection,
                    )
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.HelpOutline, title = strings.helpSupport) {
                    Text(strings.helpSupportBody, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(strings.aboutTitle, style = MaterialTheme.typography.titleSmall)
                    Text(strings.aboutBody, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onLogout,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.logout)
                    }
                    Button(
                        onClick = { showDeleteDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = FriendRoseDanger),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteAccount)
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(strings.deleteAccount) },
            text = { Text(strings.deleteAccountWarning) },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(strings.cancel) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FriendRoseDanger),
                ) {
                    Text(strings.confirmDelete)
                }
            },
        )
    }
}

@Composable
private fun SettingsCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StatusLine(label: String, configured: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            text = if (configured) "Configured" else "Needs Setup",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (configured) FriendEmeraldOnline else MaterialTheme.colorScheme.error,
        )
    }
}
