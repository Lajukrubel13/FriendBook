package com.example.data.repository

import com.example.data.model.PostComment
import com.example.data.model.SocialPost
import com.example.data.model.StoryNote
import com.example.data.model.UserProfile
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Isolated Firestore repository for social media features (feed posts, likes, comments,
 * 24-hour stories, and user discovery) so core chat/auth/WebRTC code stays clean and stable.
 */
class SocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing social feed.")

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.cleanMap(): Map<String, Any> =
        this.filterValues { it != null } as Map<String, Any>

    private fun <T> Flow<T>.logAndRethrow(op: OperationType, path: String, expectedUid: String): Flow<T> =
        this.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val ex = fsError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    // -------------------------------------------------------------------------
    // POSTS FEED
    // -------------------------------------------------------------------------
    fun observePosts(userId: String): Flow<List<SocialPost>> = flow {
        emitAll(
            db.collection("posts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, "posts", userId)
        )
    }

    suspend fun createPost(
        author: UserProfile?,
        content: String,
        mood: String?,
        styleKey: String,
    ): Result<Unit> {
        var path = "posts"
        return try {
            val uid = requireUserId()
            val cleanContent = content.trim().take(1500)
            if (cleanContent.isEmpty()) {
                return Result.failure(IllegalArgumentException("Please write something before posting."))
            }
            val ref = db.collection("posts").document()
            path = ref.path
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to (author?.displayName ?: "FriendBook User").take(120),
                "authorUsername" to (author?.username.orEmpty()).take(60),
                "authorAvatarUrl" to author?.avatarUrl?.take(1000),
                "content" to cleanContent,
                "mood" to mood?.trim()?.takeIf { it.isNotBlank() }?.take(40),
                "styleKey" to styleKey.take(24),
                "likeUids" to emptyList<String>(),
                "commentCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).cleanMap()
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(post: SocialPost): Result<Unit> {
        val path = "posts/${post.id}"
        return try {
            val uid = requireUserId()
            val alreadyLiked = uid in post.likeUids
            val op = if (alreadyLiked) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            db.collection("posts").document(post.id)
                .update(
                    mapOf(
                        "likeUids" to op,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // COMMENTS
    // -------------------------------------------------------------------------
    fun observeComments(postId: String, userId: String): Flow<List<PostComment>> = flow {
        val path = "posts/$postId/comments"
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    suspend fun addComment(postId: String, author: UserProfile?, content: String): Result<Unit> {
        var path = "posts/$postId/comments"
        return try {
            val uid = requireUserId()
            val clean = content.trim().take(600)
            if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Comment cannot be empty."))
            val postRef = db.collection("posts").document(postId)
            val commentRef = postRef.collection("comments").document()
            path = commentRef.path
            val batch = db.batch()
            val payload = mapOf(
                "postId" to postId,
                "authorId" to uid,
                "authorName" to (author?.displayName ?: "FriendBook User").take(120),
                "authorUsername" to (author?.username.orEmpty()).take(60),
                "authorAvatarUrl" to author?.avatarUrl?.take(1000),
                "content" to clean,
                "createdAt" to FieldValue.serverTimestamp(),
            ).cleanMap()
            batch.set(commentRef, payload)
            batch.update(
                postRef,
                mapOf(
                    "commentCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> {
        val path = "posts/$postId/comments/$commentId"
        return try {
            requireUserId()
            val postRef = db.collection("posts").document(postId)
            val commentRef = postRef.collection("comments").document(commentId)
            val batch = db.batch()
            batch.delete(commentRef)
            batch.update(
                postRef,
                mapOf(
                    "commentCount" to FieldValue.increment(-1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 24-HOUR STORIES / STATUS NOTES
    // -------------------------------------------------------------------------
    fun observeStories(userId: String): Flow<List<StoryNote>> = flow {
        emitAll(
            db.collection("stories")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(StoryNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.isActiveWithin24Hours(now) }
                }
                .logAndRethrow(OperationType.LIST, "stories", userId)
        )
    }

    suspend fun createStory(author: UserProfile?, text: String, styleKey: String): Result<Unit> {
        var path = "stories"
        return try {
            val uid = requireUserId()
            val clean = text.trim().take(280)
            if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Please write something for your story."))
            val ref = db.collection("stories").document()
            path = ref.path
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to (author?.displayName ?: "FriendBook User").take(120),
                "authorAvatarUrl" to author?.avatarUrl?.take(1000),
                "text" to clean,
                "styleKey" to styleKey.take(24),
                "viewerUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
            ).cleanMap()
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markStoryViewed(storyId: String): Result<Unit> {
        val path = "stories/$storyId"
        return try {
            val uid = requireUserId()
            db.collection("stories").document(storyId)
                .update(mapOf("viewerUids" to FieldValue.arrayUnion(uid)))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> {
        val path = "stories/$storyId"
        return try {
            requireUserId()
            db.collection("stories").document(storyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // DISCOVER SUGGESTED USERS
    // -------------------------------------------------------------------------
    suspend fun discoverSuggestedUsers(): Result<List<UserProfile>> {
        val uid = auth.currentUser?.uid ?: return Result.success(emptyList())
        return try {
            val snap = db.collection("profiles")
                .whereEqualTo("allowFriendRequests", true)
                .limit(40)
                .get()
                .await()
            val users = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.effectiveId != uid }
            Result.success(users)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "profiles")
            Result.failure(e)
        }
    }
}
