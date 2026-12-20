package com.example.config

import com.example.BuildConfig

data class IceServerConfig(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
)

object SupabaseConfig {
    val rawUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val googleWebClientId: String
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()

    val turnServerUrl: String
        get() = BuildConfig.TURN_SERVER_URL.trim()

    val turnUsername: String
        get() = BuildConfig.TURN_USERNAME.trim()

    val turnCredential: String
        get() = BuildConfig.TURN_CREDENTIAL.trim()

    val isSupabaseConfigured: Boolean
        get() = rawUrl.startsWith("https://") &&
            !rawUrl.contains("YOUR_SUPABASE_URL") &&
            anonKey.isNotEmpty() &&
            !anonKey.contains("YOUR_SUPABASE_ANON_KEY")

    val isGoogleSignInConfigured: Boolean
        get() = googleWebClientId.isNotEmpty() &&
            !googleWebClientId.contains("YOUR_GOOGLE_WEB_CLIENT_ID")

    val isTurnConfigured: Boolean
        get() = turnServerUrl.isNotEmpty() &&
            !turnServerUrl.contains("YOUR_TURN_SERVER_URL") &&
            turnUsername.isNotEmpty() &&
            !turnUsername.contains("YOUR_TURN_USERNAME") &&
            turnCredential.isNotEmpty() &&
            !turnCredential.contains("YOUR_TURN_CREDENTIAL")

    val realtimeWebSocketUrl: String
        get() {
            val wsBase = rawUrl.replaceFirst("https://", "wss://")
            return "$wsBase/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
        }

    fun iceServers(): List<IceServerConfig> = buildList {
        add(IceServerConfig(urls = listOf("stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302")))
        if (isTurnConfigured) {
            add(
                IceServerConfig(
                    urls = listOf(turnServerUrl),
                    username = turnUsername,
                    credential = turnCredential,
                )
            )
        }
    }
}
