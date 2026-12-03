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
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ArticlesUiState(
    val articles: List<Article> = emptyList(),
    val category: String = "all",
    val query: String = "",
    val status: String = "Загрузка…",
    val syncing: Boolean = false,
    val online: Boolean = false,
    val selectedId: String? = null,
    val detail: ArticleDetail? = null,
    val detailLoading: Boolean = false,
    val wordDialog: WordSense? = null,
    val wordSentence: String? = null,
    val paragraphTranslations: Map<Int, String> = emptyMap(),
    val translating: Int? = null,
)

class ArticlesViewModel(app: Application) : AndroidViewModel(app) {

    private val database = BriefDatabase.get(app)
    private val dictionary = OfflineDictionary.get(app)
    private val endpoints = EndpointDiscovery(app)
    private val api = BriefApi(endpoints)
    private val repository = ArticleRepository(api, endpoints, database, dictionary)

    private val _ui = MutableStateFlow(ArticlesUiState())
    val ui: StateFlow<ArticlesUiState> = _ui

    init {
        reload()
        autoSync()
    }

    fun reload() {
        _ui.update { it.copy(articles = repository.feed()) }
    }

    fun setCategory(value: String) {
        _ui.update { it.copy(category = value) }
    }

    fun setQuery(value: String) {
        _ui.update { it.copy(query = value) }
    }

    fun sync() {
        viewModelScope.launch { syncInternal() }
    }

    fun openArticle(id: String) {
        _ui.update {
            it.copy(
                selectedId = id,
                detail = repository.detail(id),
                detailLoading = true,
                paragraphTranslations = emptyMap(),
            )
        }
        viewModelScope.launch {
            val fresh = repository.refreshDetail(id, repository.base())
            _ui.update { state ->
                state.copy(
                    detail = fresh ?: state.detail,
                    detailLoading = false,
                )
            }
        }
    }

    fun closeArticle() {
        _ui.update { it.copy(selectedId = null, detail = null, wordDialog = null) }
    }

    fun lookupWord(raw: String, sentence: String?) {
        viewModelScope.launch {
            val sense = repository.lookupWord(raw, sentence, repository.base())
            _ui.update { it.copy(wordDialog = sense, wordSentence = sentence) }
        }
    }

    fun dismissWord() {
        _ui.update { it.copy(wordDialog = null, wordSentence = null) }
    }

    fun saveWord() {
        val state = _ui.value
        val sense = state.wordDialog ?: return
        val category = state.articles.firstOrNull { it.id == state.selectedId }?.category
            ?: state.category.takeIf { it != "all" }
        repository.rememberWord(sense, category, state.wordSentence)
        dismissWord()
    }

    fun translateParagraph(index: Int, text: String) {
        viewModelScope.launch {
            _ui.update { it.copy(translating = index) }
            val translated = repository.translateSentence(text, repository.base())
            _ui.update { state ->
                state.copy(
                    translating = null,
                    paragraphTranslations = state.paragraphTranslations + (index to translated),
                )
            }
        }
    }

    private fun autoSync() {
        viewModelScope.launch {
            _ui.update { it.copy(status = "Ищу сервер BRIEF…") }
            val found = repository.detect()
            if (!found && repository.base() == null) {
                _ui.update { it.copy(status = "Офлайн. Показываю сохранённые статьи") }
                return@launch
            }
            syncInternal()
        }
    }

    private suspend fun syncInternal() {
        val base = repository.base()
        if (base == null) {
            _ui.update { it.copy(status = "Сервер не найден. Работаю офлайн") }
            return
        }
        _ui.update { it.copy(syncing = true, status = "Синхронизирую…") }
        val result = runCatching {
            repository.sync(base) { message -> _ui.update { it.copy(status = message) } }
        }
        result.onSuccess { count ->
            _ui.update {
                it.copy(
                    syncing = false,
                    online = count > 0,
                    status = if (count > 0) "Синхронизировано" else "Офлайн. Сохранённые статьи",
                    articles = repository.feed(),
                )
            }
        }.onFailure { error ->
            _ui.update {
                it.copy(
                    syncing = false,
                    online = false,
                    status = "Офлайн: ${error.message ?: "нет связи"}",
                )
            }
        }
    }
}
