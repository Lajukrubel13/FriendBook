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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.components.OfflineBanner
import com.example.ui.localization.LocalStrings
import com.example.ui.localization.stringsFor
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallOverlayScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.CreatePostDialog
import com.example.ui.screens.CreateReelDialog
import com.example.ui.screens.CreateStoryDialog
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReelsViewerDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.theme.FriendBookBrandGradientColors
import com.example.ui.theme.FriendBookTheme
import com.example.ui.theme.friendBookBrandBrush
import com.example.ui.viewmodel.FriendBookViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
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
        val isCallLaunch = !intent?.getStringExtra(EXTRA_CALL_ID).isNullOrBlank() ||
            intent?.getStringExtra(EXTRA_NOTIF_TYPE) == "incoming_call"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            if (isCallLaunch) {
                setTurnScreenOn(true)
            }
        } else {
            @Suppress("DEPRECATION")
            val flags = if (isCallLaunch) {
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            } else {
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
            }
            window.addFlags(flags)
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

    val firebaseReady = remember(appContext) { FriendBookApp.isFirebaseReady(appContext) }
    val auth = remember(firebaseReady) {
        if (firebaseReady) runCatching { Firebase.auth }.getOrNull() else null
    }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth?.currentUser) }
    var authChecked by remember { mutableStateOf(false) }
    var pendingSignUpName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSignUpUsername by rememberSaveable { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val firebaseAuth = auth ?: return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { stateAuth ->
            currentUser = stateAuth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(auth) {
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
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                val activeUser = currentUser
                when {
                    !authChecked -> {
                        // Branded Splash Screen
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

                    activeUser == null -> {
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
                            onSignUpFailed = {
                                pendingSignUpName = null
                                pendingSignUpUsername = null
                            },
                        )
                    }

                    else -> {
                        key(activeUser.uid) {
                            AuthenticatedFriendBookApp(
                                userId = activeUser.uid,
                                userEmail = activeUser.email,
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

    var dbRetryToken by remember(userId) { mutableIntStateOf(0) }
    val dbResult = remember(userId, dbRetryToken) {
        runCatching {
            val dbId = runCatching { appContext.getString(R.string.firestore_database_id) }.getOrNull()
            if (!dbId.isNullOrBlank()) {
                FirebaseFirestore.getInstance(dbId)
            } else {
                FirebaseFirestore.getInstance()
            }
        }
    }
    val db = dbResult.getOrNull()
    if (db == null) {
        val err = dbResult.exceptionOrNull()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FriendBookLogoMark(size = 64.dp)
                Text(
                    text = err?.localizedMessage ?: strings.appTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { dbRetryToken++ },
                    modifier = Modifier.testTag("db_retry_button"),
                ) {
                    Text(if (prefs.language == AppLanguage.BENGALI) "আবার চেষ্টা করুন" else "Retry")
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("db_signout_button"),
                ) {
                    Text(if (prefs.language == AppLanguage.BENGALI) "লগ আউট" else "Sign Out")
                }
            }
        }
        return
    }

    val vm: FriendBookViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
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
    val reels by vm.reels.collectAsStateWithLifecycle()
    val stories by vm.stories.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val trendingHashtags by vm.trendingHashtags.collectAsStateWithLifecycle()
    val activePostComments by vm.activePostComments.collectAsStateWithLifecycle()
    val activeReelComments by vm.activeReelComments.collectAsStateWithLifecycle()
    val suggestedUsers by vm.suggestedUsers.collectAsStateWithLifecycle()
    val isRefreshingSocial by vm.isRefreshingSocial.collectAsStateWithLifecycle()
    val isLoadingMoreReels by vm.isLoadingMoreReels.collectAsStateWithLifecycle()
    val viewedProfile by vm.viewedProfile.collectAsStateWithLifecycle()
    val isLoadingViewedProfile by vm.isLoadingViewedProfile.collectAsStateWithLifecycle()

    val bookmarkedPostIds = remember(bookmarks) {
        bookmarks.filter { it.itemType == "post" }.map { it.itemId }.toSet()
    }
    val bookmarkedReelIds = remember(bookmarks) {
        bookmarks.filter { it.itemType == "reel" }.map { it.itemId }.toSet()
    }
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
    val savedPosts = remember(posts, bookmarkedPostIds) {
        posts.filter { it.id in bookmarkedPostIds }
    }
    val savedReels = remember(reels, bookmarkedReelIds) {
        reels.filter { it.id in bookmarkedReelIds }
    }
    val viewedUid = viewedProfile?.effectiveId
    val viewedProfilePosts = remember(posts, viewedUid) {
        if (viewedUid.isNullOrBlank()) emptyList()
        else posts.filter { !it.isStarter && !StarterMediaCatalog.isStarterId(it.id) && it.authorId == viewedUid }
    }
    val viewedProfileReels = remember(reels, viewedUid) {
        if (viewedUid.isNullOrBlank()) emptyList()
        else reels.filter {
            it.authorId == viewedUid &&
                !it.isStarter &&
                !StarterMediaCatalog.isStarterId(it.id) &&
                it.sourceLabel.isNullOrBlank()
        }
    }
    val viewedProfileStories = remember(stories, viewedUid) {
        if (viewedUid.isNullOrBlank()) emptyList()
        else stories.filter { it.authorId == viewedUid }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    var initialServiceStartAllowed by remember(userId) { mutableStateOf(false) }

    LaunchedEffect(userId) {
        // Wait for the first authenticated frame to render before starting the
        // foreground listener service or showing the notification permission dialog,
        // preventing transition stalls right after sign-up/sign-in.
        withFrameNanos {}
        delay(400L)
        initialServiceStartAllowed = true
        if (userId.isNotBlank() && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            FriendBookRealtimeService.start(appContext, userId)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                delay(350L)
                try {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } catch (e: Exception) {
                    Log.w("MainActivity", "Could not request notification permission", e)
                }
            }
        }
    }

    // Track foreground state and ensure the background realtime listener service is running while signed in
    DisposableEffect(lifecycleOwner, userId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    RealtimeNotificationCoordinator.isAppInForeground = true
                    if (initialServiceStartAllowed && userId.isNotBlank()) {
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
    var exploreInitialSection by remember { mutableIntStateOf(0) }
    var friendsInitialTab by remember { mutableIntStateOf(0) }
    var pendingExploreHashtag by remember { mutableStateOf<String?>(null) }
    var notificationsInitialTab by remember { mutableIntStateOf(0) }
    var notificationsNavToken by remember { mutableIntStateOf(0) }
    var openConversationId by remember { mutableStateOf<String?>(null) }
    var pendingOpenConversationId by remember { mutableStateOf<String?>(null) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showQuickCreateSheet by remember { mutableStateOf(false) }
    var showQuickCreatePostDialog by remember { mutableStateOf(false) }
    var showQuickCreateStoryDialog by remember { mutableStateOf(false) }
    var showQuickCreateReelDialog by remember { mutableStateOf(false) }
    var reelsViewerStartIndex by remember { mutableStateOf<Int?>(null) }
    var reelsViewerSource by remember { mutableStateOf("home") }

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

            viewedProfile != null -> {
                val target = viewedProfile!!
                val targetUid = target.effectiveId
                UserProfileScreen(
                    myUserId = userId,
                    profile = target,
                    isLoadingProfile = isLoadingViewedProfile,
                    isFriend = friends.any { it.effectiveId == targetUid },
                    isBlocked = blockedUsers.any { it.blockedId == targetUid },
                    incomingRequest = incomingRequests.firstOrNull { it.senderId == targetUid },
                    sentRequest = sentRequests.firstOrNull { it.receiverId == targetUid },
                    posts = viewedProfilePosts,
                    reels = viewedProfileReels,
                    stories = viewedProfileStories,
                    bookmarkedPostIds = bookmarkedPostIds,
                    activePostComments = activePostComments,
                    onBack = { vm.closeUserProfile() },
                    onSendRequest = vm::sendFriendRequest,
                    onAcceptRequest = vm::acceptFriendRequest,
                    onRejectRequest = vm::rejectFriendRequest,
                    onCancelRequest = vm::cancelFriendRequest,
                    onRemoveFriend = vm::removeFriend,
                    onBlockUser = vm::blockUser,
                    onUnblockUser = vm::unblockUser,
                    onReportUser = vm::reportUser,
                    onMessageUser = { user ->
                        vm.openDirectChat(user.effectiveId) { cid ->
                            vm.closeUserProfile()
                            openConversationId = cid
                        }
                    },
                    onCallUser = { peer, type -> vm.startCall(peer, null, type) },
                    onTogglePostLike = vm::togglePostLike,
                    onTogglePostBookmark = { id -> vm.toggleBookmark(id, "post") },
                    onDeletePost = vm::deletePost,
                    onOpenPostComments = vm::openPostComments,
                    onAddPostComment = vm::addComment,
                    onDeletePostComment = vm::deleteComment,
                    onOpenReel = { reel ->
                        val idx = viewedProfileReels.indexOfFirst { it.id == reel.id }
                        if (idx >= 0) {
                            reelsViewerSource = "viewed_profile"
                            reelsViewerStartIndex = idx
                        }
                    },
                    onStoryViewed = vm::markStoryViewed,
                    onDeleteStory = vm::deleteStory,
                )
            }

            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 700.dp
                    Scaffold(
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                GradientPlusBottomBar(
                                    selectedTab = selectedTab,
                                    unreadNotifications = unreadNotifications,
                                    incomingRequests = incomingRequests.size,
                                    homeLabel = strings.navHome,
                                    exploreLabel = strings.navExplore,
                                    alertsLabel = strings.navNotifications,
                                    profileLabel = strings.navProfile,
                                    createLabel = strings.createPost,
                                    onSelectHome = { selectedTab = 0 },
                                    onSelectExplore = {
                                        exploreInitialSection = 0
                                        selectedTab = 2
                                    },
                                    onCreateClick = { showQuickCreateSheet = true },
                                    onSelectAlerts = { selectedTab = 3 },
                                    onSelectProfile = { selectedTab = 4 },
                                )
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
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            icon = {
                                                BadgedBox(badge = {
                                                    if (item.badgeCount > 0) {
                                                        Badge(
                                                            containerColor = MaterialTheme.colorScheme.secondary,
                                                            contentColor = MaterialTheme.colorScheme.onSecondary,
                                                        ) { Text(item.badgeCount.coerceAtMost(99).toString()) }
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
                                    .then(if (selectedTab != 4) Modifier.statusBarsPadding() else Modifier),
                            ) {
                                OfflineBanner(isOffline = !isOnlineNetwork)
                                when (selectedTab) {
                                    0 -> HomeScreen(
                                        myUserId = userId,
                                        currentProfile = currentProfile,
                                        friends = friends,
                                        suggestedUsers = suggestedUsers,
                                        conversations = conversations,
                                        posts = posts,
                                        reels = reels,
                                        stories = stories,
                                        bookmarkedPostIds = bookmarkedPostIds,
                                        activePostComments = activePostComments,
                                        unreadNotificationCount = unreadNotifications,
                                        unreadChatsCount = unreadChats,
                                        isRealtimeConnected = isRealtimeConnected,
                                        isRefreshing = isRefreshingSocial,
                                        onRefresh = vm::refreshSocialFeed,
                                        onSearchClick = {
                                            exploreInitialSection = 0
                                            selectedTab = 2
                                        },
                                        onHashtagClick = { tag ->
                                            pendingExploreHashtag = tag
                                            exploreInitialSection = 0
                                            selectedTab = 2
                                        },
                                        onNotificationsClick = { selectedTab = 3 },
                                        onMessagesClick = { selectedTab = 1 },
                                        onSettingsClick = { showSettingsScreen = true },
                                        onProfileClick = { selectedTab = 4 },
                                        onFriendClick = { f ->
                                            vm.openDirectChat(f.effectiveId) { cid ->
                                                openConversationId = cid
                                            }
                                        },
                                        onSendFriendRequest = vm::sendFriendRequest,
                                        onConversationClick = { conv ->
                                            openConversationId = conv.id
                                        },
                                        onCreatePost = { content, mood, style, mediaUrl, mediaType, category, localMediaUri ->
                                            vm.createPost(content, mood, style, mediaUrl, mediaType, category, localMediaUri)
                                        },
                                        onDeletePost = vm::deletePost,
                                        onTogglePostLike = vm::togglePostLike,
                                        onTogglePostBookmark = { id -> vm.toggleBookmark(id, "post") },
                                        onOpenComments = vm::openPostComments,
                                        onAddComment = vm::addComment,
                                        onDeleteComment = vm::deleteComment,
                                        onMessageUserId = { targetUid ->
                                            vm.openDirectChat(targetUid) { cid -> openConversationId = cid }
                                        },
                                        onCreateStory = vm::createStory,
                                        onStoryViewed = vm::markStoryViewed,
                                        onDeleteStory = vm::deleteStory,
                                        onCreateReelClick = { showQuickCreateReelDialog = true },
                                        onOpenReelsViewer = { idx ->
                                            reelsViewerSource = "home"
                                            reelsViewerStartIndex = idx
                                        },
                                        onExploreClick = {
                                            exploreInitialSection = 0
                                            selectedTab = 2
                                        },
                                        isLoadingMoreReels = isLoadingMoreReels,
                                        onLoadMoreReels = vm::loadMoreReels,
                                    )
                                    1 -> ChatsScreen(
                                        myUserId = userId,
                                        currentProfile = currentProfile,
                                        stories = stories,
                                        conversations = conversations,
                                        friends = friends,
                                        onBackToHome = { selectedTab = 0 },
                                        onConversationClick = { conv ->
                                            openConversationId = conv.id
                                        },
                                        onCreateStory = vm::createStory,
                                        onStoryViewed = vm::markStoryViewed,
                                        onDeleteStory = vm::deleteStory,
                                        onMessageUserId = { targetUid ->
                                            vm.openDirectChat(targetUid) { cid -> openConversationId = cid }
                                        },
                                        onCreateGroup = { name, photoUri, memberIds ->
                                            vm.createGroup(name, photoUri, memberIds) { created ->
                                                openConversationId = created.id
                                            }
                                        },
                                        onDiscoverClick = {
                                            exploreInitialSection = 4
                                            friendsInitialTab = 3
                                            selectedTab = 2
                                        },
                                    )
                                    2 -> ExploreScreen(
                                        myUserId = userId,
                                        initialSection = exploreInitialSection,
                                        initialFriendsTab = friendsInitialTab,
                                        initialHashtag = pendingExploreHashtag,
                                        posts = posts,
                                        reels = reels,
                                        trendingHashtags = trendingHashtags,
                                        bookmarkedPostIds = bookmarkedPostIds,
                                        activePostComments = activePostComments,
                                        friends = friends,
                                        incomingRequests = incomingRequests,
                                        sentRequests = sentRequests,
                                        blockedUsers = blockedUsers,
                                        searchResults = searchResults,
                                        suggestedUsers = suggestedUsers,
                                        isSearching = isSearching,
                                        isRefreshing = isRefreshingSocial,
                                        onRefresh = vm::refreshSocialFeed,
                                        onConsumeHashtag = { pendingExploreHashtag = null },
                                        onSearchUsers = { query -> vm.searchUsers(query) },
                                        onSendRequest = vm::sendFriendRequest,
                                        onAcceptRequest = vm::acceptFriendRequest,
                                        onRejectRequest = vm::rejectFriendRequest,
                                        onCancelRequest = vm::cancelFriendRequest,
                                        onMessageUser = { user ->
                                            vm.openDirectChat(user.effectiveId) { cid -> openConversationId = cid }
                                        },
                                        onMessageUserId = { targetUid ->
                                            vm.openDirectChat(targetUid) { cid -> openConversationId = cid }
                                        },
                                        onCallUser = { peer, type -> vm.startCall(peer, null, type) },
                                        onRemoveFriend = vm::removeFriend,
                                        onBlockUser = vm::blockUser,
                                        onUnblockUser = vm::unblockUser,
                                        onReportUser = vm::reportUser,
                                        onTogglePostLike = vm::togglePostLike,
                                        onTogglePostBookmark = { id -> vm.toggleBookmark(id, "post") },
                                        onDeletePost = vm::deletePost,
                                        onOpenPostComments = vm::openPostComments,
                                        onAddPostComment = vm::addComment,
                                        onDeletePostComment = vm::deleteComment,
                                        onCreateReelClick = { showQuickCreateReelDialog = true },
                                        onOpenReelsViewer = { idx ->
                                            reelsViewerSource = "home"
                                            reelsViewerStartIndex = idx
                                        },
                                        isLoadingMoreReels = isLoadingMoreReels,
                                        onLoadMoreReels = vm::loadMoreReels,
                                        onOpenUserProfile = vm::openUserProfile,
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
                                        myUserId = userId,
                                        profile = currentProfile,
                                        email = userEmail,
                                        friendsCount = friends.size,
                                        myPosts = myPosts,
                                        myReels = myReels,
                                        myStories = stories.filter { it.authorId == userId },
                                        savedPosts = savedPosts,
                                        savedReels = savedReels,
                                        onUploadPhoto = vm::onPickProfilePhoto,
                                        onSaveProfile = vm::saveProfile,
                                        onOpenSettings = { showSettingsScreen = true },
                                        onCreateStory = vm::createStory,
                                        onDeleteStory = vm::deleteStory,
                                        onDeletePost = vm::deletePost,
                                        onCreateReelClick = { showQuickCreateReelDialog = true },
                                        onOpenReel = { reel ->
                                            val idx = myReels.indexOfFirst { it.id == reel.id }
                                            if (idx >= 0) {
                                                reelsViewerSource = "my_profile"
                                                reelsViewerStartIndex = idx
                                            }
                                        },
                                        onOpenSavedReel = { reel ->
                                            val idx = savedReels.indexOfFirst { it.id == reel.id }
                                            if (idx >= 0) {
                                                reelsViewerSource = "saved"
                                                reelsViewerStartIndex = idx
                                            }
                                        },
                                        onDeleteReel = vm::deleteReel,
                                        onLogout = triggerSignOut,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val viewerIndex = reelsViewerStartIndex
        if (viewerIndex != null) {
            val activeReelsList = when (reelsViewerSource) {
                "my_profile" -> myReels
                "saved" -> savedReels
                "viewed_profile" -> viewedProfileReels
                else -> reels
            }
            if (activeReelsList.isNotEmpty()) {
                ReelsViewerDialog(
                    reels = activeReelsList,
                    initialIndex = viewerIndex,
                    myUserId = userId,
                    bookmarkedReelIds = bookmarkedReelIds,
                    activeReelComments = activeReelComments,
                    onClose = { reelsViewerStartIndex = null },
                    onToggleLike = vm::toggleReelLike,
                    onToggleBookmark = { id -> vm.toggleBookmark(id, "reel") },
                    onOpenComments = vm::openReelComments,
                    onAddComment = vm::addReelComment,
                    onDeleteComment = vm::deleteReelComment,
                    onMessageAuthor = { authorId ->
                        reelsViewerStartIndex = null
                        vm.openDirectChat(authorId) { cid -> openConversationId = cid }
                    },
                    onDeleteReel = vm::deleteReel,
                    onReelViewed = vm::incrementReelView,
                    onCreateReelClick = {
                        reelsViewerStartIndex = null
                        showQuickCreateReelDialog = true
                    },
                    isLoadingMoreReels = isLoadingMoreReels,
                    onLoadMoreReels = vm::loadMoreReels,
                )
            } else {
                reelsViewerStartIndex = null
            }
        }

        if (showQuickCreateSheet) {
            ModalBottomSheet(
                onDismissRequest = { showQuickCreateSheet = false },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = strings.createPost,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    QuickCreateSheetRow(
                        icon = Icons.Rounded.Edit,
                        label = strings.createPost,
                        useGradient = true,
                        testTag = "quick_create_post",
                        onClick = {
                            showQuickCreateSheet = false
                            showQuickCreatePostDialog = true
                        },
                    )
                    QuickCreateSheetRow(
                        icon = Icons.Rounded.VideoLibrary,
                        label = strings.createReel,
                        testTag = "quick_create_reel",
                        onClick = {
                            showQuickCreateSheet = false
                            showQuickCreateReelDialog = true
                        },
                    )
                    QuickCreateSheetRow(
                        icon = Icons.Rounded.AutoAwesome,
                        label = strings.addStory,
                        testTag = "quick_create_story",
                        onClick = {
                            showQuickCreateSheet = false
                            showQuickCreateStoryDialog = true
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    QuickCreateSheetRow(
                        icon = Icons.Rounded.ChatBubble,
                        label = strings.navChats,
                        badgeCount = unreadChats,
                        testTag = "quick_open_chats",
                        onClick = {
                            showQuickCreateSheet = false
                            selectedTab = 1
                        },
                    )
                    QuickCreateSheetRow(
                        icon = Icons.Rounded.Settings,
                        label = strings.navProfile,
                        testTag = "quick_open_settings",
                        onClick = {
                            showQuickCreateSheet = false
                            showSettingsScreen = true
                        },
                    )
                }
            }
        }

        if (showQuickCreatePostDialog) {
            CreatePostDialog(
                onDismiss = { showQuickCreatePostDialog = false },
                onSubmit = { content, mood, style, mediaUrl, mediaType, category, localMediaUri ->
                    showQuickCreatePostDialog = false
                    vm.createPost(content, mood, style, mediaUrl, mediaType, category, localMediaUri)
                },
            )
        }

        if (showQuickCreateStoryDialog) {
            CreateStoryDialog(
                onDismiss = { showQuickCreateStoryDialog = false },
                onSubmit = { text, styleKey ->
                    showQuickCreateStoryDialog = false
                    vm.createStory(text, styleKey)
                },
            )
        }

        if (showQuickCreateReelDialog) {
            CreateReelDialog(
                onDismiss = { showQuickCreateReelDialog = false },
                onSubmit = { caption, videoUrl, thumbnailUrl, audioTitle, category, styleKey, localVideoUri, onResult ->
                    vm.createReel(
                        caption = caption,
                        videoUrl = videoUrl,
                        thumbnailUrl = thumbnailUrl,
                        audioTitle = audioTitle,
                        category = category,
                        styleKey = styleKey,
                        localVideoUri = localVideoUri,
                        onResult = onResult,
                    )
                },
            )
        }

        val call = activeCall
        if (call != null) {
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

@Composable
private fun GradientPlusBottomBar(
    selectedTab: Int,
    unreadNotifications: Int,
    incomingRequests: Int,
    homeLabel: String,
    exploreLabel: String,
    alertsLabel: String,
    profileLabel: String,
    createLabel: String,
    onSelectHome: () -> Unit,
    onSelectExplore: () -> Unit,
    onCreateClick: () -> Unit,
    onSelectAlerts: () -> Unit,
    onSelectProfile: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                BottomNavSlot(
                    label = homeLabel,
                    icon = if (selectedTab == 0) Icons.Rounded.Home else Icons.Outlined.Home,
                    selected = selectedTab == 0,
                    badgeCount = 0,
                    tag = "nav_home",
                    onClick = onSelectHome,
                    modifier = Modifier.weight(1f),
                )
                BottomNavSlot(
                    label = exploreLabel,
                    icon = if (selectedTab == 2) Icons.Rounded.Explore else Icons.Outlined.Explore,
                    selected = selectedTab == 2,
                    badgeCount = incomingRequests,
                    tag = "nav_friends",
                    onClick = onSelectExplore,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .offset(y = (-6).dp)
                            .size(54.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(friendBookBrandBrush())
                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            .clickable(onClick = onCreateClick)
                            .testTag("nav_create_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = createLabel,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                BottomNavSlot(
                    label = alertsLabel,
                    icon = if (selectedTab == 3) Icons.Rounded.Notifications else Icons.Outlined.Notifications,
                    selected = selectedTab == 3,
                    badgeCount = unreadNotifications,
                    tag = "nav_notifications",
                    onClick = onSelectAlerts,
                    modifier = Modifier.weight(1f),
                )
                BottomNavSlot(
                    label = profileLabel,
                    icon = if (selectedTab == 4) Icons.Rounded.Person else Icons.Outlined.PersonOutline,
                    selected = selectedTab == 4,
                    badgeCount = 0,
                    tag = "nav_profile",
                    onClick = onSelectProfile,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomNavSlot(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BadgedBox(badge = {
            if (badgeCount > 0) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ) {
                    Text(badgeCount.coerceAtMost(99).toString())
                }
            }
        }) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickCreateSheetRow(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    useGradient: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(
                        if (useGradient) Modifier.background(friendBookBrandBrush())
                        else Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (useGradient) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (badgeCount > 0) {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ) {
                    Text(badgeCount.coerceAtMost(99).toString())
                }
            }
        }
    }
}
