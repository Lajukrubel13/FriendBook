package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppLanguage
import com.example.data.model.AppThemeMode
import com.example.ui.components.FriendBookLogoMark
import com.example.ui.components.OfflineBanner
import com.example.ui.localization.LocalStrings
import com.example.ui.localization.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallOverlayScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FriendBluePrimary
import com.example.ui.theme.FriendBookTheme
import com.example.ui.viewmodel.MainViewModel

private data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val tag: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            FriendBookAppRoot(vm)
        }
    }
}

@Composable
private fun FriendBookAppRoot(vm: MainViewModel) {
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val sessionInitialized by vm.sessionInitialized.collectAsStateWithLifecycle()
    val currentProfile by vm.currentProfile.collectAsStateWithLifecycle()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val messagesByConversation by vm.messagesByConversation.collectAsStateWithLifecycle()
    val friends by vm.friends.collectAsStateWithLifecycle()
    val incomingRequests by vm.incomingRequests.collectAsStateWithLifecycle()
    val sentRequests by vm.sentRequests.collectAsStateWithLifecycle()
    val blockedUsers by vm.blockedUsers.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val callHistory by vm.callHistory.collectAsStateWithLifecycle()
    val isOnlineNetwork by vm.isOnlineNetwork.collectAsStateWithLifecycle()
    val isRealtimeConnected by vm.isRealtimeConnected.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val feedback by vm.feedbackMessage.collectAsStateWithLifecycle()
    val authError by vm.authError.collectAsStateWithLifecycle()
    val verificationEmail by vm.verificationEmail.collectAsStateWithLifecycle()
    val connectionCheck by vm.connectionCheck.collectAsStateWithLifecycle()
    val checkingConnection by vm.checkingConnection.collectAsStateWithLifecycle()
    val searchResults by vm.searchResults.collectAsStateWithLifecycle()
    val isSearching by vm.isSearching.collectAsStateWithLifecycle()
    val typingByConv by vm.typingByConversation.collectAsStateWithLifecycle()
    val activeCall by vm.activeCall.collectAsStateWithLifecycle()
    val groupMembersMap by vm.groupMembers.collectAsStateWithLifecycle()
    val isRecordingVoice by vm.isRecordingVoice.collectAsStateWithLifecycle()

    val isDark = when (prefs.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val strings = stringsFor(prefs.language)
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(session) {
        if (session != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(feedback) {
        if (!feedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedback!!)
            vm.clearFeedback()
        }
    }

    FriendBookTheme(darkTheme = isDark, isBengali = prefs.language == AppLanguage.BENGALI) {
        CompositionLocalProvider(LocalStrings provides strings) {
            var selectedTab by remember { mutableIntStateOf(0) }
            var friendsInitialTab by remember { mutableIntStateOf(0) }
            var openConversationId by remember { mutableStateOf<String?>(null) }
            var showSettingsScreen by remember { mutableStateOf(false) }

            val unreadNotifications = notifications.count { !it.isRead }
            val unreadChats = conversations.count { it.unreadCount > 0 }

            val navItems = listOf(
                NavTabItem(strings.navHome, Icons.Rounded.Home, Icons.Outlined.Home, 0, "nav_home"),
                NavTabItem(strings.navChats, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, unreadChats, "nav_chats"),
                NavTabItem(strings.navFriends, Icons.Rounded.People, Icons.Outlined.PeopleOutline, incomingRequests.size, "nav_friends"),
                NavTabItem(strings.navNotifications, Icons.Rounded.Notifications, Icons.Outlined.Notifications, unreadNotifications, "nav_notifications"),
                NavTabItem(strings.navProfile, Icons.Rounded.Person, Icons.Outlined.PersonOutline, 0, "nav_profile"),
            )

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    !sessionInitialized -> {
                        // Branded Splash Screen
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(FriendBluePrimary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                FriendBookLogoMark(size = 86.dp)
                                Text(
                                    text = strings.appTitle,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                )
                                CircularProgressIndicator(color = Color.White)
                            }
                        }
                    }

                    session == null -> {
                        AuthScreen(
                            language = prefs.language,
                            busy = busy,
                            authError = authError,
                            verificationEmail = verificationEmail,
                            checkingConnection = checkingConnection,
                            connectionCheck = connectionCheck,
                            onToggleLanguage = {
                                vm.setLanguage(if (prefs.language == AppLanguage.ENGLISH) AppLanguage.BENGALI else AppLanguage.ENGLISH)
                            },
                            onSignIn = vm::signIn,
                            onSignUp = vm::signUp,
                            onGoogleIdToken = vm::signInWithGoogleIdToken,
                            onGoogleError = vm::reportAuthError,
                            onForgotPassword = vm::sendPasswordReset,
                            onResendVerification = vm::resendVerification,
                            onDismissVerification = vm::clearVerificationNotice,
                            onTestConnection = vm::testConnection,
                            onClearError = vm::clearAuthError,
                        )
                    }

                    showSettingsScreen -> {
                        SettingsScreen(
                            preferences = prefs,
                            checkingConnection = checkingConnection,
                            connectionCheck = connectionCheck,
                            onBack = { showSettingsScreen = false },
                            onSetTheme = vm::setThemeMode,
                            onSetLanguage = vm::setLanguage,
                            onUpdateNotifications = vm::updateNotificationPrefs,
                            onTestConnection = vm::testConnection,
                            onOpenBlockedUsers = {
                                showSettingsScreen = false
                                friendsInitialTab = 4
                                selectedTab = 2
                            },
                            onLogout = {
                                showSettingsScreen = false
                                vm.logout()
                            },
                            onDeleteAccount = {
                                showSettingsScreen = false
                                vm.deleteAccount()
                            },
                        )
                    }

                    openConversationId != null -> {
                        val conv = conversations.firstOrNull { it.id == openConversationId }
                        if (conv != null) {
                            ChatThreadScreen(
                                conversation = conv,
                                myUserId = session!!.user.id,
                                messages = messagesByConversation[conv.id].orEmpty(),
                                friends = friends,
                                groupMembers = groupMembersMap[conv.id].orEmpty(),
                                isPeerTyping = typingByConv[conv.id].orEmpty().isNotEmpty(),
                                isRecordingVoice = isRecordingVoice,
                                onBack = { openConversationId = null },
                                onLoadMembers = { vm.loadGroupMembers(conv.id) },
                                onSendText = { text, replyId -> vm.sendTextMessage(conv.id, text, replyId) },
                                onSendAttachment = { uri, type -> vm.sendAttachment(conv.id, uri, type) },
                                onToggleVoiceRecord = { vm.toggleVoiceRecording(conv.id) },
                                onEditMessage = { msg, text -> vm.editMessage(conv.id, msg, text) },
                                onDeleteMessage = { msgId -> vm.deleteMessage(conv.id, msgId) },
                                onTypingChanged = { typing -> vm.notifyTyping(conv.id, typing) },
                                onStartCall = { peer, type -> vm.startCall(peer, conv.id, type) },
                                onAddGroupMember = { uid -> vm.addGroupMember(conv.id, uid) },
                                onRemoveGroupMember = { uid -> vm.removeGroupMember(conv.id, uid) },
                                onLeaveGroup = {
                                    vm.removeGroupMember(conv.id, session!!.user.id) {
                                        openConversationId = null
                                    }
                                },
                            )
                        } else {
                            openConversationId = null
                        }
                    }

                    else -> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 700.dp
                            Scaffold(
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                bottomBar = {
                                    if (!useRail) {
                                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                            navItems.forEachIndexed { idx, item ->
                                                val selected = selectedTab == idx
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { selectedTab = idx },
                                                    icon = {
                                                        BadgedBox(badge = {
                                                            if (item.badgeCount > 0) {
                                                                Badge { Text(item.badgeCount.coerceAtMost(99).toString()) }
                                                            }
                                                        }) {
                                                            Icon(
                                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                                contentDescription = item.label,
                                                            )
                                                        }
                                                    },
                                                    label = { Text(item.label, maxLines = 1) },
                                                    modifier = Modifier.testTag(item.tag),
                                                )
                                            }
                                        }
                                    }
                                },
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = innerPadding.calculateBottomPadding()),
                                ) {
                                    if (useRail) {
                                        NavigationRail(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxHeight().statusBarsPadding(),
                                        ) {
                                            Spacer(Modifier.height(12.dp))
                                            FriendBookLogoMark(size = 38.dp)
                                            Spacer(Modifier.height(20.dp))
                                            navItems.forEachIndexed { idx, item ->
                                                val selected = selectedTab == idx
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = { selectedTab = idx },
                                                    icon = {
                                                        BadgedBox(badge = {
                                                            if (item.badgeCount > 0) {
                                                                Badge { Text(item.badgeCount.coerceAtMost(99).toString()) }
                                                            }
                                                        }) {
                                                            Icon(
                                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                                contentDescription = item.label,
                                                            )
                                                        }
                                                    },
                                                    label = { Text(item.label) },
                                                )
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .statusBarsPadding(),
                                    ) {
                                        OfflineBanner(isOffline = !isOnlineNetwork)
                                        when (selectedTab) {
                                            0 -> HomeScreen(
                                                currentProfile = currentProfile,
                                                friends = friends,
                                                conversations = conversations,
                                                unreadNotificationCount = unreadNotifications,
                                                isRealtimeConnected = isRealtimeConnected,
                                                onSearchClick = { friendsInitialTab = 3; selectedTab = 2 },
                                                onNotificationsClick = { selectedTab = 3 },
                                                onSettingsClick = { showSettingsScreen = true },
                                                onProfileClick = { selectedTab = 4 },
                                                onFriendClick = { f ->
                                                    vm.openDirectChat(f.id) { cid ->
                                                        openConversationId = cid
                                                    }
                                                },
                                                onConversationClick = { conv ->
                                                    vm.openConversationMessages(conv.id)
                                                    openConversationId = conv.id
                                                },
                                            )
                                            1 -> ChatsScreen(
                                                conversations = conversations,
                                                friends = friends,
                                                onConversationClick = { conv ->
                                                    vm.openConversationMessages(conv.id)
                                                    openConversationId = conv.id
                                                },
                                                onCreateGroup = { name, photoUri, memberIds ->
                                                    vm.createGroup(name, photoUri, memberIds) { created ->
                                                        vm.openConversationMessages(created.id)
                                                        openConversationId = created.id
                                                    }
                                                },
                                                onDiscoverClick = { friendsInitialTab = 3; selectedTab = 2 },
                                            )
                                            2 -> FriendsScreen(
                                                initialTab = friendsInitialTab,
                                                friends = friends,
                                                incomingRequests = incomingRequests,
                                                sentRequests = sentRequests,
                                                blockedUsers = blockedUsers,
                                                searchResults = searchResults,
                                                isSearching = isSearching,
                                                onSearchQuery = vm::searchUsers,
                                                onSendRequest = vm::sendFriendRequest,
                                                onAcceptRequest = vm::acceptFriendRequest,
                                                onRejectRequest = vm::rejectFriendRequest,
                                                onCancelRequest = vm::cancelFriendRequest,
                                                onMessageUser = { user ->
                                                    vm.openDirectChat(user.id) { cid -> openConversationId = cid }
                                                },
                                                onCallUser = { peer, type -> vm.startCall(peer, null, type) },
                                                onRemoveFriend = vm::removeFriend,
                                                onBlockUser = vm::blockUser,
                                                onUnblockUser = vm::unblockUser,
                                                onReportUser = vm::reportUser,
                                            )
                                            3 -> NotificationsScreen(
                                                myUserId = session!!.user.id,
                                                notifications = notifications,
                                                callHistory = callHistory,
                                                onMarkRead = vm::markNotificationRead,
                                                onMarkAllRead = vm::markAllNotificationsRead,
                                                onRedial = { peer, type -> vm.startCall(peer, null, type) },
                                            )
                                            4 -> ProfileScreen(
                                                profile = currentProfile,
                                                email = session?.user?.email,
                                                onUploadPhoto = vm::uploadProfilePhoto,
                                                onSaveProfile = vm::saveProfile,
                                                onOpenSettings = { showSettingsScreen = true },
                                                onLogout = vm::logout,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active / Incoming Call Overlay
                AnimatedVisibility(visible = activeCall != null) {
                    activeCall?.let { call ->
                        CallOverlayScreen(
                            call = call,
                            onAccept = vm::acceptActiveCall,
                            onReject = { vm.endActiveCall(reject = true) },
                            onEnd = { vm.endActiveCall(reject = false) },
                            onToggleMute = vm::toggleCallMute,
                            onToggleCamera = vm::toggleCallCamera,
                            onSwitchCamera = vm::switchCallCamera,
                        )
                    }
                }

                // Global Snackbar on Auth screen too
                if (session == null && sessionInitialized) {
                    Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                        SnackbarHost(snackbarHostState)
                    }
                }
            }
        }
    }
}
