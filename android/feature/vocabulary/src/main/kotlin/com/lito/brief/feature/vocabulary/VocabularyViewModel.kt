package com.lito.brief.feature.vocabulary

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VocabularyUiState(
    val query: String = "",
    val filter: String = "all",
    val stats: PortfolioStats = PortfolioStats(),
    val words: List<WordWithLevel> = emptyList(),
    val dueCount: Int = 0,
    val manualDialog: Boolean = false,
    val manualError: String? = null,
    val selected: WordWithLevel? = null,
    val message: String? = null,
)

class VocabularyViewModel(app: Application) : AndroidViewModel(app) {

    private val database: BriefDatabase = BriefDatabase.get(app)
    private val dictionary: OfflineDictionary = OfflineDictionary.get(app)
    private val repository = VocabularyRepository(database, dictionary)

    private val _ui = MutableStateFlow(VocabularyUiState())
    val ui: StateFlow<VocabularyUiState> = _ui

    init {
        reload()
        viewModelScope.launch(Dispatchers.IO) { dictionary.lookup("hello") }
    }

    fun setQuery(value: String) {
        _ui.update { it.copy(query = value) }
        reload()
    }

    fun setFilter(value: String) {
        _ui.update { it.copy(filter = value) }
        reload()
    }

    fun addManual(raw: String, translation: String, category: String) {
        if (raw.isBlank()) return
        viewModelScope.launch {
            val entry = withContext(Dispatchers.IO) {
                repository.addManual(raw, translation, category)
            }
            if (entry == null) {
                _ui.update {
                    it.copy(
                        manualError = "Не удалось добавить «$raw». Укажи перевод или проверь слово.",
                    )
                }
            } else {
                _ui.update {
                    it.copy(
                        manualDialog = false,
                        manualError = null,
                        message = "Добавлено в словарик",
                    )
                }
                reload()
            }
        }
    }

    fun openManual() = _ui.update { it.copy(manualDialog = true, manualError = null) }

    fun closeManual() = _ui.update { it.copy(manualDialog = false, manualError = null) }

    fun openWord(word: WordWithLevel) = _ui.update { it.copy(selected = word) }

    fun dismissWord() = _ui.update { it.copy(selected = null) }

    fun remove(key: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.remove(key) }
            _ui.update { it.copy(selected = null, message = "Слово убрано") }
            reload()
        }
    }

    fun knowWord(key: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.setBonus(key, 3) }
            _ui.update { it.copy(message = "Слово закреплено") }
            reload()
        }
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun reload() {
        val state = _ui.value
        val stats = repository.portfolio()
        val filtered = stats.entries.filter { item ->
            val query = state.query.trim()
            val matchesQuery = query.isBlank() ||
                item.word.word.contains(query, ignoreCase = true) ||
                item.word.translation.contains(query, ignoreCase = true) ||
                item.word.category.orEmpty().contains(query, ignoreCase = true)
            val matchesFilter = when (state.filter) {
                "all" -> true
                "manual" -> item.word.manual
                else -> posGroup(item.word.pos) == state.filter
            }
            matchesQuery && matchesFilter
        }
        _ui.update {
            it.copy(
                stats = stats,
                words = filtered,
                dueCount = repository.dueWords().size,
            )
        }
    }

    companion object {
        fun posGroup(pos: String?): String {
            val value = pos.orEmpty().lowercase()
            return when {
                value.contains("сущ") || value.contains("noun") -> "noun"
                value.contains("глаг") || value.contains("verb") -> "verb"
                value.contains("прил") || value.contains("adj") -> "adj"
                value.contains("нареч") || value.contains("adv") -> "adv"
                value.contains("мест") || value.contains("pron") -> "pron"
                value.contains("числ") || value.contains("num") -> "num"
                value.contains("предлог") || value.contains("prep") -> "prep"
                value.contains("союз") || value.contains("conj") -> "conj"
                value.contains("част") || value.contains("part") -> "part"
                value.contains("межд") || value.contains("interj") -> "interj"
                value.contains("артикл") || value.contains("article") -> "article"
                else -> "other"
            }
        }
    }
}
