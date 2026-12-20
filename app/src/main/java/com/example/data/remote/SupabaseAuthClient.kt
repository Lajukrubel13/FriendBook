package com.example.data.remote

import com.example.config.SupabaseConfig
import com.example.data.model.AuthResult
import com.example.data.model.AuthSession
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

class SupabaseAuthClient(
    private val httpClient: OkHttpClient,
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val sessionAdapter = moshi.adapter(AuthSession::class.java)

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        fullName: String,
        username: String,
    ): AuthResult = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isSupabaseConfigured) {
            return@withContext AuthResult.Error("Supabase backend credentials are not configured.")
        }
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("data", JSONObject().apply {
                put("full_name", fullName.trim())
                put("username", username.trim().lowercase())
            })
        }
        val request = Request.Builder()
            .url("${SupabaseConfig.rawUrl}/auth/v1/signup")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        executeAuthRequest(request, fallbackEmail = email.trim(), allowConfirmationPending = true)
    }

    suspend fun signInWithEmail(email: String, password: String): AuthResult =
        withContext(Dispatchers.IO) {
            if (!SupabaseConfig.isSupabaseConfigured) {
                return@withContext AuthResult.Error("Supabase backend credentials are not configured.")
            }
            val body = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }
            val request = Request.Builder()
                .url("${SupabaseConfig.rawUrl}/auth/v1/token?grant_type=password")
                .header("apikey", SupabaseConfig.anonKey)
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            executeAuthRequest(request, fallbackEmail = email.trim())
        }

    suspend fun signInWithGoogleIdToken(idToken: String, nonce: String? = null): AuthResult =
        withContext(Dispatchers.IO) {
            if (!SupabaseConfig.isSupabaseConfigured) {
                return@withContext AuthResult.Error("Supabase backend credentials are not configured.")
            }
            val body = JSONObject().apply {
                put("provider", "google")
                put("id_token", idToken)
                if (!nonce.isNullOrBlank()) put("nonce", nonce)
            }
            val request = Request.Builder()
                .url("${SupabaseConfig.rawUrl}/auth/v1/token?grant_type=id_token")
                .header("apikey", SupabaseConfig.anonKey)
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            executeAuthRequest(request)
        }

    suspend fun refreshSession(refreshToken: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            if (!SupabaseConfig.isSupabaseConfigured) {
                return@withContext Result.failure(IllegalStateException("Supabase not configured"))
            }
            val body = JSONObject().put("refresh_token", refreshToken)
            val request = Request.Builder()
                .url("${SupabaseConfig.rawUrl}/auth/v1/token?grant_type=refresh_token")
                .header("apikey", SupabaseConfig.anonKey)
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            when (val result = executeAuthRequest(request)) {
                is AuthResult.Authenticated -> Result.success(result.session)
                is AuthResult.Error -> Result.failure(IOException(result.message))
                is AuthResult.ConfirmationRequired -> Result.failure(IOException("Email verification pending"))
            }
        }

    suspend fun sendPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isSupabaseConfigured) {
            return@withContext Result.failure(IllegalStateException("Supabase backend credentials are not configured."))
        }
        val body = JSONObject().put("email", email.trim())
        val request = Request.Builder()
            .url("${SupabaseConfig.rawUrl}/auth/v1/recover?redirect_to=friendbook://auth/reset")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        runSimplePost(request)
    }

    suspend fun resendVerificationEmail(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isSupabaseConfigured) {
            return@withContext Result.failure(IllegalStateException("Supabase backend credentials are not configured."))
        }
        val body = JSONObject().apply {
            put("type", "signup")
            put("email", email.trim())
        }
        val request = Request.Builder()
            .url("${SupabaseConfig.rawUrl}/auth/v1/resend")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        runSimplePost(request)
    }

    suspend fun signOut(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isSupabaseConfigured) return@withContext Result.success(Unit)
        val request = Request.Builder()
            .url("${SupabaseConfig.rawUrl}/auth/v1/logout")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $accessToken")
            .post("".toRequestBody(jsonMediaType))
            .build()
        runSimplePost(request)
    }

    private fun runSimplePost(request: Request): Result<Unit> = try {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(IOException(extractErrorMessage(raw, response.code)))
            }
        }
    } catch (e: IOException) {
        Result.failure(IOException("Network error: ${e.localizedMessage ?: "Unable to reach server"}"))
    }

    private fun executeAuthRequest(
        request: Request,
        fallbackEmail: String = "",
        allowConfirmationPending: Boolean = false,
    ): AuthResult {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AuthResult.Error(extractErrorMessage(raw, response.code))
                }
                val json = JSONObject(raw)
                if (allowConfirmationPending && !json.has("access_token")) {
                    return AuthResult.ConfirmationRequired(fallbackEmail)
                }
                val parsed = sessionAdapter.fromJson(raw)
                if (parsed != null) {
                    AuthResult.Authenticated(
                        parsed.copy(
                            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + parsed.expiresIn
                        )
                    )
                } else {
                    AuthResult.Error("Unexpected authentication response from server.")
                }
            }
        } catch (e: Exception) {
            AuthResult.Error("Network error: ${e.localizedMessage ?: "Please check your internet connection."}")
        }
    }

    private fun extractErrorMessage(rawBody: String, statusCode: Int): String {
        return try {
            val json = JSONObject(rawBody)
            json.optString("msg")
                .ifBlank { json.optString("error_description") }
                .ifBlank { json.optString("message") }
                .ifBlank { json.optString("error") }
                .ifBlank { "Authentication failed (HTTP $statusCode)." }
        } catch (_: Exception) {
            "Authentication failed (HTTP $statusCode)."
        }
    }
}
