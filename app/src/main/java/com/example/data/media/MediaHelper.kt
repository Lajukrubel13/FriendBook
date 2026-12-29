package com.example.data.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Converts a stored `data:image/...;base64,...` string into a raw ByteArray so Coil AsyncImage
 * renders uploaded photos reliably on every Android version; passes URLs/URIs straight through.
 */
fun resolveImageModel(rawUrl: String?): Any? {
    if (rawUrl.isNullOrBlank()) return null
    val trimmed = rawUrl.trim()
    if (trimmed.startsWith("data:image/", ignoreCase = true)) {
        val commaIdx = trimmed.indexOf(',')
        if (commaIdx > 0 && commaIdx < trimmed.lastIndex) {
            return try {
                Base64.decode(trimmed.substring(commaIdx + 1), Base64.DEFAULT)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
        return null
    }
    return trimmed
}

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
            wakeScreenBriefly()
        } catch (_: SecurityException) {
            // Permission not granted on Android 13+; fail silently
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly() {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (pm.isInteractive) return
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "FriendBook:NotifWake",
            )
            wl.setReferenceCounted(false)
            wl.acquire(2_500L)
        } catch (_: Exception) {
        }
    }

    /**
     * Reads a picked gallery photo, applies EXIF rotation, downscales safely to avoid OOM,
     * and compresses to a compact JPEG data URI ready for Cloud Firestore sync.
     */
    fun encodeImageToDataUri(
        uri: Uri,
        maxDimensionPx: Int = 820,
        maxDataUriChars: Int = 220_000,
    ): Result<String> = try {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return Result.failure(IllegalStateException("Unable to open selected image."))

        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) {
            return Result.failure(IllegalArgumentException("Selected file is not a valid image."))
        }

        var sampleSize = 1
        while (rawW / sampleSize > maxDimensionPx * 2 || rawH / sampleSize > maxDimensionPx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return Result.failure(IllegalStateException("Unable to decode selected image."))

        val rotated = applyExifOrientation(uri, decoded)
        val resultUri = compressBitmapToDataUri(rotated, maxDimensionPx, maxDataUriChars)
        if (rotated !== decoded) rotated.recycle()
        decoded.recycle()

        if (resultUri != null) {
            Result.success(resultUri)
        } else {
            Result.failure(IllegalStateException("Image is too large to upload. Please pick a smaller photo."))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val orientation = context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                else -> return bitmap
            }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun compressBitmapToDataUri(
        source: Bitmap,
        initialMaxDim: Int,
        maxDataUriChars: Int,
    ): String? {
        val dimensions = listOf(initialMaxDim, (initialMaxDim * 3) / 4, initialMaxDim / 2).distinct().filter { it >= 96 }
        val qualities = listOf(78, 66, 54, 42, 30)

        for (targetDim in dimensions) {
            val scaled = scaleDown(source, targetDim)
            try {
                for (q in qualities) {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    val dataUri = "data:image/jpeg;base64,$encoded"
                    if (dataUri.length <= maxDataUriChars) {
                        return dataUri
                    }
                }
            } finally {
                if (scaled !== source) scaled.recycle()
            }
        }
        return null
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    /**
     * Copies a picked gallery video into app-private storage so ExoPlayer can play it
     * reliably across restarts even after temporary Photo Picker URI grants expire.
     */
    fun copyVideoToLocalStorage(uri: Uri, maxBytes: Long = 100L * 1024 * 1024): Result<String> = try {
        val resolver = context.contentResolver
        val dir = File(context.filesDir, "local_media").apply { mkdirs() }
        val ext = when (resolver.getType(uri)?.lowercase()) {
            "video/webm" -> "webm"
            "video/3gpp" -> "3gp"
            else -> "mp4"
        }
        val dest = File(dir, "vid_${System.currentTimeMillis()}.$ext")
        var copied = 0L
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    copied += read
                    if (copied > maxBytes) {
                        dest.delete()
                        return Result.failure(IllegalArgumentException("Video exceeds 100 MB limit."))
                    }
                    output.write(buffer, 0, read)
                }
            }
        } ?: return Result.failure(IllegalStateException("Unable to read selected video."))
        if (copied == 0L) {
            dest.delete()
            return Result.failure(IllegalStateException("Selected video file is empty."))
        }
        Result.success(Uri.fromFile(dest).toString())
    } catch (e: Exception) {
        Result.failure(e)
    }

    /**
     * Extracts a preview thumbnail frame from a local video URI and encodes it as a compact
     * JPEG data URI so Reels & video cards show a real preview image.
     */
    fun extractVideoThumbnailDataUri(uri: Uri): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val timestamps = listOf(0L, 500_000L, 1_000_000L)
            var frame: Bitmap? = null
            for (ts in timestamps) {
                frame = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            ts,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            540,
                            540,
                        )
                    } else {
                        retriever.getFrameAtTime(ts, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                } catch (_: Exception) {
                    null
                }
                if (frame != null) break
            }
            val finalFrame = frame ?: try {
                retriever.frameAtTime
            } catch (_: Exception) {
                null
            } ?: return null
            val encoded = compressBitmapToDataUri(finalFrame, initialMaxDim = 540, maxDataUriChars = 110_000)
            finalFrame.recycle()
            encoded
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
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
