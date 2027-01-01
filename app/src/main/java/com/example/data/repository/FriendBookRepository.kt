package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.example.data.local.SessionPreferences
import com.example.data.media.MediaHelper
import com.example.data.model.AppLanguage
import com.example.data.model.AppNotification
import com.example.data.model.AppThemeMode
import com.example.data.model.BlockedUser
import com.example.data.model.CallRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ConnectionCheckResult
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.IceCandidateDoc
import com.example.data.model.UserProfile
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

class FriendBookRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    val preferences = SessionPreferences(context)
    val mediaHelper = MediaHelper(context)

    init {
        mediaHelper.ensureNotificationChannels()
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network: Network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun checkConnectivity(): Boolean = isNetworkAvailable()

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

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.cleanMap(): Map<String, Any> =
        this.filterValues { it != null } as Map<String, Any>

    private fun canonicalPairId(a: String, b: String): String =
        if (a < b) "${a}_${b}" else "${b}_${a}"

    // -------------------------------------------------------------------------
    // PROFILE BOOTSTRAP & OBSERVATION
    // -------------------------------------------------------------------------
    suspend fun ensureMyProfileExists(
        preferredFullName: String? = null,
        preferredUsername: String? = null,
    ): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "profiles/$uid"
        return try {
            val docRef = db.collection("profiles").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val updates = mutableMapOf<String, Any>(
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                val cleanPrefName = preferredFullName?.trim()?.takeIf { it.isNotBlank() }
                if (cleanPrefName != null && (existing?.fullName.isNullOrBlank() || existing?.fullName == "FriendBook User")) {
                    updates["fullName"] = cleanPrefName.take(100)
                    val safeUser = (preferredUsername?.trim()?.takeIf { it.isNotBlank() }
                        ?: existing?.username
                        ?: "user${uid.take(6).lowercase()}")
                        .lowercase()
                        .replace(Regex("[^a-z0-9._]"), "")
                        .ifBlank { "user${uid.take(6).lowercase()}" }
                        .take(28)
                    val code = existing?.uniqueCode?.ifBlank { "FB-${uid.take(8).uppercase()}" } ?: "FB-${uid.take(8).uppercase()}"
                    updates["username"] = safeUser
                    updates["searchKey"] = "$cleanPrefName $safeUser $code".lowercase().take(200)
                }
                try {
                    docRef.update(updates).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.UPDATE, path)
                }
                Result.success(existing ?: UserProfile(id = uid, userId = uid))
            } else {
                val user = auth.currentUser
                val cleanPrefName = preferredFullName?.trim()?.takeIf { it.isNotBlank() }
                val rawName = cleanPrefName
                    ?: user?.displayName?.takeIf { it.isNotBlank() }
                    ?: "FriendBook User"
                val baseUsername = (preferredUsername?.trim()?.takeIf { it.isNotBlank() }
                    ?: user?.email?.substringBefore("@")
                    ?: rawName)
                    .lowercase()
                    .replace(Regex("[^a-z0-9._]"), "")
                    .ifBlank { "user${uid.take(6).lowercase()}" }
                    .take(28)
                val code = "FB-${uid.take(8).uppercase()}"
                val payload = mapOf(
                    "userId" to uid,
                    "uniqueCode" to code,
                    "fullName" to rawName.take(100),
                    "username" to baseUsername,
                    "searchKey" to "$rawName $baseUsername $code".lowercase().take(200),
                    "avatarUrl" to user?.photoUrl?.toString()?.take(1000),
                    "bio" to "",
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "showOnlineStatus" to true,
                    "showLastSeen" to true,
                    "allowFriendRequests" to true,
                    "preferredLanguage" to "en",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).cleanMap()
                docRef.set(payload).await()
                val fallbackProfile = UserProfile(
                    id = uid,
                    userId = uid,
                    uniqueCode = code,
                    fullName = rawName,
                    username = baseUsername,
                )
                val created = try {
                    docRef.get().await()
                        .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: fallbackProfile
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    fallbackProfile
                }
                if (user != null && cleanPrefName != null) {
                    if (user.displayName.isNullOrBlank()) {
                        try {
                            user.updateProfile(
                                UserProfileChangeRequest.Builder()
                                    .setDisplayName(cleanPrefName)
                                    .build()
                            ).await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("Auth", "Failed to set Firebase display name", e)
                        }
                    }
                    if (!user.isEmailVerified) {
                        try {
                            user.sendEmailVerification().await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("Auth", "Failed to send verification email", e)
                        }
                    }
                }
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMyProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "profiles/$userId"
        emitAll(
            db.collection("profiles").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(OperationType.GET, path, userId)
        )
    }

    suspend fun setPresence(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        val path = "profiles/$uid"
        try {
            db.collection("profiles").document(uid)
                .update(mapOf("online" to online, "lastSeen" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()))
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    suspend fun fetchProfilesByIds(userIds: List<String>): Map<String, UserProfile> {
        val result = mutableMapOf<String, UserProfile>()
        for (uid in userIds.distinct()) {
            if (uid.isBlank()) continue
            try {
                val snap = db.collection("profiles").document(uid).get().await()
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.let { result[uid] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, "profiles/$uid")
            }
        }
        return result
    }

    suspend fun searchUsers(query: String): Result<List<UserProfile>> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val clean = query.trim().trimStart('@', '#').trim().lowercase().replace(Regex("\\s+"), " ")
        if (clean.length < 2) return Result.success(emptyList())
        val tokens = clean.split(" ").filter { it.isNotEmpty() }
        return try {
            val snap = db.collection("profiles")
                .whereEqualTo("allowFriendRequests", true)
                .limit(500)
                .get()
                .await()
            val matches = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.effectiveId != uid }
                .mapNotNull { profile ->
                    val normName = profile.fullName.trim().lowercase().replace(Regex("\\s+"), " ")
                    val normUsername = profile.username.trim().trimStart('@').lowercase()
                    val normCode = profile.uniqueCode.trim().lowercase()
                    val normSearchKey = profile.searchKey.trim().lowercase().replace(Regex("\\s+"), " ")
                    val haystack = "$normName $normUsername $normCode $normSearchKey"
                    val isMatch = haystack.contains(clean) || tokens.all { token -> haystack.contains(token) }
                    if (!isMatch) return@mapNotNull null
                    val rank = when {
                        normName == clean || normUsername == clean || normCode == clean -> 0
                        normName.startsWith(clean) || normUsername.startsWith(clean) -> 1
                        normName.contains(clean) || normUsername.contains(clean) || normCode.contains(clean) -> 2
                        else -> 3
                    }
                    rank to profile
                }
                .sortedWith(compareBy({ it.first }, { it.second.displayName.lowercase() }))
                .map { it.second }
            Result.success(matches)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "profiles")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        fullName: String,
        username: String,
        bio: String,
        showOnlineStatus: Boolean,
        showLastSeen: Boolean,
        allowFriendRequests: Boolean,
    ): Result<Unit> {
        var path = "profiles/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "profiles/$uid"
            val docRef = db.collection("profiles").document(uid)
            val snap = docRef.get().await()
            val code = snap.getString("uniqueCode").orEmpty()
            val cleanName = fullName.trim().take(100)
            val cleanUser = username.trim().lowercase().take(40).ifBlank { "user${uid.take(6)}" }
            val payload = mapOf(
                "fullName" to cleanName,
                "username" to cleanUser,
                "searchKey" to "$cleanName $cleanUser $code".lowercase().take(200),
                "bio" to bio.trim().take(280),
                "showOnlineStatus" to showOnlineStatus,
                "showLastSeen" to showLastSeen,
                "allowFriendRequests" to allowFriendRequests,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePhotoUrl(photoUrl: String): Result<Unit> {
        var path = "profiles/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "profiles/$uid"
            db.collection("profiles").document(uid)
                .update(mapOf("avatarUrl" to photoUrl.take(38_000), "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun testFirestoreConnection(): ConnectionCheckResult {
        val uid = auth.currentUser?.uid
        return try {
            if (uid == null) {
                return ConnectionCheckResult(
                    ok = false,
                    message = "Sign in with Google to verify live Firestore read/write access.",
                )
            }
            val snap = db.collection("profiles").document(uid).get().await()
            ConnectionCheckResult(
                ok = true,
                statusCode = 200,
                message = "Connected to Firebase Firestore (profile doc ${if (snap.exists()) "verified" else "ready"}).",
            )
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "profiles/${uid ?: "none"}")
            ConnectionCheckResult(ok = false, message = e.localizedMessage ?: "Firestore connection check failed.")
        }
    }

    // -------------------------------------------------------------------------
    // FRIENDSHIPS, FRIEND REQUESTS, BLOCKED USERS, REPORTS
    // -------------------------------------------------------------------------
    fun observeFriendships(userId: String): Flow<List<Friendship>> = flow {
        emitAll(
            db.collection("friendships")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap -> snap.toObjects(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(OperationType.LIST, "friendships", userId)
        )
    }

    fun observeFriendRequests(userId: String): Flow<List<FriendRequest>> = flow {
        emitAll(
            db.collection("friend_requests")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "pending" }
                }
                .logAndRethrow(OperationType.LIST, "friend_requests", userId)
        )
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        val path = "users/$userId/blocked"
        emitAll(
            db.collection("users").document(userId).collection("blocked")
                .snapshots()
                .map { snap -> snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    suspend fun sendFriendRequest(myProfile: UserProfile?, target: UserProfile): Result<Unit> {
        var path = "friend_requests"
        return try {
            val uid = requireUserId()
            val targetId = target.effectiveId
            if (uid == targetId) return Result.failure(IllegalArgumentException("You cannot send a friend request to yourself."))
            val reqId = canonicalPairId(uid, targetId)
            path = "friend_requests/$reqId"
            val payload = mapOf(
                "senderId" to uid,
                "receiverId" to targetId,
                "participantUids" to listOf(uid, targetId).sorted(),
                "senderName" to (myProfile?.displayName ?: "FriendBook User"),
                "senderUsername" to (myProfile?.username.orEmpty()),
                "senderAvatarUrl" to myProfile?.avatarUrl?.takeIf { it.length <= 1000 },
                "receiverName" to target.displayName,
                "receiverUsername" to target.username,
                "receiverAvatarUrl" to target.avatarUrl?.takeIf { it.length <= 1000 },
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).cleanMap()
            db.collection("friend_requests").document(reqId).set(payload).await()
            createNotification(
                recipientId = targetId,
                type = "friend_request",
                title = "New Friend Request",
                body = "${myProfile?.displayName ?: "Someone"} sent you a friend request.",
                referenceId = reqId,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(request: FriendRequest): Result<Unit> {
        val path = "friend_requests/${request.id}"
        return try {
            val uid = requireUserId()
            val pairId = canonicalPairId(request.senderId, request.receiverId)
            val batch = db.batch()
            batch.update(
                db.collection("friend_requests").document(request.id),
                mapOf("status" to "accepted", "updatedAt" to FieldValue.serverTimestamp()),
            )
            batch.set(
                db.collection("friendships").document(pairId),
                mapOf(
                    "memberUids" to listOf(request.senderId, request.receiverId).sorted(),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            createNotification(
                recipientId = if (request.senderId == uid) request.receiverId else request.senderId,
                type = "friend_accepted",
                title = "Friend Request Accepted",
                body = "Your friend request was accepted on FriendBook.",
                referenceId = pairId,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFriendRequestStatus(requestId: String, status: String): Result<Unit> {
        val path = "friend_requests/$requestId"
        return try {
            requireUserId()
            db.collection("friend_requests").document(requestId)
                .update(mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendId: String): Result<Unit> {
        var path = "friendships"
        return try {
            val uid = requireUserId()
            val pairId = canonicalPairId(uid, friendId)
            path = "friendships/$pairId"
            db.collection("friendships").document(pairId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(target: UserProfile): Result<Unit> {
        var path = "users/blocked"
        return try {
            val uid = requireUserId()
            val targetId = target.effectiveId
            path = "users/$uid/blocked/$targetId"
            val payload = mapOf(
                "blockerId" to uid,
                "blockedId" to targetId,
                "displayName" to target.displayName.take(120),
                "username" to target.username.take(60),
                "avatarUrl" to target.avatarUrl?.takeIf { it.length <= 1000 },
                "createdAt" to FieldValue.serverTimestamp(),
            ).cleanMap()
            db.collection("users").document(uid).collection("blocked").document(targetId).set(payload).await()
            removeFriend(targetId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUserId: String): Result<Unit> {
        var path = "users/blocked"
        return try {
            val uid = requireUserId()
            path = "users/$uid/blocked/$targetUserId"
            db.collection("users").document(uid).collection("blocked").document(targetUserId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun reportUser(targetUserId: String, reason: String, details: String): Result<Unit> {
        var path = "reports"
        return try {
            val uid = requireUserId()
            val ref = db.collection("reports").document()
            path = ref.path
            val payload = mapOf(
                "reporterId" to uid,
                "reportedUserId" to targetUserId,
                "reason" to reason.trim().take(100),
                "details" to details.trim().take(1000).takeIf { it.isNotBlank() },
                "status" to "open",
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

    // -------------------------------------------------------------------------
    // CONVERSATIONS, GROUPS, MESSAGES, TYPING
    // -------------------------------------------------------------------------
    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        emitAll(
            db.collection("conversations")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt }
                }
                .logAndRethrow(OperationType.LIST, "conversations", userId)
        )
    }

    suspend fun openDirectConversation(otherUserId: String): Result<String> {
        var path = "conversations"
        var op = OperationType.GET
        return try {
            val uid = requireUserId()
            if (uid == otherUserId) {
                return Result.failure(IllegalArgumentException("You cannot start a direct chat with yourself."))
            }
            val convId = "direct_${canonicalPairId(uid, otherUserId)}"
            path = "conversations/$convId"
            val docRef = db.collection("conversations").document(convId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                op = OperationType.CREATE
                val sorted = listOf(uid, otherUserId).sorted()
                docRef.set(
                    mapOf(
                        "group" to false,
                        "createdBy" to uid,
                        "memberUids" to sorted,
                        "adminUids" to sorted,
                        "lastMessageText" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }

    suspend fun createGroup(name: String, memberIds: List<String>): Result<Conversation> {
        var path = "conversations"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            val members = (memberIds + uid).distinct().take(50)
            val ref = db.collection("conversations").document()
            path = ref.path
            val payload = mapOf(
                "group" to true,
                "name" to cleanName,
                "createdBy" to uid,
                "memberUids" to members,
                "adminUids" to listOf(uid),
                "lastMessageText" to "Group created",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            members.filter { it != uid }.forEach { memberUid ->
                createNotification(
                    recipientId = memberUid,
                    type = "group_update",
                    title = "Added to group",
                    body = "You were added to $cleanName.",
                    referenceId = ref.id,
                )
            }
            Result.success(
                Conversation(
                    id = ref.id,
                    group = true,
                    name = cleanName,
                    createdBy = uid,
                    memberUids = members,
                    adminUids = listOf(uid),
                    lastMessageText = "Group created",
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchGroupMembers(conversation: Conversation): List<ConversationMember> {
        val profiles = fetchProfilesByIds(conversation.memberUids)
        return conversation.memberUids.map { uid ->
            ConversationMember(
                id = "${conversation.id}_$uid",
                conversationId = conversation.id,
                userId = uid,
                role = if (uid in conversation.adminUids) "admin" else "member",
                profile = profiles[uid],
            )
        }
    }

    suspend fun addGroupMember(conversation: Conversation, userId: String): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            requireUserId()
            val updatedMembers = (conversation.memberUids + userId).distinct().take(50)
            db.collection("conversations").document(conversation.id)
                .update(mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(conversation: Conversation, userId: String): Result<Unit> {
        val path = "conversations/${conversation.id}"
        return try {
            requireUserId()
            val updatedMembers = conversation.memberUids.filter { it != userId }
            db.collection("conversations").document(conversation.id)
                .update(mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(conversationId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    fun observeTyping(conversationId: String, userId: String): Flow<Set<String>> = flow {
        val path = "conversations/$conversationId/typing"
        emitAll(
            db.collection("conversations").document(conversationId).collection("typing")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        val uid = doc.getString("userId")
                        val typing = doc.getBoolean("typing") == true
                        if (typing && uid != null && uid != userId) uid else null
                    }.toSet()
                }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    suspend fun setTypingStatus(conversation: Conversation, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        val path = "conversations/${conversation.id}/typing/$uid"
        try {
            db.collection("conversations").document(conversation.id)
                .collection("typing").document(uid)
                .set(
                    mapOf(
                        "conversationId" to conversation.id,
                        "userId" to uid,
                        "typing" to isTyping,
                        "memberUids" to conversation.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
        }
    }

    suspend fun sendMessage(
        conversation: Conversation,
        content: String,
        messageType: String = "text",
        replyToId: String? = null,
        attachmentName: String? = null,
        attachmentMime: String? = null,
        attachmentSizeBytes: Long? = null,
        attachmentDurationMs: Long? = null,
    ): Result<Unit> {
        var path = "conversations/${conversation.id}/messages"
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("conversations").document(conversation.id).collection("messages").document()
            path = msgRef.path
            val batch = db.batch()
            val payload = mapOf(
                "conversationId" to conversation.id,
                "senderId" to uid,
                "memberUids" to conversation.memberUids,
                "content" to content.trim().take(4000),
                "messageType" to messageType,
                "replyToId" to replyToId?.takeIf { it.isNotBlank() },
                "status" to "sent",
                "deleted" to false,
                "attachmentName" to attachmentName?.take(255),
                "attachmentMime" to attachmentMime?.take(120),
                "attachmentSizeBytes" to attachmentSizeBytes,
                "attachmentDurationMs" to attachmentDurationMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).cleanMap()
            batch.set(msgRef, payload)
            val preview = when (messageType) {
                "image" -> "Photo"
                "video" -> "Video"
                "audio" -> "Voice message"
                "document" -> "Document"
                else -> content.trim().take(120)
            }
            batch.update(
                db.collection("conversations").document(conversation.id),
                mapOf(
                    "lastMessageText" to preview,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            conversation.memberUids.filter { it != uid }.forEach { peerUid ->
                createNotification(
                    recipientId = peerUid,
                    type = "message",
                    title = if (conversation.group) conversation.displayTitle() else "New Message",
                    body = preview,
                    referenceId = conversation.id,
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendAttachmentMetadata(conversation: Conversation, uri: Uri, type: String): Result<Unit> {
        val file = mediaHelper.readPickedFile(uri).getOrElse { return Result.failure(it) }
        return sendMessage(
            conversation = conversation,
            content = file.fileName,
            messageType = type,
            attachmentName = file.fileName,
            attachmentMime = file.mimeType,
            attachmentSizeBytes = file.sizeBytes,
        )
    }

    suspend fun sendVoiceNoteMetadata(conversation: Conversation, file: File, durationMs: Int): Result<Unit> {
        val seconds = (durationMs / 1000).coerceAtLeast(1)
        return sendMessage(
            conversation = conversation,
            content = "Voice message (${seconds}s)",
            messageType = "audio",
            attachmentName = file.name,
            attachmentMime = "audio/mp4",
            attachmentSizeBytes = file.length(),
            attachmentDurationMs = durationMs.toLong(),
        )
    }

    suspend fun editMessage(conversationId: String, messageId: String, newContent: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "content" to newContent.trim().take(4000),
                        "editedAt" to FieldValue.serverTimestamp(),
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

    suspend fun softDeleteMessage(conversationId: String, messageId: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "content" to "",
                        "deleted" to true,
                        "deletedAt" to FieldValue.serverTimestamp(),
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

    suspend fun toggleMessageReaction(
        conversationId: String,
        messageId: String,
        currentReactions: Map<String, String>,
        emoji: String,
    ): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val next = currentReactions.toMutableMap()
            if (next[uid] == emoji) next.remove(uid) else next[uid] = emoji.take(12)
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "reactions" to next,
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
    // NOTIFICATIONS
    // -------------------------------------------------------------------------
    fun observeNotifications(userId: String): Flow<List<AppNotification>> = flow {
        emitAll(
            db.collection("notifications")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, "notifications", userId)
        )
    }

    suspend fun createNotification(
        recipientId: String,
        type: String,
        title: String,
        body: String,
        referenceId: String?,
    ): Result<Unit> {
        var path = "notifications"
        return try {
            val uid = requireUserId()
            val ref = db.collection("notifications").document()
            path = ref.path
            val payload = mapOf(
                "userId" to recipientId,
                "actorId" to uid,
                "type" to type,
                "title" to title.take(140),
                "body" to body.take(400),
                "referenceId" to referenceId?.takeIf { it.isNotBlank() },
                "read" to false,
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

    suspend fun markNotificationRead(id: String): Result<Unit> {
        val path = "notifications/$id"
        return try {
            requireUserId()
            db.collection("notifications").document(id).update(mapOf("read" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(ids: List<String>): Result<Unit> {
        if (ids.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId()
            val batch = db.batch()
            ids.take(400).forEach { id ->
                batch.update(db.collection("notifications").document(id), mapOf("read" to true))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications")
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // CALLS (Signaling & History)
    // -------------------------------------------------------------------------
    fun observeCalls(userId: String): Flow<List<CallRecord>> = flow {
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, "calls", userId)
        )
    }

    suspend fun initiateCall(myProfile: UserProfile?, peer: UserProfile, conversationId: String?, callType: String): Result<CallRecord> {
        var path = "calls"
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document()
            path = ref.path
            val peerId = peer.effectiveId
            val payload = mapOf(
                "conversationId" to conversationId?.takeIf { it.isNotBlank() },
                "callerId" to uid,
                "calleeId" to peerId,
                "participantUids" to listOf(uid, peerId).sorted(),
                "callerName" to (myProfile?.displayName ?: "FriendBook User"),
                "calleeName" to peer.displayName,
                "callerAvatarUrl" to myProfile?.avatarUrl?.takeIf { it.length <= 1000 },
                "calleeAvatarUrl" to peer.avatarUrl?.takeIf { it.length <= 1000 },
                "callType" to callType,
                "status" to "ringing",
                "durationSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).cleanMap()
            ref.set(payload).await()
            createNotification(
                recipientId = peerId,
                type = "incoming_call",
                title = if (callType == "video") "Incoming Video Call" else "Incoming Voice Call",
                body = "${myProfile?.displayName ?: "A friend"} is calling you.",
                referenceId = ref.id,
            )
            Result.success(
                CallRecord(
                    id = ref.id,
                    conversationId = conversationId,
                    callerId = uid,
                    calleeId = peerId,
                    participantUids = listOf(uid, peerId).sorted(),
                    callType = callType,
                    status = "ringing",
                    peerProfile = peer,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallState(callId: String, status: String, durationSeconds: Long = 0L): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "durationSeconds" to durationSeconds,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (status == "accepted") updates["startedAt"] = FieldValue.serverTimestamp()
            if (status in listOf("ended", "rejected", "missed")) updates["endedAt"] = FieldValue.serverTimestamp()
            db.collection("calls").document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCallOffer(callId: String, offerSdp: String): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId)
                .update(
                    mapOf(
                        "offerSdp" to offerSdp.take(30000),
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

    suspend fun saveCallAnswer(callId: String, answerSdp: String): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId)
                .update(
                    mapOf(
                        "answerSdp" to answerSdp.take(30000),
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

    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String?,
        sdpMLineIndex: Int,
        candidate: String,
    ): Result<Unit> {
        var path = "calls/$callId/candidates"
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document(callId).collection("candidates").document()
            path = ref.path
            val payload = mapOf(
                "callId" to callId,
                "senderId" to uid,
                "participantUids" to participantUids,
                "sdpMid" to sdpMid?.takeIf { it.isNotBlank() }?.take(64),
                "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32).toLong(),
                "candidate" to candidate.take(2048),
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

    fun observeIceCandidates(callId: String, userId: String): Flow<List<IceCandidateDoc>> = flow {
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap -> snap.toObjects(IceCandidateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(OperationType.LIST, path, userId)
        )
    }

    // -------------------------------------------------------------------------
    // ACCOUNT DELETION & PREFERENCES
    // -------------------------------------------------------------------------
    suspend fun deleteMyProfileAndAccount(): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("profiles").document(uid).delete().await()
            auth.currentUser?.delete()?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "profiles/${auth.currentUser?.uid}")
            Result.failure(e)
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
}
