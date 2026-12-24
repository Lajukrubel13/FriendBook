package com.example.config

import com.example.BuildConfig

data class IceServerConfig(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
)

object AppBackendConfig {
    val turnServerUrl: String
        get() = BuildConfig.TURN_SERVER_URL.trim()

    val turnUsername: String
        get() = BuildConfig.TURN_USERNAME.trim()

    val turnCredential: String
        get() = BuildConfig.TURN_CREDENTIAL.trim()

    val isTurnConfigured: Boolean
        get() = turnServerUrl.isNotEmpty() &&
            !turnServerUrl.contains("YOUR_TURN_SERVER_URL") &&
            turnUsername.isNotEmpty() &&
            !turnUsername.contains("YOUR_TURN_USERNAME") &&
            turnCredential.isNotEmpty() &&
            !turnCredential.contains("YOUR_TURN_CREDENTIAL")

    fun iceServers(): List<IceServerConfig> = buildList {
        add(
            IceServerConfig(
                urls = listOf(
                    "stun:stun.l.google.com:19302",
                    "stun:stun1.l.google.com:19302",
                    "stun:stun2.l.google.com:19302",
                    "stun:stun3.l.google.com:19302",
                    "stun:stun4.l.google.com:19302",
                )
            )
        )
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
