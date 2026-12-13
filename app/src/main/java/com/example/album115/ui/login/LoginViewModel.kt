
package com.example.album115.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.album115.data.backend.BackendFactory
import com.example.album115.data.prefs.AuthSession
import com.example.album115.data.prefs.BackendType
import com.example.album115.data.prefs.TokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LoginUiState(
    val backendType: BackendType = BackendType.ALI115,
    val baseUrl: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val success: Boolean = false
)

class LoginViewModel(private val store: TokenStore) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun setType(t: BackendType) {
        _state.value = _state.value.copy(backendType = t, error = null)
    }

    fun setBaseUrl(v: String) {
        _state.value = _state.value.copy(baseUrl = v, error = null)
    }

    fun setAccessToken(v: String) {
        _state.value = _state.value.copy(accessToken = v, error = null)
    }

    fun setRefreshToken(v: String) {
        _state.value = _state.value.copy(refreshToken = v, error = null)
    }

    fun login() {
        val s = _state.value
        if (s.accessToken.isBlank()) {
            _state.value = s.copy(error = "请填写 Access Token")
            return
        }
        if (s.backendType == BackendType.OPENLIST && s.baseUrl.isBlank()) {
            _state.value = s.copy(error = "OpenList 需填写服务地址")
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            val session = AuthSession(
                type = s.backendType,
                baseUrl = s.baseUrl.trim(),
                accessToken = s.accessToken.trim(),
                refreshToken = s.refreshToken.trim(),
                expiresAt = 0L
            )
            val backend = BackendFactory.create(session)
            val result = withContext(Dispatchers.IO) { backend.verify() }
            if (result is com.example.album115.data.backend.AuthResult.Success) {
                store.save(session)
                _state.value = _state.value.copy(loading = false, success = true)
            } else {
                _state.value = _state.value.copy(
                    loading = false,
                    error = (result as? com.example.album115.data.backend.AuthResult.Failed)?.message ?: "登录失败"
                )
            }
        }
    }
}
