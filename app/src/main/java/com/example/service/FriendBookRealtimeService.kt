package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.SessionPreferences
import com.example.data.media.MediaHelper
import com.example.data.model.AppNotification
import com.example.data.model.AppPreferences
import com.example.data.model.CallRecord
import com.example.data.webrtc.CallRingtoneManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps lightweight Firestore snapshot listeners alive when the screen is off or locked
 * so incoming calls and messages wake the device and show lock-screen notifications
 * even without a separate server-side push backend.
 */
class FriendBookRealtimeService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var db: FirebaseFirestore? = null
    private var mediaHelper: MediaHelper? = null
    private var ringtoneManager: CallRingtoneManager? = null
    private var sessionPrefs: SessionPreferences? = null

    private var listeningUserId: String? = null
    private var callsListener: ListenerRegistration? = null
    private var notificationsListener: ListenerRegistration? = null
    private var cachedPrefs: AppPreferences = AppPreferences()

    private var notifBaselineCaptured = false
    private var callBaselineCaptured = false
    private val serviceStartMs = System.currentTimeMillis()
    @Volatile
    private var serviceRingingCallId: String? = null

    companion object {
        private const val TAG = "FriendBookRTService"
        private const val CHANNEL_SERVICE = "friendbook_realtime_status"
        private const val SERVICE_NOTIF_ID = 8001

        const val ACTION_START = "com.example.action.RT_START"
        const val ACTION_STOP = "com.example.action.RT_STOP"
        const val ACTION_DECLINE_CALL = "com.example.action.RT_DECLINE_CALL"
        const val EXTRA_USER_ID = "extra_user_id"
        const val EXTRA_CALL_ID = "extra_call_id"

        private const val FRESH_CALL_WINDOW_MS = 90_000L
        private const val FRESH_NOTIF_WINDOW_MS = 30_000L

        fun start(context: Context, userId: String) {
            if (userId.isBlank()) return
            val appContext = context.applicationContext
            val intent = Intent(appContext, FriendBookRealtimeService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_USER_ID, userId)
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not start realtime service", e)
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            try {
                appContext.stopService(Intent(appContext, FriendBookRealtimeService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not stop realtime service", e)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Call startForeground() immediately so Android 12+ never ANRs/crashes on service start.
        startAsForeground()

        try {
            val dbId = runCatching { getString(R.string.firestore_database_id) }.getOrNull()
            db = if (!dbId.isNullOrBlank()) {
                FirebaseFirestore.getInstance(dbId)
            } else {
                FirebaseFirestore.getInstance()
            }
            mediaHelper = MediaHelper(applicationContext)
            ringtoneManager = CallRingtoneManager.getInstance(applicationContext)
            sessionPrefs = SessionPreferences(applicationContext)
            scope.launch {
                try {
                    sessionPrefs?.preferencesFlow?.collect { cachedPrefs = it }
                } catch (e: Exception) {
                    Log.w(TAG, "Preferences flow error", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize service dependencies", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()

        when (intent?.action) {
            ACTION_STOP -> {
                detachListeners()
                runCatching { ringtoneManager?.stop() }
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_DECLINE_CALL -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID)
                if (!callId.isNullOrBlank()) {
                    declineCall(callId)
                }
                val uid = listeningUserId ?: runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                if (uid.isNullOrBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                return START_STICKY
            }

            else -> {
                val uid = intent?.getStringExtra(EXTRA_USER_ID)?.takeIf { it.isNotBlank() }
                    ?: runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                if (uid.isNullOrBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (listeningUserId != uid || callsListener == null || notificationsListener == null) {
                    attachListeners(uid)
                }
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        detachListeners()
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        try {
            ensureServiceChannel()
            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                SERVICE_NOTIF_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val title = runCatching { getString(R.string.realtime_service_title) }
                .getOrDefault("FriendBook")
            val text = runCatching { getString(R.string.realtime_service_text) }
                .getOrDefault("Real-time sync active")

            val notification: Notification = NotificationCompat.Builder(this, CHANNEL_SERVICE)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(pendingIntent)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    SERVICE_NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING,
                )
            } else {
                startForeground(SERVICE_NOTIF_ID, notification)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException in startForeground", e)
            stopSelf()
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
            stopSelf()
        }
    }

    private fun ensureServiceChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_SERVICE) != null) return
            val channelName = runCatching { getString(R.string.realtime_service_channel_name) }
                .getOrDefault("FriendBook Sync")
            val channelDesc = runCatching { getString(R.string.realtime_service_text) }
                .getOrDefault("Real-time sync active")
            val channel = NotificationChannel(
                CHANNEL_SERVICE,
                channelName,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = channelDesc
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun attachListeners(userId: String) {
        val firestore = db ?: return
        detachListeners()
        listeningUserId = userId
        RealtimeNotificationCoordinator.activeUserId = userId
        notifBaselineCaptured = false
        callBaselineCaptured = false

        scope.launch {
            try {
                sessionPrefs?.preferencesFlow?.first()?.let { cachedPrefs = it }
            } catch (_: Exception) {
            }
        }

        callsListener = firestore.collection("calls")
            .whereArrayContains("participantUids", userId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    if (error != null) Log.w(TAG, "Background calls listener error: ${error.message}")
                    return@addSnapshotListener
                }
                val calls = snap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                handleCallsSnapshot(userId, calls)
            }

        notificationsListener = firestore.collection("notifications")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null) {
                    if (error != null) Log.w(TAG, "Background notifications listener error: ${error.message}")
                    return@addSnapshotListener
                }
                val items = snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                handleNotificationsSnapshot(items)
            }
    }

    private fun handleCallsSnapshot(userId: String, calls: List<CallRecord>) {
        val now = System.currentTimeMillis()
        val isInitial = !callBaselineCaptured
        callBaselineCaptured = true

        val incomingRinging = calls.firstOrNull { call ->
            if (call.calleeId != userId || call.status != "ringing") return@firstOrNull false
            if (isInitial) {
                val createdMs = call.createdAt?.toDate()?.time ?: now
                (now - createdMs) <= FRESH_CALL_WINDOW_MS
            } else {
                true
            }
        }

        if (incomingRinging != null) {
            if (RealtimeNotificationCoordinator.isAppInForeground &&
                RealtimeNotificationCoordinator.activeCallId == incomingRinging.id
            ) {
                return
            }
            if (serviceRingingCallId == incomingRinging.id) return
            serviceRingingCallId = incomingRinging.id
            val callerName = incomingRinging.callerName.ifBlank { "FriendBook User" }
            val isVideo = incomingRinging.callType == "video"
            ringtoneManager?.startIncomingRingtone(
                callerName = callerName,
                isVideo = isVideo,
                showNotification = cachedPrefs.pushCallsEnabled,
                callId = incomingRinging.id,
            )
        } else {
            val prevRinging = serviceRingingCallId
            if (prevRinging != null) {
                serviceRingingCallId = null
                if (RealtimeNotificationCoordinator.activeCallId != prevRinging) {
                    ringtoneManager?.stop()
                } else {
                    val callDoc = calls.firstOrNull { it.id == prevRinging }
                    if (callDoc == null || callDoc.status != "ringing") {
                        ringtoneManager?.stop()
                    }
                }
            }
        }
    }

    private fun handleNotificationsSnapshot(list: List<AppNotification>) {
        if (!notifBaselineCaptured) {
            if (list.isNotEmpty()) {
                notifBaselineCaptured = true
                list.forEach { notif ->
                    val createdMs = notif.createdAt?.toDate()?.time
                    val isFresh = createdMs != null && createdMs >= serviceStartMs - FRESH_NOTIF_WINDOW_MS
                    if (isFresh && !notif.isRead && notif.type != "incoming_call") {
                        maybePostNotification(notif)
                    } else {
                        RealtimeNotificationCoordinator.markNotificationAlreadySeen(notif.id)
                    }
                }
            }
            return
        }

        list.forEach { notif ->
            if (notif.isRead || notif.type == "incoming_call") return@forEach
            maybePostNotification(notif)
        }
    }

    private fun maybePostNotification(notif: AppNotification) {
        if (RealtimeNotificationCoordinator.isAppInForeground &&
            notif.type == "message" &&
            !notif.referenceId.isNullOrBlank() &&
            notif.referenceId == RealtimeNotificationCoordinator.openConversationId
        ) {
            RealtimeNotificationCoordinator.markNotificationAlreadySeen(notif.id)
            return
        }
        val allowed = when (notif.type) {
            "message" -> cachedPrefs.pushMessagesEnabled
            "friend_request", "friend_accepted" -> cachedPrefs.pushFriendsEnabled
            "group_update" -> cachedPrefs.pushGroupsEnabled
            else -> true
        }
        if (!allowed) {
            RealtimeNotificationCoordinator.markNotificationAlreadySeen(notif.id)
            return
        }
        if (!RealtimeNotificationCoordinator.tryMarkNotificationShown(notif.id)) return

        mediaHelper?.showLocalNotification(
            title = notif.title,
            body = notif.body,
            isSocialOrCall = notif.type != "message",
            notifType = notif.type,
            referenceId = notif.referenceId,
        )
    }

    private fun declineCall(callId: String) {
        val firestore = db ?: return
        serviceRingingCallId = null
        ringtoneManager?.stop()
        scope.launch {
            try {
                firestore.collection("calls").document(callId)
                    .update(
                        mapOf(
                            "status" to "rejected",
                            "durationSeconds" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "endedAt" to FieldValue.serverTimestamp(),
                        )
                    )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to decline call $callId", e)
            }
        }
    }

    private fun detachListeners() {
        callsListener?.remove()
        callsListener = null
        notificationsListener?.remove()
        notificationsListener = null
        listeningUserId = null
        serviceRingingCallId = null
    }
}
