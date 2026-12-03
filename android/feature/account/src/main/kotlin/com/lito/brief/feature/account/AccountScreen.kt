package com.lito.brief.feature.account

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lito.brief.core.ui.BriefButton
import com.lito.brief.core.ui.BriefCard
import com.lito.brief.core.ui.BriefColors
import com.lito.brief.core.ui.BriefDivider
import com.lito.brief.core.ui.BriefIconButton
import com.lito.brief.core.ui.BriefPivotTabs
import com.lito.brief.core.ui.BriefTextField
import com.lito.brief.core.ui.BriefTopBar
import com.lito.brief.core.ui.briefPanel
import androidx.compose.foundation.text.KeyboardOptions

@Composable
fun AccountRoute(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onAccountChanged: () -> Unit,
    vm: AccountViewModel = viewModel(),
) {
    val state by vm.ui.collectAsState()
    LaunchedEffect(state.loggedIn) { onAccountChanged() }
    AccountScreen(
        state = state,
        onBack = onBack,
        onMode = vm::setMode,
        onUsername = vm::setUsername,
        onPassword = vm::setPassword,
        onTogglePassword = vm::togglePasswordVisible,
        onSubmit = vm::submit,
        onLogout = vm::logout,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
private fun AccountScreen(
    state: AccountUiState,
    onBack: () -> Unit,
    onMode: (AccountMode) -> Unit,
    onUsername: (String) -> Unit,
    onPassword: (String) -> Unit,
    onTogglePassword: () -> Unit,
    onSubmit: () -> Unit,
    onLogout: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(BriefColors.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BriefTopBar(
            title = "Аккаунт",
            subtitle = if (state.serverReady) "Сервер найден" else "Сервер не выбран",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.loggedIn) {
                LoggedInCard(
                    state = state,
                    onLogout = onLogout,
                    onOpenSettings = onOpenSettings,
                )
            } else {
                AuthCard(
                    state = state,
                    onMode = onMode,
                    onUsername = onUsername,
                    onPassword = onPassword,
                    onTogglePassword = onTogglePassword,
                    onSubmit = onSubmit,
                    onOpenSettings = onOpenSettings,
                )
            }
            state.message?.let {
                Text(
                    it,
                    modifier = Modifier
                        .fillMaxWidth()
                        .briefPanel()
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.accent,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AuthCard(
    state: AccountUiState,
    onMode: (AccountMode) -> Unit,
    onUsername: (String) -> Unit,
    onPassword: (String) -> Unit,
    onTogglePassword: () -> Unit,
    onSubmit: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BriefCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(BriefColors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Person,
                    contentDescription = null,
                    tint = BriefColors.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    "Аккаунт BRIEF",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Избранное, синхронизация, свои настройки",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = BriefColors.muted,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        BriefPivotTabs(
            tabs = listOf("login" to "Войти", "register" to "Создать аккаунт"),
            selected = if (state.mode == AccountMode.LOGIN) "login" else "register",
            onSelect = { key -> onMode(if (key == "login") AccountMode.LOGIN else AccountMode.REGISTER) },
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "Логин",
            style = MaterialTheme.typography.labelSmall,
            color = BriefColors.muted,
        )
        Spacer(Modifier.height(5.dp))
        BriefTextField(
            value = state.username,
            onValueChange = onUsername,
            placeholder = "например, artem",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Пароль",
            style = MaterialTheme.typography.labelSmall,
            color = BriefColors.muted,
        )
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BriefTextField(
                value = state.password,
                onValueChange = onPassword,
                placeholder = "минимум 6 символов",
                modifier = Modifier.weight(1f),
                visualTransformation = if (state.passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Spacer(Modifier.width(6.dp))
            BriefIconButton(
                icon = if (state.passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = if (state.passwordVisible) "Скрыть пароль" else "Показать пароль",
                onClick = onTogglePassword,
                active = state.passwordVisible,
            )
        }
        state.error?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                it,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .background(BriefColors.danger.copy(alpha = 0.12f))
                    .padding(10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = BriefColors.danger,
            )
        }
        Spacer(Modifier.height(14.dp))
        BriefButton(
            text = when {
                state.busy -> "Подключаюсь…"
                state.mode == AccountMode.LOGIN -> "Войти"
                else -> "Создать аккаунт"
            },
            onClick = onSubmit,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.busy,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Логин: 3–32 символа, латиница, цифры, точка, дефис или подчёркивание. Пароль хэшируется на сервере и нигде не выводится.",
            style = MaterialTheme.typography.bodySmall,
            color = BriefColors.dim,
        )
        Spacer(Modifier.height(12.dp))
        BriefDivider()
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Нет доступа к серверу?",
                style = MaterialTheme.typography.bodySmall,
                color = BriefColors.muted,
                modifier = Modifier.weight(1f),
            )
            BriefButton(
                text = "Настройки",
                onClick = onOpenSettings,
                icon = Icons.Outlined.Settings,
                accent = false,
            )
        }
    }
}

@Composable
private fun LoggedInCard(
    state: AccountUiState,
    onLogout: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BriefCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(BriefColors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    state.currentUsername?.take(1)?.uppercase() ?: "B",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = BriefColors.accent,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    state.currentUsername.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Вы вошли в аккаунт",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = BriefColors.muted,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Избранное синхронизируется на сервере и доступно на других устройствах.",
            style = MaterialTheme.typography.bodySmall,
            color = BriefColors.muted,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("Избранное", state.favoritesCount.toString(), Modifier.weight(1f))
            StatBox("Слова", state.wordsCount.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        BriefButton(
            text = "Настройки сервера",
            onClick = onOpenSettings,
            icon = Icons.Outlined.Settings,
            modifier = Modifier.fillMaxWidth(),
            accent = false,
        )
        Spacer(Modifier.height(8.dp))
        BriefButton(
            text = if (state.busy) "Выхожу…" else "Выйти",
            onClick = onLogout,
            icon = Icons.AutoMirrored.Outlined.Logout,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.busy,
            accent = false,
        )
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .briefPanel()
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = BriefColors.text,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Normal,
            color = BriefColors.muted,
        )
    }
}
