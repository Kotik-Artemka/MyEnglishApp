package com.lito.brief

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lito.brief.feature.articles.ArticlesRoute
import com.lito.brief.feature.articles.ArticlesViewModel
import com.lito.brief.feature.settings.SettingsRoute
import com.lito.brief.feature.vocabulary.VocabularyRoute
import com.lito.brief.ui.theme.BriefTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BriefTheme {
                BriefApp()
            }
        }
    }
}

private data class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("Новости", Icons.Default.Home),
    Tab("Словарь", Icons.AutoMirrored.Filled.List),
    Tab("Настройки", Icons.Default.Settings),
)

@Composable
private fun BriefApp() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val articlesVm: ArticlesViewModel = viewModel()
    val articlesState by articlesVm.ui.collectAsState()
    val articleOpen = selected == 0 && articlesState.selectedId != null

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!articleOpen) {
                NavigationBar {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selected == index,
                            onClick = { selected = index },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (selected) {
                0 -> ArticlesRoute(vm = articlesVm)
                1 -> VocabularyRoute()
                else -> SettingsRoute(onSync = articlesVm::sync)
            }
        }
    }
}
