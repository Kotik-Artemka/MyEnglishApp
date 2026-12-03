package com.lito.brief.feature.articles

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.WordSense
import com.lito.brief.core.network.BriefApi
import com.lito.brief.core.network.EndpointDiscovery
import com.lito.brief.core.network.SessionStore
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WordSheetState(
    val word: String,
    val key: String? = null,
    val translation: String? = null,
    val pos: String? = null,
    val alternatives: List<String> = emptyList(),
    val context: String? = null,
    val sentence: String? = null,
    val sentenceRu: String? = null,
    val sentenceLoading: Boolean = false,
    val loading: Boolean = true,
    val encounters: Int = 0,
    val level: Int = 1,
    val bonus: Int = 0,
    val error: String? = null,
)

data class ArticlesUiState(
    val articles: List<Article> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val favoriteArticles: List<Article> = emptyList(),
    val level: Int = 1,
    val category: String = "all",
    val query: String = "",
    val syncing: Boolean = false,
    val online: Boolean = false,
    val initialLoading: Boolean = true,
    val error: String? = null,
    val hooks: Map<String, String> = emptyMap(),
    val hookEnabled: Boolean = true,
    val selectedId: String? = null,
    val detail: ArticleDetail? = null,
    val detailLoading: Boolean = false,
    val wordSheet: WordSheetState? = null,
    val authMessage: String? = null,
    val message: String? = null,
    val translatorQuery: String = "",
    val translatorResult: String? = null,
    val translatorPos: String? = null,
    val translatorAlts: List<String> = emptyList(),
    val translatorLoading: Boolean = false,
    val translatorError: String? = null,
)

class ArticlesViewModel(app: Application) : AndroidViewModel(app) {

    private val database = BriefDatabase.get(app)
    private val dictionary = OfflineDictionary.get(app)
    private val endpoints = EndpointDiscovery(app)
    private val session = SessionStore(app)
    private val api = BriefApi(endpoints, session)
    private val repository = ArticleRepository(api, endpoints, database, dictionary, session)
    private val prefs = app.getSharedPreferences("brief_ui", Application.MODE_PRIVATE)

    private val _ui = MutableStateFlow(
        ArticlesUiState(
            hookEnabled = prefs.getBoolean(KEY_HOOKS, true),
        ),
    )
    val ui: StateFlow<ArticlesUiState> = _ui

    init {
        reload()
        viewModelScope.launch { autoSync() }
    }

    fun reload() {
        val cached = repository.feed()
        val favorites = repository.favorites()
        val hooks = cached.take(60).mapNotNull { article ->
            repository.cachedHook(article.id)?.let { article.id to it }
        }.toMap()
        _ui.update {
            it.copy(
                articles = cached,
                favorites = favorites,
                favoriteArticles = repository.articlesByIds(favorites),
                level = repository.portfolioLevel(),
                hooks = it.hooks + hooks,
                initialLoading = cached.isEmpty() && it.initialLoading,
            )
        }
    }

    fun setCategory(value: String) {
        _ui.update { it.copy(category = value) }
    }

    fun setQuery(value: String) {
        _ui.update { it.copy(query = value) }
    }

    fun toggleHooks() {
        val next = !_ui.value.hookEnabled
        prefs.edit().putBoolean(KEY_HOOKS, next).apply()
        _ui.update { it.copy(hookEnabled = next) }
    }

    fun sync() {
        viewModelScope.launch { syncInternal() }
    }

    fun openArticle(id: String) {
        val cachedDetail = repository.detail(id)
        _ui.update {
            it.copy(
                selectedId = id,
                detail = cachedDetail,
                detailLoading = cachedDetail == null,
                wordSheet = null,
            )
        }
        viewModelScope.launch {
            val detail = repository.refreshDetail(id, repository.base())
            if (detail != null) {
                withContext(Dispatchers.IO) { repository.registerEncounters(detail) }
            }
            _ui.update { state ->
                if (state.selectedId != id) state
                else state.copy(
                    detail = detail ?: state.detail,
                    detailLoading = false,
                )
            }
        }
    }

    fun closeArticle() {
        _ui.update { it.copy(selectedId = null, detail = null, wordSheet = null) }
    }

    fun openWord(raw: String, sentence: String?) {
        val key = dictionary.normalize(raw)
        val contextSentence = sentence?.let { sentenceAround(it, raw) }
        val existing = if (key.isBlank()) null else repository.word(key)
        _ui.update {
            it.copy(
                wordSheet = WordSheetState(
                    word = raw,
                    key = key.ifBlank { null },
                    translation = existing?.translation,
                    pos = existing?.pos,
                    alternatives = existing?.alternatives ?: emptyList(),
                    sentence = contextSentence,
                    loading = existing == null,
                    encounters = existing?.encounters ?: 1,
                    level = levelOf(existing?.encounters ?: 1, existing?.bonus ?: 0),
                    bonus = existing?.bonus ?: 0,
                ),
            )
        }
        viewModelScope.launch {
            val base = repository.base()
            val sense = repository.lookupWord(raw, contextSentence, base)
            if (sense == null) {
                _ui.update { state ->
                    val sheet = state.wordSheet
                    if (sheet?.word != raw) state
                    else state.copy(
                        wordSheet = sheet.copy(
                            loading = false,
                            error = if (sheet.translation.isNullOrBlank()) "Не удалось перевести" else null,
                        ),
                    )
                }
                return@launch
            }
            val articleCategory = _ui.value.articles.firstOrNull { it.id == _ui.value.selectedId }?.category
            val saved = withContext(Dispatchers.IO) {
                repository.rememberWord(sense, articleCategory, contextSentence)
            }
            _ui.update { state ->
                val sheet = state.wordSheet
                if (sheet?.word != raw) state
                else state.copy(
                    wordSheet = sheet.copy(
                        translation = sense.translation,
                        pos = sense.pos ?: sheet.pos,
                        alternatives = sense.alternatives.ifEmpty { sheet.alternatives },
                        context = sense.context,
                        loading = false,
                        encounters = saved.encounters,
                        level = levelOf(saved.encounters, saved.bonus),
                        bonus = saved.bonus,
                        error = null,
                    ),
                )
            }
        }
    }

    fun dismissWord() {
        _ui.update { it.copy(wordSheet = null) }
    }

    fun knowWord() {
        val sheet = _ui.value.wordSheet ?: return
        val key = sheet.key ?: return
        repository.setWordBonus(key, 3)
        _ui.update {
            it.copy(
                wordSheet = sheet.copy(
                    bonus = 3,
                    level = levelOf(sheet.encounters, 3),
                ),
                message = "Слово закреплено",
            )
        }
    }

    fun removeWord() {
        val sheet = _ui.value.wordSheet ?: return
        val key = sheet.key ?: return
        repository.removeWord(key)
        _ui.update { it.copy(wordSheet = null, message = "Слово убрано из словаря") }
    }

    fun translateSheetSentence() {
        val sheet = _ui.value.wordSheet ?: return
        val sentence = sheet.sentence ?: return
        if (sheet.sentenceLoading) return
        _ui.update {
            it.copy(
                wordSheet = sheet.copy(
                    sentenceLoading = true,
                    sentenceRu = null,
                ),
            )
        }
        viewModelScope.launch {
            val translated = repository.translateSentence(sentence, repository.base())
            _ui.update { state ->
                val current = state.wordSheet
                if (current?.sentence != sentence) state
                else state.copy(
                    wordSheet = current.copy(
                        sentenceRu = translated.ifBlank { "Не получилось перевести." },
                        sentenceLoading = false,
                    ),
                )
            }
        }
    }

    fun toggleFavorite(id: String) {
        if (!repository.isLoggedIn()) {
            _ui.update {
                it.copy(authMessage = "Войди в аккаунт, чтобы сохранять избранное")
            }
            return
        }
        val wasFavorite = _ui.value.favorites.contains(id)
        val next = !wasFavorite
        val optimistic = if (next) _ui.value.favorites + id else _ui.value.favorites - id
        repository.setFavoriteLocal(id, next)
        _ui.update {
            it.copy(
                favorites = optimistic,
                favoriteArticles = repository.articlesByIds(optimistic),
            )
        }
        viewModelScope.launch {
            val base = repository.base()
            val ok = repository.pushFavorite(base, id, next)
            if (!ok) {
                repository.setFavoriteLocal(id, wasFavorite)
                val rollback = if (wasFavorite) _ui.value.favorites + id else _ui.value.favorites - id
                _ui.update {
                    it.copy(
                        favorites = rollback,
                        favoriteArticles = repository.articlesByIds(rollback),
                        message = "Не удалось сохранить избранное. Проверь связь.",
                    )
                }
            }
        }
    }

    fun refreshFavorites() {
        viewModelScope.launch {
            val ids = repository.refreshFavorites(repository.base())
            _ui.update {
                it.copy(
                    favorites = ids,
                    favoriteArticles = repository.articlesByIds(ids),
                )
            }
        }
    }

    fun setTranslatorQuery(value: String) {
        _ui.update { it.copy(translatorQuery = value) }
    }

    fun translate() {
        val raw = _ui.value.translatorQuery.trim()
        if (raw.isEmpty() || _ui.value.translatorLoading) return
        _ui.update {
            it.copy(
                translatorLoading = true,
                translatorError = null,
                translatorResult = null,
                translatorPos = null,
                translatorAlts = emptyList(),
            )
        }
        viewModelScope.launch {
            val sense = repository.translateText(raw, repository.base())
            _ui.update {
                it.copy(
                    translatorLoading = false,
                    translatorResult = sense?.translation,
                    translatorPos = sense?.pos,
                    translatorAlts = sense?.alternatives ?: emptyList(),
                    translatorError = if (sense == null) "Не получилось перевести." else null,
                )
            }
        }
    }

    fun saveTranslatedWord() {
        val state = _ui.value
        val result = state.translatorResult ?: return
        val raw = state.translatorQuery.trim()
        if (raw.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.rememberWord(
                    WordSense(
                        word = raw,
                        translation = result,
                        pos = state.translatorPos,
                        alternatives = state.translatorAlts,
                        source = "remote",
                    ),
                    category = null,
                )
            }
            _ui.update { it.copy(message = "Добавлено в словарик") }
        }
    }

    fun clearAuthMessage() {
        _ui.update { it.copy(authMessage = null) }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    private fun autoSync() {
        viewModelScope.launch { syncInternal() }
    }

    private suspend fun syncInternal() {
        if (_ui.value.syncing) return
        _ui.update { it.copy(syncing = true, error = null) }
        var base = repository.base()
        if (base == null) {
            repository.detect()
            base = repository.base()
        }
        if (base == null) {
            _ui.update {
                it.copy(
                    syncing = false,
                    online = false,
                    initialLoading = false,
                    error = if (it.articles.isEmpty()) {
                        "Нет связи с сервером и нет сохранённых статей."
                    } else null,
                )
            }
            return
        }
        var result = runCatching { repository.sync(base) }
        if (result.isFailure) {
            repository.detect()
            val found = repository.base()
            if (found != null && found != base) {
                result = runCatching { repository.sync(found) }
                base = found
            }
        }
        result.onSuccess { count ->
            val articles = repository.feed()
            val ids = articles.take(18).map { it.id }
            val missing = ids.filter { _ui.value.hooks[it].isNullOrBlank() }
            _ui.update {
                it.copy(
                    articles = articles,
                    syncing = false,
                    online = count > 0,
                    initialLoading = false,
                    error = null,
                )
            }
            viewModelScope.launch(Dispatchers.IO) {
                if (missing.isNotEmpty()) {
                    val fetched = repository.loadHooks(base!!, missing)
                    _ui.update { it.copy(hooks = it.hooks + fetched) }
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                repository.prefetchDetails(base, articles.map { it.id })
            }
            refreshFavorites()
        }.onFailure { error ->
            _ui.update {
                it.copy(
                    syncing = false,
                    online = false,
                    initialLoading = false,
                    error = if (it.articles.isEmpty()) {
                        "Не удалось связаться с сервером. Проверь интернет."
                    } else null,
                )
            }
        }
    }

    private fun levelOf(encounters: Int, bonus: Int): Int {
        val score = encounters + bonus
        var level = 1
        for (step in LEVEL_UP) {
            if (score >= step) level += 1
        }
        return level.coerceAtMost(6)
    }

    private fun sentenceAround(text: String, word: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return clean
        val index = clean.indexOf(word, ignoreCase = true)
        if (index < 0) return clean.take(320)
        val stops = charArrayOf('.', '!', '?', '\n')
        var start = index
        while (start > 0 && clean[start - 1] !in stops) start--
        var end = index + word.length
        while (end < clean.length && clean[end] !in stops) end++
        if (end < clean.length) end++
        return clean.substring(start, end).trim().take(320)
    }

    companion object {
        private const val KEY_HOOKS = "hooks_enabled"
        private val LEVEL_UP = intArrayOf(3, 7, 12, 20, 32)
    }
}
