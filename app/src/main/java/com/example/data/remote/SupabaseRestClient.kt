package com.example.data.remote

import com.example.config.SupabaseConfig
import com.example.data.model.AppNotification
import com.example.data.model.BlockedUser
import com.example.data.model.CallRecord
import com.example.data.model.ChatMessage
import com.example.data.model.ConnectionCheckResult
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.MessageAttachment
import com.example.data.model.UserProfile
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant

class SupabaseRestClient(
    private val httpClient: OkHttpClient,
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun <T> listAdapter(clazz: Class<T>) =
        moshi.adapter<List<T>>(Types.newParameterizedType(List::class.java, clazz))

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun baseRequest(
        pathAndQuery: String,
        accessToken: String,
        prefer: String? = null,
    ): Request.Builder = Request.Builder()
        .url("${SupabaseConfig.rawUrl}/rest/v1/$pathAndQuery")
        .header("apikey", SupabaseConfig.anonKey)
        .header("Authorization", "Bearer $accessToken")
        .apply {
            if (!prefer.isNullOrBlank()) header("Prefer", prefer)
        }

    private fun <T> executeList(request: Request, clazz: Class<T>): Result<List<T>> = try {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return Result.failure(IOException(parseError(raw, response.code)))
            }
            val parsed = listAdapter(clazz).fromJson(raw.ifBlank { "[]" }) ?: emptyList()
            Result.success(parsed)
        }
    } catch (e: Exception) {
        Result.failure(IOException(e.localizedMessage ?: "Network request failed"))
    }

    private fun executeRaw(request: Request): Result<String> = try {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                Result.failure(IOException(parseError(raw, response.code)))
            } else {
                Result.success(raw)
            }
        }
    } catch (e: Exception) {
        Result.failure(IOException(e.localizedMessage ?: "Network request failed"))
    }

    private fun parseError(raw: String, code: Int): String = try {
        val json = JSONObject(raw)
        json.optString("message")
            .ifBlank { json.optString("details") }
            .ifBlank { json.optString("hint") }
            .ifBlank { "Request failed (HTTP $code)." }
    } catch (_: Exception) {
        "Request failed (HTTP $code)."
    }

    suspend fun testConnection(): ConnectionCheckResult = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isSupabaseConfigured) {
            return@withContext ConnectionCheckResult(
                ok = false,
                message = "SUPABASE_URL or SUPABASE_ANON_KEY is not configured in Secrets.",
            )
        }
        val req = Request.Builder()
            .url("${SupabaseConfig.rawUrl}/rest/v1/")
            .header("apikey", SupabaseConfig.anonKey)
            .get()
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 401) {
                    ConnectionCheckResult(
                        ok = true,
                        statusCode = resp.code,
                        message = "Connected to Supabase endpoint (HTTP ${resp.code}).",
                    )
                } else {
                    ConnectionCheckResult(
                        ok = false,
                        statusCode = resp.code,
                        message = "Endpoint returned HTTP ${resp.code}. Verify project URL and anon key.",
                    )
                }
            }
        } catch (e: Exception) {
            ConnectionCheckResult(
                ok = false,
                message = "Connection failed: ${e.localizedMessage ?: "Unknown network error"}",
            )
        }
    }

    // -------------------------------------------------------------------------
    // PROFILES & SEARCH
    // -------------------------------------------------------------------------
    suspend fun fetchProfile(token: String, userId: String): Result<UserProfile?> =
        withContext(Dispatchers.IO) {
            val req = baseRequest("profiles?id=eq.${encode(userId)}&select=*", token).get().build()
            executeList(req, UserProfile::class.java).map { it.firstOrNull() }
        }

    suspend fun fetchProfilesByIds(token: String, userIds: List<String>): Result<Map<String, UserProfile>> =
        withContext(Dispatchers.IO) {
            if (userIds.isEmpty()) return@withContext Result.success(emptyMap())
            val filter = userIds.distinct().joinToString(",") { encode(it) }
            val req = baseRequest("profiles?id=in.($filter)&select=*", token).get().build()
            executeList(req, UserProfile::class.java).map { list -> list.associateBy { it.id } }
        }

    suspend fun searchUsers(token: String, query: String, myUserId: String): Result<List<UserProfile>> =
        withContext(Dispatchers.IO) {
            val clean = query.trim().replace(",", "").replace("(", "").replace(")", "")
            if (clean.isBlank()) return@withContext Result.success(emptyList())
            val pat = encode("*$clean*")
            val path = "profiles?id=neq.${encode(myUserId)}&or=(full_name.ilike.$pat,username.ilike.$pat,unique_code.ilike.$pat)&limit=30&select=*"
            val req = baseRequest(path, token).get().build()
            executeList(req, UserProfile::class.java)
        }

    suspend fun updateProfile(token: String, userId: String, updates: JSONObject): Result<UserProfile?> =
        withContext(Dispatchers.IO) {
            updates.put("updated_at", Instant.now().toString())
            val req = baseRequest(
                "profiles?id=eq.${encode(userId)}",
                token,
                prefer = "return=representation",
            )
                .patch(updates.toString().toRequestBody(jsonType))
                .build()
            executeList(req, UserProfile::class.java).map { it.firstOrNull() }
        }

    suspend fun updatePresence(token: String, userId: String, online: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("is_online", online)
                put("last_seen", Instant.now().toString())
            }
            val req = baseRequest("profiles?id=eq.${encode(userId)}", token)
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    // -------------------------------------------------------------------------
    // FRIENDSHIPS, REQUESTS, BLOCKS, REPORTS
    // -------------------------------------------------------------------------
    suspend fun fetchFriends(token: String, myUserId: String): Result<List<UserProfile>> =
        withContext(Dispatchers.IO) {
            val path = "friendships?or=(user_a.eq.${encode(myUserId)},user_b.eq.${encode(myUserId)})&select=*"
            val req = baseRequest(path, token).get().build()
            val listRes = executeList(req, Friendship::class.java)
            listRes.fold(
                onSuccess = { rows ->
                    val friendIds = rows.map { if (it.userA == myUserId) it.userB else it.userA }
                    fetchProfilesByIds(token, friendIds).map { map -> friendIds.mapNotNull { map[it] } }
                },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun fetchFriendRequests(token: String, myUserId: String): Result<Pair<List<FriendRequest>, List<FriendRequest>>> =
        withContext(Dispatchers.IO) {
            val path = "friend_requests?status=eq.pending&or=(sender_id.eq.${encode(myUserId)},receiver_id.eq.${encode(myUserId)})&order=created_at.desc&select=*"
            val req = baseRequest(path, token).get().build()
            val listRes = executeList(req, FriendRequest::class.java)
            listRes.fold(
                onSuccess = { rows ->
                    val otherIds = rows.map { if (it.senderId == myUserId) it.receiverId else it.senderId }
                    val profilesMap = fetchProfilesByIds(token, otherIds).getOrDefault(emptyMap())
                    val enriched = rows.map { r ->
                        val otherId = if (r.senderId == myUserId) r.receiverId else r.senderId
                        r.copy(otherProfile = profilesMap[otherId])
                    }
                    val incoming = enriched.filter { it.receiverId == myUserId }
                    val sent = enriched.filter { it.senderId == myUserId }
                    Result.success(incoming to sent)
                },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun sendFriendRequest(token: String, myUserId: String, targetUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (myUserId == targetUserId) {
                return@withContext Result.failure(IllegalArgumentException("You cannot send a friend request to yourself."))
            }
            val body = JSONObject().apply {
                put("sender_id", myUserId)
                put("receiver_id", targetUserId)
                put("status", "pending")
            }
            val req = baseRequest("friend_requests", token, prefer = "return=minimal")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map {
                createNotification(
                    token = token,
                    recipientId = targetUserId,
                    actorId = myUserId,
                    type = "friend_request",
                    title = "New Friend Request",
                    body = "Someone sent you a friend request on FriendBook.",
                    referenceId = null,
                )
                Unit
            }
        }

    suspend fun acceptFriendRequest(token: String, requestId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("p_request_id", requestId)
            val req = baseRequest("rpc/accept_friend_request", token)
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    suspend fun updateFriendRequestStatus(token: String, requestId: String, status: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("status", status)
                put("updated_at", Instant.now().toString())
            }
            val req = baseRequest("friend_requests?id=eq.${encode(requestId)}", token)
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    suspend fun removeFriend(token: String, myUserId: String, friendId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val a = minOf(myUserId, friendId)
            val b = maxOf(myUserId, friendId)
            val req = baseRequest("friendships?user_a=eq.${encode(a)}&user_b=eq.${encode(b)}", token)
                .delete()
                .build()
            executeRaw(req).map { }
        }

    suspend fun fetchBlockedUsers(token: String, myUserId: String): Result<List<BlockedUser>> =
        withContext(Dispatchers.IO) {
            val req = baseRequest("blocked_users?blocker_id=eq.${encode(myUserId)}&select=*", token)
                .get()
                .build()
            executeList(req, BlockedUser::class.java).fold(
                onSuccess = { list ->
                    val profiles = fetchProfilesByIds(token, list.map { it.blockedId }).getOrDefault(emptyMap())
                    Result.success(list.map { it.copy(profile = profiles[it.blockedId]) })
                },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun blockUser(token: String, myUserId: String, targetUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("blocker_id", myUserId)
                put("blocked_id", targetUserId)
            }
            val req = baseRequest("blocked_users", token, prefer = "return=minimal")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map {
                removeFriend(token, myUserId, targetUserId)
                Unit
            }
        }

    suspend fun unblockUser(token: String, myUserId: String, targetUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val req = baseRequest(
                "blocked_users?blocker_id=eq.${encode(myUserId)}&blocked_id=eq.${encode(targetUserId)}",
                token,
            ).delete().build()
            executeRaw(req).map { }
        }

    suspend fun reportUser(
        token: String,
        reporterId: String,
        reportedUserId: String,
        reason: String,
        details: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("reporter_id", reporterId)
            put("reported_user_id", reportedUserId)
            put("reason", reason.take(100))
            put("details", details.take(1000))
        }
        val req = baseRequest("reports", token, prefer = "return=minimal")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        executeRaw(req).map { }
    }

    // -------------------------------------------------------------------------
    // CONVERSATIONS & GROUPS
    // -------------------------------------------------------------------------
    suspend fun fetchConversations(token: String, myUserId: String): Result<List<Conversation>> =
        withContext(Dispatchers.IO) {
            val membershipsReq = baseRequest(
                "conversation_members?user_id=eq.${encode(myUserId)}&select=*",
                token,
            ).get().build()
            val myMemberships = executeList(membershipsReq, ConversationMember::class.java)
                .getOrElse { return@withContext Result.failure(it) }

            if (myMemberships.isEmpty()) return@withContext Result.success(emptyList())
            val convIds = myMemberships.map { it.conversationId }.distinct()
            val convFilter = convIds.joinToString(",") { encode(it) }

            val convReq = baseRequest(
                "conversations?id=in.($convFilter)&order=last_message_at.desc.nullslast&select=*",
                token,
            ).get().build()
            val conversations = executeList(convReq, Conversation::class.java)
                .getOrElse { return@withContext Result.failure(it) }

            val allMembersReq = baseRequest(
                "conversation_members?conversation_id=in.($convFilter)&select=*",
                token,
            ).get().build()
            val allMembers = executeList(allMembersReq, ConversationMember::class.java)
                .getOrDefault(emptyList())
            val peerIds = allMembers.filter { it.userId != myUserId }.map { it.userId }.distinct()
            val profilesMap = fetchProfilesByIds(token, peerIds).getOrDefault(emptyMap())

            val membersByConv = allMembers.groupBy { it.conversationId }
            val myReadByConv = myMemberships.associateBy { it.conversationId }

            val enriched = conversations.map { conv ->
                val members = membersByConv[conv.id].orEmpty()
                val peerId = if (!conv.isGroup) members.firstOrNull { it.userId != myUserId }?.userId else null
                val myLastRead = myReadByConv[conv.id]?.lastReadAt
                val isUnread = conv.lastMessageAt != null && (myLastRead == null || conv.lastMessageAt > myLastRead)
                conv.copy(
                    peerProfile = peerId?.let { profilesMap[it] },
                    memberCount = members.size,
                    unreadCount = if (isUnread) 1 else 0,
                )
            }
            Result.success(enriched)
        }

    suspend fun getOrCreateDirectConversation(token: String, otherUserId: String): Result<String> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("p_other_user_id", otherUserId)
            val req = baseRequest("rpc/get_or_create_direct_conversation", token)
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { raw -> raw.trim().trim('"') }
        }

    suspend fun createGroupConversation(
        token: String,
        myUserId: String,
        name: String,
        photoUrl: String?,
        memberIds: List<String>,
    ): Result<Conversation> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("is_group", true)
            put("name", name.trim().take(100))
            put("created_by", myUserId)
            if (!photoUrl.isNullOrBlank()) put("photo_url", photoUrl)
        }
        val req = baseRequest("conversations", token, prefer = "return=representation")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        val created = executeList(req, Conversation::class.java)
            .getOrElse { return@withContext Result.failure(it) }
            .firstOrNull() ?: return@withContext Result.failure(IOException("Failed to create group."))

        // Add creator as admin first (satisfies RLS for adding other members)
        val creatorRow = JSONObject().apply {
            put("conversation_id", created.id)
            put("user_id", myUserId)
            put("role", "admin")
        }
        executeRaw(
            baseRequest("conversation_members", token, prefer = "return=minimal")
                .post(creatorRow.toString().toRequestBody(jsonType))
                .build()
        ).getOrElse { return@withContext Result.failure(it) }

        val otherMembers = memberIds.distinct().filter { it != myUserId }
        if (otherMembers.isNotEmpty()) {
            val arr = JSONArray()
            otherMembers.forEach { uid ->
                arr.put(JSONObject().apply {
                    put("conversation_id", created.id)
                    put("user_id", uid)
                    put("role", "member")
                })
            }
            executeRaw(
                baseRequest("conversation_members", token, prefer = "return=minimal")
                    .post(arr.toString().toRequestBody(jsonType))
                    .build()
            )
            otherMembers.forEach { uid ->
                createNotification(
                    token = token,
                    recipientId = uid,
                    actorId = myUserId,
                    type = "group_update",
                    title = "Added to group",
                    body = "You were added to ${name.trim()}.",
                    referenceId = created.id,
                )
            }
        }
        Result.success(created.copy(memberCount = otherMembers.size + 1))
    }

    suspend fun fetchConversationMembers(token: String, conversationId: String): Result<List<ConversationMember>> =
        withContext(Dispatchers.IO) {
            val req = baseRequest(
                "conversation_members?conversation_id=eq.${encode(conversationId)}&select=*",
                token,
            ).get().build()
            executeList(req, ConversationMember::class.java).fold(
                onSuccess = { members ->
                    val profiles = fetchProfilesByIds(token, members.map { it.userId }).getOrDefault(emptyMap())
                    Result.success(members.map { it.copy(profile = profiles[it.userId]) })
                },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun addGroupMember(token: String, conversationId: String, userId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("conversation_id", conversationId)
                put("user_id", userId)
                put("role", "member")
            }
            val req = baseRequest("conversation_members", token, prefer = "return=minimal")
                .post(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    suspend fun removeGroupMember(token: String, conversationId: String, userId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val req = baseRequest(
                "conversation_members?conversation_id=eq.${encode(conversationId)}&user_id=eq.${encode(userId)}",
                token,
            ).delete().build()
            executeRaw(req).map { }
        }

    suspend fun markConversationRead(token: String, conversationId: String, myUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("last_read_at", Instant.now().toString())
            val req = baseRequest(
                "conversation_members?conversation_id=eq.${encode(conversationId)}&user_id=eq.${encode(myUserId)}",
                token,
            ).patch(body.toString().toRequestBody(jsonType)).build()
            executeRaw(req).map { }
        }

    // -------------------------------------------------------------------------
    // MESSAGES & ATTACHMENTS
    // -------------------------------------------------------------------------
    suspend fun fetchMessages(token: String, conversationId: String, limit: Int = 100): Result<List<ChatMessage>> =
        withContext(Dispatchers.IO) {
            val req = baseRequest(
                "messages?conversation_id=eq.${encode(conversationId)}&order=created_at.asc&limit=$limit&select=*",
                token,
            ).get().build()
            val messages = executeList(req, ChatMessage::class.java)
                .getOrElse { return@withContext Result.failure(it) }

            if (messages.isEmpty()) return@withContext Result.success(emptyList())
            val msgFilter = messages.joinToString(",") { encode(it.id) }
            val attReq = baseRequest(
                "message_attachments?message_id=in.($msgFilter)&select=*",
                token,
            ).get().build()
            val attachments = executeList(attReq, MessageAttachment::class.java).getOrDefault(emptyList())
                .groupBy { it.messageId }

            Result.success(messages.map { it.copy(attachments = attachments[it.id].orEmpty()) })
        }

    suspend fun sendMessage(
        token: String,
        conversationId: String,
        senderId: String,
        content: String,
        messageType: String = "text",
        replyToId: String? = null,
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("conversation_id", conversationId)
            put("sender_id", senderId)
            put("content", content.take(4000))
            put("message_type", messageType)
            if (!replyToId.isNullOrBlank()) put("reply_to_id", replyToId)
            put("status", "sent")
        }
        val req = baseRequest("messages", token, prefer = "return=representation")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        executeList(req, ChatMessage::class.java).mapCatching {
            it.firstOrNull() ?: throw IOException("Message was not returned by server.")
        }
    }

    suspend fun editMessage(token: String, messageId: String, newContent: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("content", newContent.take(4000))
                put("edited_at", Instant.now().toString())
            }
            val req = baseRequest("messages?id=eq.${encode(messageId)}", token)
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    suspend fun softDeleteMessage(token: String, messageId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("content", "")
                put("deleted_at", Instant.now().toString())
            }
            val req = baseRequest("messages?id=eq.${encode(messageId)}", token)
                .patch(body.toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    suspend fun markMessagesSeen(token: String, conversationId: String, myUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("status", "seen")
            val req = baseRequest(
                "messages?conversation_id=eq.${encode(conversationId)}&sender_id=neq.${encode(myUserId)}&status=neq.seen",
                token,
            ).patch(body.toString().toRequestBody(jsonType)).build()
            executeRaw(req).map { }
        }

    suspend fun addMessageAttachment(
        token: String,
        messageId: String,
        bucket: String,
        storagePath: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
        durationMs: Int? = null,
    ): Result<MessageAttachment> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("message_id", messageId)
            put("storage_bucket", bucket)
            put("storage_path", storagePath)
            put("file_name", fileName)
            put("mime_type", mimeType)
            put("file_size_bytes", fileSizeBytes)
            if (durationMs != null) put("duration_ms", durationMs)
        }
        val req = baseRequest("message_attachments", token, prefer = "return=representation")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        executeList(req, MessageAttachment::class.java).mapCatching {
            it.firstOrNull() ?: throw IOException("Attachment metadata save failed.")
        }
    }

    // -------------------------------------------------------------------------
    // STORAGE
    // -------------------------------------------------------------------------
    suspend fun uploadFileToStorage(
        token: String,
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = "${SupabaseConfig.rawUrl}/storage/v1/object/$bucket/$objectPath"
        val req = Request.Builder()
            .url(url)
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $token")
            .header("x-upsert", "true")
            .header("Content-Type", mimeType)
            .post(bytes.toRequestBody(mimeType.toMediaType()))
            .build()
        executeRaw(req).map {
            if (bucket == "avatars") {
                "${SupabaseConfig.rawUrl}/storage/v1/object/public/$bucket/$objectPath"
            } else {
                objectPath
            }
        }
    }

    // -------------------------------------------------------------------------
    // NOTIFICATIONS
    // -------------------------------------------------------------------------
    suspend fun fetchNotifications(token: String, myUserId: String): Result<List<AppNotification>> =
        withContext(Dispatchers.IO) {
            val req = baseRequest(
                "notifications?user_id=eq.${encode(myUserId)}&order=created_at.desc&limit=60&select=*",
                token,
            ).get().build()
            executeList(req, AppNotification::class.java)
        }

    suspend fun createNotification(
        token: String,
        recipientId: String,
        actorId: String,
        type: String,
        title: String,
        body: String,
        referenceId: String?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("user_id", recipientId)
            put("actor_id", actorId)
            put("type", type)
            put("title", title)
            put("body", body)
            if (!referenceId.isNullOrBlank()) put("reference_id", referenceId)
        }
        val req = baseRequest("notifications", token, prefer = "return=minimal")
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        executeRaw(req).map { }
    }

    suspend fun markNotificationRead(token: String, notificationId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val req = baseRequest("notifications?id=eq.${encode(notificationId)}", token)
                .patch(JSONObject().put("is_read", true).toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    suspend fun markAllNotificationsRead(token: String, myUserId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val req = baseRequest("notifications?user_id=eq.${encode(myUserId)}&is_read=eq.false", token)
                .patch(JSONObject().put("is_read", true).toString().toRequestBody(jsonType))
                .build()
            executeRaw(req).map { }
        }

    // -------------------------------------------------------------------------
    // CALLS (Signaling & Call History)
    // -------------------------------------------------------------------------
    suspend fun fetchCallHistory(token: String, myUserId: String): Result<List<CallRecord>> =
        withContext(Dispatchers.IO) {
            val req = baseRequest(
                "calls?or=(caller_id.eq.${encode(myUserId)},callee_id.eq.${encode(myUserId)})&order=created_at.desc&limit=50&select=*",
                token,
            ).get().build()
            executeList(req, CallRecord::class.java).fold(
                onSuccess = { calls ->
                    val peerIds = calls.map { if (it.callerId == myUserId) it.calleeId else it.callerId }
                    val profiles = fetchProfilesByIds(token, peerIds).getOrDefault(emptyMap())
                    Result.success(
                        calls.map { c ->
                            val peer = if (c.callerId == myUserId) c.calleeId else c.callerId
                            c.copy(peerProfile = profiles[peer])
                        }
                    )
                },
                onFailure = { Result.failure(it) },
            )
        }

    suspend fun createCallRecord(
        token: String,
        callerId: String,
        calleeId: String,
        conversationId: String?,
        callType: String,
    ): Result<CallRecord> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("caller_id", callerId)
            put("callee_id", calleeId)
            put("call_type", callType)
            put("status", "ringing")
            if (!conversationId.isNullOrBlank()) put("conversation_id", conversationId)
        }
        val req = baseRequest("calls", token, prefer = "return=representation")
            .post(body.toString().toRequestBody(jsonType))
            .build()
        executeList(req, CallRecord::class.java).mapCatching {
            it.firstOrNull() ?: throw IOException("Failed to create call signaling record.")
        }
    }

    suspend fun updateCallStatus(
        token: String,
        callId: String,
        status: String,
        startedAt: String? = null,
        endedAt: String? = null,
        durationSeconds: Int? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("status", status)
            if (startedAt != null) put("started_at", startedAt)
            if (endedAt != null) put("ended_at", endedAt)
            if (durationSeconds != null) put("duration_seconds", durationSeconds)
        }
        val req = baseRequest("calls?id=eq.${encode(callId)}", token)
            .patch(body.toString().toRequestBody(jsonType))
            .build()
        executeRaw(req).map { }
    }

    suspend fun deleteMyAccount(token: String): Result<Unit> = withContext(Dispatchers.IO) {
        val req = baseRequest("rpc/delete_my_account", token)
            .post("{}".toRequestBody(jsonType))
            .build()
        executeRaw(req).map { }
    }
}
