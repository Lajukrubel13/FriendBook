package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.FriendEmeraldOnline
import com.example.ui.theme.FriendRoseDanger

private enum class SettingsSubPage(val defaultTitle: String) {
    ROOT("Settings and privacy"),
    MANAGE_POSTS("Manage posts"),
    CONTENT_PREFERENCES("Content preferences"),
    NOTIFICATIONS("Notifications"),
    ACCOUNT("Account"),
    SECURITY_PRIVACY("Security and permissions"),
    ANALYTICS("Analytics"),
    CONNECTION("Connection status"),
    HELP_ABOUT("Help and about"),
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
    profile: UserProfile? = null,
    email: String? = null,
    friendsCount: Int = 0,
    blockedCount: Int = 0,
    myPosts: List<SocialPost> = emptyList(),
    myReels: List<ReelItem> = emptyList(),
    myStories: List<StoryNote> = emptyList(),
    onSaveProfile: (String, String, String, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onDeletePost: (String) -> Unit = {},
    onDeleteReel: (String) -> Unit = {},
    onDeleteStory: (String) -> Unit = {},
    onOpenFriends: () -> Unit = onBack,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    var currentPage by remember { mutableStateOf(SettingsSubPage.ROOT) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (currentPage == SettingsSubPage.ROOT) onBack() else currentPage = SettingsSubPage.ROOT
    }

    val headerTitle = when (currentPage) {
        SettingsSubPage.ROOT -> "Settings and privacy"
        SettingsSubPage.NOTIFICATIONS -> strings.notificationSettings
        SettingsSubPage.HELP_ABOUT -> strings.helpSupport
        else -> currentPage.defaultTitle
    }

    val themeLabel = when (preferences.themeMode) {
        AppThemeMode.SYSTEM -> strings.themeSystem
        AppThemeMode.LIGHT -> strings.themeLight
        AppThemeMode.DARK -> strings.themeDark
    }

    val privacyLabel = if (profile?.allowFriendRequests != false) "Public" else "Private"

    val shareProfileAction: () -> Unit = {
        val displayName = profile?.displayName ?: "FriendBook User"
        val handle = profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
        val code = profile?.uniqueCode?.takeIf { it.isNotBlank() }?.let { "\nID: $it" }.orEmpty()
        val shareText = "Connect with $displayName $handle on FriendBook!$code".trim()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Share profile"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Centered TikTok-style top app bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            IconButton(
                onClick = {
                    if (currentPage == SettingsSubPage.ROOT) onBack()
                    else currentPage = SettingsSubPage.ROOT
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .testTag("settings_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = headerTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp),
            )
        }

        when (currentPage) {
            SettingsSubPage.ROOT -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Top primary grouped card (matches TikTok screenshot)
                    item {
                        TikTokSettingsGroup {
                            TikTokSettingsRow(
                                icon = Icons.Rounded.VideoLibrary,
                                label = "Manage posts",
                                trailingText = (myPosts.size + myReels.size).takeIf { it > 0 }?.toString(),
                                testTag = "settings_manage_posts",
                                onClick = { currentPage = SettingsSubPage.MANAGE_POSTS },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Palette,
                                label = "Content preferences",
                                trailingText = "$themeLabel • ${preferences.language.code.uppercase()}",
                                testTag = "settings_content_prefs",
                                onClick = { currentPage = SettingsSubPage.CONTENT_PREFERENCES },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Language,
                                label = strings.languageSettings,
                                trailingText = preferences.language.displayLabel,
                                testTag = "settings_language_row",
                                onClick = { currentPage = SettingsSubPage.CONTENT_PREFERENCES },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Notifications,
                                label = strings.notificationSettings,
                                testTag = "settings_notifications_row",
                                onClick = { currentPage = SettingsSubPage.NOTIFICATIONS },
                            )
                        }
                    }

                    // Account section
                    item {
                        TikTokSettingsSectionLabel("Account")
                        TikTokSettingsGroup {
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Person,
                                label = "Account",
                                trailingText = profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" },
                                testTag = "settings_account_row",
                                onClick = { currentPage = SettingsSubPage.ACCOUNT },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Shield,
                                label = "Security and permissions",
                                testTag = "settings_security_row",
                                onClick = { currentPage = SettingsSubPage.SECURITY_PRIVACY },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.ShowChart,
                                label = "Analytics",
                                testTag = "settings_analytics_row",
                                onClick = { currentPage = SettingsSubPage.ANALYTICS },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Share,
                                label = "Share profile",
                                testTag = "settings_share_profile_row",
                                onClick = shareProfileAction,
                            )
                        }
                    }

                    // Visibility section
                    item {
                        TikTokSettingsSectionLabel("Visibility")
                        TikTokSettingsGroup {
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Lock,
                                label = "Private account",
                                trailingText = privacyLabel,
                                testTag = "settings_privacy_row",
                                onClick = { currentPage = SettingsSubPage.SECURITY_PRIVACY },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Star,
                                label = strings.tabFriends,
                                trailingText = friendsCount.toString(),
                                testTag = "settings_friends_row",
                                onClick = onOpenFriends,
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Block,
                                label = strings.blockedUsersTitle,
                                trailingText = blockedCount.toString(),
                                testTag = "settings_blocked_row",
                                onClick = onOpenBlockedUsers,
                            )
                        }
                    }

                    // Support & About section
                    item {
                        TikTokSettingsSectionLabel("Support & About")
                        TikTokSettingsGroup {
                            TikTokSettingsRow(
                                icon = Icons.Rounded.Info,
                                label = strings.backendStatusTitle,
                                testTag = "settings_connection_row",
                                onClick = { currentPage = SettingsSubPage.CONNECTION },
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.HelpOutline,
                                label = strings.helpSupport,
                                testTag = "settings_help_row",
                                onClick = { currentPage = SettingsSubPage.HELP_ABOUT },
                            )
                        }
                    }

                    // Login section
                    item {
                        TikTokSettingsSectionLabel("Login")
                        TikTokSettingsGroup {
                            TikTokSettingsRow(
                                icon = Icons.AutoMirrored.Rounded.Logout,
                                label = strings.logout,
                                showChevron = false,
                                testTag = "settings_logout_row",
                                onClick = onLogout,
                            )
                            SettingsRowDivider()
                            TikTokSettingsRow(
                                icon = Icons.Rounded.DeleteForever,
                                label = strings.deleteAccount,
                                tintColor = FriendRoseDanger,
                                showChevron = false,
                                testTag = "settings_delete_account_row",
                                onClick = { showDeleteDialog = true },
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            SettingsSubPage.MANAGE_POSTS -> {
                ManagePostsSubPage(
                    myPosts = myPosts,
                    myReels = myReels,
                    myStories = myStories,
                    onDeletePost = onDeletePost,
                    onDeleteReel = onDeleteReel,
                    onDeleteStory = onDeleteStory,
                )
            }

            SettingsSubPage.CONTENT_PREFERENCES -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        TikTokSettingsSectionLabel(strings.languageSettings)
                        TikTokSettingsGroup {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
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
                    }
                    item {
                        TikTokSettingsSectionLabel(strings.themeSettings)
                        TikTokSettingsGroup {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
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
                    }
                }
            }

            SettingsSubPage.NOTIFICATIONS -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    item {
                        TikTokSettingsSectionLabel("Push notifications")
                        TikTokSettingsGroup {
                            TikTokSettingsToggleRow(strings.msgAlerts, preferences.pushMessagesEnabled) {
                                onUpdateNotifications(it, null, null, null)
                            }
                            SettingsRowDivider()
                            TikTokSettingsToggleRow(strings.friendAlerts, preferences.pushFriendsEnabled) {
                                onUpdateNotifications(null, it, null, null)
                            }
                            SettingsRowDivider()
                            TikTokSettingsToggleRow(strings.callAlerts, preferences.pushCallsEnabled) {
                                onUpdateNotifications(null, null, it, null)
                            }
                            SettingsRowDivider()
                            TikTokSettingsToggleRow(strings.groupAlerts, preferences.pushGroupsEnabled) {
                                onUpdateNotifications(null, null, null, it)
                            }
                        }
                    }
                }
            }

            SettingsSubPage.ACCOUNT -> {
                AccountSettingsSubPage(
                    profile = profile,
                    email = email,
                    onSaveProfile = onSaveProfile,
                    onDeleteClick = { showDeleteDialog = true },
                )
            }

            SettingsSubPage.SECURITY_PRIVACY -> {
                SecurityPrivacySubPage(
                    profile = profile,
                    blockedCount = blockedCount,
                    onSaveProfile = onSaveProfile,
                    onOpenBlockedUsers = onOpenBlockedUsers,
                )
            }

            SettingsSubPage.ANALYTICS -> {
                AnalyticsSubPage(
                    myPosts = myPosts,
                    myReels = myReels,
                    friendsCount = friendsCount,
                )
            }

            SettingsSubPage.CONNECTION -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        TikTokSettingsSectionLabel(strings.backendStatusTitle)
                        TikTokSettingsGroup {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                StatusLine("Firebase Firestore", true)
                                StatusLine("Google Sign-In", true)
                                StatusLine("Custom TURN Relay", AppBackendConfig.isTurnConfigured)
                                Spacer(Modifier.height(4.dp))
                                BackendSetupBanner(
                                    isConfigured = false,
                                    checking = checkingConnection,
                                    checkResult = connectionCheck,
                                    onTestConnection = onTestConnection,
                                )
                            }
                        }
                    }
                }
            }

            SettingsSubPage.HELP_ABOUT -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        TikTokSettingsSectionLabel(strings.helpSupport)
                        TikTokSettingsGroup {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = strings.helpSupportBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                Text(
                                    text = strings.aboutTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = strings.aboutBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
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
private fun ManagePostsSubPage(
    myPosts: List<SocialPost>,
    myReels: List<ReelItem>,
    myStories: List<StoryNote>,
    onDeletePost: (String) -> Unit,
    onDeleteReel: (String) -> Unit,
    onDeleteStory: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var tab by remember { mutableIntStateOf(0) } // 0=Posts, 1=Reels, 2=Stories
    var pendingDelete by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = tab == 0,
                onClick = { tab = 0 },
                label = { Text("${strings.feedTab} (${myPosts.size})") },
            )
            FilterChip(
                selected = tab == 1,
                onClick = { tab = 1 },
                label = { Text("${strings.reelsTitle} (${myReels.size})") },
            )
            FilterChip(
                selected = tab == 2,
                onClick = { tab = 2 },
                label = { Text("${strings.storiesTitle} (${myStories.size})") },
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (tab) {
                0 -> if (myPosts.isEmpty()) {
                    item { EmptySettingsHint(strings.noPostsTitle) }
                } else {
                    items(myPosts, key = { it.id }) { post ->
                        ManageItemCard(
                            title = post.content,
                            subtitle = "${post.likeUids.size} likes • ${post.commentCount} comments",
                            thumbnailUrl = if (post.hasImage) post.mediaUrl else null,
                            styleKey = post.styleKey,
                            onDelete = {
                                pendingDelete = Triple("Delete post?", post.content) { onDeletePost(post.id) }
                            },
                        )
                    }
                }

                1 -> if (myReels.isEmpty()) {
                    item { EmptySettingsHint(strings.noReelsTitle) }
                } else {
                    items(myReels, key = { it.id }) { reel ->
                        ManageItemCard(
                            title = reel.caption,
                            subtitle = "${reel.viewCount} views • ${reel.likeUids.size} likes",
                            thumbnailUrl = reel.thumbnailUrl,
                            styleKey = reel.styleKey,
                            onDelete = {
                                pendingDelete = Triple("Delete reel?", reel.caption) { onDeleteReel(reel.id) }
                            },
                        )
                    }
                }

                else -> if (myStories.isEmpty()) {
                    item { EmptySettingsHint("No active stories") }
                } else {
                    items(myStories, key = { it.id }) { story ->
                        ManageItemCard(
                            title = story.text,
                            subtitle = "${story.viewerUids.size} views",
                            thumbnailUrl = null,
                            styleKey = story.styleKey,
                            onDelete = {
                                pendingDelete = Triple("Delete story?", story.text) { onDeleteStory(story.id) }
                            },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { (title, body, action) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(title) },
            text = { Text(body, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(strings.cancel) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        action()
                        pendingDelete = null
                    },
                ) {
                    Text(strings.delete, color = FriendRoseDanger)
                }
            },
        )
    }
}

@Composable
private fun ManageItemCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    styleKey: String,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(socialGradientFor(styleKey)),
            ) {
                if (!thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = resolveImageModel(thumbnailUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete",
                    tint = FriendRoseDanger,
                )
            }
        }
    }
}

@Composable
private fun AccountSettingsSubPage(
    profile: UserProfile?,
    email: String?,
    onSaveProfile: (String, String, String, Boolean, Boolean, Boolean) -> Unit,
    onDeleteClick: () -> Unit,
) {
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    var fullName by remember(profile?.id, profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var username by remember(profile?.id, profile?.username) { mutableStateOf(profile?.username.orEmpty()) }
    var bio by remember(profile?.id, profile?.bio) { mutableStateOf(profile?.bio.orEmpty()) }
    var copied by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TikTokSettingsSectionLabel("Account information")
            TikTokSettingsGroup {
                if (!email.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Email", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SettingsRowDivider()
                }
                if (!profile?.uniqueCode.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                clipboard.setText(AnnotatedString(profile!!.uniqueCode))
                                copied = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings.friendBookId, style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = profile!!.uniqueCode,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = if (copied) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                contentDescription = strings.copyId,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        item {
            TikTokSettingsSectionLabel("Edit profile info")
            TikTokSettingsGroup {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text(strings.fullName) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' || c == '.' } },
                        label = { Text(strings.username) },
                        prefix = { Text("@") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text(strings.bio) },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            onSaveProfile(
                                fullName,
                                username,
                                bio,
                                profile?.showOnlineStatus ?: true,
                                profile?.showLastSeen ?: true,
                                profile?.allowFriendRequests ?: true,
                            )
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_save_account_button"),
                    ) {
                        Text(strings.save)
                    }
                }
            }
        }
        item {
            TikTokSettingsGroup {
                TikTokSettingsRow(
                    icon = Icons.Rounded.DeleteForever,
                    label = strings.deleteAccount,
                    tintColor = FriendRoseDanger,
                    showChevron = false,
                    onClick = onDeleteClick,
                )
            }
        }
    }
}

@Composable
private fun SecurityPrivacySubPage(
    profile: UserProfile?,
    blockedCount: Int,
    onSaveProfile: (String, String, String, Boolean, Boolean, Boolean) -> Unit,
    onOpenBlockedUsers: () -> Unit,
) {
    val strings = LocalStrings.current
    var showOnline by remember(profile?.id, profile?.showOnlineStatus) { mutableStateOf(profile?.showOnlineStatus ?: true) }
    var showLastSeen by remember(profile?.id, profile?.showLastSeen) { mutableStateOf(profile?.showLastSeen ?: true) }
    var allowRequests by remember(profile?.id, profile?.allowFriendRequests) { mutableStateOf(profile?.allowFriendRequests ?: true) }

    val persist: (Boolean, Boolean, Boolean) -> Unit = { online, lastSeen, requests ->
        onSaveProfile(
            profile?.fullName.orEmpty(),
            profile?.username.orEmpty(),
            profile?.bio.orEmpty(),
            online,
            lastSeen,
            requests,
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TikTokSettingsSectionLabel(strings.privacySettings)
            TikTokSettingsGroup {
                TikTokSettingsToggleRow(strings.showOnlineToggle, showOnline) {
                    showOnline = it
                    persist(it, showLastSeen, allowRequests)
                }
                SettingsRowDivider()
                TikTokSettingsToggleRow(strings.showLastSeenToggle, showLastSeen) {
                    showLastSeen = it
                    persist(showOnline, it, allowRequests)
                }
                SettingsRowDivider()
                TikTokSettingsToggleRow(strings.allowRequestsToggle, allowRequests) {
                    allowRequests = it
                    persist(showOnline, showLastSeen, it)
                }
            }
        }
        item {
            TikTokSettingsSectionLabel("Interactions")
            TikTokSettingsGroup {
                TikTokSettingsRow(
                    icon = Icons.Rounded.Block,
                    label = strings.blockedUsersTitle,
                    trailingText = blockedCount.toString(),
                    onClick = onOpenBlockedUsers,
                )
            }
        }
    }
}

@Composable
private fun AnalyticsSubPage(
    myPosts: List<SocialPost>,
    myReels: List<ReelItem>,
    friendsCount: Int,
) {
    val totalViews = remember(myReels) { myReels.sumOf { it.viewCount } }
    val totalLikes = remember(myPosts, myReels) {
        myPosts.sumOf { it.likeUids.size.toLong() } + myReels.sumOf { it.likeUids.size.toLong() }
    }
    val totalComments = remember(myPosts, myReels) {
        myPosts.sumOf { it.commentCount } + myReels.sumOf { it.commentCount }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TikTokSettingsSectionLabel("Overview")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnalyticsMetricCard("Reel views", formatCompactCount(totalViews), Modifier.weight(1f))
                AnalyticsMetricCard("Total likes", formatCompactCount(totalLikes), Modifier.weight(1f))
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnalyticsMetricCard("Comments", formatCompactCount(totalComments), Modifier.weight(1f))
                AnalyticsMetricCard("Friends", friendsCount.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnalyticsMetricCard("Posts", myPosts.size.toString(), Modifier.weight(1f))
                AnalyticsMetricCard("Reels", myReels.size.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AnalyticsMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun TikTokSettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 10.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
internal fun TikTokSettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun TikTokSettingsRow(
    icon: ImageVector,
    label: String,
    trailingText: String? = null,
    tintColor: Color = MaterialTheme.colorScheme.onSurface,
    showChevron: Boolean = true,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (tintColor == FriendRoseDanger) FriendRoseDanger else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = tintColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun TikTokSettingsToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SettingsRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = Modifier.padding(start = 52.dp, end = 16.dp),
    )
}

@Composable
private fun EmptySettingsHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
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

@Composable
private fun StatusLine(label: String, configured: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = if (configured) "Configured" else "Needs Setup",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (configured) FriendEmeraldOnline else MaterialTheme.colorScheme.error,
        )
    }
}
