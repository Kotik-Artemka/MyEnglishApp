package com.lito.brief.feature.vocabulary

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import kotlin.random.Random

data class CardsUiState(
    val current: WordWithLevel? = null,
    val choices: List<String> = emptyList(),
    val correct: String = "",
    val picked: String? = null,
    val wasCorrect: Boolean? = null,
    val answeredToday: Int = 0,
    val correctToday: Int = 0,
    val wrongToday: Int = 0,
    val finished: Boolean = false,
    val empty: Boolean = false,
    val message: String? = null,
)

class CardsViewModel(app: Application) : AndroidViewModel(app) {

    private val database = BriefDatabase.get(app)
    private val dictionary = OfflineDictionary.get(app)
    private val repository = VocabularyRepository(database, dictionary)
    private val prefs = app.getSharedPreferences("brief_cards", Application.MODE_PRIVATE)

    private val _ui = MutableStateFlow(CardsUiState())
    val ui: StateFlow<CardsUiState> = _ui

    init {
        resetDayIfNeeded()
        loadNext()
    }

    fun answer(choice: String) {
        val state = _ui.value
        val current = state.current ?: return
        if (state.picked != null) return
        val correct = state.correct
        val ok = choice.trim().equals(correct.trim(), ignoreCase = true)
        repository.review(current.word.key, ok)
        val done = doneSet().apply { add(current.word.key) }
        val answered = state.answeredToday + 1
        val correctCount = state.correctToday + if (ok) 1 else 0
        val wrongCount = state.wrongToday + if (ok) 0 else 1
        prefs.edit()
            .putString(KEY_DATE, today())
            .putStringSet(KEY_DONE, done)
            .putInt(KEY_ANSWERED, answered)
            .putInt(KEY_CORRECT, correctCount)
            .putInt(KEY_WRONG, wrongCount)
            .apply()
        _ui.update {
            it.copy(
                picked = choice,
                wasCorrect = ok,
                answeredToday = answered,
                correctToday = correctCount,
                wrongToday = wrongCount,
            )
        }
    }

    fun next() {
        val state = _ui.value
        if (state.picked == null) return
        if (state.answeredToday >= CARDS_PER_DAY) {
            _ui.update { it.copy(finished = true, current = null) }
            return
        }
        loadNext()
    }

    fun refresh() {
        resetDayIfNeeded()
        loadNext()
    }

    fun consumeMessage() {
        _ui.update { it.copy(message = null) }
    }

    private fun loadNext() {
        val answered = prefs.getInt(KEY_ANSWERED, 0)
        if (answered >= CARDS_PER_DAY) {
            _ui.update {
                it.copy(
                    current = null,
                    choices = emptyList(),
                    finished = true,
                    answeredToday = answered,
                    correctToday = prefs.getInt(KEY_CORRECT, it.correctToday),
                    wrongToday = prefs.getInt(KEY_WRONG, it.wrongToday),
                )
            }
            return
        }
        val stats = repository.portfolio()
        val done = doneSet()
        val available = stats.entries.filter {
            !done.contains(it.word.key) && it.word.translation.isNotBlank()
        }
        if (available.isEmpty()) {
            _ui.update {
                it.copy(
                    current = null,
                    choices = emptyList(),
                    finished = it.answeredToday >= CARDS_PER_DAY,
                    empty = stats.entries.isEmpty(),
                )
            }
            return
        }
        val todayDate = today()
        val weighted = available.maxByOrNull { item ->
            val wordStats = repository.stats(item.word.key)
            val due = wordStats.due == 0L || wordStats.due <= System.currentTimeMillis()
            val wrong = wordStats.wrong + wordStats.lapses
            val right = wordStats.correct
            val probability = if (due) {
                (wrong + 1.0) / (wrong + right + 1.0) + if (wordStats.streak == 0) 0.25 else 0.0
            } else {
                (wrong + 1.0) / (wrong + right + 1.0) * 0.15
            }
            val exposure = 1.0 + minOf(5.0, (item.word.taps + item.word.encounters) * 0.15)
            probability * exposure * (0.7 + Random.nextDouble() * 0.6)
        } ?: available.first()
        val correct = weighted.word.translation.trim()
        val seen = mutableSetOf(correct.lowercase())
        val distractors = stats.entries
            .filter { it.word.key != weighted.word.key }
            .map { it.word.translation.trim() }
            .filter { it.isNotBlank() }
            .shuffled()
            .filter { candidate ->
                val key = candidate.lowercase()
                if (seen.contains(key)) {
                    false
                } else {
                    seen += key
                    true
                }
            }
            .take(3)
        val choices = (listOf(correct) + distractors).shuffled()
        _ui.update {
            it.copy(
                current = weighted,
                choices = choices,
                correct = correct,
                picked = null,
                wasCorrect = null,
                finished = false,
                empty = false,
                answeredToday = prefs.getInt(KEY_ANSWERED, it.answeredToday),
                correctToday = prefs.getInt(KEY_CORRECT, it.correctToday),
                wrongToday = prefs.getInt(KEY_WRONG, it.wrongToday),
                message = if (todayDate == today()) it.message else null,
            )
        }
    }

    private fun resetDayIfNeeded() {
        if (prefs.getString(KEY_DATE, "") != today()) {
            prefs.edit()
                .putString(KEY_DATE, today())
                .putStringSet(KEY_DONE, emptySet())
                .putInt(KEY_ANSWERED, 0)
                .putInt(KEY_CORRECT, 0)
                .putInt(KEY_WRONG, 0)
                .apply()
        }
    }

    private fun doneSet(): MutableSet<String> =
        (prefs.getStringSet(KEY_DONE, emptySet()) ?: emptySet()).toMutableSet()

    private fun today(): String = LocalDate.now().toString()

    companion object {
        private const val CARDS_PER_DAY = 10
        private const val KEY_DATE = "date"
        private const val KEY_DONE = "done"
        private const val KEY_ANSWERED = "answered"
        private const val KEY_CORRECT = "correct"
        private const val KEY_WRONG = "wrong"
    }
}
