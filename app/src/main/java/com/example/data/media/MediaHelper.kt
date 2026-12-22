package com.example.data.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import java.io.File

data class PickedFile(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

class MediaHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var activeRecordingFile: File? = null
    private var recordingStartMs: Long = 0L
    private var mediaPlayer: MediaPlayer? = null

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_messages_desc)
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val socialChannel = NotificationChannel(
                CHANNEL_SOCIAL,
                context.getString(R.string.notification_channel_social),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_social_desc)
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(msgChannel)
            nm.createNotificationChannel(socialChannel)
        }
    }

    fun showLocalNotification(
        title: String,
        body: String,
        isSocialOrCall: Boolean = false,
        notifType: String? = null,
        referenceId: String? = null,
    ) {
        try {
            ensureNotificationChannels()
            val notifId = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!notifType.isNullOrBlank()) putExtra(MainActivity.EXTRA_NOTIF_TYPE, notifType)
                if (!referenceId.isNullOrBlank()) putExtra(MainActivity.EXTRA_NOTIF_REF_ID, referenceId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notifId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notification = NotificationCompat.Builder(
                context,
                if (isSocialOrCall) CHANNEL_SOCIAL else CHANNEL_MESSAGES,
            )
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .build()
            nm.notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission not granted on Android 13+; fail silently
        }
    }

    fun readPickedFile(uri: Uri, maxBytes: Long = 15L * 1024 * 1024): Result<PickedFile> = try {
        val resolver = context.contentResolver
        var displayName = "attachment_${System.currentTimeMillis()}"
        var size = 0L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        if (size > maxBytes) {
            return Result.failure(IllegalArgumentException("File exceeds maximum allowed size of 15 MB."))
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return Result.failure(IllegalStateException("Unable to read selected file."))
        if (bytes.size.toLong() > maxBytes) {
            return Result.failure(IllegalArgumentException("File exceeds maximum allowed size of 15 MB."))
        }
        Result.success(
            PickedFile(
                bytes = bytes,
                fileName = displayName,
                mimeType = mime,
                sizeBytes = bytes.size.toLong(),
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun startVoiceRecording(): Result<File> = try {
        stopVoiceRecording()
        val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64000)
            setAudioSamplingRate(22050)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = rec
        activeRecordingFile = file
        recordingStartMs = System.currentTimeMillis()
        Result.success(file)
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun stopVoiceRecording(): Pair<File, Int>? {
        val file = activeRecordingFile
        val durationMs = (System.currentTimeMillis() - recordingStartMs).toInt().coerceAtLeast(0)
        return try {
            recorder?.apply {
                stop()
                release()
            }
            recorder = null
            activeRecordingFile = null
            if (file != null && file.exists() && file.length() > 0) file to durationMs else null
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            activeRecordingFile = null
            null
        }
    }

    fun playAudioUrl(url: String, headers: Map<String, String> = emptyMap(), onComplete: () -> Unit) {
        stopAudioPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(context, Uri.parse(url), headers)
                setOnPreparedListener { start() }
                setOnCompletionListener { onComplete() }
                setOnErrorListener { _, _, _ ->
                    onComplete()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            onComplete()
        }
    }

    fun stopAudioPlayback() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    companion object {
        const val CHANNEL_MESSAGES = "friendbook_messages"
        const val CHANNEL_SOCIAL = "friendbook_social_calls"
    }
}
