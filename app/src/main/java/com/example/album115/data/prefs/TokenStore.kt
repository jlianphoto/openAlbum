
package com.example.album115.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class BackendType { OPENLIST, ALI115 }

/**
 * 登录凭据的本地持久化（DataStore Preferences）。
 * 说明：生产环境可替换为 EncryptedSharedPreferences 提升安全性。
 */
private val Context.dataStore by preferencesDataStore(name = "album_auth")

class TokenStore(private val context: Context) {

    private object Keys {
        val TYPE = stringPreferencesKey("backend_type")
        val BASE_URL = stringPreferencesKey("base_url")
        val ACCESS = stringPreferencesKey("access_token")
        val REFRESH = stringPreferencesKey("refresh_token")
        val EXPIRES = stringPreferencesKey("expires_at")
    }

    val session: Flow<AuthSession?> = context.dataStore.data.map { p ->
        val access = p[Keys.ACCESS] ?: return@map null
        AuthSession(
            type = runCatching { BackendType.valueOf(p[Keys.TYPE] ?: BackendType.OPENLIST.name) }.getOrNull() ?: BackendType.OPENLIST,
            baseUrl = p[Keys.BASE_URL].orEmpty(),
            accessToken = access,
            refreshToken = p[Keys.REFRESH].orEmpty(),
            expiresAt = p[Keys.EXPIRES]?.toLongOrNull() ?: 0L
        )
    }

    suspend fun save(session: AuthSession) {
        context.dataStore.edit { p ->
            p[Keys.TYPE] = session.type.name
            p[Keys.BASE_URL] = session.baseUrl
            p[Keys.ACCESS] = session.accessToken
            p[Keys.REFRESH] = session.refreshToken
            p[Keys.EXPIRES] = session.expiresAt.toString()
        }
    }

    suspend fun updateTokens(access: String, refresh: String, expiresAt: Long) {
        context.dataStore.edit { p ->
            p[Keys.ACCESS] = access
            if (refresh.isNotBlank()) p[Keys.REFRESH] = refresh
            p[Keys.EXPIRES] = expiresAt.toString()
        }
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }
}

data class AuthSession(
    val type: BackendType,
    val baseUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long
)
