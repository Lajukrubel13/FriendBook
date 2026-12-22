package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.SessionPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.repository.FriendBookRepository
import com.example.data.repository.SocialRepository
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
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.theme.FriendBluePrimary
import com.example.ui.theme.FriendBookTheme
import com.example.ui.viewmodel.FriendBookViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val tag: String,
)

class MainActivity : ComponentActivity() {
    private val _pendingNotifNav = MutableStateFlow<Pair<String, String?>?>(null)
    private val pendingNotifNav: StateFlow<Pair<String, String?>?> = _pendingNotifNav.asStateFlow()

    companion object {
        const val EXTRA_NOTIF_TYPE = "extra_notif_type"
        const val EXTRA_NOTIF_REF_ID = "extra_notif_ref_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWakeUp()
        enableEdgeToEdge()
        captureNotificationIntent(intent)
        setContent {
            val pendingNav by pendingNotifNav.collectAsState()
            FriendBookAppGate(
                pendingNotifNav = pendingNav,
                onConsumePendingNotifNav = { _pendingNotifNav.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureNotificationIntent(intent)
    }

    private fun configureLockScreenWakeUp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun captureNotificationIntent(intent: Intent?) {
        val type = intent?.getStringExtra(EXTRA_NOTIF_TYPE)
        if (!type.isNullOrBlank()) {
            val refId = intent.getStringExtra(EXTRA_NOTIF_REF_ID)
            _pendingNotifNav.value = type to refId
            intent.removeExtra(EXTRA_NOTIF_TYPE)
            intent.removeExtra(EXTRA_NOTIF_REF_ID)
        }
    }
}

@Composable
private fun FriendBookAppGate(
    pendingNotifNav: Pair<String, String?>?,
    onConsumePendingNotifNav: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val preferencesStore = remember(appContext) { SessionPreferences(appContext) }
    val prefs by preferencesStore.preferencesFlow.collectAsState(initial = AppPreferences())

    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }
    var authChecked by remember { mutableStateOf(false) }
    var pendingSignUpName by remember { mutableStateOf<String?>(null) }
    var pendingSignUpUsername by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(context)
        }
        currentUser = auth.currentUser
        authChecked = true
    }

    val isDark = when (prefs.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val strings = stringsFor(prefs.language)

    FriendBookTheme(darkTheme = isDark, isBengali = prefs.language == AppLanguage.BENGALI) {
        CompositionLocalProvider(LocalStrings provides strings) {
            when {
                !authChecked -> {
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

                currentUser == null -> {
                    AuthScreen(
                        language = prefs.language,
                        onToggleLanguage = {
                            val next = if (prefs.language == AppLanguage.ENGLISH) AppLanguage.BENGALI else AppLanguage.ENGLISH
                            scope.launch { preferencesStore.setLanguage(next) }
                        },
                        onSignUpProfileReady = { fullName, username ->
                            pendingSignUpName = fullName
                            pendingSignUpUsername = username
                        },
                    )
                }

                else -> {
                    val user = currentUser!!
                    key(user.uid) {
                        AuthenticatedFriendBookApp(
                            userId = user.uid,
                            userEmail = user.email,
                            initialFullName = pendingSignUpName,
                            initialUsername = pendingSignUpUsername,
                            prefs = prefs,
                            pendingNotifNav = pendingNotifNav,
                            onConsumePendingNotifNav = onConsumePendingNotifNav,
                            onSignOut = {
                                pendingSignUpName = null
                                pendingSignUpUsername = null
                                scope.launch {
                                    withContext(NonCancellable) {
                                        try {
                                            CredentialManager.create(appContext)
                                                .clearCredentialState(ClearCredentialStateRequest())
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            Log.w("Auth", "Failed to clear credential state", e)
                                        }
                                        auth.signOut()
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedFriendBookApp(
    userId: String,
    userEmail: String?,
    initialFullName: String?,
    initialUsername: String?,
    prefs: AppPreferences,
    pendingNotifNav: Pair<String, String?>?,
    onConsumePendingNotifNav: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val strings = LocalStrings.current

    val vm: FriendBookViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val db = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
                val repository = FriendBookRepository(
                    context = appContext,
                    db = db,
                    auth = Firebase.auth,
                )
                val socialRepository = SocialRepository(
                    db = db,
                    auth = Firebase.auth,
                )
                FriendBookViewModel(
                    appContext = appContext,
                    repository = repository,
                    socialRepository = socialRepository,
                    currentUserId = userId,
                    initialFullName = initialFullName,
                    initialUsername = initialUsername,
                )
            }
        },
    )

    val currentProfile by vm.currentProfile.collectAsStateWithLifecycle()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val activeMessages by vm.activeMessages.collectAsStateWithLifecycle()
    val activeTypingUsers by vm.activeTypingUsers.collectAsStateWithLifecycle()
    val friends by vm.friends.collectAsStateWithLifecycle()
    val incomingRequests by vm.incomingRequests.collectAsStateWithLifecycle()
    val sentRequests by vm.sentRequests.collectAsStateWithLifecycle()
    val blockedUsers by vm.blockedUsers.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val callHistory by vm.callHistory.collectAsStateWithLifecycle()
    val isOnlineNetwork by vm.isOnlineNetwork.collectAsStateWithLifecycle()
    val isRealtimeConnected by vm.isRealtimeConnected.collectAsStateWithLifecycle()
    val feedback by vm.feedbackMessage.collectAsStateWithLifecycle()
    val connectionCheck by vm.connectionCheck.collectAsStateWithLifecycle()
    val checkingConnection by vm.checkingConnection.collectAsStateWithLifecycle()
    val searchResults by vm.searchResults.collectAsStateWithLifecycle()
    val isSearching by vm.isSearching.collectAsStateWithLifecycle()
    val activeCall by vm.activeCall.collectAsStateWithLifecycle()
    val groupMembersMap by vm.groupMembers.collectAsStateWithLifecycle()
    val isRecordingVoice by vm.isRecordingVoice.collectAsStateWithLifecycle()
    val posts by vm.posts.collectAsStateWithLifecycle()
    val stories by vm.stories.collectAsStateWithLifecycle()
    val activePostComments by vm.activePostComments.collectAsStateWithLifecycle()
    val suggestedUsers by vm.suggestedUsers.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(userId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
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

    // Keep screen awake during active/incoming calls
    val hasActiveCall = activeCall != null
    DisposableEffect(context, hasActiveCall) {
        val window = (context as? Activity)?.window
        if (hasActiveCall) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (hasActiveCall) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var friendsInitialTab by remember { mutableIntStateOf(0) }
    var notificationsInitialTab by remember { mutableIntStateOf(0) }
    var notificationsNavToken by remember { mutableIntStateOf(0) }
    var openConversationId by remember { mutableStateOf<String?>(null) }
    var pendingOpenConversationId by remember { mutableStateOf<String?>(null) }
    var showSettingsScreen by remember { mutableStateOf(false) }

    val handleNotificationNavigation: (String, String?) -> Unit = { type, refId ->
        showSettingsScreen = false
        when (type) {
            "friend_request" -> {
                openConversationId = null
                pendingOpenConversationId = null
                friendsInitialTab = 1
                selectedTab = 2
            }
            "friend_accepted" -> {
                openConversationId = null
                pendingOpenConversationId = null
                friendsInitialTab = 0
                selectedTab = 2
            }
            "message", "group_update" -> {
                if (!refId.isNullOrBlank()) {
                    if (conversations.any { it.id == refId }) {
                        openConversationId = refId
                        pendingOpenConversationId = null
                    } else {
                        pendingOpenConversationId = refId
                        selectedTab = 1
                    }
                } else {
                    openConversationId = null
                    selectedTab = 1
                }
            }
            "incoming_call" -> {
                if (activeCall == null) {
                    openConversationId = null
                    pendingOpenConversationId = null
                    notificationsInitialTab = 1
                    notificationsNavToken++
                    selectedTab = 3
                }
            }
        }
    }

    LaunchedEffect(pendingNotifNav) {
        if (pendingNotifNav != null) {
            handleNotificationNavigation(pendingNotifNav.first, pendingNotifNav.second)
            onConsumePendingNotifNav()
        }
    }

    LaunchedEffect(pendingOpenConversationId, conversations) {
        val targetId = pendingOpenConversationId
        if (!targetId.isNullOrBlank() && conversations.any { it.id == targetId }) {
            openConversationId = targetId
            pendingOpenConversationId = null
        }
    }

    LaunchedEffect(openConversationId) {
        vm.setOpenConversation(openConversationId)
    }

    val unreadNotifications = notifications.count { !it.isRead }
    val unreadChats = conversations.count { it.unreadCount > 0 }

    val navItems = listOf(
        NavTabItem(strings.navHome, Icons.Rounded.Home, Icons.Outlined.Home, 0, "nav_home"),
        NavTabItem(strings.navChats, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, unreadChats, "nav_chats"),
        NavTabItem(strings.navFriends, Icons.Rounded.People, Icons.Outlined.PeopleOutline, incomingRequests.size, "nav_friends"),
        NavTabItem(strings.navNotifications, Icons.Rounded.Notifications, Icons.Outlined.Notifications, unreadNotifications, "nav_notifications"),
        NavTabItem(strings.navProfile, Icons.Rounded.Person, Icons.Outlined.PersonOutline, 0, "nav_profile"),
    )

    val triggerSignOut: () -> Unit = {
        vm.setPresence(false)
        onSignOut()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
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
                        triggerSignOut()
                    },
                    onDeleteAccount = {
                        showSettingsScreen = false
                        vm.deleteAccount(onDeleted = triggerSignOut)
                    },
                )
            }

            openConversationId != null -> {
                val conv = conversations.firstOrNull { it.id == openConversationId }
                if (conv != null) {
                    ChatThreadScreen(
                        conversation = conv,
                        myUserId = userId,
                        messages = activeMessages,
                        friends = friends,
                        groupMembers = groupMembersMap[conv.id].orEmpty(),
                        isPeerTyping = activeTypingUsers.isNotEmpty(),
                        isRecordingVoice = isRecordingVoice,
                        onBack = { openConversationId = null },
                        onLoadMembers = { vm.loadGroupMembers(conv) },
                        onSendText = { text, replyId -> vm.sendTextMessage(conv, text, replyId) },
                        onSendAttachment = { uri, type -> vm.sendAttachment(conv, uri, type) },
                        onToggleVoiceRecord = { vm.toggleVoiceRecording(conv) },
                        onEditMessage = { msg, text -> vm.editMessage(conv.id, msg, text) },
                        onDeleteMessage = { msgId -> vm.deleteMessage(conv.id, msgId) },
                        onToggleReaction = { msg, emoji -> vm.toggleMessageReaction(conv.id, msg, emoji) },
                        onTypingChanged = { typing -> vm.notifyTyping(conv, typing) },
                        onStartCall = { peer, type -> vm.startCall(peer, conv.id, type) },
                        onAddGroupMember = { uid -> vm.addGroupMember(conv, uid) },
                        onRemoveGroupMember = { uid -> vm.removeGroupMember(conv, uid) },
                        onLeaveGroup = {
                            vm.removeGroupMember(conv, userId) {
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
                                        myUserId = userId,
                                        currentProfile = currentProfile,
                                        friends = friends,
                                        conversations = conversations,
                                        posts = posts,
                                        stories = stories,
                                        activePostComments = activePostComments,
                                        unreadNotificationCount = unreadNotifications,
                                        isRealtimeConnected = isRealtimeConnected,
                                        onSearchClick = { friendsInitialTab = 3; selectedTab = 2 },
                                        onNotificationsClick = { selectedTab = 3 },
                                        onSettingsClick = { showSettingsScreen = true },
                                        onProfileClick = { selectedTab = 4 },
                                        onFriendClick = { f ->
                                            vm.openDirectChat(f.effectiveId) { cid ->
                                                openConversationId = cid
                                            }
                                        },
                                        onConversationClick = { conv ->
                                            openConversationId = conv.id
                                        },
                                        onCreatePost = vm::createPost,
                                        onDeletePost = vm::deletePost,
                                        onTogglePostLike = vm::togglePostLike,
                                        onOpenComments = vm::openPostComments,
                                        onAddComment = vm::addComment,
                                        onDeleteComment = vm::deleteComment,
                                        onMessageUserId = { targetUid ->
                                            vm.openDirectChat(targetUid) { cid -> openConversationId = cid }
                                        },
                                        onCreateStory = vm::createStory,
                                        onStoryViewed = vm::markStoryViewed,
                                        onDeleteStory = vm::deleteStory,
                                    )
                                    1 -> ChatsScreen(
                                        conversations = conversations,
                                        friends = friends,
                                        onConversationClick = { conv ->
                                            openConversationId = conv.id
                                        },
                                        onCreateGroup = { name, photoUri, memberIds ->
                                            vm.createGroup(name, photoUri, memberIds) { created ->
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
                                        suggestedUsers = suggestedUsers,
                                        isSearching = isSearching,
                                        onSearchQuery = { query -> vm.searchUsers(query) },
                                        onSendRequest = vm::sendFriendRequest,
                                        onAcceptRequest = vm::acceptFriendRequest,
                                        onRejectRequest = vm::rejectFriendRequest,
                                        onCancelRequest = vm::cancelFriendRequest,
                                        onMessageUser = { user ->
                                            vm.openDirectChat(user.effectiveId) { cid -> openConversationId = cid }
                                        },
                                        onCallUser = { peer, type -> vm.startCall(peer, null, type) },
                                        onRemoveFriend = vm::removeFriend,
                                        onBlockUser = vm::blockUser,
                                        onUnblockUser = vm::unblockUser,
                                        onReportUser = vm::reportUser,
                                    )
                                    3 -> NotificationsScreen(
                                        myUserId = userId,
                                        notifications = notifications,
                                        callHistory = callHistory,
                                        onNotificationClick = { notif ->
                                            if (!notif.isRead) vm.markNotificationRead(notif.id)
                                            handleNotificationNavigation(notif.type, notif.referenceId)
                                        },
                                        onMarkAllRead = vm::markAllNotificationsRead,
                                        onRedial = { peer, type -> vm.startCall(peer, null, type) },
                                        initialTabIndex = notificationsInitialTab,
                                        navToken = notificationsNavToken,
                                    )
                                    4 -> ProfileScreen(
                                        profile = currentProfile,
                                        email = userEmail,
                                        onUploadPhoto = vm::onPickProfilePhoto,
                                        onSaveProfile = vm::saveProfile,
                                        onOpenSettings = { showSettingsScreen = true },
                                        onLogout = triggerSignOut,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active / Incoming Call Overlay (no exit animation delay so GL surfaces tear down immediately)
        activeCall?.let { call ->
            CallOverlayScreen(
                call = call,
                onPermissionsReady = vm::onCallPermissionsReady,
                onAccept = vm::acceptActiveCall,
                onReject = { vm.endActiveCall(reject = true) },
                onEnd = { vm.endActiveCall(reject = false) },
                onToggleMute = vm::toggleCallMute,
                onToggleSpeaker = vm::toggleCallSpeaker,
                onToggleCamera = vm::toggleCallCamera,
                onSwitchCamera = vm::switchCallCamera,
                onAttachSink = vm::attachVideoSink,
                onDetachSink = vm::detachVideoSink,
            )
        }
    }
}
