package com.example.data.webrtc

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.service.FriendBookRealtimeService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Handles real Android incoming call ringtones, vibration, screen wake-up, high-priority
 * full-screen incoming call notifications, and outgoing ringback tones strictly off the UI thread.
 */
class CallRingtoneManager(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var ringtonePlayer: MediaPlayer? = null
    @Volatile
    private var toneGenerator: ToneGenerator? = null
    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile
    private var ringbackJob: Job? = null

    private val isRingingIncoming = AtomicBoolean(false)
    private val isPlayingRingback = AtomicBoolean(false)
    private val sessionCounter = AtomicInteger(0)

    companion object {
        private const val TAG = "CallRingtone"
        private const val CHANNEL_CALLS = "friendbook_incoming_call_v3"
        private const val CALL_NOTIFICATION_ID = 9001
        private const val REQ_CODE_ANSWER = 9002
        private const val REQ_CODE_DECLINE = 9003
        private const val WAKE_LOCK_TIMEOUT_MS = 30_000L
        private val VIBRATION_PATTERN = longArrayOf(0L, 900L, 900L)

        @Volatile
        private var instance: CallRingtoneManager? = null

        fun getInstance(context: Context): CallRingtoneManager {
            return instance ?: synchronized(this) {
                instance ?: CallRingtoneManager(context.applicationContext).also { instance = it }
            }
        }
    }

    init {
        scope.launch { ensureCallNotificationChannel() }
    }

    private fun ensureCallNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager?.getNotificationChannel(CHANNEL_CALLS)
            if (existing != null) return
            val channel = NotificationChannel(
                CHANNEL_CALLS,
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Wakes screen, rings, and vibrates for incoming voice and video calls."
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
                setSound(null, null) // Sound managed by CallRingtoneManager to avoid double ringing
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            notificationManager?.createNotificationChannel(channel)
        }
    }

    fun startIncomingRingtone(
        callerName: String,
        isVideo: Boolean,
        showNotification: Boolean = true,
        callId: String? = null,
    ) {
        if (!isRingingIncoming.compareAndSet(false, true)) return
        val session = sessionCounter.incrementAndGet()
        isPlayingRingback.set(false)

        scope.launch {
            releaseAudioResourcesOnly()
            if (session != sessionCounter.get() || !isRingingIncoming.get()) return@launch

            wakeUpScreen()
            if (showNotification) {
                postIncomingCallNotification(callerName, isVideo, callId)
            }

            val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            if (ringerMode == AudioManager.RINGER_MODE_SILENT) {
                Log.d(TAG, "Device is silent; skipping ringtone and vibration.")
                return@launch
            }

            startVibration()

            if (ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                try {
                    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    if (uri != null) {
                        val player = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build()
                            )
                            setDataSource(appContext, uri)
                            isLooping = true
                            setOnPreparedListener { mp ->
                                if (session == sessionCounter.get() && isRingingIncoming.get()) {
                                    try {
                                        mp.start()
                                    } catch (e: Exception) {
                                        Log.w(TAG, "MediaPlayer start failed", e)
                                        startFallbackRingBeep(session)
                                    }
                                } else {
                                    try { mp.release() } catch (_: Exception) {}
                                }
                            }
                            setOnErrorListener { mp, _, _ ->
                                try { mp.release() } catch (_: Exception) {}
                                if (ringtonePlayer === mp) ringtonePlayer = null
                                if (session == sessionCounter.get() && isRingingIncoming.get()) {
                                    startFallbackRingBeep(session)
                                }
                                true
                            }
                        }
                        ringtonePlayer = player
                        player.prepareAsync()
                    } else {
                        startFallbackRingBeep(session)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not start MediaPlayer ringtone, trying fallback tone", e)
                    startFallbackRingBeep(session)
                }
            }
        }
    }

    private fun startFallbackRingBeep(session: Int) {
        ringbackJob?.cancel()
        ringbackJob = scope.launch {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_RING, 85)
                toneGenerator = tg
                while (isActive && session == sessionCounter.get() && isRingingIncoming.get()) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1000)
                    delay(2600L)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fallback ringtone tone failed", e)
            }
        }
    }

    fun startOutgoingRingback() {
        if (!isPlayingRingback.compareAndSet(false, true)) return
        val session = sessionCounter.incrementAndGet()
        isRingingIncoming.set(false)

        ringbackJob?.cancel()
        ringbackJob = scope.launch {
            releaseAudioResourcesOnly()
            try {
                val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
                toneGenerator = tg
                while (isActive && session == sessionCounter.get() && isPlayingRingback.get()) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1300)
                    delay(3500L)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Outgoing ringback tone failed", e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeUpScreen() {
        try {
            if (powerManager?.isInteractive == true) return
            releaseWakeLock()
            val wl = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "FriendBook:IncomingCallWake",
            )
            wl?.setReferenceCounted(false)
            wl?.acquire(WAKE_LOCK_TIMEOUT_MS)
            wakeLock = wl
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire wake lock for incoming call", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun startVibration() {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() != true) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION_PATTERN, 0), attrs)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(VIBRATION_PATTERN, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed", e)
        }
    }

    private fun stopVibration() {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun postIncomingCallNotification(callerName: String, isVideo: Boolean, callId: String?) {
        try {
            ensureCallNotificationChannel()
            val intent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_NOTIF_TYPE, "incoming_call")
                if (!callId.isNullOrBlank()) {
                    putExtra(MainActivity.EXTRA_CALL_ID, callId)
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                CALL_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val title = if (isVideo) "Incoming Video Call" else "Incoming Voice Call"
            val builder = NotificationCompat.Builder(appContext, CHANNEL_CALLS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText("$callerName is calling you…")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pendingIntent)

            if (!callId.isNullOrBlank()) {
                val answerIntent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_NOTIF_TYPE, "incoming_call")
                    putExtra(MainActivity.EXTRA_CALL_ID, callId)
                    putExtra(MainActivity.EXTRA_CALL_ACTION, "accept")
                }
                val answerPendingIntent = PendingIntent.getActivity(
                    appContext,
                    REQ_CODE_ANSWER,
                    answerIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val declineIntent = Intent(appContext, FriendBookRealtimeService::class.java).apply {
                    action = FriendBookRealtimeService.ACTION_DECLINE_CALL
                    putExtra(FriendBookRealtimeService.EXTRA_CALL_ID, callId)
                }
                val declinePendingIntent = PendingIntent.getService(
                    appContext,
                    REQ_CODE_DECLINE,
                    declineIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                builder
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Decline", declinePendingIntent)
                    .addAction(android.R.drawable.ic_menu_call, "Answer", answerPendingIntent)
            }

            notificationManager?.notify(CALL_NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted yet on Android 13+
        } catch (e: Exception) {
            Log.w(TAG, "Could not post incoming call notification", e)
        }
    }

    private fun releaseAudioResourcesOnly() {
        val player = ringtonePlayer
        ringtonePlayer = null
        if (player != null) {
            try {
                if (player.isPlaying) player.stop()
            } catch (_: Exception) {
            }
            try { player.reset() } catch (_: Exception) {}
            try { player.release() } catch (_: Exception) {}
        }

        val tg = toneGenerator
        toneGenerator = null
        if (tg != null) {
            try { tg.stopTone() } catch (_: Exception) {}
            try { tg.release() } catch (_: Exception) {}
        }
    }

    fun stop() {
        sessionCounter.incrementAndGet()
        isRingingIncoming.set(false)
        isPlayingRingback.set(false)
        ringbackJob?.cancel()
        ringbackJob = null

        scope.launch {
            releaseAudioResourcesOnly()
            stopVibration()
            releaseWakeLock()
            try {
                notificationManager?.cancel(CALL_NOTIFICATION_ID)
            } catch (_: Exception) {
            }
        }
    }
}
