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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lito.brief.core.ui.BriefBadge
import com.lito.brief.core.ui.BriefButton
import com.lito.brief.core.ui.BriefCard
import com.lito.brief.core.ui.BriefColors
import com.lito.brief.core.ui.BriefDivider
import com.lito.brief.core.ui.BriefEmpty
import com.lito.brief.core.ui.BriefIconButton
import com.lito.brief.core.ui.BriefPivotTabs
import com.lito.brief.core.ui.BriefTag
import com.lito.brief.core.ui.BriefTextField
import com.lito.brief.core.ui.BriefTopBar
import com.lito.brief.core.ui.briefPanel
import kotlinx.coroutines.delay

private val POS_FILTERS = listOf(
    "all" to "Все",
    "noun" to "Сущ.",
    "verb" to "Глаг.",
    "adj" to "Прил.",
    "adv" to "Нареч.",
    "pron" to "Мест.",
    "num" to "Числ.",
    "prep" to "Предл.",
    "conj" to "Союз",
    "part" to "Част.",
    "interj" to "Межд.",
    "article" to "Артикль",
    "other" to "Другое",
    "manual" to "Свои",
)

private val POS_GROUPS = listOf(
    "noun" to "Существительные",
    "verb" to "Глаголы",
    "adj" to "Прилагательные",
    "adv" to "Наречия",
    "pron" to "Местоимения",
    "num" to "Числительные",
    "prep" to "Предлоги",
    "conj" to "Союзы",
    "part" to "Частицы",
    "interj" to "Междометия",
    "article" to "Артикли",
)

private data class VocabGroup(val label: String, val items: List<WordWithLevel>)

@Composable
fun VocabularyRoute(vm: VocabularyViewModel = viewModel()) {
    val state by vm.ui.collectAsState()

    VocabularyScreen(
        state = state,
        onQuery = vm::setQuery,
        onFilter = vm::setFilter,
        onAdd = vm::addManual,
        onOpenWord = vm::openWord,
    )

    state.selected?.let { selected ->
        WordDetailSheet(
            item = selected,
            onDismiss = vm::dismissWord,
            onKnow = {
                vm.knowWord(it)
                vm.dismissWord()
            },
            onRemove = {
                vm.remove(it)
            },
        )
    }

    ToastOverlay(message = state.message, onConsume = vm::consumeMessage)
}

@Composable
private fun VocabularyScreen(
    state: VocabularyUiState,
    onQuery: (String) -> Unit,
    onFilter: (String) -> Unit,
    onAdd: (String, String, String) -> Unit,
    onOpenWord: (WordWithLevel) -> Unit,
) {
    val stats = state.stats
    val progress = (stats.progress / 100f).coerceIn(0f, 1f)

    val groups = remember(state.words, state.filter, state.query) {
        if (state.filter == "all" && state.query.isBlank()) {
            val own = state.words.filter { it.word.manual }
            val rest = state.words.filter { !it.word.manual }
            buildList {
                if (own.isNotEmpty()) add(VocabGroup("Свои слова", own))
                POS_GROUPS.forEach { (key, label) ->
                    val rows = rest.filter {
                        VocabularyViewModel.posGroup(it.word.pos) == key
                    }
                    if (rows.isNotEmpty()) add(VocabGroup(label, rows))
                }
                val other = rest.filter {
                    VocabularyViewModel.posGroup(it.word.pos) == "other"
                }
                if (other.isNotEmpty()) add(VocabGroup("Другое", other))
            }
        } else {
            listOf(VocabGroup("", state.words))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BriefColors.bg)
            .statusBarsPadding(),
    ) {
        BriefTopBar(
            title = "Словарик",
            subtitle = "L${stats.level} · ${stats.entries.size} слов · к повторению ${state.dueCount}",
            actions = {
                BriefIconButton(
                    icon = Icons.Outlined.MenuBook,
                    contentDescription = "Словарь",
                    onClick = {},
                    active = true,
                )
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                HeroCard(
                    level = stats.level,
                    points = stats.points,
                    progress = progress,
                    total = stats.entries.size,
                    today = stats.today,
                    due = state.dueCount,
                )
            }
            item { Distribution(stats.byLevel) }
            item {
                AddWordCard(error = state.manualError, onAdd = onAdd)
            }
            item {
                BriefTextField(
                    value = state.query,
                    onValueChange = onQuery,
                    placeholder = "Поиск по слову, переводу, категории…",
                )
            }
            item {
                BriefPivotTabs(
                    tabs = POS_FILTERS,
                    selected = state.filter,
                    onSelect = onFilter,
                )
            }

            if (state.words.isEmpty()) {
                item {
                    BriefEmpty(
                        text = if (state.filter == "manual") {
                            "Пока нет своих слов. Добавь слово выше."
                        } else {
                            "Ничего не найдено."
                        },
                    )
                }
            } else {
                groups.forEach { group ->
                    if (group.label.isNotEmpty()) {
                        item(key = "head:${group.label}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 2.dp, top = 6.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    group.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BriefColors.dim,
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    group.items.size.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BriefColors.dim,
                                )
                            }
                        }
                    }
                    items(group.items.size, key = { index -> group.items[index].word.key }) { index ->
                        val item = group.items[index]
                        WordRow(item = item, onClick = { onOpenWord(item) })
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    level: Int,
    points: Int,
    progress: Float,
    total: Int,
    today: Int,
    due: Int,
) {
    BriefCard(contentPadding = PaddingValues(16.dp)) {
        Text(
            "ПОРТФЕЛЬ СЛОВ",
            style = MaterialTheme.typography.labelSmall,
            color = BriefColors.dim,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                level.toString(),
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Black,
                color = BriefColors.accent,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                "уровень",
                modifier = Modifier.padding(bottom = 7.dp),
                style = MaterialTheme.typography.labelLarge,
                color = BriefColors.muted,
            )
        }
        Spacer(Modifier.height(10.dp))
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
            "$points очков · до следующего ${100 - (points % 100)}%",
            style = MaterialTheme.typography.bodySmall,
            color = BriefColors.muted,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell("слов", total.toString(), Modifier.weight(1f))
            StatCell("сегодня", today.toString(), Modifier.weight(1f))
            StatCell("к повторению", due.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(BriefColors.bg2)
            .border(1.dp, BriefColors.line, RoundedCornerShape(3.dp))
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = BriefColors.text,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Normal,
            color = BriefColors.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun Distribution(byLevel: Map<Int, Int>) {
    val max = (1..6).maxOfOrNull { byLevel[it] ?: 0 }?.coerceAtLeast(1) ?: 1
    BriefCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            (1..6).forEach { level ->
                val count = byLevel[level] ?: 0
                val fraction = count.toFloat() / max
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = BriefColors.dim,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .width(26.dp)
                            .height(46.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height((4 + 42 * fraction).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (level >= 5) BriefColors.accent else BriefColors.line2,
                                ),
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "L$level",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = BriefColors.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddWordCard(error: String?, onAdd: (String, String, String) -> Unit) {
    var word by rememberSaveable { mutableStateOf("") }
    var translation by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }

    BriefCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = null,
                tint = BriefColors.accent,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                "ДОБАВИТЬ СВОЁ СЛОВО",
                style = MaterialTheme.typography.labelSmall,
                color = BriefColors.dim,
            )
        }
        Spacer(Modifier.height(10.dp))
        BriefTextField(
            value = word,
            onValueChange = { word = it },
            placeholder = "Слово…",
        )
        Spacer(Modifier.height(7.dp))
        BriefTextField(
            value = translation,
            onValueChange = { translation = it },
            placeholder = "перевод (можно оставить пустым)",
        )
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BriefTextField(
                value = category,
                onValueChange = { category = it },
                placeholder = "своя категория (необяз.)",
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(7.dp))
            BriefButton(
                text = "Добавить",
                onClick = {
                    if (word.isNotBlank()) {
                        onAdd(word.trim(), translation.trim(), category.trim())
                        word = ""
                        translation = ""
                        category = ""
                    }
                },
            )
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = BriefColors.danger,
            )
        }
    }
}

@Composable
private fun WordRow(item: WordWithLevel, onClick: () -> Unit) {
    val word = item.word
    val topic = word.category.orEmpty()
    BriefCard(onClick = onClick) {
        Row(
            modifier = Modifier.padding(start = 13.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        word.word,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (word.manual) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "своё",
                            modifier = Modifier
                                .clip(RoundedCornerShape(2.dp))
                                .background(BriefColors.accentSoft)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = BriefColors.accent,
                        )
                    }
                    word.transcription?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = BriefColors.dim,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    word.translation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = BriefColors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    BriefTag(POS_LABEL[VocabularyViewModel.posGroup(word.pos)] ?: "слово")
                    if (topic.isNotBlank()) BriefTag(topic)
                    BriefBadge("L${item.level}")
                }
            }
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = BriefColors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordDetailSheet(
    item: WordWithLevel,
    onDismiss: () -> Unit,
    onKnow: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val word = item.word
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BriefColors.surface,
        contentColor = BriefColors.text,
        scrimColor = Color(0xAA030406),
        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 10.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(BriefColors.line2),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        word.word,
                        fontSize = 27.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                    )
                    word.transcription?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = BriefColors.dim,
                        )
                    }
                }
                BriefIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 34,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                word.translation,
                fontSize = 20.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
                color = BriefColors.accent,
            )
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                word.pos?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Normal,
                        color = BriefColors.dim,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                BriefBadge("уровень ${item.level}")
                Spacer(Modifier.width(8.dp))
                Text(
                    "встречалось ${word.encounters} раз",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = BriefColors.dim,
                )
            }
            if (word.alternatives.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "ДРУГИЕ ЗНАЧЕНИЯ",
                    style = MaterialTheme.typography.labelSmall,
                    color = BriefColors.dim,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    word.alternatives.take(4).forEach { BriefTag(it) }
                }
            }
            word.sentence?.takeIf { it.isNotBlank() }?.let { sentence ->
                Spacer(Modifier.height(14.dp))
                BriefDivider()
                Spacer(Modifier.height(12.dp))
                Text(
                    sentence,
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.muted,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BriefButton(
                    text = if (word.bonus > 0) "Закреплено" else "Уже знаю",
                    onClick = { onKnow(word.key) },
                    icon = Icons.Outlined.Check,
                    enabled = word.bonus == 0,
                )
                BriefButton(
                    text = "Убрать",
                    onClick = { onRemove(word.key) },
                    icon = Icons.Outlined.DeleteOutline,
                    accent = false,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "слово хранится в портфеле на этом телефоне",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Normal,
                color = BriefColors.dim,
            )
        }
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

private val POS_LABEL = mapOf(
    "noun" to "сущ.",
    "verb" to "глаг.",
    "adj" to "прил.",
    "adv" to "нареч.",
    "pron" to "мест.",
    "num" to "числ.",
    "prep" to "предл.",
    "conj" to "союз",
    "part" to "част.",
    "interj" to "межд.",
    "article" to "артикль",
    "other" to "другое",
)
