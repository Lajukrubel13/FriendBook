package com.example.data.model

import com.google.firebase.Timestamp
import java.util.Date

data class QuickVideoPreset(
    val label: String,
    val category: String,
    val videoUrl: String,
    val thumbnailUrl: String,
    val audioTitle: String,
    val styleKey: String,
    val sampleCaption: String,
)

/**
 * Curated HTTPS-only public starter videos & Reels hosted on open CDNs
 * (GitHub Pages, Mozilla MDN CC0, W3C HTML5 Media, MediaElement GitHub Raw, Unified Streaming).
 * Avoids Google's restricted gtv-videos-bucket paths that return HTTP 403.
 */
object StarterMediaCatalog {
    private const val VID_BUTTERFLY = "https://flutter.github.io/assets-for-api-docs/assets/videos/butterfly.mp4"
    private const val VID_BEE = "https://flutter.github.io/assets-for-api-docs/assets/videos/bee.mp4"
    private const val VID_FLOWER = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"
    private const val VID_SINTEL = "https://test-videos.co.uk/vids/sintel/mp4/h264/360/Sintel_360_10s_1MB.mp4"
    private const val VID_BUNNY_W3 = "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4"
    private const val VID_BUNNY_GH = "https://raw.githubusercontent.com/mediaelement/mediaelement-files/master/big_buck_bunny.mp4"
    private const val VID_ECHO_GH = "https://raw.githubusercontent.com/mediaelement/mediaelement-files/master/echo-hereweare.mp4"
    private const val VID_OCEANS = "https://vjs.zencdn.net/v/oceans.mp4"
    private const val VID_JELLYFISH = "https://test-videos.co.uk/vids/jellyfish/mp4/h264/360/Jellyfish_360_10s_1MB.mp4"

    private const val THUMB_SINTEL = "https://media.w3.org/2010/05/sintel/poster.png"
    private const val THUMB_NATURE = "https://picsum.photos/id/1018/720/1280"
    private const val THUMB_VALLEY = "https://picsum.photos/id/1015/720/1280"
    private const val THUMB_FLOWER = "https://picsum.photos/id/106/720/1280"
    private const val THUMB_WATERFALL = "https://picsum.photos/id/1039/720/1280"
    private const val THUMB_FOREST = "https://picsum.photos/id/1043/720/1280"
    private const val THUMB_OCEAN = "https://picsum.photos/id/1016/720/1280"
    private const val THUMB_CITY = "https://picsum.photos/id/1076/720/1280"
    private const val THUMB_VIBES = "https://picsum.photos/id/1060/720/1280"

    fun isStarterId(id: String): Boolean = id.startsWith("starter_") || id.startsWith("remote_")

    /**
     * Remaps legacy/restricted video URLs (gtv-videos-bucket 403, media.w3.org 403,
     * unified-streaming 404) to verified HTTP-206 open-CDN HTTPS video mirrors so any
     * previously saved or cached Reels/posts still play cleanly.
     */
    fun resolvePlayableVideoUrl(rawUrl: String): String {
        val url = rawUrl.trim()
        return when {
            url.contains("media.w3.org/2010/05/sintel/trailer.mp4", ignoreCase = true) -> VID_SINTEL
            url.contains("media.w3.org/2010/05/bunny/trailer.mp4", ignoreCase = true) -> VID_BUNNY_W3
            url.contains("demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel", ignoreCase = true) -> VID_OCEANS
            url.contains("gtv-videos-bucket/sample/", ignoreCase = true) -> when {
                url.contains("ForBiggerBlazes", ignoreCase = true) -> VID_SINTEL
                url.contains("ForBiggerEscapes", ignoreCase = true) -> VID_BUTTERFLY
                url.contains("ForBiggerFun", ignoreCase = true) -> VID_BEE
                url.contains("ForBiggerJoyrides", ignoreCase = true) -> VID_FLOWER
                url.contains("ForBiggerMeltdowns", ignoreCase = true) -> VID_ECHO_GH
                url.contains("BigBuckBunny", ignoreCase = true) -> VID_BUNNY_W3
                url.contains("Sintel", ignoreCase = true) -> VID_SINTEL
                url.contains("SubaruOutback", ignoreCase = true) -> VID_OCEANS
                url.contains("WeAreGoingOnBullrun", ignoreCase = true) -> VID_JELLYFISH
                else -> VID_BUTTERFLY
            }
            else -> url
        }
    }

    private fun ago(minutesAgo: Long): Timestamp =
        Timestamp(Date(System.currentTimeMillis() - minutesAgo * 60_000L))

    fun starterReels(): List<ReelItem> = listOf(
        ReelItem(
            id = "starter_reel_butterfly",
            authorId = "official_nature_pulse",
            authorName = "Nature Pulse",
            authorUsername = "naturepulse",
            caption = "Peaceful butterfly moment in full HD — pause and breathe! #nature #travel #reels #trending",
            videoUrl = VID_BUTTERFLY,
            thumbnailUrl = THUMB_NATURE,
            audioTitle = "Morning Breeze • Nature Pulse",
            category = "Travel",
            hashtags = listOf("nature", "travel", "reels", "trending"),
            styleKey = "ocean",
            likeUids = listOf("seed_u1", "seed_u2", "seed_u3", "seed_u4", "seed_u5"),
            commentCount = 2L,
            viewCount = 12_480L,
            createdAt = ago(14),
            updatedAt = ago(14),
            isStarter = true,
        ),
        ReelItem(
            id = "starter_reel_flower",
            authorId = "official_good_vibes",
            authorName = "Good Vibes Daily",
            authorUsername = "goodvibes",
            caption = "Fresh blooming flowers and golden sunlight vibes. #lifestyle #flower #aesthetic #reels",
            videoUrl = VID_FLOWER,
            thumbnailUrl = THUMB_FLOWER,
            audioTitle = "Sunny Lo-Fi • Good Vibes",
            category = "Lifestyle",
            hashtags = listOf("lifestyle", "flower", "aesthetic", "reels"),
            styleKey = "rose",
            likeUids = listOf("seed_u1", "seed_u2", "seed_u3", "seed_u6"),
            commentCount = 2L,
            viewCount = 9_340L,
            createdAt = ago(36),
            updatedAt = ago(36),
            isStarter = true,
        ),
        ReelItem(
            id = "starter_reel_sintel",
            authorId = "official_cinema_club",
            authorName = "Cinema Club",
            authorUsername = "cinemaclub",
            caption = "Epic fantasy trailer — Sintel in crisp HD! Turn the sound on. #cinema #trending #viral #reels",
            videoUrl = VID_SINTEL,
            thumbnailUrl = THUMB_SINTEL,
            audioTitle = "Sintel Score • Jan Morgenstern",
            category = "Entertainment",
            hashtags = listOf("cinema", "trending", "viral", "reels"),
            styleKey = "sunset",
            likeUids = listOf("seed_u1", "seed_u2", "seed_u3", "seed_u4", "seed_u5", "seed_u6"),
            commentCount = 2L,
            viewCount = 28_640L,
            createdAt = ago(65),
            updatedAt = ago(65),
            isStarter = true,
        ),
        ReelItem(
            id = "starter_reel_bee",
            authorId = "official_nature_pulse",
            authorName = "Nature Pulse",
            authorUsername = "naturepulse",
            caption = "Tiny wings, huge energy — macro bee clip up close! #nature #wildlife #science #reels",
            videoUrl = VID_BEE,
            thumbnailUrl = THUMB_FOREST,
            audioTitle = "Garden Hum • Original Audio",
            category = "Vlog",
            hashtags = listOf("nature", "wildlife", "science", "reels"),
            styleKey = "emerald",
            likeUids = listOf("seed_u2", "seed_u3", "seed_u4"),
            commentCount = 1L,
            viewCount = 7_820L,
            createdAt = ago(110),
            updatedAt = ago(110),
            isStarter = true,
        ),
        ReelItem(
            id = "starter_reel_bunny",
            authorId = "official_cinema_club",
            authorName = "Cinema Club",
            authorUsername = "cinemaclub",
            caption = "Classic open-source animation — Big Buck Bunny trailer! #animation #cinema #fun #comedy",
            videoUrl = VID_BUNNY_W3,
            thumbnailUrl = THUMB_VALLEY,
            audioTitle = "Forest Theme • Cinema Club",
            category = "Comedy",
            hashtags = listOf("animation", "cinema", "fun", "comedy"),
            styleKey = "emerald",
            likeUids = listOf("seed_u1", "seed_u3", "seed_u4", "seed_u5"),
            commentCount = 2L,
            viewCount = 18_190L,
            createdAt = ago(180),
            updatedAt = ago(180),
            isStarter = true,
        ),
        ReelItem(
            id = "starter_reel_echo",
            authorId = "official_music_wave",
            authorName = "Music Wave",
            authorUsername = "musicwave",
            caption = "Late-night indie vibes — Here We Are! Tag a music lover. #music #chill #vibes #trending",
            videoUrl = VID_ECHO_GH,
            thumbnailUrl = THUMB_CITY,
            audioTitle = "Echo • Here We Are",
            category = "Music",
            hashtags = listOf("music", "chill", "vibes", "trending"),
            styleKey = "midnight",
            likeUids = listOf("seed_u1", "seed_u5"),
            commentCount = 1L,
            viewCount = 11_410L,
            createdAt = ago(255),
            updatedAt = ago(255),
            isStarter = true,
        ),
        ReelItem(
            id = "starter_reel_tears",
            authorId = "official_watch_entertainment",
            authorName = "FriendBook Watch",
            authorUsername = "friendbook_watch",
            caption = "Deep ocean wonders & gentle waves in crisp HD! #ocean #nature #relax #viral",
            videoUrl = VID_OCEANS,
            thumbnailUrl = THUMB_OCEAN,
            audioTitle = "Ocean Horizon • Watch Original",
            category = "Travel",
            hashtags = listOf("ocean", "nature", "relax", "viral"),
            styleKey = "ocean",
            likeUids = listOf("seed_u2", "seed_u4", "seed_u6"),
            commentCount = 1L,
            viewCount = 21_050L,
            createdAt = ago(340),
            updatedAt = ago(340),
            isStarter = true,
        ),
        ReelItem(
            id = "starter_reel_bunny_full",
            authorId = "official_watch_entertainment",
            authorName = "FriendBook Watch",
            authorUsername = "friendbook_watch",
            caption = "Weekend throwback clip — smooth streaming right in Reels! #fun #friends #reels #watch",
            videoUrl = VID_BUNNY_GH,
            thumbnailUrl = THUMB_WATERFALL,
            audioTitle = "Happy Mood • Viral Mix",
            category = "Entertainment",
            hashtags = listOf("fun", "friends", "reels", "watch"),
            styleKey = "sunset",
            likeUids = listOf("seed_u1", "seed_u2", "seed_u3", "seed_u5", "seed_u6"),
            commentCount = 1L,
            viewCount = 15_730L,
            createdAt = ago(480),
            updatedAt = ago(480),
            isStarter = true,
        ),
    )

    fun starterPosts(): List<SocialPost> = listOf(
        SocialPost(
            id = "starter_post_butterfly",
            authorId = "official_watch_entertainment",
            authorName = "FriendBook Watch",
            authorUsername = "friendbook_watch",
            content = "Welcome to FriendBook Watch! Tap play to stream crisp HD videos right inside your feed. #trending #watch #reels #nature",
            mood = "🔥 Trending",
            styleKey = "ocean",
            mediaUrl = VID_BUTTERFLY,
            mediaType = "video",
            category = "Travel",
            hashtags = listOf("trending", "watch", "reels", "nature"),
            likeUids = listOf("seed_u1", "seed_u2", "seed_u3", "seed_u4"),
            commentCount = 2L,
            createdAt = ago(22),
            updatedAt = ago(22),
            thumbnailUrl = THUMB_NATURE,
            isStarter = true,
        ),
        SocialPost(
            id = "starter_post_sintel",
            authorId = "official_cinema_club",
            authorName = "Cinema Club",
            authorUsername = "cinemaclub",
            content = "Featured Short Film Trailer: Sintel — stunning fantasy storytelling in HD! #cinema #fantasy #trending #entertainment",
            mood = "🎬 Watching",
            styleKey = "midnight",
            mediaUrl = VID_SINTEL,
            mediaType = "video",
            category = "Entertainment",
            hashtags = listOf("cinema", "fantasy", "trending", "entertainment"),
            likeUids = listOf("seed_u1", "seed_u2", "seed_u5"),
            commentCount = 2L,
            createdAt = ago(78),
            updatedAt = ago(78),
            thumbnailUrl = THUMB_SINTEL,
            isStarter = true,
        ),
        SocialPost(
            id = "starter_post_flower",
            authorId = "official_good_vibes",
            authorName = "Good Vibes Daily",
            authorUsername = "goodvibes",
            content = "Slow down and enjoy the little things today. Tap play for calm golden-hour blooms! #lifestyle #nature #goodvibes #explore",
            mood = "😊 Happy",
            styleKey = "emerald",
            mediaUrl = VID_FLOWER,
            mediaType = "video",
            category = "Lifestyle",
            hashtags = listOf("lifestyle", "nature", "goodvibes", "explore"),
            likeUids = listOf("seed_u1", "seed_u2", "seed_u3", "seed_u4", "seed_u5"),
            commentCount = 1L,
            createdAt = ago(155),
            updatedAt = ago(155),
            thumbnailUrl = THUMB_FLOWER,
            isStarter = true,
        ),
        SocialPost(
            id = "starter_post_photo_vibes",
            authorId = "official_good_vibes",
            authorName = "Good Vibes Daily",
            authorUsername = "goodvibes",
            content = "Fresh morning coffee, warm light, and good energy with friends. Double-tap if you agree! #morning #friends #lifestyle #coffee",
            mood = "☕ Chilling",
            styleKey = "sunset",
            mediaUrl = THUMB_VIBES,
            mediaType = "image",
            category = "Lifestyle",
            hashtags = listOf("morning", "friends", "lifestyle", "coffee"),
            likeUids = listOf("seed_u2", "seed_u3", "seed_u6"),
            commentCount = 1L,
            createdAt = ago(210),
            updatedAt = ago(210),
            thumbnailUrl = THUMB_VIBES,
            isStarter = true,
        ),
        SocialPost(
            id = "starter_post_bunny",
            authorId = "official_watch_entertainment",
            authorName = "FriendBook Watch",
            authorUsername = "friendbook_watch",
            content = "Big Buck Bunny classic trailer — fun, colorful, and smooth playback on ExoPlayer! #animation #fun #viral #watch",
            mood = "⚡ Pumped",
            styleKey = "midnight",
            mediaUrl = VID_BUNNY_W3,
            mediaType = "video",
            category = "Comedy",
            hashtags = listOf("animation", "fun", "viral", "watch"),
            likeUids = listOf("seed_u1", "seed_u4", "seed_u6"),
            commentCount = 1L,
            createdAt = ago(300),
            updatedAt = ago(300),
            thumbnailUrl = THUMB_VALLEY,
            isStarter = true,
        ),
    )

    fun starterReelComments(reelId: String): List<ReelComment> = when (reelId) {
        "starter_reel_butterfly" -> listOf(
            ReelComment(
                id = "${reelId}_c1",
                reelId = reelId,
                authorId = "seed_u1",
                authorName = "Tanvir Hasan",
                authorUsername = "tanvir",
                content = "So peaceful and super smooth playback!",
                createdAt = ago(10),
            ),
            ReelComment(
                id = "${reelId}_c2",
                reelId = reelId,
                authorId = "seed_u2",
                authorName = "Nadia Islam",
                authorUsername = "nadia",
                content = "Love this energy 🔥",
                createdAt = ago(6),
            ),
        )
        "starter_reel_flower" -> listOf(
            ReelComment(
                id = "${reelId}_c1",
                reelId = reelId,
                authorId = "seed_u3",
                authorName = "Rafi Ahmed",
                authorUsername = "rafi",
                content = "Such calming colors!",
                createdAt = ago(25),
            ),
            ReelComment(
                id = "${reelId}_c2",
                reelId = reelId,
                authorId = "seed_u4",
                authorName = "Sadia Karim",
                authorUsername = "sadia",
                content = "Saved for daily inspiration ✨",
                createdAt = ago(18),
            ),
        )
        "starter_reel_sintel", "starter_reel_bunny" -> listOf(
            ReelComment(
                id = "${reelId}_c1",
                reelId = reelId,
                authorId = "seed_u5",
                authorName = "Arif Rahman",
                authorUsername = "arif",
                content = "Classic animation, never gets old!",
                createdAt = ago(120),
            ),
            ReelComment(
                id = "${reelId}_c2",
                reelId = reelId,
                authorId = "seed_u2",
                authorName = "Nadia Islam",
                authorUsername = "nadia",
                content = "So crisp in full screen 😍",
                createdAt = ago(95),
            ),
        )
        else -> listOf(
            ReelComment(
                id = "${reelId}_c1",
                reelId = reelId,
                authorId = "seed_u1",
                authorName = "FriendBook Community",
                authorUsername = "community",
                content = "Great clip! Drop your thoughts below.",
                createdAt = ago(12),
            ),
        )
    }

    fun starterPostComments(postId: String): List<PostComment> = when (postId) {
        "starter_post_butterfly", "starter_post_sintel" -> listOf(
            PostComment(
                id = "${postId}_c1",
                postId = postId,
                authorId = "seed_u1",
                authorName = "Tanvir Hasan",
                authorUsername = "tanvir",
                content = "Feels just like scrolling Watch on Facebook!",
                createdAt = ago(15),
            ),
            PostComment(
                id = "${postId}_c2",
                postId = postId,
                authorId = "seed_u3",
                authorName = "Rafi Ahmed",
                authorUsername = "rafi",
                content = "Super smooth video streaming 🔥",
                createdAt = ago(9),
            ),
        )
        else -> listOf(
            PostComment(
                id = "${postId}_c1",
                postId = postId,
                authorId = "seed_u2",
                authorName = "Nadia Islam",
                authorUsername = "nadia",
                content = "Thanks for sharing! ✨",
                createdAt = ago(20),
            ),
        )
    }

    val quickVideoPresets: List<QuickVideoPreset> = listOf(
        QuickVideoPreset(
            label = "Nature",
            category = "Travel",
            videoUrl = VID_BUTTERFLY,
            thumbnailUrl = THUMB_NATURE,
            audioTitle = "Morning Breeze",
            styleKey = "ocean",
            sampleCaption = "Peaceful butterfly moment! #nature #travel #reels",
        ),
        QuickVideoPreset(
            label = "Flower",
            category = "Lifestyle",
            videoUrl = VID_FLOWER,
            thumbnailUrl = THUMB_FLOWER,
            audioTitle = "Sunny Lo-Fi",
            styleKey = "rose",
            sampleCaption = "Golden hour blooms #aesthetic #lifestyle #reels",
        ),
        QuickVideoPreset(
            label = "Cinema",
            category = "Entertainment",
            videoUrl = VID_SINTEL,
            thumbnailUrl = THUMB_SINTEL,
            audioTitle = "Sintel Score",
            styleKey = "sunset",
            sampleCaption = "Epic fantasy trailer #cinema #trending #viral",
        ),
        QuickVideoPreset(
            label = "Macro",
            category = "Vlog",
            videoUrl = VID_BEE,
            thumbnailUrl = THUMB_FOREST,
            audioTitle = "Garden Hum",
            styleKey = "emerald",
            sampleCaption = "Up close in nature! #nature #vlog #reels",
        ),
    )
}
