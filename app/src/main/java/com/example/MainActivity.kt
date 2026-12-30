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
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.SessionPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.StarterMediaCatalog
import com.example.data.repository.FriendBookRepository
import com.example.data.repository.SocialRepository
import com.example.service.FriendBookRealtimeService
import com.example.service.RealtimeNotificationCoordinator
import com.example.ui.components.FriendBookLogoMark
import com.example.ui.localization.LocalStrings
import com.example.ui.localization.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.theme.FriendBookBrandGradientColors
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

    private val _pendingCallAction = MutableStateFlow<Pair<String, String>?>(null)
    private val pendingCallAction: StateFlow<Pair<String, String>?> = _pendingCallAction.asStateFlow()

    companion object {
        const val EXTRA_NOTIF_TYPE = "extra_notif_type"
        const val EXTRA_NOTIF_REF_ID = "extra_notif_ref_id"
        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_CALL_ACTION = "extra_call_action"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { configureLockScreenWakeUp() }
        runCatching { enableEdgeToEdge() }
        runCatching { captureNotificationIntent(intent) }
        setContent {
            val pendingNav by pendingNotifNav.collectAsState()
            val pendingCall by pendingCallAction.collectAsState()
            FriendBookAppGate(
                pendingNotifNav = pendingNav,
                onConsumePendingNotifNav = { _pendingNotifNav.value = null },
                pendingCallAction = pendingCall,
                onConsumePendingCallAction = { _pendingCallAction.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        runCatching { captureNotificationIntent(intent) }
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
        val callId = intent?.getStringExtra(EXTRA_CALL_ID)
        val callAction = intent?.getStringExtra(EXTRA_CALL_ACTION)
        if (!callId.isNullOrBlank() && !callAction.isNullOrBlank()) {
            _pendingCallAction.value = callId to callAction
            intent.removeExtra(EXTRA_CALL_ID)
            intent.removeExtra(EXTRA_CALL_ACTION)
        }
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
    pendingCallAction: Pair<String, String>?,
    onConsumePendingCallAction: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val preferencesStore = remember(appContext) { SessionPreferences(appContext) }
    val prefs by preferencesStore.preferencesFlow.collectAsState(initial = AppPreferences())

    val auth = remember { runCatching { Firebase.auth }.getOrNull() }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth?.currentUser) }
    var authChecked by remember { mutableStateOf(false) }
    var pendingSignUpName by remember { mutableStateOf<String?>(null) }
    var pendingSignUpUsername by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val firebaseAuth = auth ?: return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { stateAuth ->
            currentUser = stateAuth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (auth != null && auth.currentUser == null) {
            runCatching { attemptAutoSignIn(context) }
        }
        currentUser = auth?.currentUser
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(FriendBookBrandGradientColors)),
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
                            pendingCallAction = pendingCallAction,
                            onConsumePendingCallAction = onConsumePendingCallAction,
                            onSignOut = {
                                pendingSignUpName = null
                                pendingSignUpUsername = null
                                FriendBookRealtimeService.stop(appContext)
                                RealtimeNotificationCoordinator.clear()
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
                                        runCatching { auth?.signOut() }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedFriendBookApp(
    userId: String,
    userEmail: String?,
    initialFullName: String?,
    initialUsername: String?,
    prefs: AppPreferences,
    pendingNotifNav: Pair<String, String?>?,
    onConsumePendingNotifNav: () -> Unit,
    pendingCallAction: Pair<String, String>?,
    onConsumePendingCallAction: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = LocalStrings.current

    val vm: FriendBookViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                val dbId = runCatching { appContext.getString(R.string.firestore_database_id) }.getOrNull()
                val db = if (!dbId.isNullOrBlank()) {
                    FirebaseFirestore.getInstance(dbId)
                } else {
                    FirebaseFirestore.getInstance()
                }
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
    val blockedUsers by vm.blockedUsers.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val feedback by vm.feedbackMessage.collectAsStateWithLifecycle()
    val connectionCheck by vm.connectionCheck.collectAsStateWithLifecycle()
    val checkingConnection by vm.checkingConnection.collectAsStateWithLifecycle()
    val activeCall by vm.activeCall.collectAsStateWithLifecycle()
    val groupMembersMap by vm.groupMembers.collectAsStateWithLifecycle()
    val isRecordingVoice by vm.isRecordingVoice.collectAsStateWithLifecycle()
    val posts by vm.posts.collectAsStateWithLifecycle()
    val reels by vm.reels.collectAsStateWithLifecycle()
    val stories by vm.stories.collectAsStateWithLifecycle()

    val myPosts = remember(posts, userId) {
        posts.filter { !it.isStarter && !StarterMediaCatalog.isStarterId(it.id) && it.authorId == userId }
    }
    val myReels = remember(reels, userId) {
        reels.filter {
            it.authorId == userId &&
                !it.isStarter &&
                !StarterMediaCatalog.isStarterId(it.id) &&
                it.sourceLabel.isNullOrBlank()
        }
    }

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

    // Track foreground state and ensure the background realtime listener service is running while signed in
    DisposableEffect(lifecycleOwner, userId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    RealtimeNotificationCoordinator.isAppInForeground = true
                    if (userId.isNotBlank()) {
                        FriendBookRealtimeService.start(appContext, userId)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    RealtimeNotificationCoordinator.isAppInForeground = false
                }
                else -> Unit
            }
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            RealtimeNotificationCoordinator.isAppInForeground = true
            if (userId.isNotBlank()) {
                FriendBookRealtimeService.start(appContext, userId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            RealtimeNotificationCoordinator.isAppInForeground = false
        }
    }

    LaunchedEffect(pendingCallAction, activeCall?.record?.id) {
        val (targetCallId, action) = pendingCallAction ?: return@LaunchedEffect
        val current = activeCall
        if (current != null && current.record.id == targetCallId) {
            if (action == "accept" && current.isIncoming && !current.isAccepted) {
                vm.acceptActiveCall()
            }
            onConsumePendingCallAction()
        }
    }

    LaunchedEffect(feedback) {
        if (!feedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedback!!)
            vm.clearFeedback()
        }
    }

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
    var exploreInitialSection by remember { mutableIntStateOf(0) }
    var friendsInitialTab by remember { mutableIntStateOf(0) }
    var notificationsInitialTab by remember { mutableIntStateOf(0) }
    var notificationsNavToken by remember { mutableIntStateOf(0) }
    var openConversationId by remember { mutableStateOf<String?>(null) }
    var pendingOpenConversationId by remember { mutableStateOf<String?>(null) }
    var showSettingsScreen by remember { mutableStateOf(false) }

    val handleNotificationNavigation: (String, String?) -> Unit = { type, refId ->
        showSettingsScreen = false
        vm.closeUserProfile()
        when (type) {
            "friend_request" -> {
                openConversationId = null
                pendingOpenConversationId = null
                exploreInitialSection = 4
                friendsInitialTab = 1
                selectedTab = 2
            }
            "friend_accepted" -> {
                openConversationId = null
                pendingOpenConversationId = null
                exploreInitialSection = 4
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

    @Suppress("UNUSED_VARIABLE")
    val navItems = listOf(
        NavTabItem(strings.navHome, Icons.Rounded.Home, Icons.Outlined.Home, 0, "nav_home"),
        NavTabItem(strings.navChats, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, unreadChats, "nav_chats"),
        NavTabItem(strings.navExplore, Icons.Rounded.Explore, Icons.Outlined.Explore, incomingRequests.size, "nav_friends"),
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
                        exploreInitialSection = 4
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
                    profile = currentProfile,
                    email = userEmail,
                    friendsCount = friends.size,
                    blockedCount = blockedUsers.size,
                    myPosts = myPosts,
                    myReels = myReels,
                    myStories = stories.filter { it.authorId == userId },
                    onSaveProfile = vm::saveProfile,
                    onDeletePost = vm::deletePost,
                    onDeleteReel = vm::deleteReel,
                    onDeleteStory = vm::deleteStory,
                    onOpenFriends = {
                        showSettingsScreen = false
                        exploreInitialSection = 4
                        friendsInitialTab = 0
                        selectedTab = 2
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
        }
    }
}
