package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.AuthResult
import com.example.data.model.CallRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ConnectionCheckResult
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.RealtimeEvent
import com.example.data.model.UserProfile
import com.example.data.repository.FriendBookRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant

data class ActiveCallUiState(
    val record: CallRecord,
    val peer: UserProfile,
    val isIncoming: Boolean,
    val isAccepted: Boolean = false,
    val isMuted: Boolean = false,
    val isCameraOn: Boolean = false,
    val isFrontCamera: Boolean = true,
    val durationSeconds: Int = 0,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val repository = FriendBookRepository(application.applicationContext)

    val preferences: StateFlow<AppPreferences> = repository.preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val session = repository.session
    val sessionInitialized = repository.sessionInitialized
    val currentProfile = repository.currentProfile
    val conversations = repository.conversations
    val messagesByConversation = repository.messagesByConversation
    val friends = repository.friends
    val incomingRequests = repository.incomingRequests
    val sentRequests = repository.sentRequests
    val blockedUsers = repository.blockedUsers
    val notifications = repository.notifications
    val callHistory = repository.callHistory
    val isOnlineNetwork = repository.isOnlineNetwork
    val isRealtimeConnected = repository.isRealtimeConnected

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _verificationEmail = MutableStateFlow<String?>(null)
    val verificationEmail: StateFlow<String?> = _verificationEmail.asStateFlow()

    private val _connectionCheck = MutableStateFlow<ConnectionCheckResult?>(null)
    val connectionCheck: StateFlow<ConnectionCheckResult?> = _connectionCheck.asStateFlow()

    private val _checkingConnection = MutableStateFlow(false)
    val checkingConnection: StateFlow<Boolean> = _checkingConnection.asStateFlow()

    private val _searchResults = MutableStateFlow<List<UserProfile>>(emptyList())
    val searchResults: StateFlow<List<UserProfile>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _typingByConversation = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val typingByConversation: StateFlow<Map<String, Set<String>>> = _typingByConversation.asStateFlow()

    private val _activeCall = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCall: StateFlow<ActiveCallUiState?> = _activeCall.asStateFlow()

    private val _groupMembers = MutableStateFlow<Map<String, List<ConversationMember>>>(emptyMap())
    val groupMembers: StateFlow<Map<String, List<ConversationMember>>> = _groupMembers.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    init {
        viewModelScope.launch {
            repository.realtimeEvents.collect { event ->
                when (event) {
                    is RealtimeEvent.TypingStatus -> {
                        val me = session.value?.user?.id
                        if (event.userId != me) {
                            val current = _typingByConversation.value[event.conversationId].orEmpty()
                            val updated = if (event.isTyping) current + event.userId else current - event.userId
                            _typingByConversation.value = _typingByConversation.value + (event.conversationId to updated)
                        }
                    }
                    is RealtimeEvent.CallChanged -> {
                        val active = _activeCall.value
                        if (active != null && active.record.id == event.callId) {
                            when (event.status) {
                                "accepted" -> {
                                    _activeCall.value = active.copy(isAccepted = true)
                                    startCallTimer(active.record.id)
                                }
                                "ended", "rejected", "missed" -> _activeCall.value = null
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun clearVerificationNotice() {
        _verificationEmail.value = null
    }

    fun testConnection() {
        viewModelScope.launch {
            _checkingConnection.value = true
            _connectionCheck.value = repository.testSupabaseConnection()
            _checkingConnection.value = false
        }
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _authError.value = "Please enter both email and password."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _authError.value = null
            when (val res = repository.signIn(email, password)) {
                is AuthResult.Authenticated -> _feedbackMessage.value = "Signed in successfully."
                is AuthResult.ConfirmationRequired -> _verificationEmail.value = res.email
                is AuthResult.Error -> _authError.value = res.message
            }
            _busy.value = false
        }
    }

    fun signUp(fullName: String, username: String, email: String, password: String) {
        val cleanUser = username.trim().lowercase()
        if (fullName.isBlank() || cleanUser.length < 3 || !email.contains("@") || password.length < 6) {
            _authError.value = "Enter full name, 3+ char username, valid email, and 6+ char password."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _authError.value = null
            when (val res = repository.signUp(email, password, fullName, cleanUser)) {
                is AuthResult.Authenticated -> _feedbackMessage.value = "Account created."
                is AuthResult.ConfirmationRequired -> _verificationEmail.value = res.email
                is AuthResult.Error -> _authError.value = res.message
            }
            _busy.value = false
        }
    }

    fun signInWithGoogleIdToken(idToken: String) {
        viewModelScope.launch {
            _busy.value = true
            _authError.value = null
            when (val res = repository.signInWithGoogleIdToken(idToken)) {
                is AuthResult.Authenticated -> _feedbackMessage.value = "Signed in with Google."
                is AuthResult.ConfirmationRequired -> _verificationEmail.value = res.email
                is AuthResult.Error -> _authError.value = res.message
            }
            _busy.value = false
        }
    }

    fun reportAuthError(message: String) {
        _authError.value = message
    }

    fun sendPasswordReset(email: String, onSuccess: () -> Unit) {
        if (!email.contains("@")) {
            _authError.value = "Please enter a valid email address."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            repository.sendPasswordReset(email).fold(
                onSuccess = {
                    _feedbackMessage.value = "Password reset link sent (if account exists)."
                    onSuccess()
                },
                onFailure = { _authError.value = it.message ?: "Failed to send reset link." },
            )
            _busy.value = false
        }
    }

    fun resendVerification(email: String) {
        viewModelScope.launch {
            repository.resendVerification(email).fold(
                onSuccess = { _feedbackMessage.value = "Verification email sent." },
                onFailure = { _authError.value = it.message ?: "Failed to resend email." },
            )
        }
    }

    fun logout() {
        viewModelScope.launch { repository.signOut() }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            _busy.value = true
            repository.deleteAccount().fold(
                onSuccess = { _feedbackMessage.value = "Account permanently deleted." },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not delete account." },
            )
            _busy.value = false
        }
    }

    fun refreshAll() {
        viewModelScope.launch { repository.refreshAllData() }
    }

    fun searchUsers(query: String) {
        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            repository.searchUsers(query).fold(
                onSuccess = { _searchResults.value = it },
                onFailure = { _feedbackMessage.value = it.message ?: "Search failed." },
            )
            _isSearching.value = false
        }
    }

    fun sendFriendRequest(userId: String) {
        viewModelScope.launch {
            repository.sendFriendRequest(userId).fold(
                onSuccess = { _feedbackMessage.value = "Friend request sent." },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not send request." },
            )
        }
    }

    fun acceptFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.acceptFriendRequest(requestId).fold(
                onSuccess = { _feedbackMessage.value = "Friend request accepted." },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not accept request." },
            )
        }
    }

    fun rejectFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.rejectFriendRequest(requestId).onFailure {
                _feedbackMessage.value = it.message ?: "Action failed."
            }
        }
    }

    fun cancelFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.cancelFriendRequest(requestId).onFailure {
                _feedbackMessage.value = it.message ?: "Action failed."
            }
        }
    }

    fun removeFriend(friendId: String) {
        viewModelScope.launch {
            repository.removeFriend(friendId).fold(
                onSuccess = { _feedbackMessage.value = "Friend removed." },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not remove friend." },
            )
        }
    }

    fun blockUser(userId: String) {
        viewModelScope.launch {
            repository.blockUser(userId).fold(
                onSuccess = { _feedbackMessage.value = "User blocked." },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not block user." },
            )
        }
    }

    fun unblockUser(userId: String) {
        viewModelScope.launch {
            repository.unblockUser(userId).fold(
                onSuccess = { _feedbackMessage.value = "User unblocked." },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not unblock user." },
            )
        }
    }

    fun reportUser(userId: String, reason: String, details: String) {
        if (reason.isBlank()) return
        viewModelScope.launch {
            repository.reportUser(userId, reason, details).fold(
                onSuccess = { _feedbackMessage.value = "Report submitted." },
                onFailure = { _feedbackMessage.value = it.message ?: "Report failed." },
            )
        }
    }

    fun openDirectChat(otherUserId: String, onOpen: (String) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            repository.openDirectConversation(otherUserId).fold(
                onSuccess = { convId -> onOpen(convId) },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not open chat." },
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
            repository.createGroup(name, photoUri, memberIds).fold(
                onSuccess = { onCreated(it) },
                onFailure = { _feedbackMessage.value = it.message ?: "Group creation failed." },
            )
            _busy.value = false
        }
    }

    fun loadGroupMembers(conversationId: String) {
        viewModelScope.launch {
            repository.fetchGroupMembers(conversationId).onSuccess { list ->
                _groupMembers.value = _groupMembers.value + (conversationId to list)
            }
        }
    }

    fun addGroupMember(conversationId: String, userId: String) {
        viewModelScope.launch {
            repository.addGroupMember(conversationId, userId).fold(
                onSuccess = {
                    loadGroupMembers(conversationId)
                    _feedbackMessage.value = "Member added."
                },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not add member." },
            )
        }
    }

    fun removeGroupMember(conversationId: String, userId: String, onLeft: (() -> Unit)? = null) {
        viewModelScope.launch {
            repository.removeGroupMember(conversationId, userId).fold(
                onSuccess = {
                    if (userId == session.value?.user?.id) {
                        onLeft?.invoke()
                    } else {
                        loadGroupMembers(conversationId)
                    }
                },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not update members." },
            )
        }
    }

    fun openConversationMessages(conversationId: String) {
        viewModelScope.launch { repository.loadMessages(conversationId) }
    }

    fun sendTextMessage(conversationId: String, content: String, replyToId: String?) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.sendTextMessage(conversationId, clean, replyToId).onFailure {
                _feedbackMessage.value = it.message ?: "Message failed to send."
            }
            repository.sendTypingIndicator(conversationId, false)
        }
    }

    fun sendAttachment(conversationId: String, uri: Uri, type: String) {
        viewModelScope.launch {
            _busy.value = true
            repository.sendAttachmentMessage(conversationId, uri, type).onFailure {
                _feedbackMessage.value = it.message ?: "Attachment upload failed."
            }
            _busy.value = false
        }
    }

    fun toggleVoiceRecording(conversationId: String) {
        if (_isRecordingVoice.value) {
            val recorded = repository.mediaHelper.stopVoiceRecording()
            _isRecordingVoice.value = false
            if (recorded != null) {
                val (file, durationMs) = recorded
                viewModelScope.launch {
                    repository.sendVoiceNoteMessage(conversationId, file, durationMs).onFailure {
                        _feedbackMessage.value = it.message ?: "Voice note upload failed."
                    }
                }
            }
        } else {
            repository.mediaHelper.startVoiceRecording().fold(
                onSuccess = { _isRecordingVoice.value = true },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not start microphone." },
            )
        }
    }

    fun editMessage(conversationId: String, message: ChatMessage, newContent: String) {
        if (newContent.isBlank()) return
        viewModelScope.launch {
            repository.editMessage(conversationId, message.id, newContent.trim()).onFailure {
                _feedbackMessage.value = it.message ?: "Could not edit message."
            }
        }
    }

    fun deleteMessage(conversationId: String, messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(conversationId, messageId).onFailure {
                _feedbackMessage.value = it.message ?: "Could not delete message."
            }
        }
    }

    fun notifyTyping(conversationId: String, isTyping: Boolean) {
        repository.sendTypingIndicator(conversationId, isTyping)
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
                onFailure = { _feedbackMessage.value = it.message ?: "Profile update failed." },
            )
            _busy.value = false
        }
    }

    fun uploadProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            repository.uploadProfilePhoto(uri).fold(
                onSuccess = { _feedbackMessage.value = "Profile photo updated." },
                onFailure = { _feedbackMessage.value = it.message ?: "Photo upload failed." },
            )
            _busy.value = false
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { repository.markAllNotificationsRead() }
    }

    fun startCall(peer: UserProfile, conversationId: String?, callType: String) {
        viewModelScope.launch {
            repository.initiateCall(peer, conversationId, callType).fold(
                onSuccess = { rec ->
                    _activeCall.value = ActiveCallUiState(
                        record = rec,
                        peer = peer,
                        isIncoming = false,
                        isCameraOn = callType == "video",
                    )
                },
                onFailure = { _feedbackMessage.value = it.message ?: "Could not initiate call signaling." },
            )
        }
    }

    fun acceptActiveCall() {
        val current = _activeCall.value ?: return
        _activeCall.value = current.copy(isAccepted = true)
        viewModelScope.launch {
            repository.updateCallState(current.record.id, "accepted", startedAt = Instant.now().toString())
        }
        startCallTimer(current.record.id)
    }

    fun endActiveCall(reject: Boolean = false) {
        val current = _activeCall.value ?: return
        val status = when {
            reject -> "rejected"
            current.isAccepted -> "ended"
            else -> "missed"
        }
        _activeCall.value = null
        viewModelScope.launch {
            repository.updateCallState(
                callId = current.record.id,
                status = status,
                durationSeconds = current.durationSeconds,
            )
        }
    }

    fun toggleCallMute() {
        _activeCall.value = _activeCall.value?.let { it.copy(isMuted = !it.isMuted) }
    }

    fun toggleCallCamera() {
        _activeCall.value = _activeCall.value?.let { it.copy(isCameraOn = !it.isCameraOn) }
    }

    fun switchCallCamera() {
        _activeCall.value = _activeCall.value?.let { it.copy(isFrontCamera = !it.isFrontCamera) }
    }

    private fun startCallTimer(callId: String) {
        viewModelScope.launch {
            while (_activeCall.value?.record?.id == callId && _activeCall.value?.isAccepted == true) {
                delay(1_000L)
                val curr = _activeCall.value ?: break
                if (curr.record.id == callId && curr.isAccepted) {
                    _activeCall.value = curr.copy(durationSeconds = curr.durationSeconds + 1)
                }
            }
        }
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
