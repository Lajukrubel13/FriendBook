package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppLanguage
import com.example.data.model.AppPreferences
import com.example.data.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.friendBookDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "friendbook_prefs"
)

class SessionPreferences(private val context: Context) {

    private object Keys {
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
