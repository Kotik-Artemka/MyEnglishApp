package com.lito.brief.feature.vocabulary

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.model.WordEntry
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DrillState(
    val cards: List<WordEntry>,
    val index: Int = 0,
    val revealed: Boolean = false,
    val correct: Int = 0,
    val wrong: Int = 0,
    val finished: Boolean = false,
) {
    val current: WordEntry? get() = cards.getOrNull(index)
}

data class VocabularyUiState(
    val words: List<WordEntry> = emptyList(),
    val query: String = "",
    val dueCount: Int = 0,
    val drill: DrillState? = null,
    val manualDialog: Boolean = false,
    val manualError: String? = null,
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

    fun addManual(raw: String) {
        if (raw.isBlank()) return
        viewModelScope.launch {
            val entry = withContext(Dispatchers.IO) { repository.addManual(raw) }
            if (entry == null) {
                _ui.update { it.copy(manualError = "Слово «$raw» не найдено в офлайн-словаре") }
            } else {
                _ui.update { it.copy(manualDialog = false, manualError = null) }
                reload()
            }
        }
    }

    fun openManual() = _ui.update { it.copy(manualDialog = true, manualError = null) }

    fun closeManual() = _ui.update { it.copy(manualDialog = false, manualError = null) }

    fun remove(key: String) {
        repository.remove(key)
        reload()
    }

    fun startDrill() {
        val due = repository.dueWords()
        val cards = if (due.isEmpty()) repository.words() else due
        if (cards.isEmpty()) {
            _ui.update { it.copy(manualError = "Сначала добавь слова в словарь") }
            return
        }
        _ui.update {
            it.copy(
                drill = DrillState(cards = cards.shuffled()),
                manualError = null,
            )
        }
    }

    fun reveal() {
        _ui.update { state ->
            state.drill?.let { drill -> state.copy(drill = drill.copy(revealed = true)) } ?: state
        }
    }

    fun answer(correct: Boolean) {
        val state = _ui.value
        val drill = state.drill ?: return
        val card = drill.current ?: return
        repository.review(card.key, correct)
        val nextCorrect = drill.correct + if (correct) 1 else 0
        val nextWrong = drill.wrong + if (correct) 0 else 1
        val last = drill.index >= drill.cards.lastIndex
        _ui.update {
            it.copy(
                drill = drill.copy(
                    index = if (last) drill.index else drill.index + 1,
                    revealed = false,
                    correct = nextCorrect,
                    wrong = nextWrong,
                    finished = last,
                ),
                dueCount = repository.dueWords().size,
            )
        }
    }

    fun closeDrill() {
        _ui.update { it.copy(drill = null) }
        reload()
    }

    private fun reload() {
        val query = _ui.value.query
        _ui.update {
            it.copy(
                words = repository.words(query),
                dueCount = repository.dueWords().size,
            )
        }
    }
}
