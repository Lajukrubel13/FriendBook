package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppLanguage
import com.example.data.model.AppNotification
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.BlockedUser
import com.example.data.model.CallRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ConnectionCheckResult
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.FriendRequest
import com.example.data.model.PostComment
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.data.repository.FriendBookRepository
import com.example.data.repository.SocialRepository
import com.example.data.webrtc.CallRingtoneManager
import com.example.data.webrtc.WebRtcCallManager
import com.example.data.webrtc.WebRtcConnectionState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActiveCallUiState(
    val record: CallRecord,
    val peer: UserProfile,
    val isIncoming: Boolean,
    val isAccepted: Boolean = false,
    val isMuted: Boolean = false,
    val isCameraOn: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isSpeakerOn: Boolean = false,
    val durationSeconds: Int = 0,
    val connectionState: WebRtcConnectionState = WebRtcConnectionState.IDLE,
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null,
    val eglBaseContext: EglBase.Context? = null,
    val mediaError: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class FriendBookViewModel(
    private val appContext: Context,
    private val repository: FriendBookRepository,
    private val socialRepository: SocialRepository,
    val currentUserId: String,
    private val initialFullName: String? = null,
    private val initialUsername: String? = null,
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _connectionCheck = MutableStateFlow<ConnectionCheckResult?>(null)
    val connectionCheck: StateFlow<ConnectionCheckResult?> = _connectionCheck.asStateFlow()

    private val _checkingConnection = MutableStateFlow(false)
    val checkingConnection: StateFlow<Boolean> = _checkingConnection.asStateFlow()

    private val _searchResults = MutableStateFlow<List<UserProfile>>(emptyList())
    val searchResults: StateFlow<List<UserProfile>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var searchJob: Job? = null

    private val _activeCall = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCall: StateFlow<ActiveCallUiState?> = _activeCall.asStateFlow()

    private val ringtoneManager = CallRingtoneManager(appContext)
    private var webRtcManager: WebRtcCallManager? = null
    private var activeCallIdForRtc: String? = null
    private var iceCandidatesJob: Job? = null
    private var rtcStateJob: Job? = null
    private var callTimerJob: Job? = null
    private var lastAudioPerm = false
    private var lastCameraPerm = false
    private val sessionStartMs = System.currentTimeMillis()
    private var initialNotificationsBaselineCaptured = false
    private val shownSystemNotifIds = mutableSetOf<String>()

    private val _openPostIdForComments = MutableStateFlow<String?>(null)
    private val _suggestedUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val suggestedUsers: StateFlow<List<UserProfile>> = _suggestedUsers.asStateFlow()

    val posts: StateFlow<List<SocialPost>> = socialRepository.observePosts(currentUserId)
        .handleStreamError("posts", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val stories: StateFlow<List<StoryNote>> = socialRepository.observeStories(currentUserId)
        .handleStreamError("stories", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activePostComments: StateFlow<List<PostComment>> = _openPostIdForComments
        .flatMapLatest { postId ->
            if (postId == null) flowOf(emptyList())
            else socialRepository.observeComments(postId, currentUserId)
                .handleStreamError("comments/$postId", emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _groupMembers = MutableStateFlow<Map<String, List<ConversationMember>>>(emptyMap())
    val groupMembers: StateFlow<Map<String, List<ConversationMember>>> = _groupMembers.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _openConversationId = MutableStateFlow<String?>(null)

    private val _isOnlineNetwork = MutableStateFlow(repository.checkConnectivity())
    val isOnlineNetwork: StateFlow<Boolean> = _isOnlineNetwork.asStateFlow()

    private val _isRealtimeConnected = MutableStateFlow(true)
    val isRealtimeConnected: StateFlow<Boolean> = _isRealtimeConnected.asStateFlow()

    private val _profileCache = MutableStateFlow<Map<String, UserProfile>>(emptyMap())

    private fun <T> Flow<T>.handleStreamError(tag: String, fallback: T): Flow<T> =
        this.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.e("FriendBookVM", "Stream failed for $tag", error)
            _isRealtimeConnected.value = false
            _feedbackMessage.value = fsError?.localizedMessage ?: error.localizedMessage ?: "Firestore sync error."
            emit(fallback)
        }

    val preferences: StateFlow<AppPreferences> = repository.preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppPreferences())

    val currentProfile: StateFlow<UserProfile?> = repository.observeMyProfile(currentUserId)
        .handleStreamError("myProfile", null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val rawConversations: StateFlow<List<Conversation>> = repository.observeConversations(currentUserId)
        .handleStreamError("conversations", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversations: StateFlow<List<Conversation>> = combine(rawConversations, _profileCache) { list, cache ->
        list.map { conv ->
            if (conv.isGroup) conv
            else {
                val peerId = conv.memberUids.firstOrNull { it != currentUserId }
                conv.copy(peerProfile = peerId?.let { cache[it] })
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val rawFriendships = repository.observeFriendships(currentUserId)
        .handleStreamError("friendships", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val friends: StateFlow<List<UserProfile>> = combine(rawFriendships, _profileCache) { list, cache ->
        list.mapNotNull { fs ->
            val friendId = fs.memberUids.firstOrNull { it != currentUserId } ?: return@mapNotNull null
            cache[friendId] ?: UserProfile(id = friendId, userId = friendId, fullName = "FriendBook User")
        }.distinctBy { it.effectiveId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val rawRequests: StateFlow<List<FriendRequest>> = repository.observeFriendRequests(currentUserId)
        .handleStreamError("friendRequests", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val incomingRequests: StateFlow<List<FriendRequest>> = rawRequests.map { list ->
        list.filter { it.receiverId == currentUserId && it.status == "pending" }
            .map { req ->
                req.copy(
                    otherProfile = UserProfile(
                        id = req.senderId,
                        userId = req.senderId,
                        fullName = req.senderName,
                        username = req.senderUsername,
                        avatarUrl = req.senderAvatarUrl,
                    )
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sentRequests: StateFlow<List<FriendRequest>> = rawRequests.map { list ->
        list.filter { it.senderId == currentUserId && it.status == "pending" }
            .map { req ->
                req.copy(
                    otherProfile = UserProfile(
                        id = req.receiverId,
                        userId = req.receiverId,
                        fullName = req.receiverName,
                        username = req.receiverUsername,
                        avatarUrl = req.receiverAvatarUrl,
                    )
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val blockedUsers: StateFlow<List<BlockedUser>> = repository.observeBlockedUsers(currentUserId)
        .handleStreamError("blockedUsers", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<AppNotification>> = repository.observeNotifications(currentUserId)
        .handleStreamError("notifications", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val rawCalls: StateFlow<List<CallRecord>> = repository.observeCalls(currentUserId)
        .handleStreamError("calls", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val callHistory: StateFlow<List<CallRecord>> = combine(rawCalls, _profileCache) { calls, cache ->
        calls.map { call ->
            val isOutgoing = call.callerId == currentUserId
            val peerId = if (isOutgoing) call.calleeId else call.callerId
            val fallbackName = if (isOutgoing) call.calleeName else call.callerName
            val fallbackAvatar = if (isOutgoing) call.calleeAvatarUrl else call.callerAvatarUrl
            val peer = cache[peerId] ?: UserProfile(
                id = peerId,
                userId = peerId,
                fullName = fallbackName,
                avatarUrl = fallbackAvatar,
            )
            call.copy(peerProfile = peer)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeMessages: StateFlow<List<ChatMessage>> = _openConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList())
            else repository.observeMessages(convId, currentUserId)
                .handleStreamError("messages/$convId", emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeTypingUsers: StateFlow<Set<String>> = _openConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptySet())
            else repository.observeTyping(convId, currentUserId)
                .handleStreamError("typing/$convId", emptySet())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    init {
        viewModelScope.launch {
            repository.ensureMyProfileExists(
                preferredFullName = initialFullName,
                preferredUsername = initialUsername,
            ).onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Could not initialize user profile."
            }
            _isOnlineNetwork.value = repository.checkConnectivity()
        }

        // Hydrate peer profiles whenever friendships or direct conversations change
        viewModelScope.launch {
            combine(rawFriendships, rawConversations, rawCalls) { fs, convs, calls ->
                buildSet {
                    fs.forEach { addAll(it.memberUids) }
                    convs.forEach { if (!it.isGroup) addAll(it.memberUids) }
                    calls.forEach { addAll(it.participantUids) }
                    remove(currentUserId)
                }.toList()
            }.collect { neededIds ->
                val missing = neededIds.filter { it !in _profileCache.value }
                if (missing.isNotEmpty()) {
                    val fetched = repository.fetchProfilesByIds(missing)
                    if (fetched.isNotEmpty()) {
                        _profileCache.value = _profileCache.value + fetched
                    }
                }
                _isRealtimeConnected.value = true
                _isOnlineNetwork.value = repository.checkConnectivity()
            }
        }

        // Sync active & incoming call signaling
        viewModelScope.launch {
            callHistory.collect { calls ->
                val current = _activeCall.value
                if (current != null) {
                    val updated = calls.firstOrNull { it.id == current.record.id }
                    if (updated != null) {
                        when (updated.status) {
                            "ringing" -> {
                                _activeCall.value = current.copy(record = updated)
                            }
                            "accepted" -> {
                                val newlyAccepted = !current.isAccepted
                                if (newlyAccepted) {
                                    ringtoneManager.stop()
                                    startCallTimer(current.record.id)
                                }
                                _activeCall.value = current.copy(isAccepted = true, record = updated)
                                if (!current.isIncoming && !updated.answerSdp.isNullOrBlank()) {
                                    webRtcManager?.applyRemoteAnswer(updated.answerSdp)
                                }
                                if (current.isIncoming && !updated.offerSdp.isNullOrBlank()) {
                                    webRtcManager?.applyRemoteOfferAndSendAnswer(updated.offerSdp)
                                }
                            }
                            "ended", "rejected", "missed" -> cleanupActiveCall()
                        }
                    }
                } else {
                    val incoming = calls.firstOrNull { it.calleeId == currentUserId && it.status == "ringing" }
                    val peer = incoming?.peerProfile
                    if (incoming != null && peer != null) {
                        _activeCall.value = ActiveCallUiState(
                            record = incoming,
                            peer = peer,
                            isIncoming = true,
                            isCameraOn = incoming.callType == "video",
                            isSpeakerOn = incoming.callType == "video",
                        )
                        ringtoneManager.startIncomingRingtone(
                            callerName = peer.displayName,
                            isVideo = incoming.callType == "video",
                            showNotification = preferences.value.pushCallsEnabled,
                        )
                    }
                }
            }
        }

        // Load suggested discoverable users once signed in
        viewModelScope.launch {
            socialRepository.discoverSuggestedUsers().onSuccess { users ->
                _suggestedUsers.value = users
            }
        }

        // Surface real Android system notification bar alerts for newly arrived unread events
        viewModelScope.launch {
            notifications.collect { list ->
                if (!initialNotificationsBaselineCaptured) {
                    if (list.isNotEmpty()) {
                        initialNotificationsBaselineCaptured = true
                        val prefs = preferences.value
                        list.forEach { notif ->
                            shownSystemNotifIds.add(notif.id)
                            val createdMs = notif.createdAt?.toDate()?.time ?: return@forEach
                            if (createdMs >= sessionStartMs - 30_000L && !notif.isRead && notif.type != "incoming_call") {
                                val allowed = when (notif.type) {
                                    "message" -> prefs.pushMessagesEnabled
                                    "friend_request", "friend_accepted" -> prefs.pushFriendsEnabled
                                    "group_update" -> prefs.pushGroupsEnabled
                                    else -> true
                                }
                                if (allowed) {
                                    repository.mediaHelper.showLocalNotification(
                                        title = notif.title,
                                        body = notif.body,
                                        isSocialOrCall = notif.type != "message",
                                        notifType = notif.type,
                                        referenceId = notif.referenceId,
                                    )
                                }
                            }
                        }
                    }
                    return@collect
                }
                val prefs = preferences.value
                list.forEach { notif ->
                    if (notif.isRead || notif.id in shownSystemNotifIds) return@forEach
                    shownSystemNotifIds.add(notif.id)
                    // Incoming calls already trigger a full-screen call alert in CallRingtoneManager
                    if (notif.type == "incoming_call") return@forEach
                    // Suppress alert if user is currently viewing the exact conversation
                    if (notif.type == "message" && !notif.referenceId.isNullOrBlank() && notif.referenceId == _openConversationId.value) {
                        return@forEach
                    }
                    val allowed = when (notif.type) {
                        "message" -> prefs.pushMessagesEnabled
                        "friend_request", "friend_accepted" -> prefs.pushFriendsEnabled
                        "group_update" -> prefs.pushGroupsEnabled
                        else -> true
                    }
                    if (allowed) {
                        repository.mediaHelper.showLocalNotification(
                            title = notif.title,
                            body = notif.body,
                            isSocialOrCall = notif.type != "message",
                            notifType = notif.type,
                            referenceId = notif.referenceId,
                        )
                    }
                }
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun setOpenConversation(conversationId: String?) {
        _openConversationId.value = conversationId
    }

    fun testConnection() {
        viewModelScope.launch {
            _checkingConnection.value = true
            _connectionCheck.value = repository.testFirestoreConnection()
            _checkingConnection.value = false
        }
    }

    fun setPresence(online: Boolean) {
        viewModelScope.launch { repository.setPresence(online) }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            repository.deleteMyProfileAndAccount().fold(
                onSuccess = {
                    _feedbackMessage.value = "Account permanently deleted."
                    onDeleted()
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not delete account." },
            )
            _busy.value = false
        }
    }

    fun searchUsers(query: String, immediate: Boolean = false) {
        searchJob?.cancel()
        val normalized = query.trim().trimStart('@').trim()
        if (normalized.length < 2) {
            _isSearching.value = false
            _searchResults.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            if (!immediate) delay(250L)
            _isSearching.value = true
            repository.searchUsers(normalized).fold(
                onSuccess = { _searchResults.value = it },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Search failed." },
            )
            _isSearching.value = false
        }
    }

    fun sendFriendRequest(target: UserProfile) {
        viewModelScope.launch {
            repository.sendFriendRequest(currentProfile.value, target).fold(
                onSuccess = { _feedbackMessage.value = "Friend request sent." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not send request." },
            )
        }
    }

    fun acceptFriendRequest(request: FriendRequest) {
        viewModelScope.launch {
            repository.acceptFriendRequest(request).fold(
                onSuccess = { _feedbackMessage.value = "Friend request accepted." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not accept request." },
            )
        }
    }

    fun rejectFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.updateFriendRequestStatus(requestId, "rejected").onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Action failed."
            }
        }
    }

    fun cancelFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.updateFriendRequestStatus(requestId, "cancelled").onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Action failed."
            }
        }
    }

    fun removeFriend(friendId: String) {
        viewModelScope.launch {
            repository.removeFriend(friendId).fold(
                onSuccess = { _feedbackMessage.value = "Friend removed." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not remove friend." },
            )
        }
    }

    fun blockUser(target: UserProfile) {
        viewModelScope.launch {
            repository.blockUser(target).fold(
                onSuccess = { _feedbackMessage.value = "User blocked." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not block user." },
            )
        }
    }

    fun unblockUser(userId: String) {
        viewModelScope.launch {
            repository.unblockUser(userId).fold(
                onSuccess = { _feedbackMessage.value = "User unblocked." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not unblock user." },
            )
        }
    }

    fun reportUser(userId: String, reason: String, details: String) {
        if (reason.isBlank()) return
        viewModelScope.launch {
            repository.reportUser(userId, reason, details).fold(
                onSuccess = { _feedbackMessage.value = "Report submitted." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Report failed." },
            )
        }
    }

    fun openDirectChat(otherUserId: String, onOpen: (String) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            repository.openDirectConversation(otherUserId).fold(
                onSuccess = { convId ->
                    _openConversationId.value = convId
                    onOpen(convId)
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not open chat." },
            )
            _busy.value = false
        }
    }

    fun createGroup(name: String, photoUri: Uri?, memberIds: List<String>, onCreated: (Conversation) -> Unit) {
        if (name.isBlank()) {
            _feedbackMessage.value = "Please enter a group name."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            repository.createGroup(name, memberIds).fold(
                onSuccess = {
                    if (photoUri != null) {
                        _feedbackMessage.value = "Group created. Binary group photo upload requires enabling Firebase Storage in Firebase Console."
                    }
                    _openConversationId.value = it.id
                    onCreated(it)
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Group creation failed." },
            )
            _busy.value = false
        }
    }

    fun loadGroupMembers(conversation: Conversation) {
        viewModelScope.launch {
            val list = repository.fetchGroupMembers(conversation)
            _groupMembers.value = _groupMembers.value + (conversation.id to list)
        }
    }

    fun addGroupMember(conversation: Conversation, userId: String) {
        viewModelScope.launch {
            repository.addGroupMember(conversation, userId).fold(
                onSuccess = {
                    loadGroupMembers(conversation.copy(memberUids = (conversation.memberUids + userId).distinct()))
                    _feedbackMessage.value = "Member added."
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not add member." },
            )
        }
    }

    fun removeGroupMember(conversation: Conversation, userId: String, onLeft: (() -> Unit)? = null) {
        viewModelScope.launch {
            repository.removeGroupMember(conversation, userId).fold(
                onSuccess = {
                    if (userId == currentUserId) {
                        _openConversationId.value = null
                        onLeft?.invoke()
                    } else {
                        loadGroupMembers(conversation.copy(memberUids = conversation.memberUids.filter { it != userId }))
                    }
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not update members." },
            )
        }
    }

    fun sendTextMessage(conversation: Conversation, content: String, replyToId: String?) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.sendMessage(conversation = conversation, content = clean, messageType = "text", replyToId = replyToId)
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Message failed to send." }
            repository.setTypingStatus(conversation, false)
        }
    }

    fun sendAttachment(conversation: Conversation, uri: Uri, type: String) {
        viewModelScope.launch {
            _busy.value = true
            repository.sendAttachmentMetadata(conversation, uri, type).fold(
                onSuccess = {
                    _feedbackMessage.value = "Attachment metadata sent (binary upload requires Firebase Storage)."
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Attachment failed." },
            )
            _busy.value = false
        }
    }

    fun toggleVoiceRecording(conversation: Conversation) {
        if (_isRecordingVoice.value) {
            val recorded = repository.mediaHelper.stopVoiceRecording()
            _isRecordingVoice.value = false
            if (recorded != null) {
                val (file, durationMs) = recorded
                viewModelScope.launch {
                    repository.sendVoiceNoteMetadata(conversation, file, durationMs).fold(
                        onSuccess = {
                            _feedbackMessage.value = "Voice note metadata sent (audio upload requires Firebase Storage)."
                        },
                        onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Voice note failed." },
                    )
                }
            }
        } else {
            repository.mediaHelper.startVoiceRecording().fold(
                onSuccess = { _isRecordingVoice.value = true },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not start microphone." },
            )
        }
    }

    fun editMessage(conversationId: String, message: ChatMessage, newContent: String) {
        if (newContent.isBlank()) return
        viewModelScope.launch {
            repository.editMessage(conversationId, message.id, newContent.trim()).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not edit message."
            }
        }
    }

    fun deleteMessage(conversationId: String, messageId: String) {
        viewModelScope.launch {
            repository.softDeleteMessage(conversationId, messageId).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not delete message."
            }
        }
    }

    fun notifyTyping(conversation: Conversation, isTyping: Boolean) {
        viewModelScope.launch {
            repository.setTypingStatus(conversation, isTyping)
        }
    }

    fun saveProfile(
        fullName: String,
        username: String,
        bio: String,
        showOnline: Boolean,
        showLastSeen: Boolean,
        allowRequests: Boolean,
    ) {
        viewModelScope.launch {
            _busy.value = true
            repository.updateProfile(fullName, username, bio, showOnline, showLastSeen, allowRequests).fold(
                onSuccess = { _feedbackMessage.value = "Profile saved." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Profile update failed." },
            )
            _busy.value = false
        }
    }

    fun onPickProfilePhoto(@Suppress("UNUSED_PARAMETER") uri: Uri) {
        _feedbackMessage.value = "Custom photo upload requires enabling Firebase Storage in the Firebase Console. Your Google profile photo is shown automatically."
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        val unreadIds = notifications.value.filter { !it.isRead }.map { it.id }
        viewModelScope.launch { repository.markAllNotificationsRead(unreadIds) }
    }

    fun startCall(peer: UserProfile, conversationId: String?, callType: String) {
        viewModelScope.launch {
            repository.initiateCall(currentProfile.value, peer, conversationId, callType).fold(
                onSuccess = { rec ->
                    _activeCall.value = ActiveCallUiState(
                        record = rec,
                        peer = peer,
                        isIncoming = false,
                        isCameraOn = callType == "video",
                        isSpeakerOn = callType == "video",
                    )
                    ringtoneManager.startOutgoingRingback()
                },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not initiate call signaling." },
            )
        }
    }

    fun onCallPermissionsReady(callId: String, hasAudioPermission: Boolean, hasCameraPermission: Boolean) {
        lastAudioPerm = hasAudioPermission
        lastCameraPerm = hasCameraPermission
        val current = _activeCall.value ?: return
        if (current.record.id != callId) return
        if (current.isIncoming && !current.isAccepted) return

        val manager = ensureWebRtcManager(current)
        manager.start(
            hasAudioPermission = hasAudioPermission,
            hasCameraPermission = hasCameraPermission,
            startAsCaller = !current.isIncoming,
        )
        manager.setMuted(current.isMuted)
        manager.setCameraEnabled(current.isCameraOn)

        if (!current.isIncoming && !current.record.answerSdp.isNullOrBlank()) {
            manager.applyRemoteAnswer(current.record.answerSdp)
        }
        if (current.isIncoming && !current.record.offerSdp.isNullOrBlank()) {
            manager.applyRemoteOfferAndSendAnswer(current.record.offerSdp)
        }
    }

    private fun ensureWebRtcManager(current: ActiveCallUiState): WebRtcCallManager {
        val callId = current.record.id
        val existing = webRtcManager
        if (existing != null && activeCallIdForRtc == callId) return existing

        releaseWebRtcOnly()
        activeCallIdForRtc = callId
        val isVideo = current.record.callType == "video"
        val participants = current.record.participantUids

        val manager = WebRtcCallManager(
            context = appContext,
            isVideoCall = isVideo,
            onLocalOffer = { sdp ->
                viewModelScope.launch {
                    repository.saveCallOffer(callId, sdp)
                        .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to publish call offer." }
                }
            },
            onLocalAnswer = { sdp ->
                viewModelScope.launch {
                    repository.saveCallAnswer(callId, sdp)
                        .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to publish call answer." }
                }
            },
            onLocalIceCandidate = { sdpMid, sdpMLineIndex, candidate ->
                viewModelScope.launch {
                    repository.addIceCandidate(
                        callId = callId,
                        participantUids = participants,
                        sdpMid = sdpMid,
                        sdpMLineIndex = sdpMLineIndex,
                        candidate = candidate,
                    )
                }
            },
        )
        webRtcManager = manager

        data class RtcSnapshot(
            val localTrack: VideoTrack?,
            val remoteTrack: VideoTrack?,
            val connState: WebRtcConnectionState,
            val mediaErr: String?,
            val isFront: Boolean,
            val isSpeaker: Boolean,
            val eglContext: EglBase.Context?,
        )

        rtcStateJob = viewModelScope.launch {
            val baseFlow = combine(
                manager.localVideoTrack,
                manager.remoteVideoTrack,
                manager.connectionState,
                manager.mediaError,
                manager.isFrontCamera,
            ) { localTrack, remoteTrack, connState, mediaErr, isFront ->
                RtcSnapshot(
                    localTrack = localTrack,
                    remoteTrack = remoteTrack,
                    connState = connState,
                    mediaErr = mediaErr,
                    isFront = isFront,
                    isSpeaker = manager.isSpeakerOn.value,
                    eglContext = manager.eglBaseContext.value,
                )
            }
            val withSpeaker = combine(baseFlow, manager.isSpeakerOn) { base, isSpeaker ->
                base.copy(isSpeaker = isSpeaker)
            }
            combine(withSpeaker, manager.eglBaseContext) { base, egl ->
                base.copy(eglContext = egl)
            }.collect { snap ->
                val latest = _activeCall.value
                if (latest != null && latest.record.id == callId) {
                    _activeCall.value = latest.copy(
                        localVideoTrack = snap.localTrack,
                        remoteVideoTrack = snap.remoteTrack,
                        connectionState = snap.connState,
                        mediaError = snap.mediaErr,
                        isFrontCamera = snap.isFront,
                        isSpeakerOn = snap.isSpeaker,
                        eglBaseContext = snap.eglContext,
                    )
                }
            }
        }

        iceCandidatesJob = viewModelScope.launch {
            repository.observeIceCandidates(callId, currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w("FriendBookVM", "ICE candidate stream ended for $callId", error)
                }
                .collect { candidates ->
                    candidates.forEach { doc ->
                        if (doc.senderId != currentUserId && doc.candidate.isNotBlank()) {
                            manager.addRemoteIceCandidate(
                                id = doc.id.ifBlank { "${doc.senderId}_${doc.sdpMLineIndex}_${doc.candidate}" },
                                sdpMid = doc.sdpMid,
                                sdpMLineIndex = doc.sdpMLineIndex.toInt(),
                                candidateSdp = doc.candidate,
                            )
                        }
                    }
                }
        }

        return manager
    }

    fun acceptActiveCall() {
        val current = _activeCall.value ?: return
        ringtoneManager.stop()
        val updated = current.copy(isAccepted = true)
        _activeCall.value = updated
        viewModelScope.launch {
            repository.updateCallState(current.record.id, "accepted", durationSeconds = 0L)
        }
        startCallTimer(current.record.id)
        if (lastAudioPerm || lastCameraPerm) {
            onCallPermissionsReady(current.record.id, lastAudioPerm, lastCameraPerm)
        }
    }

    fun endActiveCall(reject: Boolean = false) {
        val current = _activeCall.value ?: return
        val status = when {
            reject -> "rejected"
            current.isAccepted -> "ended"
            else -> "missed"
        }
        cleanupActiveCall()
        viewModelScope.launch {
            repository.updateCallState(
                callId = current.record.id,
                status = status,
                durationSeconds = current.durationSeconds.toLong(),
            )
        }
    }

    fun toggleCallMute() {
        val current = _activeCall.value ?: return
        val next = !current.isMuted
        _activeCall.value = current.copy(isMuted = next)
        webRtcManager?.setMuted(next)
    }

    fun toggleCallCamera() {
        val current = _activeCall.value ?: return
        val next = !current.isCameraOn
        _activeCall.value = current.copy(isCameraOn = next)
        webRtcManager?.setCameraEnabled(next)
    }

    fun switchCallCamera() {
        webRtcManager?.switchCamera()
    }

    fun attachVideoSink(track: VideoTrack, sink: VideoSink) {
        webRtcManager?.attachVideoSink(track, sink)
    }

    fun detachVideoSink(track: VideoTrack, sink: VideoSink) {
        webRtcManager?.detachVideoSink(track, sink)
    }

    fun toggleCallSpeaker() {
        val current = _activeCall.value ?: return
        val next = !current.isSpeakerOn
        _activeCall.value = current.copy(isSpeakerOn = next)
        webRtcManager?.setSpeakerphoneOn(next)
    }

    // -------------------------------------------------------------------------
    // SOCIAL FEED, COMMENTS, STORIES & MESSAGE REACTIONS
    // -------------------------------------------------------------------------
    fun openPostComments(postId: String?) {
        _openPostIdForComments.value = postId
    }

    fun createPost(content: String, mood: String?, styleKey: String) {
        viewModelScope.launch {
            socialRepository.createPost(currentProfile.value, content, mood, styleKey).fold(
                onSuccess = { _feedbackMessage.value = "Post shared!" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not publish post." },
            )
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            socialRepository.deletePost(postId).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not delete post."
            }
        }
    }

    fun togglePostLike(post: SocialPost) {
        viewModelScope.launch {
            socialRepository.toggleLike(post).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not update like."
            }
        }
    }

    fun addComment(postId: String, content: String) {
        viewModelScope.launch {
            socialRepository.addComment(postId, currentProfile.value, content).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not add comment."
            }
        }
    }

    fun deleteComment(postId: String, commentId: String) {
        viewModelScope.launch {
            socialRepository.deleteComment(postId, commentId).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not delete comment."
            }
        }
    }

    fun createStory(text: String, styleKey: String) {
        viewModelScope.launch {
            socialRepository.createStory(currentProfile.value, text, styleKey).fold(
                onSuccess = { _feedbackMessage.value = "Story added for 24 hours!" },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not add story." },
            )
        }
    }

    fun markStoryViewed(storyId: String) {
        viewModelScope.launch { socialRepository.markStoryViewed(storyId) }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            socialRepository.deleteStory(storyId).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not delete story."
            }
        }
    }

    fun refreshSuggestedUsers() {
        viewModelScope.launch {
            socialRepository.discoverSuggestedUsers().onSuccess { _suggestedUsers.value = it }
        }
    }

    fun toggleMessageReaction(conversationId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleMessageReaction(conversationId, message.id, message.reactions, emoji).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not react to message."
            }
        }
    }

    private fun startCallTimer(callId: String) {
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (_activeCall.value?.record?.id == callId && _activeCall.value?.isAccepted == true) {
                delay(1_000L)
                val curr = _activeCall.value ?: break
                if (curr.record.id == callId && curr.isAccepted) {
                    _activeCall.value = curr.copy(durationSeconds = curr.durationSeconds + 1)
                }
            }
        }
    }

    private fun releaseWebRtcOnly() {
        iceCandidatesJob?.cancel()
        iceCandidatesJob = null
        rtcStateJob?.cancel()
        rtcStateJob = null
        webRtcManager?.release()
        webRtcManager = null
        activeCallIdForRtc = null
    }

    private fun cleanupActiveCall() {
        ringtoneManager.stop()
        callTimerJob?.cancel()
        callTimerJob = null
        releaseWebRtcOnly()
        _activeCall.value = null
    }

    override fun onCleared() {
        cleanupActiveCall()
        super.onCleared()
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun updateNotificationPrefs(
        messages: Boolean? = null,
        friends: Boolean? = null,
        calls: Boolean? = null,
        groups: Boolean? = null,
    ) {
        viewModelScope.launch {
            repository.updateNotificationPrefs(messages, friends, calls, groups)
        }
    }
}
