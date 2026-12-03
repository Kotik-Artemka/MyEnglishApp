package com.lito.brief

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lito.brief.core.ui.BriefColors
import com.lito.brief.core.ui.BriefDivider
import com.lito.brief.core.ui.BriefTheme
import com.lito.brief.feature.account.AccountRoute
import com.lito.brief.feature.articles.ArticlesRoute
import com.lito.brief.feature.articles.ArticlesViewModel
import com.lito.brief.feature.settings.SettingsRoute
import com.lito.brief.feature.settings.UpdateUiState
import com.lito.brief.feature.settings.SettingsViewModel
import com.lito.brief.feature.vocabulary.CardsRoute
import com.lito.brief.feature.vocabulary.VocabularyRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            BriefTheme {
                BriefApp()
            }
        }
    }
}

private enum class RootTab(val label: String, val icon: ImageVector) {
    FEED("Статьи", Icons.Outlined.Article),
    CARDS("Карточки", Icons.Outlined.Style),
    VOCAB("Словарь", Icons.Outlined.MenuBook),
}

private enum class Overlay { ACCOUNT, SETTINGS }

@Composable
private fun BriefApp() {
    var tab by rememberSaveable { mutableStateOf(RootTab.FEED) }
    var overlay by rememberSaveable { mutableStateOf<Overlay?>(null) }
    var settingsFromAccount by rememberSaveable { mutableStateOf(true) }

    val articlesVm: ArticlesViewModel = viewModel()
    val settingsVm: SettingsViewModel = viewModel()
    val articlesState by articlesVm.ui.collectAsState()
    val settingsState by settingsVm.ui.collectAsState()
    val articleOpen = tab == RootTab.FEED && articlesState.selectedId != null
    val chromeVisible = overlay == null && !articleOpen

    BackHandler(enabled = overlay != null) { overlay = null }

    LaunchedEffect(tab, overlay) {
        if (tab == RootTab.FEED && overlay == null) articlesVm.reload()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = BriefColors.bg,
        bottomBar = {
            if (chromeVisible) {
                Column {
                    if (settingsState.update.available && !settingsState.update.downloading) {
                        UpdateBar(
                            version = settingsState.update.info?.versionName.orEmpty(),
                            onClick = settingsVm::showPrompt,
                        )
                    }
                    BriefBottomBar(selected = tab, onSelect = { tab = it })
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (overlay) {
                Overlay.ACCOUNT -> AccountRoute(
                    onBack = { overlay = null },
                    onOpenSettings = {
                        settingsFromAccount = true
                        overlay = Overlay.SETTINGS
                    },
                    onAccountChanged = { articlesVm.refreshFavorites() },
                )

                Overlay.SETTINGS -> SettingsRoute(
                    onBack = { overlay = if (settingsFromAccount) Overlay.ACCOUNT else null },
                    onSync = articlesVm::sync,
                    vm = settingsVm,
                )

                null -> when (tab) {
                    RootTab.FEED -> ArticlesRoute(
                        vm = articlesVm,
                        onOpenAccount = { overlay = Overlay.ACCOUNT },
                        onOpenVocabulary = { tab = RootTab.VOCAB },
                    )

                    RootTab.CARDS -> CardsRoute()

                    RootTab.VOCAB -> VocabularyRoute()
                }
            }
        }
    }

    if (settingsState.update.prompt && settingsState.update.available) {
        UpdateDialog(
            state = settingsState.update,
            onDismiss = settingsVm::dismissPrompt,
            onUpdate = settingsVm::startUpdate,
            onInstall = settingsVm::installUpdate,
        )
    }
}

@Composable
private fun UpdateBar(version: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        BriefDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BriefColors.accentSoft)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.SystemUpdate,
                contentDescription = null,
                tint = BriefColors.accent,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (version.isBlank()) "Доступно обновление" else "Доступно обновление $version",
                fontSize = 12.sp,
                color = BriefColors.text,
                modifier = Modifier.weight(1f),
            )
            Text(
                "Открыть",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = BriefColors.accent,
            )
        }
    }
}

@Composable
private fun UpdateDialog(
    state: UpdateUiState,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
    onInstall: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!state.downloading) onDismiss() },
        dismissButton = if (state.downloading) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text("Позже")
                }
            }
        },
        confirmButton = {
            if (state.downloading) {
                TextButton(onClick = {}, enabled = false) {
                    Text("Скачиваю…")
                }
            } else if (state.downloaded) {
                TextButton(onClick = onInstall) {
                    Text("Установить")
                }
            } else {
                TextButton(onClick = onUpdate) {
                    Text("Обновить")
                }
            }
        },
        title = {
            val versionName = state.info?.versionName
            Text(
                if (versionName.isNullOrBlank()) "Обновление" else "Обновление $versionName",
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.info?.let { info ->
                    Text(
                        "Версия ${info.versionName} · ${formatSize(info.size)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (info.changelog.isNotBlank()) {
                        Text(
                            "Что нового: ${info.changelog}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BriefColors.muted,
                        )
                    }
                }
                if (state.downloading) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = BriefColors.accent,
                        trackColor = BriefColors.surface2,
                    )
                    Text(
                        "Скачано ${(state.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = BriefColors.muted,
                    )
                }
                if (state.status.isNotBlank()) {
                    Text(
                        state.status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.error) BriefColors.danger else BriefColors.muted,
                    )
                }
            }
        },
    )
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "размер неизвестен"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 0.1) {
        String.format(java.util.Locale.US, "%.1f МБ", mb)
    } else {
        "${(bytes / 1024).coerceAtLeast(1)} КБ"
    }
}

@Composable
private fun BriefBottomBar(selected: RootTab, onSelect: (RootTab) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(BriefColors.bg),
    ) {
        BriefDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(58.dp),
        ) {
            RootTab.entries.forEach { item ->
                val active = item == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelect(item) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                if (active) BriefColors.accent else androidx.compose.ui.graphics.Color.Transparent,
                            ),
                    )
                    Spacer(Modifier.height(6.dp))
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = if (active) BriefColors.accent else BriefColors.dim,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.label,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) BriefColors.text else BriefColors.muted,
                    )
                }
            }
        }
    }
}
