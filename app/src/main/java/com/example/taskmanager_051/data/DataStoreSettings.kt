package com.example.taskmanager_051.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStoreSettings by preferencesDataStore(name = "task_settings")

private object KeySettings {
    val ONLY_NOT_COMPLETED = booleanPreferencesKey("only_not_completed")
    val ACCESS_TOKEN = stringPreferencesKey("access_token")
    val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
    val USER_ID = stringPreferencesKey("user_id")
    val USER_EMAIL = stringPreferencesKey("user_email")
    val USER_DISPLAY_NAME = stringPreferencesKey("user_display_name")
    val USER_ROLE = stringPreferencesKey("user_role")
}

class DataStoreSettings(private val context: Context) {
    val onlyNotCompleted: Flow<Boolean> = context.dataStoreSettings.data.map { preferences ->
        preferences[KeySettings.ONLY_NOT_COMPLETED] ?: true
    }

    val authSession: Flow<AuthSession?> = context.dataStoreSettings.data.map { preferences ->
        val accessToken = preferences[KeySettings.ACCESS_TOKEN].orEmpty()
        val refreshToken = preferences[KeySettings.REFRESH_TOKEN].orEmpty()
        val userId = preferences[KeySettings.USER_ID].orEmpty()
        val email = preferences[KeySettings.USER_EMAIL].orEmpty()
        val displayName = preferences[KeySettings.USER_DISPLAY_NAME].orEmpty()
        val role = preferences[KeySettings.USER_ROLE].orEmpty()

        if (accessToken.isBlank() || refreshToken.isBlank() || userId.isBlank()) {
            null
        } else {
            AuthSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                user = AuthUser(
                    id = userId,
                    email = email,
                    displayName = displayName,
                    role = role.ifBlank { "user" }
                )
            )
        }
    }

    suspend fun saveOnlyNotCompleted(value: Boolean) {
        context.dataStoreSettings.edit { preferences ->
            preferences[KeySettings.ONLY_NOT_COMPLETED] = value
        }
    }

    suspend fun saveSession(session: AuthSession) {
        context.dataStoreSettings.edit { preferences ->
            preferences[KeySettings.ACCESS_TOKEN] = session.accessToken
            preferences[KeySettings.REFRESH_TOKEN] = session.refreshToken
            preferences[KeySettings.USER_ID] = session.user.id
            preferences[KeySettings.USER_EMAIL] = session.user.email
            preferences[KeySettings.USER_DISPLAY_NAME] = session.user.displayName
            preferences[KeySettings.USER_ROLE] = session.user.role
        }
    }

    suspend fun clearSession() {
        context.dataStoreSettings.edit { preferences ->
            preferences.remove(KeySettings.ACCESS_TOKEN)
            preferences.remove(KeySettings.REFRESH_TOKEN)
            preferences.remove(KeySettings.USER_ID)
            preferences.remove(KeySettings.USER_EMAIL)
            preferences.remove(KeySettings.USER_DISPLAY_NAME)
            preferences.remove(KeySettings.USER_ROLE)
        }
    }
}
