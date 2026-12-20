package com.example.data.remote

import com.example.config.SupabaseConfig
import com.example.data.model.RealtimeEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight Supabase Realtime (Phoenix Channels v1) WebSocket client.
 * Subscribes to postgres_changes (messages, friend_requests, notifications, calls, profiles)
 * and supports broadcast events for typing indicators & WebRTC signaling.
 */
class SupabaseRealtimeClient(
    private val httpClient: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicInteger(1)
    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeEvent> = _events.asSharedFlow()

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var activeToken: String? = null
    private var activeUserId: String? = null
    private var shouldStayConnected: Boolean = false
    private var reconnectAttempts = 0

    fun connect(accessToken: String, userId: String) {
        if (!SupabaseConfig.isSupabaseConfigured) return
        activeToken = accessToken
        activeUserId = userId
        shouldStayConnected = true
        reconnectAttempts = 0
        openSocket()
    }

    fun updateAccessToken(accessToken: String) {
        activeToken = accessToken
        val ws = webSocket ?: return
        val payload = JSONObject().put("access_token", accessToken)
        sendPhoenixMessage(ws, "realtime:friendbook", "access_token", payload)
    }

    fun sendTypingStatus(conversationId: String, userId: String, isTyping: Boolean) {
        val ws = webSocket ?: return
        val eventPayload = JSONObject().apply {
            put("type", "broadcast")
            put("event", "typing")
            put("payload", JSONObject().apply {
                put("conversation_id", conversationId)
                put("user_id", userId)
                put("is_typing", isTyping)
            })
        }
        sendPhoenixMessage(ws, "realtime:typing", "broadcast", eventPayload)
    }

    fun sendWebRtcSignal(callId: String, kind: String, sdpOrIceJson: String) {
        val ws = webSocket ?: return
        val eventPayload = JSONObject().apply {
            put("type", "broadcast")
            put("event", "webrtc_signal")
            put("payload", JSONObject().apply {
                put("call_id", callId)
                put("kind", kind)
                put("data", sdpOrIceJson)
            })
        }
        sendPhoenixMessage(ws, "realtime:calls", "broadcast", eventPayload)
    }

    fun disconnect() {
        shouldStayConnected = false
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        webSocket?.close(1000, "Client logout")
        webSocket = null
        _events.tryEmit(RealtimeEvent.ConnectionState(false))
    }

    private fun openSocket() {
        webSocket?.cancel()
        val request = Request.Builder().url(SupabaseConfig.realtimeWebSocketUrl).build()
        webSocket = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    reconnectAttempts = 0
                    _events.tryEmit(RealtimeEvent.ConnectionState(true))
                    joinMainChannel(webSocket)
                    joinBroadcastChannel(webSocket, "realtime:typing")
                    joinBroadcastChannel(webSocket, "realtime:calls")
                    startHeartbeat(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingMessage(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _events.tryEmit(RealtimeEvent.ConnectionState(false))
                    heartbeatJob?.cancel()
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _events.tryEmit(RealtimeEvent.ConnectionState(false))
                    heartbeatJob?.cancel()
                    scheduleReconnect()
                }
            },
        )
    }

    private fun joinMainChannel(ws: WebSocket) {
        val token = activeToken ?: return
        val pgChanges = JSONArray().apply {
            listOf("messages", "friend_requests", "notifications", "calls", "profiles").forEach { table ->
                put(JSONObject().apply {
                    put("event", "*")
                    put("schema", "public")
                    put("table", table)
                })
            }
        }
        val payload = JSONObject().apply {
            put("config", JSONObject().apply {
                put("postgres_changes", pgChanges)
            })
            put("access_token", token)
        }
        sendPhoenixMessage(ws, "realtime:friendbook", "phx_join", payload)
    }

    private fun joinBroadcastChannel(ws: WebSocket, topic: String) {
        val token = activeToken ?: return
        val payload = JSONObject().apply {
            put("config", JSONObject().apply {
                put("broadcast", JSONObject().put("self", false))
            })
            put("access_token", token)
        }
        sendPhoenixMessage(ws, topic, "phx_join", payload)
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && shouldStayConnected) {
                delay(25_000L)
                sendPhoenixMessage(ws, "phoenix", "heartbeat", JSONObject())
            }
        }
    }

    private fun scheduleReconnect() {
        if (!shouldStayConnected) return
        reconnectJob?.cancel()
        val backoffMs = minOf(30_000L, 1_500L * (1L shl minOf(reconnectAttempts, 4)))
        reconnectAttempts++
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (shouldStayConnected && activeToken != null && activeUserId != null) {
                openSocket()
            }
        }
    }

    private fun sendPhoenixMessage(ws: WebSocket, topic: String, event: String, payload: JSONObject) {
        val msg = JSONObject().apply {
            put("topic", topic)
            put("event", event)
            put("payload", payload)
            put("ref", refCounter.getAndIncrement().toString())
        }
        ws.send(msg.toString())
    }

    private fun handleIncomingMessage(raw: String) {
        try {
            val json = JSONObject(raw)
            val event = json.optString("event")
            val payload = json.optJSONObject("payload") ?: return
            when (event) {
                "postgres_changes" -> {
                    val data = payload.optJSONObject("data") ?: return
                    val table = data.optString("table")
                    val record = data.optJSONObject("record")
                    when (table) {
                        "messages" -> {
                            val convId = record?.optString("conversation_id").orEmpty()
                            if (convId.isNotBlank()) _events.tryEmit(RealtimeEvent.MessageChanged(convId))
                        }
                        "friend_requests" -> _events.tryEmit(RealtimeEvent.FriendRequestsChanged(table))
                        "notifications" -> {
                            val uid = record?.optString("user_id").orEmpty()
                            _events.tryEmit(RealtimeEvent.NotificationInserted(uid))
                        }
                        "calls" -> {
                            val callId = record?.optString("id").orEmpty()
                            val status = record?.optString("status")
                            _events.tryEmit(RealtimeEvent.CallChanged(callId, status))
                        }
                        "profiles" -> {
                            val uid = record?.optString("id").orEmpty()
                            _events.tryEmit(RealtimeEvent.ProfilePresenceChanged(uid))
                        }
                    }
                }
                "broadcast" -> {
                    val innerEvent = payload.optString("event")
                    val innerPayload = payload.optJSONObject("payload") ?: return
                    when (innerEvent) {
                        "typing" -> {
                            _events.tryEmit(
                                RealtimeEvent.TypingStatus(
                                    conversationId = innerPayload.optString("conversation_id"),
                                    userId = innerPayload.optString("user_id"),
                                    isTyping = innerPayload.optBoolean("is_typing", false),
                                )
                            )
                        }
                        "webrtc_signal" -> {
                            _events.tryEmit(
                                RealtimeEvent.WebRtcSignal(
                                    callId = innerPayload.optString("call_id"),
                                    kind = innerPayload.optString("kind"),
                                    payload = innerPayload.optString("data"),
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore malformed realtime frames
        }
    }
}
