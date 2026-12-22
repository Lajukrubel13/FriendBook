package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(value: String?): AppThemeMode =
            entries.firstOrNull { it.key == value } ?: SYSTEM
    }
}

enum class AppLanguage(val code: String, val displayLabel: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val uniqueCode: String = "",
    val fullName: String = "",
    val username: String = "",
    val searchKey: String = "",
    val avatarUrl: String? = null,
    val bio: String = "",
    val online: Boolean = false,
    @ServerTimestamp val lastSeen: Timestamp? = null,
    val showOnlineStatus: Boolean = true,
    val showLastSeen: Boolean = true,
    val allowFriendRequests: Boolean = true,
    val preferredLanguage: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    @get:Exclude
    val isOnline: Boolean get() = online

    @get:Exclude
    val effectiveId: String get() = userId.ifBlank { id }

    @get:Exclude
    val displayName: String
        get() = fullName.ifBlank { username.ifBlank { "FriendBook User" } }

    @get:Exclude
    val initials: String
        get() = displayName.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "FB" }
}

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val participantUids: List<String> = emptyList(),
    val senderName: String = "",
    val senderUsername: String = "",
    val senderAvatarUrl: String? = null,
    val receiverName: String = "",
    val receiverUsername: String = "",
    val receiverAvatarUrl: String? = null,
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val otherProfile: UserProfile? = null,
)

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val group: Boolean = false,
    val name: String? = null,
    val photoUrl: String? = null,
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val lastMessageText: String? = null,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val peerProfile: UserProfile? = null,
    @get:Exclude val unreadCount: Int = 0,
) {
    @get:Exclude
    val isGroup: Boolean get() = group

    @get:Exclude
    val memberCount: Int get() = memberUids.size

    fun displayTitle(fallbackGroup: String = "Group Chat"): String =
        if (group) name?.takeIf { it.isNotBlank() } ?: fallbackGroup
        else peerProfile?.displayName ?: "Direct Chat"
}

@Keep
@IgnoreExtraProperties
data class ConversationMember(
    val id: String = "",
    val conversationId: String = "",
    val userId: String = "",
    val role: String = "member",
    val profile: UserProfile? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val content: String = "",
    val messageType: String = "text",
    val replyToId: String? = null,
    val status: String = "sent",
    val deleted: Boolean = false,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val attachmentSizeBytes: Long? = null,
    val attachmentDurationMs: Long? = null,
    val reactions: Map<String, String> = emptyMap(),
    @ServerTimestamp val editedAt: Timestamp? = null,
    @ServerTimestamp val deletedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorId: String = "",
    val type: String = "system",
    val title: String = "",
    val body: String = "",
    val referenceId: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    @get:Exclude
    val isRead: Boolean get() = read
}

@Keep
@IgnoreExtraProperties
data class CallRecord(
    @DocumentId val id: String = "",
    val conversationId: String? = null,
    val callerId: String = "",
    val calleeId: String = "",
    val participantUids: List<String> = emptyList(),
    val callerName: String = "",
    val calleeName: String = "",
    val callerAvatarUrl: String? = null,
    val calleeAvatarUrl: String? = null,
    val callType: String = "audio",
    val status: String = "ringing",
    val durationSeconds: Long = 0L,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    @ServerTimestamp val startedAt: Timestamp? = null,
    @ServerTimestamp val endedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val peerProfile: UserProfile? = null,
)

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String? = null,
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockerId: String = "",
    val blockedId: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class ConnectionCheckResult(
    val ok: Boolean,
    val statusCode: Int? = null,
    val message: String,
)

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val pushMessagesEnabled: Boolean = true,
    val pushFriendsEnabled: Boolean = true,
    val pushCallsEnabled: Boolean = true,
    val pushGroupsEnabled: Boolean = true,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
