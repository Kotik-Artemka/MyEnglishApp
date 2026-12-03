package com.lito.brief.feature.vocabulary

import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.model.WordEntry
import com.lito.brief.core.model.WordSense
import com.lito.brief.core.model.WordStats
import com.lito.brief.core.storage.BriefDatabase
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

data class WordWithLevel(
    val word: WordEntry,
    val level: Int,
    val score: Int,
)

data class PortfolioStats(
    val entries: List<WordWithLevel> = emptyList(),
    val points: Int = 0,
    val level: Int = 1,
    val progress: Int = 0,
    val today: Int = 0,
    val byLevel: Map<Int, Int> = emptyMap(),
)

class VocabularyRepository(
    private val db: BriefDatabase,
    private val dictionary: OfflineDictionary,
) {
    fun words(query: String = ""): List<WordEntry> =
        db.words().filter {
            query.isBlank() || it.word.contains(query, ignoreCase = true) ||
                it.translation.contains(query, ignoreCase = true) ||
                it.category.orEmpty().contains(query, ignoreCase = true)
        }

    fun portfolio(): PortfolioStats {
        val entries = db.words().map { word ->
            val score = word.encounters + word.bonus
            WordWithLevel(word = word, level = levelOf(score), score = score)
        }.sortedWith(
            compareByDescending<WordWithLevel> { it.level }
                .thenByDescending { it.score }
                .thenByDescending { it.word.lastSeen },
        )
        val points = entries.sumOf { it.level * 10 }
        val level = points / 100 + 1
        val progress = points % 100
        val dayStart = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val today = entries.count { it.word.firstSeen >= dayStart }
        val byLevel = (1..6).associateWith { value -> entries.count { it.level == value } }
        return PortfolioStats(
            entries = entries,
            points = points,
            level = level,
            progress = progress,
            today = today,
            byLevel = byLevel,
        )
    }

    fun stats(key: String): WordStats = db.stats(key) ?: WordStats()

    fun dueWords(): List<WordEntry> {
        val now = System.currentTimeMillis()
        return db.words().filter { stats(it.key).due <= now }
    }

    fun addManual(raw: String, rawTranslation: String, rawCategory: String): WordEntry? {
        val word = raw.trim()
        if (word.isEmpty()) return null
        val lookup = dictionary.lookup(word)
        val translation = rawTranslation.trim().ifBlank { lookup?.translation.orEmpty() }
        if (translation.isBlank()) return null
        val sense = WordSense(
            word = lookup?.word ?: word,
            translation = translation,
            pos = lookup?.pos,
            transcription = lookup?.transcription,
            alternatives = lookup?.alternatives ?: emptyList(),
            source = if (lookup != null) "offline" else "manual",
        )
        return save(
            sense = sense,
            category = rawCategory.trim().ifBlank { null },
            sentence = null,
            manual = true,
        )
    }

    fun save(
        sense: WordSense,
        category: String?,
        sentence: String?,
        manual: Boolean = false,
    ): WordEntry {
        val key = dictionary.normalize(sense.word).ifBlank { dictionary.normalize(sense.translation) }
        val existing = db.word(key)
        val now = System.currentTimeMillis()
        val entry = existing?.copy(
            word = sense.word,
            translation = sense.translation,
            pos = sense.pos ?: existing.pos,
            alternatives = sense.alternatives.ifEmpty { existing.alternatives },
            transcription = sense.transcription ?: existing.transcription,
            lastSeen = now,
            category = category ?: existing.category,
            sentence = sentence ?: existing.sentence,
            manual = existing.manual || manual,
        ) ?: WordEntry(
            key = key,
            word = sense.word,
            translation = sense.translation,
            pos = sense.pos,
            alternatives = sense.alternatives,
            transcription = sense.transcription,
            firstSeen = now,
            lastSeen = now,
            category = category,
            sentence = sentence,
            manual = manual,
        )
        db.upsertWord(entry)
        return entry
    }

    fun remove(key: String) = db.deleteWord(key)

    fun setBonus(key: String, bonus: Int) = db.setWordBonus(key, bonus)

    fun review(key: String, correct: Boolean): WordStats {
        val previous = stats(key)
        val now = System.currentTimeMillis()
        val next = if (correct) {
            val strength = min(5, max(1, previous.strength + 1))
            val intervalDays = when (strength) {
                1 -> 1
                2 -> 2
                3 -> 4
                4 -> 7
                else -> 14
            }
            previous.copy(
                strength = strength,
                streak = previous.streak + 1,
                correct = previous.correct + 1,
                due = now + intervalDays * DAY_MS,
                last = now,
            )
        } else {
            previous.copy(
                strength = max(0, previous.strength - 1),
                streak = 0,
                lapses = previous.lapses + 1,
                wrong = previous.wrong + 1,
                due = now + 10 * 60 * 1000L,
                last = now,
            )
        }
        db.saveStats(key, next)
        return next
    }

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private val LEVEL_UP = intArrayOf(3, 7, 12, 20, 32)

        fun levelOf(score: Int): Int {
            var level = 1
            for (step in LEVEL_UP) {
                if (score >= step) level += 1
            }
            return level.coerceAtMost(6)
        }
    }
}
