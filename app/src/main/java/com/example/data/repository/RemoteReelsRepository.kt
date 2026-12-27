package com.example.data.repository

import android.util.Log
import com.example.data.model.ReelItem
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Date

/**
 * Fetches real, public, playable HTTPS MP4 short videos dynamically with infinite pagination
 * from the open Internet Archive Video API (no API key or login required).
 *
 * All streams are verified direct HTTPS MP4 files with real thumbnails, ready for ExoPlayer.
 */
class RemoteReelsRepository {

    companion object {
        private const val TAG = "RemoteReelsRepo"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_FILE_BYTES = 85L * 1024L * 1024L
        private const val MIN_FILE_BYTES = 180L * 1024L

        private data class DiscoveryTopic(
            val query: String,
            val category: String,
            val tags: List<String>,
            val styleKey: String,
        )

        private val TOPICS = listOf(
            DiscoveryTopic("nature wildlife short", "Travel", listOf("nature", "wildlife", "reels", "live"), "ocean"),
            DiscoveryTopic("travel city timelapse", "Travel", listOf("travel", "city", "adventure", "explore"), "sunset"),
            DiscoveryTopic("animation short film", "Entertainment", listOf("animation", "cinema", "trending", "short"), "emerald"),
            DiscoveryTopic("music concert clip", "Music", listOf("music", "live", "viral", "beats"), "rose"),
            DiscoveryTopic("comedy funny short", "Comedy", listOf("comedy", "fun", "viral", "reels"), "midnight"),
            DiscoveryTopic("sports action highlight", "Sports", listOf("sports", "action", "trending", "video"), "ocean"),
            DiscoveryTopic("science space cosmos", "Tech", listOf("tech", "space", "science", "discover"), "midnight"),
            DiscoveryTopic("food cooking recipe", "Food", listOf("food", "cooking", "lifestyle", "trending"), "sunset"),
            DiscoveryTopic("ocean waves beach", "Lifestyle", listOf("ocean", "relax", "nature", "vibes"), "ocean"),
            DiscoveryTopic("vintage cinema reel", "Entertainment", listOf("cinema", "classic", "reel", "watch"), "rose"),
        )
    }

    suspend fun fetchReelsPage(page: Int): List<ReelItem> = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        val topic = TOPICS[(safePage - 1) % TOPICS.size]
        val archivePage = ((safePage - 1) / TOPICS.size) + 1

        val rawQuery = "mediatype:movies AND format:MPEG4 AND (${topic.query})"
        val encodedQuery = URLEncoder.encode(rawQuery, "UTF-8")
        val searchUrl = buildString {
            append("https://archive.org/advancedsearch.php?q=")
            append(encodedQuery)
            append("&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=downloads")
            append("&sort[]=downloads+desc")
            append("&rows=10&page=")
            append(archivePage)
            append("&output=json")
        }

        val searchJson = httpGetString(searchUrl) ?: return@withContext emptyList()
        val docs = try {
            JSONObject(searchJson)
                .optJSONObject("response")
                ?.optJSONArray("docs")
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing search JSON", e)
            return@withContext emptyList()
        } ?: return@withContext emptyList()

        val candidates = buildList {
            for (i in 0 until docs.length()) {
                val obj = docs.optJSONObject(i) ?: continue
                val id = obj.optString("identifier").trim()
                if (id.isBlank() || id.length > 90) continue
                val title = obj.optString("title").trim().ifBlank { id }
                val creator = extractCreator(obj)
                val downloads = obj.optLong("downloads", 250L).coerceAtLeast(100L)
                add(Triple(id, title, creator to downloads))
            }
        }

        // Resolve direct HTTPS .mp4 file links in parallel (bounded concurrency = 4)
        val semaphore = Semaphore(4)
        coroutineScope {
            candidates.mapIndexed { idx, (identifier, title, meta) ->
                async {
                    semaphore.withPermit {
                        val mp4Url = resolveBestMp4Url(identifier) ?: return@withPermit null
                        val (creator, downloads) = meta
                        val cleanCreator = creator.ifBlank { "Archive Creator" }.take(40)
                        val username = cleanCreator.lowercase()
                            .replace(Regex("[^a-z0-9]+"), "_")
                            .trim('_')
                            .ifBlank { "open_video" }
                            .take(24)

                        val cleanTitle = title.replace(Regex("\\s+"), " ").trim().take(180)
                        val tagString = topic.tags.joinToString(" ") { "#$it" }
                        val approxMinutesAgo = ((safePage - 1) * 18L) + (idx * 3L) + 5L

                        ReelItem(
                            id = "remote_ia_${identifier.replace(Regex("[^a-zA-Z0-9_]"), "_").take(80)}",
                            authorId = "remote_channel_$username",
                            authorName = cleanCreator,
                            authorUsername = username,
                            caption = "$cleanTitle $tagString",
                            videoUrl = mp4Url,
                            thumbnailUrl = "https://archive.org/services/img/$identifier",
                            audioTitle = "Original Audio • $cleanCreator",
                            category = topic.category,
                            hashtags = topic.tags,
                            styleKey = topic.styleKey,
                            likeUids = buildSeedLikes(downloads),
                            commentCount = 1L,
                            viewCount = downloads.coerceIn(320L, 950_000L),
                            createdAt = Timestamp(Date(System.currentTimeMillis() - approxMinutesAgo * 60_000L)),
                            updatedAt = Timestamp(Date(System.currentTimeMillis() - approxMinutesAgo * 60_000L)),
                            isStarter = true,
                            sourceLabel = "Open Web",
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun resolveBestMp4Url(identifier: String): String? {
        val metaUrl = "https://archive.org/metadata/$identifier"
        val jsonStr = httpGetString(metaUrl) ?: return null
        return try {
            val root = JSONObject(jsonStr)
            if (root.optBoolean("is_dark", false)) return null
            val itemMeta = root.optJSONObject("metadata")
            if (itemMeta != null) {
                val restricted = itemMeta.optString("access-restricted-item").trim()
                if (restricted.equals("true", ignoreCase = true)) return null
            }

            val files = root.optJSONArray("files") ?: return null
            var bestName: String? = null
            var bestScore = Long.MAX_VALUE

            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optString("private").equals("true", ignoreCase = true)) continue
                val name = f.optString("name").trim()
                if (!name.endsWith(".mp4", ignoreCase = true)) continue
                val format = f.optString("format").lowercase()
                val size = f.optString("size").toLongOrNull() ?: 0L
                if (size in 1L until MIN_FILE_BYTES) continue
                if (size > MAX_FILE_BYTES) continue

                // Prefer compact H.264 / MPEG4 files for instant mobile streaming
                val penalty = when {
                    name.contains(".ia.", ignoreCase = true) -> -2_000_000L
                    format.contains("h.264") -> -1_000_000L
                    format.contains("mpeg4") -> 0L
                    else -> 2_000_000L
                }
                val score = (if (size > 0L) size else 20_000_000L) + penalty
                if (score < bestScore) {
                    bestScore = score
                    bestName = name
                }
            }

            if (bestName == null) return null
            val encodedPath = bestName.split("/")
                .joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
            val candidateUrl = "https://archive.org/download/$identifier/$encodedPath"
            if (isStreamReachable(candidateUrl)) candidateUrl else null
        } catch (_: Exception) {
            null
        }
    }

    private fun isStreamReachable(urlStr: String): Boolean {
        if (!urlStr.startsWith("https://", ignoreCase = true)) return false
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            val stillHttps = conn.url.protocol.equals("https", ignoreCase = true)
            stillHttps && (code in 200..299 || code == HttpURLConnection.HTTP_PARTIAL)
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractCreator(obj: JSONObject): String {
        val raw = obj.opt("creator") ?: return "Open Reel"
        return when (raw) {
            is String -> raw
            is org.json.JSONArray -> raw.optString(0, "Open Reel")
            else -> "Open Reel"
        }.trim().ifBlank { "Open Reel" }
    }

    private fun buildSeedLikes(downloads: Long): List<String> {
        val count = when {
            downloads > 50_000 -> 6
            downloads > 10_000 -> 5
            downloads > 2_000 -> 4
            else -> 3
        }
        return (1..count).map { "seed_web_$it" }
    }

    private fun httpGetString(urlStr: String): String? {
        if (!urlStr.startsWith("https://", ignoreCase = true)) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (!conn.url.protocol.equals("https", ignoreCase = true)) return null
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                Log.w(TAG, "HTTP ${conn.responseCode} for $urlStr")
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Request failed for $urlStr: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }
}
