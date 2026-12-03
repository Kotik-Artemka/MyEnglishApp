package com.lito.brief.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lito.brief.core.model.RemoteEndpoint

@Composable
fun SettingsRoute(onSync: () -> Unit, vm: SettingsViewModel = viewModel()) {
    val state by vm.ui.collectAsState()
    SettingsScreen(
        state = state,
        onManual = vm::setManual,
        onDetect = vm::detect,
        onSave = vm::saveManual,
        onReset = vm::resetEndpoint,
        onSync = onSync,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    state: SettingsUiState,
    onManual: (String) -> Unit,
    onDetect: () -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
    onSync: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Настройки", fontWeight = FontWeight.Bold) })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard("Подключение") {
                EndpointLine(state.endpoint)
                if (state.status.isNotBlank()) {
                    Text(
                        state.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = state.manual,
                    onValueChange = onManual,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Адрес сервера") },
                    placeholder = { Text("http://192.168.1.150:8080") },
                    shape = RoundedCornerShape(14.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onDetect, enabled = !state.busy) {
                        if (state.busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Найти сервер")
                    }
                    OutlinedButton(onClick = onSave, enabled = !state.busy) {
                        Text("Сохранить адрес")
                    }
                }
                Text(
                    "Приложение сначала пробует домен, затем домашний IP и Tailscale. " +
                        "Если сервер не отвечает, открываются сохранённые статьи.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onReset) { Text("Сбросить адрес") }
            }

            SectionCard("Статьи офлайн") {
                Text(
                    "После синхронизации список и тексты статей сохраняются в памяти телефона. " +
                        "Словарь на 20 036 слов работает без интернета.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = onSync, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Синхронизировать статьи")
                }
                Text(
                    "Кнопка запускает обновление в фоне. Вернись на вкладку «Новости» и дождись статуса «Синхронизировано».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard("О приложении") {
                Text("BRIEF 2.0", fontWeight = FontWeight.Bold)
                Text(
                    "Нативное Android-приложение: новости, офлайн-чтение, словарь и тренировка слов. " +
                        "Серверная часть не менялась.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun EndpointLine(endpoint: RemoteEndpoint?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Сейчас: ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            endpoint?.let { "${it.name} · ${it.baseUrl}" } ?: "не выбран",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}
