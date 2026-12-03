package com.lito.brief.feature.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lito.brief.core.model.RemoteEndpoint
import com.lito.brief.core.network.BriefApi
import com.lito.brief.core.network.EndpointDiscovery
import com.lito.brief.core.network.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val endpoint: RemoteEndpoint? = null,
    val manual: String = "",
    val status: String = "",
    val busy: Boolean = false,
)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val endpoints = EndpointDiscovery(app)
    private val session = SessionStore(app)
    private val api = BriefApi(endpoints, session)

    private val _ui = MutableStateFlow(
        SettingsUiState(
            endpoint = endpoints.cached(),
            manual = endpoints.cached()?.baseUrl.orEmpty(),
        ),
    )
    val ui: StateFlow<SettingsUiState> = _ui

    fun setManual(value: String) {
        _ui.update { it.copy(manual = value) }
    }

    fun detect() {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, status = "Ищу сервер…") }
            val found = api.detect { message -> _ui.update { it.copy(status = "Проверяю: $message…") } }
            _ui.update {
                it.copy(
                    endpoint = found ?: it.endpoint,
                    manual = found?.baseUrl ?: it.manual,
                    busy = false,
                    status = if (found == null) {
                        "Сервер не найден. Статьи доступны офлайн."
                    } else {
                        "Подключено: ${found.name}"
                    },
                )
            }
        }
    }

    fun saveManual() {
        val raw = _ui.value.manual.trim().trimEnd('/')
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
            _ui.update {
                it.copy(status = "Адрес должен начинаться с http:// или https://")
            }
            return
        }
        endpoints.saveManual(raw)
        val saved = endpoints.cached()
        _ui.update {
            it.copy(
                endpoint = saved,
                manual = raw,
                busy = true,
                status = "Проверяю адрес…",
            )
        }
        viewModelScope.launch {
            val ok = api.isOnline(raw)
            _ui.update {
                it.copy(
                    busy = false,
                    status = if (ok) {
                        "Сервер отвечает. Адрес сохранён."
                    } else {
                        "Адрес сохранён, но сервер не ответил. Проверь Wi-Fi/VPN."
                    },
                )
            }
        }
    }

    fun resetEndpoint() {
        endpoints.clear()
        _ui.update {
            it.copy(
                endpoint = null,
                manual = "",
                status = "Адрес сброшен. При следующем запуске поиск начнётся заново.",
            )
        }
    }
}
