package com.lito.brief.feature.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lito.brief.core.model.RemoteEndpoint
import com.lito.brief.core.model.UpdateInfo
import com.lito.brief.core.network.BriefApi
import com.lito.brief.core.network.EndpointDiscovery
import com.lito.brief.core.network.SessionStore
import com.lito.brief.core.update.UpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UpdateUiState(
    val currentVersionCode: Int = 0,
    val currentVersionName: String = "",
    val checking: Boolean = false,
    val info: UpdateInfo? = null,
    val available: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloaded: Boolean = false,
    val downloadedPath: String? = null,
    val prompt: Boolean = false,
    val status: String = "",
    val error: Boolean = false,
)

data class SettingsUiState(
    val endpoint: RemoteEndpoint? = null,
    val manual: String = "",
    val status: String = "",
    val busy: Boolean = false,
    val update: UpdateUiState = UpdateUiState(),
)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val endpoints = EndpointDiscovery(app)
    private val session = SessionStore(app)
    private val api = BriefApi(endpoints, session)
    private val updates = UpdateManager(app)
    private val installed = updates.installedVersion()
    private val prefs = app.getSharedPreferences("brief-updates", 0)

    private val _ui = MutableStateFlow(
        SettingsUiState(
            endpoint = endpoints.cached(),
            manual = endpoints.cached()?.baseUrl.orEmpty(),
            update = UpdateUiState(
                currentVersionCode = installed.versionCode,
                currentVersionName = installed.versionName,
            ),
        ),
    )
    val ui: StateFlow<SettingsUiState> = _ui

    init {
        checkForUpdates(silent = true)
    }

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

    fun checkForUpdates(
        force: Boolean = false,
        silent: Boolean = false,
        allowPrompt: Boolean = true,
    ) {
        val update = _ui.value.update
        if (update.checking || update.downloading) return
        if (!force && update.info != null) return
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    update = it.update.copy(
                        checking = true,
                        error = false,
                        status = if (silent) it.update.status else "Проверяю обновления…",
                    ),
                )
            }
            try {
                val base = resolveBase() ?: error("Сервер недоступен")
                val info = api.updateInfo(base)
                val current = _ui.value.update.currentVersionCode
                val available = info.versionCode > current
                val prompt = allowPrompt && available && info.versionCode > skippedVersion()
                _ui.update {
                    it.copy(
                        update = it.update.copy(
                            checking = false,
                            info = info,
                            available = available,
                            prompt = prompt,
                            error = false,
                            status = if (available) {
                                "Доступна версия ${info.versionName}"
                            } else {
                                "Установлена последняя версия"
                            },
                        ),
                    )
                }
            } catch (_: Exception) {
                _ui.update {
                    it.copy(
                        update = it.update.copy(
                            checking = false,
                            status = if (silent) it.update.status else "Не удалось проверить обновления",
                            error = !silent,
                        ),
                    )
                }
            }
        }
    }

    fun showPrompt() {
        if (_ui.value.update.available) {
            _ui.update { it.copy(update = it.update.copy(prompt = true)) }
        }
    }

    fun dismissPrompt() {
        _ui.value.update.info?.let { info ->
            prefs.edit().putInt("skipped_version_code", info.versionCode).apply()
        }
        _ui.update { it.copy(update = it.update.copy(prompt = false)) }
    }

    fun startUpdate() {
        if (_ui.value.update.downloading) return
        downloadUpdate(autoInstall = true)
    }

    fun downloadUpdate(autoInstall: Boolean = false) {
        val update = _ui.value.update
        val info = update.info ?: return
        if (update.downloading) return
        if (!updates.canInstallPackages()) {
            requestInstallPermission()
            return
        }
        val existing = updates.downloadedFile(info)
        if (existing != null) {
            _ui.update {
                it.copy(update = it.update.copy(downloaded = true, downloadedPath = existing.absolutePath))
            }
            installFile(existing)
            return
        }
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    update = it.update.copy(
                        downloading = true,
                        progress = 0f,
                        error = false,
                        status = "Скачиваю ${info.versionName}…",
                    ),
                )
            }
            try {
                val file = updates.download(info) { done, total ->
                    val fraction = if (total > 0) {
                        (done.toFloat() / total).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    _ui.update { it.copy(update = it.update.copy(progress = fraction)) }
                }
                _ui.update {
                    it.copy(
                        update = it.update.copy(
                            downloading = false,
                            progress = 1f,
                            downloaded = true,
                            downloadedPath = file.absolutePath,
                            error = false,
                            status = "Загрузка завершена",
                        ),
                    )
                }
                if (autoInstall) installFile(file)
            } catch (error: Exception) {
                _ui.update {
                    it.copy(
                        update = it.update.copy(
                            downloading = false,
                            progress = 0f,
                            error = true,
                            status = "Ошибка загрузки: ${error.message ?: "сеть"}",
                        ),
                    )
                }
            }
        }
    }

    fun installUpdate() {
        val update = _ui.value.update
        val info = update.info ?: return
        val file = update.downloadedPath?.let(::File) ?: updates.downloadedFile(info)
        if (file == null || !file.exists()) {
            _ui.update {
                it.copy(
                    update = it.update.copy(
                        downloaded = false,
                        downloadedPath = null,
                        error = true,
                        status = "Файл обновления не найден. Скачай заново.",
                    ),
                )
            }
            return
        }
        installFile(file)
    }

    private fun requestInstallPermission() {
        _ui.update {
            it.copy(
                update = it.update.copy(
                    error = true,
                    status = "Разреши установку приложений из BRIEF",
                ),
            )
        }
        runCatching {
            getApplication<Application>().startActivity(updates.installPermissionIntent())
        }
    }

    private fun installFile(file: File) {
        if (!updates.canInstallPackages()) {
            requestInstallPermission()
            return
        }
        runCatching { updates.install(file) }
            .onSuccess {
                _ui.update {
                    it.copy(
                        update = it.update.copy(
                            prompt = false,
                            error = false,
                            status = "Открыто окно установки. Подтверди обновление.",
                        ),
                    )
                }
            }
            .onFailure {
                _ui.update {
                    it.copy(
                        update = it.update.copy(
                            error = true,
                            status = "Не удалось открыть установщик",
                        ),
                    )
                }
            }
    }

    private suspend fun resolveBase(): String? {
        val cached = _ui.value.endpoint
        if (cached != null && api.isOnline(cached.baseUrl)) return cached.baseUrl
        val found = api.detect()
        if (found != null) {
            _ui.update { it.copy(endpoint = found, manual = found.baseUrl) }
            return found.baseUrl
        }
        return null
    }

    private fun skippedVersion(): Int = prefs.getInt("skipped_version_code", 0)
}
