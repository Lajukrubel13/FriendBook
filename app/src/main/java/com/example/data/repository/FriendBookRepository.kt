package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import com.example.config.SupabaseConfig
import com.example.data.local.SessionPreferences
import com.example.data.media.MediaHelper
import com.example.data.model.AppLanguage
import com.example.data.model.AppNotification
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.AuthResult
import com.example.data.model.AuthSession
import com.example.data.model.BlockedUser
import com.example.data.model.CallRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ConnectionCheckResult
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.FriendRequest
import com.example.data.model.RealtimeEvent
import com.example.data.model.UserProfile
import com.example.data.remote.SupabaseAuthClient
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.SupabaseRestClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

class FriendBookRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    val preferences = SessionPreferences(context)
    val mediaHelper = MediaHelper(context)
    private val authClient = SupabaseAuthClient(httpClient)
    private val restClient = SupabaseRestClient(httpClient)
    private val realtimeClient = SupabaseRealtimeClient(httpClient)

    val realtimeEvents: SharedFlow<RealtimeEvent> = realtimeClient.events

    private val _session = MutableStateFlow<AuthSession?>(null)
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    private val _currentProfile = MutableStateFlow<UserProfile?>(null)
    val currentProfile: StateFlow<UserProfile?> = _currentProfile.asStateFlow()

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _messagesByConversation = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val messagesByConversation: StateFlow<Map<String, List<ChatMessage>>> = _messagesByConversation.asStateFlow()

    private val _friends = MutableStateFlow<List<UserProfile>>(emptyList())
    val friends: StateFlow<List<UserProfile>> = _friends.asStateFlow()

    private val _incomingRequests = MutableStateFlow<List<FriendRequest>>(emptyList())
    val incomingRequests: StateFlow<List<FriendRequest>> = _incomingRequests.asStateFlow()

    private val _sentRequests = MutableStateFlow<List<FriendRequest>>(emptyList())
    val sentRequests: StateFlow<List<FriendRequest>> = _sentRequests.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<BlockedUser>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUser>> = _blockedUsers.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _callHistory = MutableStateFlow<List<CallRecord>>(emptyList())
    val callHistory: StateFlow<List<CallRecord>> = _callHistory.asStateFlow()

    private val _isOnlineNetwork = MutableStateFlow(checkNetworkAvailable())
    val isOnlineNetwork: StateFlow<Boolean> = _isOnlineNetwork.asStateFlow()

    private val _isRealtimeConnected = MutableStateFlow(false)
    val isRealtimeConnected: StateFlow<Boolean> = _isRealtimeConnected.asStateFlow()

    private val _sessionInitialized = MutableStateFlow(false)
    val sessionInitialized: StateFlow<Boolean> = _sessionInitialized.asStateFlow()

    init {
        mediaHelper.ensureNotificationChannels()
        observeNetworkConnectivity()
        observeRealtimeEvents()
        scope.launch { restoreSession() }
    }

    private fun checkNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun observeNetworkConnectivity() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        try {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOnlineNetwork.value = true
                    val active = _session.value
                    if (active != null && SupabaseConfig.isSupabaseConfigured) {
                        realtimeClient.connect(active.accessToken, active.user.id)
                    }
                }

                override fun onLost(network: Network) {
                    _isOnlineNetwork.value = false
                }
            })
        } catch (_: Exception) {
        }
    }

    private fun observeRealtimeEvents() {
        scope.launch {
            realtimeClient.events.collect { event ->
                when (event) {
                    is RealtimeEvent.ConnectionState -> _isRealtimeConnected.value = event.connected
                    is RealtimeEvent.MessageChanged -> {
                        loadMessages(event.conversationId)
                        refreshConversations()
                    }
                    is RealtimeEvent.FriendRequestsChanged -> refreshFriendsAndRequests()
                    is RealtimeEvent.NotificationInserted -> {
                        if (event.userId == _session.value?.user?.id) {
                            refreshNotifications()
                            val latest = _notifications.value.firstOrNull()
                            if (latest != null && !latest.isRead) {
                                mediaHelper.showLocalNotification(
                                    title = latest.title,
                                    body = latest.body,
                                    isSocialOrCall = latest.type != "message",
                                )
                            }
                        }
                    }
                    is RealtimeEvent.CallChanged -> refreshCallHistory()
                    is RealtimeEvent.ProfilePresenceChanged -> {
                        refreshFriendsAndRequests()
                        refreshConversations()
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun restoreSession() {
        try {
            if (!SupabaseConfig.isSupabaseConfigured) {
                _sessionInitialized.value = true
                return
            }
            val saved = preferences.loadSession()
            if (saved != null) {
                val nowSec = System.currentTimeMillis() / 1000L
                val validSession = if (saved.expiresAtEpochSeconds <= nowSec + 60L) {
                    authClient.refreshSession(saved.refreshToken).getOrNull()
                } else {
                    saved
                }
                if (validSession != null) {
                    applyAuthenticatedSession(validSession)
                } else {
                    preferences.clearSession()
                }
            }
        } finally {
            _sessionInitialized.value = true
        }
    }

    private suspend fun ensureFreshToken(): String? {
        val current = _session.value ?: return null
        val nowSec = System.currentTimeMillis() / 1000L
        return if (current.expiresAtEpochSeconds <= nowSec + 60L) {
            authClient.refreshSession(current.refreshToken).fold(
                onSuccess = { refreshed ->
                    _session.value = refreshed
                    preferences.saveSession(refreshed)
                    realtimeClient.updateAccessToken(refreshed.accessToken)
                    refreshed.accessToken
                },
                onFailure = { null },
            )
        } else {
            current.accessToken
        }
    }

    private suspend fun applyAuthenticatedSession(session: AuthSession) {
        _session.value = session
        preferences.saveSession(session)
        realtimeClient.connect(session.accessToken, session.user.id)
        restClient.updatePresence(session.accessToken, session.user.id, true)
        refreshAllData()
    }

    suspend fun testSupabaseConnection(): ConnectionCheckResult = restClient.testConnection()

    suspend fun signUp(
        email: String,
        password: String,
        fullName: String,
        username: String,
    ): AuthResult {
        val result = authClient.signUpWithEmail(email, password, fullName, username)
        if (result is AuthResult.Authenticated) {
            applyAuthenticatedSession(result.session)
        }
        return result
    }

    suspend fun signIn(email: String, password: String): AuthResult {
        val result = authClient.signInWithEmail(email, password)
        if (result is AuthResult.Authenticated) {
            applyAuthenticatedSession(result.session)
        }
        return result
    }

    suspend fun signInWithGoogleIdToken(idToken: String): AuthResult {
        val result = authClient.signInWithGoogleIdToken(idToken)
        if (result is AuthResult.Authenticated) {
            applyAuthenticatedSession(result.session)
        }
        return result
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = authClient.sendPasswordReset(email)

    suspend fun resendVerification(email: String): Result<Unit> = authClient.resendVerificationEmail(email)

    suspend fun signOut() {
        val current = _session.value
        if (current != null) {
            restClient.updatePresence(current.accessToken, current.user.id, false)
            authClient.signOut(current.accessToken)
        }
        realtimeClient.disconnect()
        preferences.clearSession()
        _session.value = null
        _currentProfile.value = null
        _conversations.value = emptyList()
        _messagesByConversation.value = emptyMap()
        _friends.value = emptyList()
        _incomingRequests.value = emptyList()
        _sentRequests.value = emptyList()
        _blockedUsers.value = emptyList()
        _notifications.value = emptyList()
        _callHistory.value = emptyList()
    }

    suspend fun deleteAccount(): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not authenticated"))
        return restClient.deleteMyAccount(token).onSuccess {
            signOut()
        }
    }

    suspend fun refreshAllData() {
        refreshMyProfile()
        refreshConversations()
        refreshFriendsAndRequests()
        refreshBlockedUsers()
        refreshNotifications()
        refreshCallHistory()
    }

    suspend fun refreshMyProfile() {
        val token = ensureFreshToken() ?: return
        val uid = _session.value?.user?.id ?: return
        restClient.fetchProfile(token, uid).onSuccess { _currentProfile.value = it }
    }

    suspend fun refreshConversations() {
        val token = ensureFreshToken() ?: return
        val uid = _session.value?.user?.id ?: return
        restClient.fetchConversations(token, uid).onSuccess { _conversations.value = it }
    }

    suspend fun refreshFriendsAndRequests() {
        val token = ensureFreshToken() ?: return
        val uid = _session.value?.user?.id ?: return
        restClient.fetchFriends(token, uid).onSuccess { _friends.value = it }
        restClient.fetchFriendRequests(token, uid).onSuccess { (incoming, sent) ->
            _incomingRequests.value = incoming
            _sentRequests.value = sent
        }
    }

    suspend fun refreshBlockedUsers() {
        val token = ensureFreshToken() ?: return
        val uid = _session.value?.user?.id ?: return
        restClient.fetchBlockedUsers(token, uid).onSuccess { _blockedUsers.value = it }
    }

    suspend fun refreshNotifications() {
        val token = ensureFreshToken() ?: return
        val uid = _session.value?.user?.id ?: return
        restClient.fetchNotifications(token, uid).onSuccess { _notifications.value = it }
    }

    suspend fun refreshCallHistory() {
        val token = ensureFreshToken() ?: return
        val uid = _session.value?.user?.id ?: return
        restClient.fetchCallHistory(token, uid).onSuccess { _callHistory.value = it }
    }

    suspend fun searchUsers(query: String): Result<List<UserProfile>> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.searchUsers(token, query, uid)
    }

    suspend fun sendFriendRequest(targetUserId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.sendFriendRequest(token, uid, targetUserId).onSuccess { refreshFriendsAndRequests() }
    }

    suspend fun acceptFriendRequest(requestId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.acceptFriendRequest(token, requestId).onSuccess { refreshFriendsAndRequests() }
    }

    suspend fun rejectFriendRequest(requestId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.updateFriendRequestStatus(token, requestId, "rejected")
            .onSuccess { refreshFriendsAndRequests() }
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.updateFriendRequestStatus(token, requestId, "cancelled")
            .onSuccess { refreshFriendsAndRequests() }
    }

    suspend fun removeFriend(friendId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.removeFriend(token, uid, friendId).onSuccess { refreshFriendsAndRequests() }
    }

    suspend fun blockUser(targetUserId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.blockUser(token, uid, targetUserId).onSuccess {
            refreshBlockedUsers()
            refreshFriendsAndRequests()
        }
    }

    suspend fun unblockUser(targetUserId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.unblockUser(token, uid, targetUserId).onSuccess { refreshBlockedUsers() }
    }

    suspend fun reportUser(targetUserId: String, reason: String, details: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.reportUser(token, uid, targetUserId, reason, details)
    }

    suspend fun openDirectConversation(otherUserId: String): Result<String> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.getOrCreateDirectConversation(token, otherUserId).onSuccess {
            refreshConversations()
            loadMessages(it)
        }
    }

    suspend fun createGroup(name: String, photoUri: Uri?, memberIds: List<String>): Result<Conversation> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        var photoUrl: String? = null
        if (photoUri != null) {
            val file = mediaHelper.readPickedFile(photoUri).getOrNull()
            if (file != null) {
                val path = "$uid/groups/${UUID.randomUUID()}.jpg"
                photoUrl = restClient.uploadFileToStorage(token, "avatars", path, file.bytes, file.mimeType).getOrNull()
            }
        }
        return restClient.createGroupConversation(token, uid, name, photoUrl, memberIds)
            .onSuccess { refreshConversations() }
    }

    suspend fun fetchGroupMembers(conversationId: String): Result<List<ConversationMember>> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.fetchConversationMembers(token, conversationId)
    }

    suspend fun addGroupMember(conversationId: String, userId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.addGroupMember(token, conversationId, userId)
    }

    suspend fun removeGroupMember(conversationId: String, userId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.removeGroupMember(token, conversationId, userId).onSuccess {
            refreshConversations()
        }
    }

    suspend fun loadMessages(conversationId: String): Result<List<ChatMessage>> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.fetchMessages(token, conversationId).onSuccess { list ->
            val deduped = list.distinctBy { it.id }
            _messagesByConversation.value = _messagesByConversation.value + (conversationId to deduped)
            restClient.markConversationRead(token, conversationId, uid)
            restClient.markMessagesSeen(token, conversationId, uid)
        }
    }

    suspend fun sendTextMessage(
        conversationId: String,
        content: String,
        replyToId: String? = null,
    ): Result<ChatMessage> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.sendMessage(token, conversationId, uid, content, "text", replyToId)
            .onSuccess { msg ->
                appendUniqueMessage(conversationId, msg)
                refreshConversations()
            }
    }

    suspend fun sendAttachmentMessage(
        conversationId: String,
        uri: Uri,
        messageType: String,
        caption: String = "",
    ): Result<ChatMessage> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        val file = mediaHelper.readPickedFile(uri).getOrElse { return Result.failure(it) }
        val bucket = if (messageType == "document") "chat-documents" else "chat-media"
        val safeName = file.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val path = "$conversationId/${UUID.randomUUID()}_$safeName"

        restClient.uploadFileToStorage(token, bucket, path, file.bytes, file.mimeType)
            .getOrElse { return Result.failure(it) }

        val msg = restClient.sendMessage(
            token,
            conversationId,
            uid,
            caption.ifBlank { file.fileName },
            messageType,
        ).getOrElse { return Result.failure(it) }

        restClient.addMessageAttachment(
            token, msg.id, bucket, path, file.fileName, file.mimeType, file.sizeBytes
        )
        loadMessages(conversationId)
        refreshConversations()
        return Result.success(msg)
    }

    suspend fun sendVoiceNoteMessage(conversationId: String, file: File, durationMs: Int): Result<ChatMessage> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        val bytes = file.readBytes()
        val path = "$conversationId/${UUID.randomUUID()}_voice.m4a"
        restClient.uploadFileToStorage(token, "chat-media", path, bytes, "audio/mp4")
            .getOrElse { return Result.failure(it) }
        val seconds = (durationMs / 1000).coerceAtLeast(1)
        val msg = restClient.sendMessage(token, conversationId, uid, "Voice message (${seconds}s)", "audio")
            .getOrElse { return Result.failure(it) }
        restClient.addMessageAttachment(
            token, msg.id, "chat-media", path, file.name, "audio/mp4", bytes.size.toLong(), durationMs
        )
        loadMessages(conversationId)
        refreshConversations()
        return Result.success(msg)
    }

    suspend fun editMessage(conversationId: String, messageId: String, content: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.editMessage(token, messageId, content).onSuccess { loadMessages(conversationId) }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.softDeleteMessage(token, messageId).onSuccess { loadMessages(conversationId) }
    }

    fun sendTypingIndicator(conversationId: String, isTyping: Boolean) {
        val uid = _session.value?.user?.id ?: return
        realtimeClient.sendTypingStatus(conversationId, uid, isTyping)
    }

    suspend fun updateProfile(
        fullName: String,
        username: String,
        bio: String,
        showOnlineStatus: Boolean,
        showLastSeen: Boolean,
        allowFriendRequests: Boolean,
    ): Result<UserProfile?> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        val updates = JSONObject().apply {
            put("full_name", fullName.trim())
            put("username", username.trim().lowercase())
            put("bio", bio.trim())
            put("show_online_status", showOnlineStatus)
            put("show_last_seen", showLastSeen)
            put("allow_friend_requests", allowFriendRequests)
        }
        return restClient.updateProfile(token, uid, updates).onSuccess { updated ->
            if (updated != null) _currentProfile.value = updated
        }
    }

    suspend fun uploadProfilePhoto(uri: Uri): Result<String> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        val file = mediaHelper.readPickedFile(uri).getOrElse { return Result.failure(it) }
        val ext = when {
            file.mimeType.contains("png") -> "png"
            file.mimeType.contains("webp") -> "webp"
            else -> "jpg"
        }
        val path = "$uid/avatar_${System.currentTimeMillis()}.$ext"
        val publicUrl = restClient.uploadFileToStorage(token, "avatars", path, file.bytes, file.mimeType)
            .getOrElse { return Result.failure(it) }
        val updates = JSONObject().put("avatar_url", publicUrl)
        restClient.updateProfile(token, uid, updates).onSuccess { updated ->
            if (updated != null) _currentProfile.value = updated
        }
        return Result.success(publicUrl)
    }

    suspend fun markNotificationRead(id: String) {
        val token = ensureFreshToken() ?: return
        restClient.markNotificationRead(token, id).onSuccess { refreshNotifications() }
    }

    suspend fun markAllNotificationsRead() {
        val token = ensureFreshToken() ?: return
        val uid = _session.value?.user?.id ?: return
        restClient.markAllNotificationsRead(token, uid).onSuccess { refreshNotifications() }
    }

    suspend fun initiateCall(peer: UserProfile, conversationId: String?, callType: String): Result<CallRecord> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = _session.value?.user?.id ?: return Result.failure(IllegalStateException("Not signed in"))
        return restClient.createCallRecord(token, uid, peer.id, conversationId, callType).onSuccess { rec ->
            restClient.createNotification(
                token = token,
                recipientId = peer.id,
                actorId = uid,
                type = "incoming_call",
                title = if (callType == "video") "Incoming Video Call" else "Incoming Voice Call",
                body = "${_currentProfile.value?.displayName ?: "A friend"} is calling you.",
                referenceId = rec.id,
            )
            realtimeClient.sendWebRtcSignal(rec.id, "invite", callType)
            refreshCallHistory()
        }.map { it.copy(peerProfile = peer) }
    }

    suspend fun updateCallState(
        callId: String,
        status: String,
        startedAt: String? = null,
        durationSeconds: Int? = null,
    ): Result<Unit> {
        val token = ensureFreshToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        val endedAt = if (status in listOf("ended", "rejected", "missed")) Instant.now().toString() else null
        return restClient.updateCallStatus(token, callId, status, startedAt, endedAt, durationSeconds)
            .onSuccess {
                realtimeClient.sendWebRtcSignal(callId, "status", status)
                refreshCallHistory()
            }
    }

    suspend fun setThemeMode(mode: AppThemeMode) = preferences.setThemeMode(mode)
    suspend fun setLanguage(language: AppLanguage) = preferences.setLanguage(language)
    suspend fun updateNotificationPrefs(
        messages: Boolean? = null,
        friends: Boolean? = null,
        calls: Boolean? = null,
        groups: Boolean? = null,
    ) = preferences.updateNotificationPrefs(messages, friends, calls, groups)

    private fun appendUniqueMessage(conversationId: String, msg: ChatMessage) {
        val currentList = _messagesByConversation.value[conversationId].orEmpty()
        if (currentList.none { it.id == msg.id }) {
            _messagesByConversation.value = _messagesByConversation.value + (conversationId to (currentList + msg))
        }
    }
}
