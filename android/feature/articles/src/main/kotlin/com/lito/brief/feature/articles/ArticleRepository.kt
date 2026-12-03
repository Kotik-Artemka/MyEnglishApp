package com.lito.brief.feature.articles

import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.Paragraph
import com.lito.brief.core.model.WordEntry
import com.lito.brief.core.model.WordSense
import com.lito.brief.core.network.BriefApi
import com.lito.brief.core.network.EndpointDiscovery
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class ArticleRepository(
    private val api: BriefApi,
    private val endpoints: EndpointDiscovery,
    private val db: BriefDatabase,
    private val dictionary: OfflineDictionary,
) {
    fun feed(category: String = "all", query: String? = null): List<Article> = db.articles(category, query)

    fun article(id: String): Article? = db.article(id)

    suspend fun sync(base: String?, onProgress: (String) -> Unit = {}): Int = withContext(Dispatchers.IO) {
        if (base == null) return@withContext 0
        onProgress("Загружаю список статей…")
        val remote = api.articles(base)
        if (remote.isEmpty()) return@withContext 0
        db.replaceArticles(remote)

        val limit = remote.take(DETAIL_LIMIT)
        val semaphore = Semaphore(PARALLEL_DETAILS)
        val savedCount = AtomicInteger(0)
        supervisorScope {
            val jobs = limit.map { article ->
                async {
                    semaphore.withPermit {
                        runCatching { api.article(base, article.id) }
                            .onSuccess { detail ->
                                db.saveDetail(detail)
                                registerEncounters(detail)
                                savedCount.incrementAndGet()
                            }
                        onProgress("Статьи: ${savedCount.get()} / ${limit.size}")
                    }
                }
            }
            jobs.forEach { it.await() }
        }
        db.setMeta("last_sync", System.currentTimeMillis().toString())
        onProgress("Готово. Сохранено статей: ${remote.size}, текстов: ${savedCount.get()}")
        remote.size
    }

    fun detail(id: String): ArticleDetail? {
        val local = db.detail(id)
        if (local != null) return local
        val article = db.article(id) ?: return null
        val paragraph = Paragraph(type = "p", text = article.summary.orEmpty())
        return ArticleDetail(id = id, paragraphs = listOf(paragraph), partial = true)
    }

    suspend fun refreshDetail(id: String, base: String?): ArticleDetail? = withContext(Dispatchers.IO) {
        if (base == null) return@withContext detail(id)
        val fresh = runCatching { api.article(base, id) }.getOrNull()
        if (fresh != null) {
            db.saveDetail(fresh)
            registerEncounters(fresh)
        }
        detail(id)
    }

    suspend fun lookupWord(raw: String, sentence: String? = null, base: String? = null): WordSense? =
        withContext(Dispatchers.IO) {
            val offline = dictionary.lookup(raw)
            if (base == null) return@withContext offline
            val remote = runCatching { api.translateWord(base, raw, sentence) }.getOrNull()
            if (remote == null) return@withContext offline
            if (offline == null) return@withContext remote
            remote.copy(
                pos = remote.pos ?: offline.pos,
                transcription = remote.transcription ?: offline.transcription,
                alternatives = (remote.alternatives + offline.alternatives).distinct().take(8),
            )
        }

    suspend fun translateSentence(sentence: String, base: String?): String = withContext(Dispatchers.IO) {
        if (base != null) {
            val remote = runCatching { api.translateSentence(base, sentence) }.getOrNull()
            if (!remote.isNullOrBlank()) return@withContext remote
        }
        dictionary.glossSentence(sentence)
    }

    fun rememberWord(sense: WordSense, category: String?, sentence: String? = null): WordEntry {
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

    fun words(): List<WordEntry> = db.words()

    fun base(): String? = endpoints.cached()?.baseUrl

    suspend fun detect(): Boolean {
        val found = api.detect()
        return found != null
    }

    private fun registerEncounters(detail: ArticleDetail) {
        val known = db.words().associateBy { dictionary.normalize(it.word) }
        if (known.isEmpty()) return
        val text = detail.paragraphs.joinToString(" ") { it.text }
        dictionary.tokenize(text).distinct().forEach { token ->
            if (known.containsKey(token)) {
                runCatching { db.touchWord(token, encounter = true, tap = false) }
            }
        }
    }

    companion object {
        private const val DETAIL_LIMIT = 120
        private const val PARALLEL_DETAILS = 4
    }
}
