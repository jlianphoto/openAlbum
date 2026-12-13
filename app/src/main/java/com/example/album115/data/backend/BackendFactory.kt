
package com.example.album115.data.backend

import com.example.album115.data.prefs.AuthSession
import com.example.album115.data.prefs.BackendType

/** 根据登录会话创建对应后端实例 */
object BackendFactory {
    fun create(session: AuthSession, onTokenRefreshed: (String, String, Long) -> Unit = { _, _, _ -> }): CloudBackend {
        return when (session.type) {
            BackendType.OPENLIST -> OpenListBackend(
                baseUrl = session.baseUrl.ifBlank { "https://your-openlist.example.com" },
                token = session.accessToken
            )
            BackendType.ALI115 -> Ali115Backend(
                accessToken = session.accessToken,
                refreshToken = session.refreshToken,
                onTokenRefreshed = onTokenRefreshed
            )
        }
    }
}
