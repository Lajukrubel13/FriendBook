package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SocialPost(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarUrl: String? = null,
    val content: String = "",
    val mood: String? = null,
    val styleKey: String = "classic",
    val mediaUrl: String? = null,
    val mediaType: String = "none", // "none", "image", "video"
    val category: String? = null,
    val hashtags: List<String> = emptyList(),
    val likeUids: List<String> = emptyList(),
    val commentCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val thumbnailUrl: String? = null,
    @get:Exclude val isStarter: Boolean = false,
) {
    fun isLikedBy(userId: String): Boolean = userId in likeUids
    val hasImage: Boolean get() = mediaType == "image" && !mediaUrl.isNullOrBlank()
    val hasVideo: Boolean get() = mediaType == "video" && !mediaUrl.isNullOrBlank()
    val engagementScore: Long get() = likeUids.size * 2L + commentCount * 3L
}

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarUrl: String? = null,
    val content: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StoryNote(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String? = null,
    val text: String = "",
    val styleKey: String = "ocean",
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun isActiveWithin24Hours(nowMs: Long = System.currentTimeMillis()): Boolean {
        val createdMs = createdAt?.toDate()?.time ?: return true
        return (nowMs - createdMs) <= 24L * 60L * 60L * 1000L
    }
}

@Keep
@IgnoreExtraProperties
data class ReelItem(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarUrl: String? = null,
    val caption: String = "",
    val videoUrl: String? = null,
    val thumbnailUrl: String? = null,
    val audioTitle: String? = null,
    val category: String = "Entertainment",
    val hashtags: List<String> = emptyList(),
    val styleKey: String = "ocean",
    val likeUids: List<String> = emptyList(),
    val commentCount: Long = 0L,
    val viewCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val isStarter: Boolean = false,
    @get:Exclude val sourceLabel: String? = null,
) {
    fun isLikedBy(userId: String): Boolean = userId in likeUids
    val hasPlayableVideo: Boolean get() = !videoUrl.isNullOrBlank() && (
        videoUrl.startsWith("https://", ignoreCase = true) ||
            videoUrl.startsWith("content://", ignoreCase = true) ||
            videoUrl.startsWith("file://", ignoreCase = true)
        )
    val engagementScore: Long get() = likeUids.size * 2L + commentCount * 3L + (viewCount / 5L)
}

@Keep
@IgnoreExtraProperties
data class ReelComment(
    @DocumentId val id: String = "",
    val reelId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarUrl: String? = null,
    val content: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedBookmark(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemType: String = "post", // "post" or "reel"
    @ServerTimestamp val createdAt: Timestamp? = null,
)

fun extractHashtags(text: String): List<String> {
    val regex = Regex("#([A-Za-z0-9_\\u0980-\\u09FF]{2,30})")
    return regex.findAll(text)
        .map { it.groupValues[1].lowercase() }
        .distinct()
        .take(10)
        .toList()
}

fun isValidHttpsUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val trimmed = url.trim()
    return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length <= 1500
}

fun isValidMediaUrl(url: String?, maxDataUriChars: Int = 340_000): Boolean {
    if (url.isNullOrBlank()) return false
    val trimmed = url.trim()
    return when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed.length <= 1500
        trimmed.startsWith("file://", ignoreCase = true) -> trimmed.length <= 1500
        trimmed.startsWith("content://", ignoreCase = true) -> trimmed.length <= 1500
        trimmed.startsWith("data:image/", ignoreCase = true) && trimmed.contains("base64,") ->
            trimmed.length <= maxDataUriChars
        else -> false
    }
}
