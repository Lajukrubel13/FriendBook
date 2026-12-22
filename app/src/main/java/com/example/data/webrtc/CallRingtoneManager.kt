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
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Handles real Android incoming call ringtones, vibration, high-priority incoming call
 * notifications, and outgoing ringback tones. Safe to call repeatedly across call states.
 */
class CallRingtoneManager(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var ringtonePlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var ringbackJob: Job? = null
    private var isRingingIncoming = false
    private var isPlayingRingback = false

    companion object {
        private const val TAG = "CallRingtone"
        private const val CHANNEL_CALLS = "friendbook_incoming_call_v2"
        private const val CALL_NOTIFICATION_ID = 9001
        private val VIBRATION_PATTERN = longArrayOf(0L, 900L, 900L)
    }

    init {
        ensureCallNotificationChannel()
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
                description = "Rings and vibrates for incoming voice and video calls."
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
                setSound(null, null) // Sound managed by CallRingtoneManager to avoid double ringing
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            notificationManager?.createNotificationChannel(channel)
        }
    }

    @Synchronized
    fun startIncomingRingtone(callerName: String, isVideo: Boolean, showNotification: Boolean = true) {
        if (isRingingIncoming) return
        stop()
        isRingingIncoming = true

        if (showNotification) {
            postIncomingCallNotification(callerName, isVideo)
        }

        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) {
            Log.d(TAG, "Device is silent; skipping ringtone and vibration.")
            return
        }

        // Start repeating vibration in normal or vibrate mode
        startVibration()

        // Only play ringtone audio in normal mode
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
                        prepare()
                        start()
                    }
                    ringtonePlayer = player
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not start MediaPlayer ringtone, trying fallback tone", e)
                startFallbackRingBeep()
            }
        }
    }

    private fun startFallbackRingBeep() {
        ringbackJob?.cancel()
        ringbackJob = scope.launch {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_RING, 85)
                toneGenerator = tg
                while (isActive && isRingingIncoming) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1000)
                    delay(2600L)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fallback ringtone tone failed", e)
            }
        }
    }

    @Synchronized
    fun startOutgoingRingback() {
        if (isPlayingRingback) return
        stop()
        isPlayingRingback = true

        ringbackJob = scope.launch {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
                toneGenerator = tg
                while (isActive && isPlayingRingback) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1300)
                    delay(3500L)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Outgoing ringback tone failed", e)
            }
        }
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

    private fun postIncomingCallNotification(callerName: String, isVideo: Boolean) {
        try {
            ensureCallNotificationChannel()
            val intent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                CALL_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val title = if (isVideo) "Incoming Video Call" else "Incoming Voice Call"
            val notification = NotificationCompat.Builder(appContext, CHANNEL_CALLS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText("$callerName is calling you…")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(pendingIntent)
                .build()
            notificationManager?.notify(CALL_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted yet on Android 13+
        } catch (e: Exception) {
            Log.w(TAG, "Could not post incoming call notification", e)
        }
    }

    @Synchronized
    fun stop() {
        isRingingIncoming = false
        isPlayingRingback = false

        ringbackJob?.cancel()
        ringbackJob = null

        try {
            ringtonePlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        } catch (_: Exception) {
        }
        ringtonePlayer = null

        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null

        stopVibration()
        try {
            notificationManager?.cancel(CALL_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }
}
