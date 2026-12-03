package com.lito.brief.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lito.brief.core.model.RemoteEndpoint
import com.lito.brief.core.ui.BriefButton
import com.lito.brief.core.ui.BriefCard
import com.lito.brief.core.ui.BriefColors
import com.lito.brief.core.ui.BriefDivider
import com.lito.brief.core.ui.BriefTextField
import com.lito.brief.core.ui.BriefTopBar

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onSync: () -> Unit,
    vm: SettingsViewModel = viewModel(),
) {
    val state by vm.ui.collectAsState()
    SettingsScreen(
        state = state,
        onBack = onBack,
        onManual = vm::setManual,
        onDetect = vm::detect,
        onSave = vm::saveManual,
        onReset = vm::resetEndpoint,
        onSync = onSync,
    )
}

@Composable
private fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onManual: (String) -> Unit,
    onDetect: () -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
    onSync: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(BriefColors.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BriefTopBar(
            title = "Настройки",
            subtitle = "Сервер и офлайн",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("ПОДКЛЮЧЕНИЕ") {
                EndpointLine(state.endpoint)
                if (state.status.isNotBlank()) {
                    Text(
                        state.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.status.contains("не найден") || state.status.contains("не ответил")) {
                            BriefColors.danger
                        } else {
                            BriefColors.muted
                        },
                    )
                }
                Spacer(Modifier.height(2.dp))
                BriefTextField(
                    value = state.manual,
                    onValueChange = onManual,
                    placeholder = "http://192.168.1.150:8080",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BriefButton(
                        text = if (state.busy) "Ищу…" else "Найти сервер",
                        onClick = onDetect,
                        icon = Icons.Outlined.Search,
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f),
                    )
                    BriefButton(
                        text = "Сохранить адрес",
                        onClick = onSave,
                        enabled = !state.busy,
                        accent = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    "Приложение сначала пробует домен, затем домашний IP и Tailscale. " +
                        "Если сервер не отвечает, открываются сохранённые статьи.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.dim,
                )
                BriefButton(
                    text = "Сбросить адрес",
                    onClick = onReset,
                    accent = false,
                )
            }

            Section("СТАТЬИ ОФЛАЙН") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = BriefColors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Список и тексты статей сохраняются в памяти телефона.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BriefColors.text,
                    )
                }
                Text(
                    "Словарь на 20 036 слов и переведённые слова работают без интернета.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.muted,
                )
                BriefButton(
                    text = "Синхронизировать статьи",
                    onClick = onSync,
                    icon = Icons.Outlined.Refresh,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Обновление идёт в фоне: лента не блокируется и продолжает показывать кэш.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.dim,
                )
            }

            Section("О ПРИЛОЖЕНИИ") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = BriefColors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "BRIEF 2.1",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    "Нативное Android-приложение: новости на английском, офлайн-чтение, " +
                        "словарь, перевод и карточки слов. Серверная часть не менялась.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.muted,
                )
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    BriefCard(contentPadding = PaddingValues(14.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            color = BriefColors.dim,
        )
        Spacer(Modifier.height(8.dp))
        BriefDivider()
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            content()
        }
    }
}

@Composable
private fun EndpointLine(endpoint: RemoteEndpoint?) {
    Column {
        Text(
            "СЕЙЧАС",
            style = MaterialTheme.typography.labelSmall,
            color = BriefColors.dim,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            endpoint?.name ?: "не выбран",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            endpoint?.baseUrl ?: "поиск выполнится при первом запросе",
            style = MaterialTheme.typography.bodySmall,
            color = BriefColors.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
