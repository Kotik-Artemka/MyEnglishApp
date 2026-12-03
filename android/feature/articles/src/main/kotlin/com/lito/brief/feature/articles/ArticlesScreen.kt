package com.lito.brief.feature.articles

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.Paragraph
import com.lito.brief.core.model.WordSense

@Composable
fun ArticlesRoute(vm: ArticlesViewModel = viewModel()) {
    val state by vm.ui.collectAsState()
    val selected = state.selectedId
    if (selected == null) {
        ArticleFeedScreen(
            state = state,
            onQuery = vm::setQuery,
            onCategory = vm::setCategory,
            onOpen = vm::openArticle,
            onSync = vm::sync,
        )
    } else {
        ArticleDetailScreen(
            state = state,
            onBack = vm::closeArticle,
            onWord = vm::lookupWord,
            onTranslate = vm::translateParagraph,
            onDismissWord = vm::dismissWord,
            onSaveWord = vm::saveWord,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleFeedScreen(
    state: ArticlesUiState,
    onQuery: (String) -> Unit,
    onCategory: (String) -> Unit,
    onOpen: (String) -> Unit,
    onSync: () -> Unit,
) {
    val categories = remember(state.articles) {
        buildList {
            add("all" to "Все")
            state.articles.map { it.category to it.categoryName }
                .distinctBy { it.first }
                .forEach { add(it) }
        }
    }
    val visible = remember(state.articles, state.category, state.query) {
        state.articles.filter { article ->
            (state.category == "all" || article.category == state.category) &&
                (state.query.isBlank() || listOf(
                    article.title,
                    article.summary.orEmpty(),
                    article.source,
                ).any { it.contains(state.query, ignoreCase = true) })
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("BRIEF", fontWeight = FontWeight.Black)
                        Text(
                            state.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    if (state.syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .size(22.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        IconButton(onClick = onSync) {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.syncing) LinearProgressIndicator(Modifier.fillMaxWidth())

            OutlinedTextField(
                value = state.query,
                onValueChange = onQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Поиск по статьям") },
                shape = RoundedCornerShape(18.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories, key = { it.first }) { (key, label) ->
                    FilterChip(
                        selected = state.category == key,
                        onClick = { onCategory(key) },
                        label = { Text(label) },
                    )
                }
            }

            if (visible.isEmpty()) {
                EmptyFeed(onSync)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(visible, key = { it.id }) { article ->
                        ArticleCard(article, onClick = { onOpen(article.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFeed(onSync: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Пока пусто", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Подключи интернет и нажми обновление. После синхронизации статьи останутся доступны офлайн.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onSync) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Загрузить статьи")
            }
        }
    }
}

@Composable
private fun ArticleCard(article: Article, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column {
            if (!article.image.isNullOrBlank()) {
                AsyncImage(
                    model = article.image,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        article.categoryName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        article.source,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    article.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                article.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleDetailScreen(
    state: ArticlesUiState,
    onBack: () -> Unit,
    onWord: (String, String?) -> Unit,
    onTranslate: (Int, String) -> Unit,
    onDismissWord: () -> Unit,
    onSaveWord: () -> Unit,
) {
    val detail = state.detail
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        detail?.let { state.articles.firstOrNull { a -> a.id == it.id }?.source ?: "Статья" }
                            ?: "Статья",
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
    ) { padding ->
        if (detail == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            DetailContent(
                detail = detail,
                article = state.articles.firstOrNull { it.id == detail.id },
                translations = state.paragraphTranslations,
                translating = state.translating,
                modifier = Modifier.padding(padding),
                onWord = onWord,
                onTranslate = onTranslate,
            )
        }
    }

    state.wordDialog?.let { sense ->
        WordDialog(
            sense = sense,
            onDismiss = onDismissWord,
            onSave = onSaveWord,
        )
    }
}

@Composable
private fun DetailContent(
    detail: ArticleDetail,
    article: Article?,
    translations: Map<Int, String>,
    translating: Int?,
    modifier: Modifier = Modifier,
    onWord: (String, String?) -> Unit,
    onTranslate: (Int, String) -> Unit,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    article?.title ?: "Статья",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        article?.source.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    article?.published?.let {
                        Text("  ·  $it", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (detail.partial) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Краткая версия — полный текст не загрузился") },
                    )
                }
                Text(
                    "Нажми на слово, чтобы перевести. Перевод абзаца — кнопка под текстом.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(Modifier.padding(top = 4.dp))
            }
        }
        itemsIndexed(detail.paragraphs) { index, paragraph ->
            ParagraphView(
                paragraph = paragraph,
                translation = translations[index],
                translating = translating == index,
                onWord = onWord,
                onTranslate = { onTranslate(index, paragraph.text) },
            )
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun ParagraphView(
    paragraph: Paragraph,
    translation: String?,
    translating: Boolean,
    onWord: (String, String?) -> Unit,
    onTranslate: () -> Unit,
) {
    when (paragraph.type) {
        "img" -> {
            if (!paragraph.src.isNullOrBlank()) {
                AsyncImage(
                    model = paragraph.src,
                    contentDescription = paragraph.alt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.FillWidth,
                )
                paragraph.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(
                        caption,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        "h" -> Text(
            paragraph.text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 10.dp),
        )

        "li" -> Row {
            Text("• ", style = MaterialTheme.typography.bodyLarge)
            ClickableParagraphText(
                paragraph.text,
                onWord = { word -> onWord(word, paragraph.text) },
            )
        }

        else -> {
            ClickableParagraphText(
                paragraph.text,
                onWord = { word -> onWord(word, paragraph.text) },
                style = if (paragraph.type == "quote") {
                    MaterialTheme.typography.bodyLarge.copy(
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    )
                } else {
                    MaterialTheme.typography.bodyLarge
                },
            )
            if (paragraph.text.length > 60) {
                TextButton(onClick = onTranslate, enabled = !translating) {
                    if (translating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Outlined.Translate, contentDescription = null)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (translation == null) "Перевести абзац" else "Перевести заново")
                }
            }
            translation?.let {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        it,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClickableParagraphText(
    text: String,
    onWord: (String) -> Unit,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val annotated = remember(text) {
        val wordPattern = Regex("[A-Za-z][A-Za-z'’-]{1,}")
        androidx.compose.ui.text.buildAnnotatedString {
            var cursor = 0
            wordPattern.findAll(text).forEach { match ->
                append(text.substring(cursor, match.range.first))
                pushStringAnnotation("word", match.value)
                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) {
                    append(match.value)
                }
                pop()
                cursor = match.range.last + 1
            }
            append(text.substring(cursor))
        }
    }
    ClickableText(
        text = annotated,
        style = style.copy(lineHeight = 26.sp),
        onClick = { offset ->
            annotated.getStringAnnotations("word", offset, offset)
                .firstOrNull()
                ?.let { onWord(it.item) }
        },
    )
}

@Composable
private fun WordDialog(
    sense: WordSense,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(sense.word, fontWeight = FontWeight.Bold)
                sense.transcription?.takeIf { it.isNotBlank() }?.let { transcription ->
                    Text(
                        transcription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(sense.translation, style = MaterialTheme.typography.headlineSmall)
                sense.pos?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium)
                }
                if (sense.alternatives.isNotEmpty()) {
                    Text(
                        sense.alternatives.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!sense.past.isNullOrBlank() || !sense.participle.isNullOrBlank()) {
                    Text(
                        "V2: ${sense.past ?: "—"}   V3: ${sense.participle ?: "—"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    if (sense.source == "remote") "Онлайн-перевод" else "Офлайн-словарь",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onSave, enabled = sense.translation.isNotBlank()) {
                Text("В словарь")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
    )
}
