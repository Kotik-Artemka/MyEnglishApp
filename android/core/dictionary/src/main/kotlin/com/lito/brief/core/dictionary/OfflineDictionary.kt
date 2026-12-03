package com.lito.brief.core.dictionary

import android.content.Context
import com.lito.brief.core.model.WordSense
import org.json.JSONObject

class OfflineDictionary(context: Context) {

    private val appContext = context.applicationContext
    private val data: JSONObject by lazy {
        appContext.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { reader ->
            JSONObject(reader.readText())
        }
    }

    fun lookup(rawWord: String): WordSense? {
        val key = normalize(rawWord)
        if (key.length < 2) return null
        val entries = data.optJSONArray(key) ?: return null
        val entry = entries.optJSONObject(0) ?: return null
        val translations = optStrings(entry, "translation_ru")
        if (translations.isEmpty()) return null
        return WordSense(
            word = key,
            translation = translations.first(),
            pos = optStrings(entry, "part_of_speech").firstOrNull(),
            transcription = optStrings(entry, "transcription").firstOrNull(),
            alternatives = translations.drop(1).take(7),
            past = optStrings(entry, "2").firstOrNull(),
            participle = optStrings(entry, "3").firstOrNull(),
            source = "offline",
        )
    }

    fun tokenize(text: String): List<String> =
        WORD_REGEX.findAll(text).map { it.value.lowercase() }.toList()

    fun glossSentence(sentence: String): String {
        val words = tokenize(sentence)
        if (words.isEmpty()) return ""
        return words.joinToString(" ") { word ->
            lookup(word)?.translation?.let { "$word — $it" } ?: word
        }
    }

    fun normalize(raw: String): String = raw
        .trim()
        .lowercase()
        .removeSuffix("'s")
        .removeSuffix("’s")
        .trim { it !in 'a'..'z' && it !in '0'..'9' && it != '\'' && it != '-' }

    private fun optStrings(entry: JSONObject, key: String): List<String> {
        val array = entry.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optString(it, null) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    companion object {
        private const val ASSET_NAME = "en-ru-dictionary.json"
        private val WORD_REGEX = Regex("[A-Za-z][A-Za-z'’-]{1,}")

        @Volatile
        private var instance: OfflineDictionary? = null

        fun get(context: Context): OfflineDictionary =
            instance ?: synchronized(this) {
                instance ?: OfflineDictionary(context).also { instance = it }
            }
    }
}
