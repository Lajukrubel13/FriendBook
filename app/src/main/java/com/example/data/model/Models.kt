package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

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

@JsonClass(generateAdapter = true)
data class AuthUser(
    val id: String,
    val email: String? = null,
    @Json(name = "email_confirmed_at") val emailConfirmedAt: String? = null,
    @Json(name = "user_metadata") val userMetadata: Map<String, Any>? = null,
)

@JsonClass(generateAdapter = true)
data class AuthSession(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "expires_in") val expiresIn: Long = 3600,
    @Json(name = "expires_at") val expiresAtEpochSeconds: Long = 0,
    val user: AuthUser,
)

@JsonClass(generateAdapter = true)
data class UserProfile(
    val id: String,
    @Json(name = "unique_code") val uniqueCode: String = "",
    @Json(name = "full_name") val fullName: String = "",
    val username: String = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val bio: String = "",
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "last_seen") val lastSeen: String? = null,
    @Json(name = "show_online_status") val showOnlineStatus: Boolean = true,
    @Json(name = "show_last_seen") val showLastSeen: Boolean = true,
    @Json(name = "allow_friend_requests") val allowFriendRequests: Boolean = true,
    @Json(name = "fcm_token") val fcmToken: String? = null,
    @Json(name = "preferred_language") val preferredLanguage: String = "en",
) {
    val displayName: String
        get() = fullName.ifBlank { username.ifBlank { "FriendBook User" } }

    val initials: String
        get() = displayName.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "FB" }
}

@JsonClass(generateAdapter = true)
data class FriendRequest(
    val id: String,
    @Json(name = "sender_id") val senderId: String,
    @Json(name = "receiver_id") val receiverId: String,
    val status: String = "pending",
    @Json(name = "created_at") val createdAt: String? = null,
    @Transient val otherProfile: UserProfile? = null,
)

@JsonClass(generateAdapter = true)
data class Friendship(
    val id: String,
    @Json(name = "user_a") val userA: String,
    @Json(name = "user_b") val userB: String,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class Conversation(
    val id: String,
    @Json(name = "is_group") val isGroup: Boolean = false,
    val name: String? = null,
    @Json(name = "photo_url") val photoUrl: String? = null,
    @Json(name = "created_by") val createdBy: String? = null,
    @Json(name = "last_message_text") val lastMessageText: String? = null,
    @Json(name = "last_message_at") val lastMessageAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    @Transient val peerProfile: UserProfile? = null,
    @Transient val unreadCount: Int = 0,
    @Transient val memberCount: Int = 2,
) {
    fun displayTitle(fallbackGroup: String = "Group Chat"): String =
        if (isGroup) name?.takeIf { it.isNotBlank() } ?: fallbackGroup
        else peerProfile?.displayName ?: "Direct Chat"
}

@JsonClass(generateAdapter = true)
data class ConversationMember(
    val id: String,
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "user_id") val userId: String,
    val role: String = "member",
    @Json(name = "last_read_at") val lastReadAt: String? = null,
    @Json(name = "is_muted") val isMuted: Boolean = false,
    @Transient val profile: UserProfile? = null,
)

@JsonClass(generateAdapter = true)
data class ChatMessage(
    val id: String,
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "sender_id") val senderId: String,
    val content: String = "",
    @Json(name = "message_type") val messageType: String = "text",
    @Json(name = "reply_to_id") val replyToId: String? = null,
    val status: String = "sent",
    @Json(name = "edited_at") val editedAt: String? = null,
    @Json(name = "deleted_at") val deletedAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    @Transient val attachments: List<MessageAttachment> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MessageAttachment(
    val id: String,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "storage_bucket") val storageBucket: String,
    @Json(name = "storage_path") val storagePath: String,
    @Json(name = "file_name") val fileName: String,
    @Json(name = "mime_type") val mimeType: String,
    @Json(name = "file_size_bytes") val fileSizeBytes: Long = 0,
    @Json(name = "duration_ms") val durationMs: Int? = null,
)

@JsonClass(generateAdapter = true)
data class AppNotification(
    val id: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "actor_id") val actorId: String? = null,
    val type: String = "system",
    val title: String = "",
    val body: String = "",
    @Json(name = "reference_id") val referenceId: String? = null,
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CallRecord(
    val id: String,
    @Json(name = "conversation_id") val conversationId: String? = null,
    @Json(name = "caller_id") val callerId: String,
    @Json(name = "callee_id") val calleeId: String,
    @Json(name = "call_type") val callType: String = "audio",
    val status: String = "ringing",
    @Json(name = "sdp_offer") val sdpOffer: String? = null,
    @Json(name = "sdp_answer") val sdpAnswer: String? = null,
    @Json(name = "started_at") val startedAt: String? = null,
    @Json(name = "ended_at") val endedAt: String? = null,
    @Json(name = "duration_seconds") val durationSeconds: Int = 0,
    @Json(name = "created_at") val createdAt: String? = null,
    @Transient val peerProfile: UserProfile? = null,
)

@JsonClass(generateAdapter = true)
data class BlockedUser(
    val id: String,
    @Json(name = "blocker_id") val blockerId: String,
    @Json(name = "blocked_id") val blockedId: String,
    @Json(name = "created_at") val createdAt: String? = null,
    @Transient val profile: UserProfile? = null,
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

sealed interface AuthResult {
    data class Authenticated(val session: AuthSession) : AuthResult
    data class ConfirmationRequired(val email: String) : AuthResult
    data class Error(val message: String) : AuthResult
}

sealed interface RealtimeEvent {
    data class MessageChanged(val conversationId: String) : RealtimeEvent
    data class FriendRequestsChanged(val payload: String) : RealtimeEvent
    data class NotificationInserted(val userId: String) : RealtimeEvent
    data class CallChanged(val callId: String, val status: String?) : RealtimeEvent
    data class TypingStatus(val conversationId: String, val userId: String, val isTyping: Boolean) : RealtimeEvent
    data class WebRtcSignal(val callId: String, val kind: String, val payload: String) : RealtimeEvent
    data class ProfilePresenceChanged(val userId: String) : RealtimeEvent
    data class ConnectionState(val connected: Boolean) : RealtimeEvent
}
