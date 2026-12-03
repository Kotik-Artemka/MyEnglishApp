package com.lito.brief.feature.account

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lito.brief.core.network.BriefApi
import com.lito.brief.core.network.EndpointDiscovery
import com.lito.brief.core.network.SessionStore
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AccountMode { LOGIN, REGISTER }

data class AccountUiState(
    val mode: AccountMode = AccountMode.LOGIN,
    val username: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val loggedIn: Boolean = false,
    val currentUsername: String? = null,
    val favoritesCount: Int = 0,
    val wordsCount: Int = 0,
    val serverReady: Boolean = false,
)

class AccountViewModel(app: Application) : AndroidViewModel(app) {

    private val endpoints = EndpointDiscovery(app)
    private val session = SessionStore(app)
    private val api = BriefApi(endpoints, session)
    private val database = BriefDatabase.get(app)

    private val _ui = MutableStateFlow(
        AccountUiState(
            loggedIn = session.isLoggedIn(),
            currentUsername = session.username(),
            favoritesCount = database.favoriteIds().size,
            wordsCount = database.wordCount(),
            serverReady = endpoints.cached() != null,
        ),
    )
    val ui: StateFlow<AccountUiState> = _ui

    init {
        if (session.isLoggedIn()) {
            viewModelScope.launch { refreshFavorites() }
        }
    }

    fun setMode(mode: AccountMode) {
        _ui.update { it.copy(mode = mode, error = null) }
    }

    fun setUsername(value: String) {
        _ui.update { it.copy(username = value, error = null) }
    }

    fun setPassword(value: String) {
        _ui.update { it.copy(password = value, error = null) }
    }

    fun togglePasswordVisible() {
        _ui.update { it.copy(passwordVisible = !it.passwordVisible) }
    }

    fun submit() {
        val state = _ui.value
        if (state.busy) return
        val username = state.username.trim()
        val password = state.password
        val validation = validate(username, password)
        if (validation != null) {
            _ui.update { it.copy(error = validation) }
            return
        }
        _ui.update { it.copy(busy = true, error = null, message = null) }
        viewModelScope.launch {
            val base = ensureBase()
            if (base == null) {
                _ui.update {
                    it.copy(
                        busy = false,
                        error = "Сервер BRIEF не найден. Проверь интернет или адрес в настройках.",
                    )
                }
                return@launch
            }
            val result = if (state.mode == AccountMode.LOGIN) {
                api.login(base, username, password)
            } else {
                api.register(base, username, password)
            }
            val token = result.token
            if (!result.ok || token == null) {
                _ui.update {
                    it.copy(
                        busy = false,
                        error = friendlyError(result.error),
                    )
                }
                return@launch
            }
            session.save(token, result.user?.username ?: username)
            val ids = withContext(Dispatchers.IO) {
                runCatching { api.favorites(base) }.getOrDefault(emptyList())
            }
            database.replaceFavorites(ids)
            _ui.update {
                it.copy(
                    busy = false,
                    error = null,
                    message = if (state.mode == AccountMode.LOGIN) {
                        "С возвращением, ${result.user?.username ?: username}"
                    } else {
                        "Аккаунт создан. Избранное теперь синхронизируется."
                    },
                    loggedIn = true,
                    currentUsername = result.user?.username ?: username,
                    favoritesCount = ids.size,
                    wordsCount = database.wordCount(),
                    password = "",
                    serverReady = true,
                )
            }
        }
    }

    fun logout() {
        if (_ui.value.busy) return
        _ui.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val base = endpoints.cached()?.baseUrl
            if (base != null) {
                withContext(Dispatchers.IO) { runCatching { api.logout(base) } }
            }
            session.clear()
            database.clearFavorites()
            _ui.update {
                it.copy(
                    busy = false,
                    loggedIn = false,
                    currentUsername = null,
                    favoritesCount = 0,
                    wordsCount = database.wordCount(),
                    message = "Вы вышли из аккаунта",
                    password = "",
                )
            }
        }
    }

    fun refreshFavorites() {
        viewModelScope.launch {
            val base = endpoints.cached()?.baseUrl ?: return@launch
            val ids = withContext(Dispatchers.IO) {
                runCatching { api.favorites(base) }.getOrNull()
            }
            if (ids != null) {
                database.replaceFavorites(ids)
                _ui.update {
                    it.copy(
                        favoritesCount = ids.size,
                        wordsCount = database.wordCount(),
                        loggedIn = session.isLoggedIn(),
                        currentUsername = session.username(),
                        serverReady = true,
                    )
                }
            }
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun clearError() {
        _ui.update { it.copy(error = null) }
    }

    private suspend fun ensureBase(): String? {
        endpoints.cached()?.baseUrl?.let { base ->
            if (withContext(Dispatchers.IO) { api.isOnline(base) }) return base
        }
        withContext(Dispatchers.IO) { api.detect() }
        val found = endpoints.cached()?.baseUrl
        if (found != null) _ui.update { it.copy(serverReady = true) }
        return found
    }

    private fun validate(username: String, password: String): String? {
        if (!Regex("[A-Za-z0-9_.-]{3,32}").matches(username)) {
            return "Логин: 3–32 символа, латиница, цифры, точка, дефис или подчёркивание."
        }
        if (password.length < 6) {
            return "Пароль должен быть не короче 6 символов."
        }
        return null
    }

    private fun friendlyError(raw: String?): String = when (raw) {
        "username taken" -> "Это имя уже занято. Попробуй другое."
        "bad login" -> "Неверный логин или пароль."
        "username: 3-32 A-Za-z0-9_.-" -> "Логин: 3–32 символа, латиница, цифры, точка, дефис или подчёркивание."
        "password min 6" -> "Пароль должен быть не короче 6 символов."
        "network", null, "" -> "Нет связи с сервером. Проверь интернет и попробуй снова."
        else -> "Не получилось: $raw"
    }
}
