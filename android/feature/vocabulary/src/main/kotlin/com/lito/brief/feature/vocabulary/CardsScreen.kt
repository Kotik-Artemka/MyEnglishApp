package com.lito.brief.feature.vocabulary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Style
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lito.brief.core.ui.BriefCard
import com.lito.brief.core.ui.BriefColors
import com.lito.brief.core.ui.BriefDivider
import com.lito.brief.core.ui.BriefEmpty
import com.lito.brief.core.ui.BriefTag
import com.lito.brief.core.ui.BriefTopBar
import com.lito.brief.core.ui.briefPanel
import kotlinx.coroutines.delay

private const val CARDS_PER_DAY = 10

@Composable
fun CardsRoute(vm: CardsViewModel = viewModel()) {
    val state by vm.ui.collectAsState()

    CardsScreen(
        state = state,
        onAnswer = vm::answer,
        onNext = vm::next,
        onRefresh = vm::refresh,
    )

    ToastOverlay(message = state.message, onConsume = vm::consumeMessage)
}

@Composable
private fun CardsScreen(
    state: CardsUiState,
    onAnswer: (String) -> Unit,
    onNext: () -> Unit,
    onRefresh: () -> Unit,
) {
    val progress = (state.answeredToday.toFloat() / CARDS_PER_DAY).coerceIn(0f, 1f)

    Column(
        Modifier
            .fillMaxSize()
            .background(BriefColors.bg)
            .statusBarsPadding(),
    ) {
        BriefTopBar(
            title = "Карточки",
            subtitle = "верно ${state.correctToday} · ошибки ${state.wrongToday}",
            actions = {
                Icon(
                    Icons.Outlined.Style,
                    contentDescription = null,
                    tint = BriefColors.accent,
                    modifier = Modifier.padding(end = 10.dp),
                )
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                BriefCard(contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${state.answeredToday} / $CARDS_PER_DAY",
                            style = MaterialTheme.typography.labelLarge,
                            color = BriefColors.text,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = BriefColors.muted,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(BriefColors.bg2),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(BriefColors.accent),
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "Карточки слов · выбери перевод",
                        style = MaterialTheme.typography.labelSmall,
                        color = BriefColors.dim,
                    )
                }
            }

            val current = state.current
            if (current == null) {
                item {
                    BriefEmpty(
                        text = when {
                            state.empty -> "Карточек нет. Добавь слова в Словарик или тапни слово в статье."
                            state.finished -> "На сегодня $CARDS_PER_DAY карточек сделано. Неправильные слова попадутся чаще завтра."
                            else -> "На сегодня всё. Возвращайся завтра."
                        },
                        actionLabel = "Обновить",
                        onAction = onRefresh,
                    )
                }
            } else {
                item {
                    BriefCard(contentPadding = PaddingValues(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BriefTag(
                                current.word.category?.takeIf { it.isNotBlank() } ?: "слово",
                            )
                            current.word.pos?.let {
                                Spacer(Modifier.padding(horizontal = 3.dp))
                                BriefTag(it)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "L${current.level}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BriefColors.accent,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            current.word.word,
                            fontSize = 34.sp,
                            lineHeight = 39.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.6).sp,
                            color = BriefColors.text,
                        )
                        current.word.transcription?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = BriefColors.dim,
                            )
                        }
                        current.word.sentence?.takeIf { it.isNotBlank() }?.let { sentence ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "В КОНТЕКСТЕ",
                                style = MaterialTheme.typography.labelSmall,
                                color = BriefColors.dim,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                sentence,
                                style = MaterialTheme.typography.bodyMedium,
                                color = BriefColors.muted,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        state.choices.forEachIndexed { index, choice ->
                            ChoiceRow(
                                number = index + 1,
                                text = choice,
                                picked = state.picked == choice,
                                correct = choice.trim().equals(state.correct.trim(), ignoreCase = true),
                                answered = state.picked != null,
                                onClick = { onAnswer(choice) },
                            )
                            Spacer(Modifier.height(7.dp))
                        }
                    }
                }

                if (state.picked != null) {
                    item {
                        val ok = state.wasCorrect == true
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .briefPanel()
                                .border(
                                    1.dp,
                                    if (ok) BriefColors.ok.copy(alpha = 0.5f) else BriefColors.danger.copy(alpha = 0.5f),
                                    RoundedCornerShape(3.dp),
                                )
                                .padding(14.dp),
                        ) {
                            Text(
                                if (ok) "Правильно" else "Неправильно",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (ok) BriefColors.ok else BriefColors.danger,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (ok) {
                                    state.correct
                                } else {
                                    "Правильный ответ: ${state.correct}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = BriefColors.text,
                            )
                            val alts = current.word.alternatives.filter {
                                !it.equals(state.correct, ignoreCase = true)
                            }.take(5)
                            if (alts.isNotEmpty()) {
                                Spacer(Modifier.height(9.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    alts.forEach { BriefTag(it) }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(BriefColors.accentSoft)
                                    .border(1.dp, BriefColors.accentStrong, RoundedCornerShape(3.dp))
                                    .clickable(onClick = onNext)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    if (state.answeredToday >= CARDS_PER_DAY) "Завершить" else "Дальше",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BriefColors.text,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    number: Int,
    text: String,
    picked: Boolean,
    correct: Boolean,
    answered: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(3.dp)
    val background = when {
        answered && correct -> BriefColors.ok.copy(alpha = 0.16f)
        answered && picked -> BriefColors.danger.copy(alpha = 0.16f)
        else -> BriefColors.surface2
    }
    val border = when {
        answered && correct -> BriefColors.ok.copy(alpha = 0.65f)
        answered && picked -> BriefColors.danger.copy(alpha = 0.65f)
        else -> BriefColors.line2
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background, shape)
            .border(1.dp, border, shape)
            .clickable(enabled = !answered, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$number.",
            style = MaterialTheme.typography.labelLarge,
            color = BriefColors.dim,
        )
        Spacer(Modifier.padding(horizontal = 4.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (answered && (correct || picked)) BriefColors.text else BriefColors.text,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ToastOverlay(message: String?, onConsume: () -> Unit) {
    if (message == null) return
    LaunchedEffect(message) {
        delay(2200)
        onConsume()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Text(
            message,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 84.dp)
                .briefPanel()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge,
            color = BriefColors.text,
        )
    }
}
