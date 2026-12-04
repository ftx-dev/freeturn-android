package com.freeturn.app.viewmodel.proxy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.freeturn.app.domain.proxy.ProxyEngine
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OkAuthUiState(
    val sessionActive: Boolean = false,
    val webViewOpen: Boolean = false,
    val sheetOpen: Boolean = false,
    val startProxyOnSuccess: Boolean = false,
    val saveError: Boolean = false,
)

/** Вход в аккаунт OK: веб-сессия из WebView уходит в ядро (`ok_session.json`). */
class OkAuthViewModel(private val engine: ProxyEngine) : ViewModel() {

    private val _state = MutableStateFlow(OkAuthUiState())
    val state: StateFlow<OkAuthUiState> = _state.asStateFlow()

    private val _startAfterAuth = Channel<Unit>(Channel.CONFLATED)
    /** Подключиться после входа, если вход запросили кнопкой подключения. */
    val startAfterAuth = _startAfterAuth.receiveAsFlow()

    init {
        refresh()
    }

    fun refresh() = viewModelScope.launch {
        val active = engine.hasOkSession()
        _state.update { it.copy(sessionActive = active) }
    }

    fun openWebLogin(startProxyOnSuccess: Boolean = false) = _state.update {
        it.copy(webViewOpen = true, sheetOpen = false, startProxyOnSuccess = startProxyOnSuccess, saveError = false)
    }

    fun dismissWebLogin() = _state.update { it.copy(webViewOpen = false, startProxyOnSuccess = false) }

    fun submitSession(cookies: String, userAgent: String) = viewModelScope.launch {
        val start = _state.value.startProxyOnSuccess
        engine.setOkSession(cookies, userAgent).fold(
            onSuccess = {
                _state.update { it.copy(sessionActive = true, webViewOpen = false, startProxyOnSuccess = false) }
                if (start) _startAfterAuth.trySend(Unit)
            },
            onFailure = { _state.update { it.copy(saveError = true) } },
        )
    }

    fun openAccountSheet() = _state.update { it.copy(sheetOpen = true) }

    fun dismissAccountSheet() = _state.update { it.copy(sheetOpen = false) }

    fun clearSession() = viewModelScope.launch {
        engine.clearOkSession()
        _state.update { it.copy(sessionActive = false, sheetOpen = false) }
    }
}
