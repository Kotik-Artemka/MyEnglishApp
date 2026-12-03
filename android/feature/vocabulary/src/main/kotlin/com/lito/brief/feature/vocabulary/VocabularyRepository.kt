package com.lito.brief.feature.vocabulary

import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.model.WordEntry
import com.lito.brief.core.model.WordSense
import com.lito.brief.core.model.WordStats
import com.lito.brief.core.storage.BriefDatabase
import kotlin.math.max
import kotlin.math.min

class VocabularyRepository(
    private val db: BriefDatabase,
    private val dictionary: OfflineDictionary,
) {
    fun words(query: String = ""): List<WordEntry> =
        db.words().filter {
            query.isBlank() || it.word.contains(query, ignoreCase = true) ||
                it.translation.contains(query, ignoreCase = true)
        }

    fun stats(key: String): WordStats = db.stats(key) ?: WordStats()

    fun dueWords(): List<WordEntry> {
        val now = System.currentTimeMillis()
        return db.words().filter { stats(it.key).due <= now }
    }

    fun addManual(raw: String): WordEntry? {
        val sense = dictionary.lookup(raw) ?: return null
        return save(sense, category = null, sentence = null)
    }

    fun save(sense: WordSense, category: String?, sentence: String?): WordEntry {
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
        )
        db.upsertWord(entry)
        return entry
    }

    fun remove(key: String) = db.deleteWord(key)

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
    }
}
