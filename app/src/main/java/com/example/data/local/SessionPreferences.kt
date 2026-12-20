package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.AuthSession
import com.example.data.model.AuthUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.friendBookDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "friendbook_prefs"
)

class SessionPreferences(private val context: Context) {

    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("auth_access_token")
        val REFRESH_TOKEN = stringPreferencesKey("auth_refresh_token")
        val EXPIRES_AT = longPreferencesKey("auth_expires_at")
        val USER_ID = stringPreferencesKey("auth_user_id")
        val USER_EMAIL = stringPreferencesKey("auth_user_email")

        val THEME_MODE = stringPreferencesKey("pref_theme_mode")
        val LANGUAGE = stringPreferencesKey("pref_language")
        val PUSH_MESSAGES = booleanPreferencesKey("pref_push_messages")
        val PUSH_FRIENDS = booleanPreferencesKey("pref_push_friends")
        val PUSH_CALLS = booleanPreferencesKey("pref_push_calls")
        val PUSH_GROUPS = booleanPreferencesKey("pref_push_groups")
    }

    val preferencesFlow: Flow<AppPreferences> = context.friendBookDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            pushMessagesEnabled = prefs[Keys.PUSH_MESSAGES] ?: true,
            pushFriendsEnabled = prefs[Keys.PUSH_FRIENDS] ?: true,
            pushCallsEnabled = prefs[Keys.PUSH_CALLS] ?: true,
            pushGroupsEnabled = prefs[Keys.PUSH_GROUPS] ?: true,
        )
    }

    suspend fun saveSession(session: AuthSession) {
        val expiresAt = if (session.expiresAtEpochSeconds > 0) {
            session.expiresAtEpochSeconds
        } else {
            (System.currentTimeMillis() / 1000L) + session.expiresIn
        }
        context.friendBookDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = session.accessToken
            prefs[Keys.REFRESH_TOKEN] = session.refreshToken
            prefs[Keys.EXPIRES_AT] = expiresAt
            prefs[Keys.USER_ID] = session.user.id
            prefs[Keys.USER_EMAIL] = session.user.email.orEmpty()
        }
    }

    suspend fun loadSession(): AuthSession? {
        val prefs = context.friendBookDataStore.data.first()
        val accessToken = prefs[Keys.ACCESS_TOKEN].orEmpty()
        val refreshToken = prefs[Keys.REFRESH_TOKEN].orEmpty()
        val userId = prefs[Keys.USER_ID].orEmpty()
        if (accessToken.isBlank() || refreshToken.isBlank() || userId.isBlank()) {
            return null
        }
        return AuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSeconds = prefs[Keys.EXPIRES_AT] ?: 0L,
            user = AuthUser(
                id = userId,
                email = prefs[Keys.USER_EMAIL]?.takeIf { it.isNotBlank() },
            ),
        )
    }

    suspend fun clearSession() {
        context.friendBookDataStore.edit { prefs ->
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.EXPIRES_AT)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.USER_EMAIL)
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.friendBookDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.friendBookDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun updateNotificationPrefs(
        messages: Boolean? = null,
        friends: Boolean? = null,
        calls: Boolean? = null,
        groups: Boolean? = null,
    ) {
        context.friendBookDataStore.edit { prefs ->
            messages?.let { prefs[Keys.PUSH_MESSAGES] = it }
            friends?.let { prefs[Keys.PUSH_FRIENDS] = it }
            calls?.let { prefs[Keys.PUSH_CALLS] = it }
            groups?.let { prefs[Keys.PUSH_GROUPS] = it }
        }
    }
}
