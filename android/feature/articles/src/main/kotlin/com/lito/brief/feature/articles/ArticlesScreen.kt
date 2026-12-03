package com.lito.brief.feature.articles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.Paragraph
import com.lito.brief.core.ui.BriefBadge
import com.lito.brief.core.ui.BriefButton
import com.lito.brief.core.ui.BriefCard
import com.lito.brief.core.ui.BriefColors
import com.lito.brief.core.ui.BriefDivider
import com.lito.brief.core.ui.BriefEmpty
import com.lito.brief.core.ui.BriefIconButton
import com.lito.brief.core.ui.BriefPivotTabs
import com.lito.brief.core.ui.BriefSkeletonCard
import com.lito.brief.core.ui.BriefTag
import com.lito.brief.core.ui.BriefTextField
import com.lito.brief.core.ui.ClickableWordText
import com.lito.brief.core.ui.briefPanel
import kotlinx.coroutines.delay

private val CATEGORIES = listOf(
    "all" to "Все",
    "tech" to "Железо",
    "games" to "Игры",
    "3d" to "3D и DIY",
    "auto" to "Авто",
    "science" to "Наука",
    "humor" to "Юмор",
    "translator" to "Переводчик",
    "easy" to "Лёгкое",
    "favorites" to "Избранное",
)

@Composable
fun ArticlesRoute(
    vm: ArticlesViewModel = viewModel(),
    onOpenAccount: () -> Unit = {},
    onOpenVocabulary: () -> Unit = {},
) {
    val state by vm.ui.collectAsState()
    val open = state.selectedId != null

    BackHandler(enabled = open) { vm.closeArticle() }

    if (open) {
        ArticleDetailScreen(
            state = state,
            onBack = vm::closeArticle,
            onWord = vm::openWord,
            onFavorite = vm::toggleFavorite,
            onDismissWord = vm::dismissWord,
            onKnowWord = vm::knowWord,
            onRemoveWord = vm::removeWord,
            onTranslateSentence = vm::translateSheetSentence,
            onOpenAccount = onOpenAccount,
            onConsumeMessage = vm::consumeMessage,
            onClearAuth = vm::clearAuthMessage,
        )
    } else {
        FeedScreen(
            state = state,
            onQuery = vm::setQuery,
            onCategory = vm::setCategory,
            onOpen = vm::openArticle,
            onSync = vm::sync,
            onToggleHooks = vm::toggleHooks,
            onOpenAccount = onOpenAccount,
            onOpenVocabulary = onOpenVocabulary,
            onTranslatorQuery = vm::setTranslatorQuery,
            onTranslate = vm::translate,
            onSaveTranslated = vm::saveTranslatedWord,
            onWord = vm::openWord,
            onConsumeMessage = vm::consumeMessage,
        )
        state.wordSheet?.let { sheet ->
            WordSheet(
                sheet = sheet,
                onDismiss = vm::dismissWord,
                onKnow = vm::knowWord,
                onRemove = vm::removeWord,
                onTranslateSentence = vm::translateSheetSentence,
            )
        }
    }
}

@Composable
private fun FeedScreen(
    state: ArticlesUiState,
    onQuery: (String) -> Unit,
    onCategory: (String) -> Unit,
    onOpen: (String) -> Unit,
    onSync: () -> Unit,
    onToggleHooks: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenVocabulary: () -> Unit,
    onTranslatorQuery: (String) -> Unit,
    onTranslate: () -> Unit,
    onSaveTranslated: () -> Unit,
    onWord: (String, String?) -> Unit,
    onConsumeMessage: () -> Unit,
) {
    var shown by rememberSaveable { mutableIntStateOf(18) }
    LaunchedEffect(state.category, state.query) { shown = 18 }

    val visible = remember(state.articles, state.category, state.query) {
        state.articles.filter { article ->
            (state.category == "all" || article.category == state.category) &&
                (state.query.isBlank() || listOf(
                    article.title,
                    article.summary.orEmpty(),
                    article.source,
                    article.categoryName,
                ).any { it.contains(state.query, ignoreCase = true) })
        }
    }

    Column(Modifier.fillMaxSize().background(BriefColors.bg)) {
        Header(
            state = state,
            onSync = onSync,
            onToggleHooks = onToggleHooks,
            onOpenAccount = onOpenAccount,
            onOpenVocabulary = onOpenVocabulary,
        )
        BriefPivotTabs(
            tabs = CATEGORIES,
            selected = state.category,
            onSelect = onCategory,
            modifier = Modifier.padding(bottom = 9.dp),
        )

        when (state.category) {
            "translator" -> TranslatorView(
                state = state,
                onQuery = onTranslatorQuery,
                onTranslate = onTranslate,
                onSave = onSaveTranslated,
            )

            "easy" -> EasyView(onWord = onWord)

            "favorites" -> FavoritesView(
                state = state,
                onOpen = onOpen,
                onOpenAccount = onOpenAccount,
            )

            else -> {
                if (state.initialLoading && state.articles.isEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(3) { BriefSkeletonCard() }
                    }
                } else if (state.error != null && state.articles.isEmpty()) {
                    BriefEmpty(
                        text = state.error,
                        actionLabel = "Попробовать снова",
                        onAction = onSync,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (visible.isEmpty()) {
                    BriefEmpty(
                        text = if (state.query.isBlank()) {
                            "В этой теме пока пусто."
                        } else {
                            "Ничего не найдено."
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val page = visible.take(shown)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(page, key = { it.id }) { article ->
                            ArticleCard(
                                article = article,
                                hook = state.hooks[article.id].takeIf { state.hookEnabled },
                                onOpen = { onOpen(article.id) },
                            )
                        }
                        if (visible.size > page.size) {
                            item {
                                BriefButton(
                                    text = "Показать ещё",
                                    onClick = { shown += 18 },
                                    modifier = Modifier.fillMaxWidth(),
                                    accent = false,
                                )
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                }
            }
        }
    }

    ToastOverlay(message = state.message, onConsume = onConsumeMessage)
}

@Composable
private fun Header(
    state: ArticlesUiState,
    onSync: () -> Unit,
    onToggleHooks: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenVocabulary: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .background(BriefColors.bg.copy(alpha = 0.96f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "BRIEF",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.4.sp,
                color = BriefColors.accent,
            )
            Spacer(Modifier.width(8.dp))
            BriefBadge("L${state.level}")
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BriefIconButton(
                    icon = Icons.Outlined.Translate,
                    contentDescription = "Русская подсказка",
                    onClick = onToggleHooks,
                    active = state.hookEnabled,
                )
                BriefIconButton(
                    icon = Icons.Outlined.Person,
                    contentDescription = "Аккаунт",
                    onClick = onOpenAccount,
                )
                BriefIconButton(
                    icon = Icons.Outlined.MenuBook,
                    contentDescription = "Словарь",
                    onClick = onOpenVocabulary,
                )
                BriefIconButton(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "Обновить",
                    onClick = onSync,
                    active = state.syncing,
                    enabled = !state.syncing,
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BriefColors.line2.copy(alpha = 0.6f)),
        )
    }
}

@Composable
private fun ArticleCard(article: Article, hook: String?, onOpen: () -> Unit) {
    BriefCard(onClick = onOpen) {
        if (!article.image.isNullOrBlank()) {
            AsyncImage(
                model = article.image,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(BriefColors.bg2),
                contentScale = ContentScale.Crop,
            )
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(categoryColor(article.category)),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    categoryLabel(article),
                    style = MaterialTheme.typography.labelSmall,
                    color = categoryColor(article.category),
                    maxLines = 1,
                )
                Text(
                    "  ·  ${article.source}  ·  ${relTime(article)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = BriefColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                article.title,
                style = MaterialTheme.typography.titleMedium,
                color = BriefColors.text,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (!hook.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Row {
                    Box(
                        Modifier
                            .width(2.dp)
                            .height(34.dp)
                            .background(BriefColors.accentStrong),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        hook,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = Color(0xFFB9C6D6),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            article.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                Spacer(Modifier.height(5.dp))
                Text(
                    summary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = BriefColors.muted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(11.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = BriefColors.accent,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArticleDetailScreen(
    state: ArticlesUiState,
    onBack: () -> Unit,
    onWord: (String, String?) -> Unit,
    onFavorite: (String) -> Unit,
    onDismissWord: () -> Unit,
    onKnowWord: () -> Unit,
    onRemoveWord: () -> Unit,
    onTranslateSentence: () -> Unit,
    onOpenAccount: () -> Unit,
    onConsumeMessage: () -> Unit,
    onClearAuth: () -> Unit,
) {
    val article = state.articles.firstOrNull { it.id == state.selectedId }
    val detail = state.detail
    val uriHandler = LocalUriHandler.current

    Column(Modifier.fillMaxSize().background(BriefColors.bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .background(BriefColors.bg.copy(alpha = 0.96f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BriefIconButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Назад",
                onClick = onBack,
            )
            Text(
                article?.source.orEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Normal,
                color = BriefColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!article?.link.isNullOrBlank()) {
                BriefIconButton(
                    icon = Icons.Outlined.OpenInNew,
                    contentDescription = "Оригинал",
                    onClick = { uriHandler.openUri(article.link) },
                )
            }
        }
        BriefDivider()

        if (detail == null) {
            DetailPlaceholder(loading = state.detailLoading, article = article, onBack = onBack)
        } else {
            DetailContent(
                article = article,
                detail = detail,
                hook = state.hooks[detail.id].takeIf { state.hookEnabled },
                favorites = state.favorites,
                onWord = onWord,
                onFavorite = onFavorite,
                onOpenOriginal = { article?.link?.let(uriHandler::openUri) },
            )
        }
    }

    state.wordSheet?.let { sheet ->
        WordSheet(
            sheet = sheet,
            onDismiss = onDismissWord,
            onKnow = onKnowWord,
            onRemove = onRemoveWord,
            onTranslateSentence = onTranslateSentence,
        )
    }

    state.authMessage?.let { message ->
        AlertDialog(
            onDismissRequest = onClearAuth,
            containerColor = BriefColors.surface,
            titleContentColor = BriefColors.text,
            textContentColor = BriefColors.muted,
            title = { Text("Аккаунт") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = {
                    onClearAuth()
                    onOpenAccount()
                }) { Text("Открыть аккаунт") }
            },
            dismissButton = {
                TextButton(onClick = onClearAuth) { Text("Позже") }
            },
        )
    }

    ToastOverlay(message = state.message, onConsume = onConsumeMessage)
}

@Composable
private fun DetailPlaceholder(loading: Boolean, article: Article?, onBack: () -> Unit) {
    if (!loading) {
        BriefEmpty(
            text = "Не получилось открыть статью. Попробуй ещё раз или открой оригинал.",
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        BriefSkeletonCard()
        Spacer(Modifier.height(12.dp))
        BriefSkeletonCard()
    }
}

@Composable
private fun DetailContent(
    article: Article?,
    detail: ArticleDetail,
    hook: String?,
    favorites: Set<String>,
    onWord: (String, String?) -> Unit,
    onFavorite: (String) -> Unit,
    onOpenOriginal: () -> Unit,
) {
    val title = article?.title.orEmpty()
    val summary = article?.summary
    val category = article?.category ?: "all"
    val favorite = favorites.contains(detail.id)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 48.dp),
    ) {
        if (!article?.image.isNullOrBlank()) {
            item {
                AsyncImage(
                    model = article.image,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp)
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(BriefColors.bg2),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(categoryColor(category)),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        article?.let(::categoryLabel).orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = categoryColor(category),
                    )
                    Text(
                        "  ·  ${article?.source.orEmpty()}  ·  ${article?.let(::relTime).orEmpty()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = BriefColors.muted,
                    )
                }
                Spacer(Modifier.height(8.dp))
                ClickableWordText(
                    text = title,
                    onWord = { onWord(it, title) },
                    style = MaterialTheme.typography.titleLarge,
                )
                if (!hook.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(34.dp)
                                .background(BriefColors.accentStrong),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            hook,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = Color(0xFFB9C6D6),
                        )
                    }
                }
                summary?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(10.dp))
                    ClickableWordText(
                        text = it,
                        onWord = { word -> onWord(word, it) },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = BriefColors.muted,
                            lineHeight = 23.sp,
                        ),
                    )
                }
                if (detail.partial) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Сайт не отдал полный текст — здесь только описание. Полная версия по кнопке ниже.",
                        modifier = Modifier
                            .fillMaxWidth()
                            .briefPanel()
                            .padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = BriefColors.muted,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Тапни любое слово — покажу перевод и предложение.",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = BriefColors.dim,
                )
                Spacer(Modifier.height(4.dp))
            }
        }
        itemsIndexed(detail.paragraphs) { _, paragraph ->
            ParagraphView(paragraph = paragraph, onWord = onWord)
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BriefButton(
                        text = "Больше такого",
                        onClick = {},
                        icon = Icons.Outlined.ThumbUp,
                        modifier = Modifier.weight(1f),
                        accent = false,
                    )
                    BriefButton(
                        text = "Меньше",
                        onClick = {},
                        icon = Icons.Outlined.ThumbDown,
                        modifier = Modifier.weight(1f),
                        accent = false,
                    )
                }
                Spacer(Modifier.height(12.dp))
                BriefButton(
                    text = "Читать в источнике",
                    onClick = onOpenOriginal,
                    icon = Icons.Outlined.OpenInNew,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                BriefButton(
                    text = if (favorite) "В избранном" else "В избранное",
                    onClick = { onFavorite(detail.id) },
                    icon = Icons.Outlined.MenuBook,
                    modifier = Modifier.fillMaxWidth(),
                    accent = favorite,
                )
            }
        }
    }
}

@Composable
private fun ParagraphView(paragraph: Paragraph, onWord: (String, String?) -> Unit) {
    when (paragraph.type) {
        "img" -> {
            if (!paragraph.src.isNullOrBlank()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    AsyncImage(
                        model = paragraph.src,
                        contentDescription = paragraph.alt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(3.dp))
                            .background(BriefColors.bg2),
                        contentScale = ContentScale.FillWidth,
                    )
                    paragraph.caption?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            modifier = Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = BriefColors.muted,
                        )
                    }
                }
            }
        }

        "h" -> Text(
            paragraph.text,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
            style = MaterialTheme.typography.titleSmall.copy(color = BriefColors.text),
            fontWeight = FontWeight.Bold,
        )

        "li" -> Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(
                "•  ",
                style = MaterialTheme.typography.bodyLarge.copy(color = BriefColors.text),
            )
            ClickableWordText(
                text = paragraph.text,
                onWord = { word -> onWord(word, paragraph.text) },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        else -> {
            val style = if (paragraph.type == "quote") {
                MaterialTheme.typography.bodyLarge.copy(
                    color = BriefColors.muted,
                    lineHeight = 28.sp,
                )
            } else {
                MaterialTheme.typography.bodyLarge.copy(color = BriefColors.text)
            }
            ClickableWordText(
                text = paragraph.text,
                onWord = { word -> onWord(word, paragraph.text) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = style,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordSheet(
    sheet: WordSheetState,
    onDismiss: () -> Unit,
    onKnow: () -> Unit,
    onRemove: () -> Unit,
    onTranslateSentence: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                Text(
                    sheet.word,
                    modifier = Modifier.weight(1f),
                    fontSize = 27.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                )
                BriefIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Закрыть",
                    onClick = onDismiss,
                    size = 34,
                )
            }
            Spacer(Modifier.height(4.dp))
            when {
                sheet.translation != null -> {
                    Text(
                        sheet.translation,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BriefColors.accent,
                    )
                    if (!sheet.context.isNullOrBlank() &&
                        sheet.context.lowercase() != sheet.translation.lowercase()
                    ) {
                        Text(
                            "перевод в этом предложении",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = BriefColors.dim,
                        )
                    }
                }

                sheet.loading -> Text(
                    "перевожу…",
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.dim,
                )

                else -> Text(
                    sheet.error ?: "не удалось перевести",
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.dim,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                sheet.pos?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Normal,
                        color = BriefColors.dim,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                BriefBadge("уровень ${sheet.level}")
                Spacer(Modifier.width(8.dp))
                Text(
                    "встречалось ${sheet.encounters} раз",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = BriefColors.dim,
                )
            }
            if (sheet.alternatives.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "ДРУГИЕ ЗНАЧЕНИЯ",
                    style = MaterialTheme.typography.labelSmall,
                    color = BriefColors.dim,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sheet.alternatives.take(4).forEach { alt ->
                        BriefTag(alt)
                    }
                }
            }
            sheet.sentence?.takeIf { it.isNotBlank() }?.let { sentence ->
                Spacer(Modifier.height(14.dp))
                BriefDivider()
                Spacer(Modifier.height(12.dp))
                Text(
                    sentence,
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.muted,
                )
                if (!sheet.sentenceRu.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        sheet.sentenceRu,
                        style = MaterialTheme.typography.bodyMedium,
                        color = BriefColors.text,
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    BriefButton(
                        text = if (sheet.sentenceLoading) "Перевожу…" else "Перевести предложение",
                        onClick = onTranslateSentence,
                        enabled = !sheet.sentenceLoading,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BriefButton(
                    text = if (sheet.bonus > 0) "Закреплено" else "Уже знаю",
                    onClick = onKnow,
                    icon = Icons.Outlined.Check,
                    enabled = sheet.bonus == 0,
                )
                BriefButton(
                    text = "Убрать",
                    onClick = onRemove,
                    icon = Icons.Outlined.DeleteOutline,
                    accent = false,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "слово сохранено в портфель",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Normal,
                color = BriefColors.dim,
            )
        }
    }
}

@Composable
private fun TranslatorView(
    state: ArticlesUiState,
    onQuery: (String) -> Unit,
    onTranslate: () -> Unit,
    onSave: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        BriefCard(contentPadding = PaddingValues(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Translate,
                    contentDescription = null,
                    tint = BriefColors.accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "Встроенный переводчик",
                    style = MaterialTheme.typography.labelLarge,
                    color = BriefColors.muted,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BriefTextField(
                    value = state.translatorQuery,
                    onValueChange = onQuery,
                    placeholder = "слово или фраза…",
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                BriefButton(text = "Перевести", onClick = onTranslate)
            }
            Spacer(Modifier.height(12.dp))
            when {
                state.translatorLoading -> Text(
                    "перевожу…",
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.dim,
                )

                state.translatorResult != null -> {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            state.translatorResult,
                            fontSize = 18.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = BriefColors.text,
                        )
                        state.translatorPos?.let {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Normal,
                                color = BriefColors.dim,
                            )
                        }
                    }
                    if (state.translatorAlts.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.translatorAlts.take(6).forEach { BriefTag(it) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    BriefButton(
                        text = "В словарь",
                        onClick = onSave,
                        icon = Icons.Outlined.MenuBook,
                    )
                }

                state.translatorError != null -> Text(
                    state.translatorError,
                    style = MaterialTheme.typography.bodySmall,
                    color = BriefColors.muted,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Одно слово можно сразу добавить в словарик. Контекстный перевод слова работает и внутри статей.",
                style = MaterialTheme.typography.bodySmall,
                color = BriefColors.dim,
            )
        }
    }
}

private data class EasyRead(val category: String, val title: String, val text: String)

private val EASY_READS = listOf(
    EasyRead(
        "tech",
        "What is Wi-Fi?",
        "Wi-Fi is a radio link. A router sends data to your phone, and your phone sends data back. You do not need a cable. The name does not mean wireless fidelity to a network you can touch. Small facts go over the air. Speed can change with distance, walls, and other networks.",
    ),
    EasyRead(
        "tech",
        "Inside a small computer",
        "A tiny computer has a chip, memory, storage, and pins. The chip does simple steps very fast. Memory holds data for now. Storage keeps data when power is off. Pins connect sensors and lights. A lot of useful things are just a small computer with good software.",
    ),
    EasyRead(
        "3d",
        "How a 3D printer works",
        "A small 3D printer adds plastic layer by layer. The model is sliced into thin layers. A hot nozzle moves and melts a thin thread called filament. One layer cools, then the next is added. A flat part can take minutes. A tall part can take hours.",
    ),
    EasyRead(
        "games",
        "What is a frame rate?",
        "A game draws many pictures every second. Frame rate is how many pictures you see. A higher number can feel smoother. If the number changes a lot, the game can feel rough. Graphics, input, and code all matter.",
    ),
    EasyRead(
        "auto",
        "What a brake pad does",
        "A brake pad presses against a metal disc to slow a wheel. Friction turns motion into heat. Brakes must be checked. Worn pads can make a car stop worse. Braking well is part of driving safely.",
    ),
    EasyRead(
        "science",
        "Why the sky is blue",
        "Sunlight has many colors. Air scatters short blue light more than red light. You see scattered blue light from all directions. Near sunset, light travels through more air, and red can look stronger. It is a small effect with a clear result.",
    ),
    EasyRead(
        "science",
        "Water is made of atoms",
        "Water is made of tiny parts. Two hydrogen atoms join one oxygen atom. The small structure helps water be liquid at common temperatures. It can be ice, liquid water, or steam. Big effects start with a tiny structure.",
    ),
    EasyRead(
        "humor",
        "A quiet robot",
        "A robot can be useful and boring. It can sort parts. It can count things. It can wait. It can do one job again and again. The funny part is that a machine can be useful without being noisy.",
    ),
)

@Composable
private fun EasyView(onWord: (String, String?) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "Отдельный раздел лёгкого чтения. Не статьи, просто короткое интересное. Тап по любому слову.",
                modifier = Modifier
                    .fillMaxWidth()
                    .briefPanel()
                    .padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = BriefColors.muted,
            )
        }
        items(EASY_READS) { item ->
            BriefCard(contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(categoryColor(item.category)),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        CATEGORIES.firstOrNull { it.first == item.category }?.second ?: item.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = categoryColor(item.category),
                    )
                    Text(
                        "  ·  лёгкое",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = BriefColors.dim,
                    )
                }
                Spacer(Modifier.height(8.dp))
                ClickableWordText(
                    text = item.title,
                    onWord = { onWord(it, item.title) },
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(6.dp))
                ClickableWordText(
                    text = item.text,
                    onWord = { onWord(it, item.text) },
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 25.sp),
                )
            }
        }
    }
}

@Composable
private fun FavoritesView(
    state: ArticlesUiState,
    onOpen: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    if (state.favoriteArticles.isEmpty()) {
        BriefEmpty(
            text = if (state.favorites.isEmpty()) {
                "Пока нет избранного. Открой статью и нажми «В избранное»."
            } else {
                "Избранные статьи не найдены в текущей ленте."
            },
            modifier = Modifier.fillMaxSize(),
            actionLabel = if (state.favorites.isEmpty()) "Аккаунт" else null,
            onAction = if (state.favorites.isEmpty()) onOpenAccount else null,
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.favoriteArticles, key = { it.id }) { article ->
            ArticleCard(
                article = article,
                hook = state.hooks[article.id].takeIf { state.hookEnabled },
                onOpen = { onOpen(article.id) },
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
                .padding(bottom = 18.dp)
                .briefPanel()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge,
            color = BriefColors.text,
        )
    }
}

private fun categoryLabel(article: Article): String =
    article.categoryName.ifBlank {
        CATEGORIES.firstOrNull { it.first == article.category }?.second ?: "Новости"
    }

private fun categoryColor(category: String): Color = when (category) {
    "games" -> Color(0xFFB3A6CC)
    "3d" -> Color(0xFFA3BDA9)
    "auto" -> Color(0xFFC9B6A1)
    "science" -> Color(0xFF9DBDBF)
    "humor" -> Color(0xFFC3AAB4)
    else -> BriefColors.accent
}

private fun relTime(article: Article): String {
    val millis = when {
        article.ts > 1_000_000_000_000L -> article.ts
        article.ts > 1_000_000_000L -> (article.ts * 1000).toLong()
        else -> return ""
    }
    val seconds = ((System.currentTimeMillis() - millis) / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "только что"
        seconds < 3600 -> "${seconds / 60} мин"
        seconds < 86400 -> "${seconds / 3600} ч"
        seconds < 86400 * 7 -> "${seconds / 86400} дн"
        else -> {
            val days = (seconds / 86400).toInt()
            "$days дн"
        }
    }
}
