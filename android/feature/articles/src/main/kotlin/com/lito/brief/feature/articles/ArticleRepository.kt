package com.lito.brief.feature.articles

import com.lito.brief.core.dictionary.OfflineDictionary
import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.Paragraph
import com.lito.brief.core.model.WordEntry
import com.lito.brief.core.model.WordSense
import com.lito.brief.core.network.BriefApi
import com.lito.brief.core.network.EndpointDiscovery
import com.lito.brief.core.network.SessionStore
import com.lito.brief.core.storage.BriefDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class ArticleRepository(
    private val api: BriefApi,
    private val endpoints: EndpointDiscovery,
    private val db: BriefDatabase,
    private val dictionary: OfflineDictionary,
    private val session: SessionStore,
) {
    fun feed(category: String = "all", query: String? = null): List<Article> =
        db.articles(category, query)

    fun article(id: String): Article? = db.article(id)

    fun articlesByIds(ids: Collection<String>): List<Article> = db.articlesByIds(ids)

    fun favorites(): Set<String> = db.favoriteIds()

    fun isFavorite(id: String): Boolean = db.isFavorite(id)

    fun setFavoriteLocal(id: String, favorite: Boolean) = db.setFavorite(id, favorite)

    fun isLoggedIn(): Boolean = session.isLoggedIn()

    fun username(): String? = session.username()

    fun cachedHook(id: String): String? = db.getMeta("hook:$id")

    suspend fun loadHooks(base: String, ids: List<String>): Map<String, String> =
        withContext(Dispatchers.IO) {
            val fresh = runCatching { api.hooks(base, ids) }.getOrDefault(emptyMap())
            fresh.forEach { (id, value) -> db.setMeta("hook:$id", value) }
            fresh
        }

    suspend fun sync(base: String?): Int = withContext(Dispatchers.IO) {
        if (base == null) return@withContext 0
        val remote = api.articles(base)
        if (remote.isEmpty()) return@withContext 0
        db.replaceArticles(remote)
        db.setMeta("last_sync", System.currentTimeMillis().toString())
        remote.size
    }

    /**
     * Background prefetch. It never blocks the feed and never reports a visible
     * progress state: the UI keeps showing cached cards while this warms the cache.
     */
    suspend fun prefetchDetails(
        base: String?,
        ids: List<String>,
        limit: Int = PREFETCH_LIMIT,
    ): List<String> = withContext(Dispatchers.IO) {
        if (base == null) return@withContext emptyList()
        val missing = ids.take(limit).filter { db.detail(it) == null }
        if (missing.isEmpty()) return@withContext emptyList()
        val semaphore = Semaphore(PREFETCH_PARALLEL)
        val saved = java.util.Collections.synchronizedList(mutableListOf<String>())
        supervisorScope {
            missing.map { id ->
                async {
                    semaphore.withPermit {
                        runCatching { api.article(base, id) }
                            .onSuccess { detail ->
                                db.saveDetail(detail)
                                saved += id
                            }
                    }
                }
            }.forEach { it.await() }
        }
        saved.toList()
    }

    fun detail(id: String): ArticleDetail? {
        val local = db.detail(id)
        if (local != null) return local
        val article = db.article(id) ?: return null
        val summary = article.summary.orEmpty().trim()
        if (summary.isEmpty()) return null
        val paragraph = Paragraph(type = "p", text = summary)
        return ArticleDetail(id = id, paragraphs = listOf(paragraph), partial = true)
    }

    suspend fun refreshDetail(id: String, base: String?): ArticleDetail? = withContext(Dispatchers.IO) {
        if (base != null) {
            val fresh = runCatching { api.article(base, id) }.getOrNull()
            if (fresh != null) {
                db.saveDetail(fresh)
            }
        }
        detail(id)
    }

    suspend fun lookupWord(raw: String, sentence: String? = null, base: String? = null): WordSense? =
        withContext(Dispatchers.IO) {
            val offline = runCatching { dictionary.lookup(raw) }.getOrNull()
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

    suspend fun translateText(raw: String, base: String?): WordSense? = withContext(Dispatchers.IO) {
        val single = Regex("^[A-Za-z][A-Za-z0-9'’\\-]*$").matches(raw.trim())
        if (single) return@withContext lookupWord(raw, null, base)
        val translated = translateSentence(raw, base)
        if (translated.isBlank()) null else WordSense(
            word = raw.trim(),
            translation = translated,
            source = if (base != null) "remote" else "offline",
        )
    }

    fun rememberWord(
        sense: WordSense,
        category: String?,
        sentence: String? = null,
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

    fun word(key: String): WordEntry? = db.word(key)

    fun wordCount(): Int = db.wordCount()

    fun portfolioLevel(): Int {
        val points = db.words().sumOf { word ->
            var level = 1
            val score = word.encounters + word.bonus
            for (step in LEVEL_UP) {
                if (score >= step) level += 1
            }
            level.coerceAtMost(6) * 10
        }
        return points / 100 + 1
    }

    fun setWordBonus(key: String, bonus: Int) = db.setWordBonus(key, bonus)

    fun removeWord(key: String) = db.deleteWord(key)

    fun registerEncounters(detail: ArticleDetail) {
        val known = db.words().associateBy { dictionary.normalize(it.word) }
        if (known.isEmpty()) return
        val text = detail.paragraphs.joinToString(" ") { it.text }
        dictionary.tokenize(text).distinct().forEach { token ->
            if (known.containsKey(token)) {
                runCatching { db.touchWord(token, encounter = true, tap = false) }
            }
        }
    }

    fun base(): String? = endpoints.cached()?.baseUrl

    suspend fun detect(): Boolean = api.detect() != null

    suspend fun refreshFavorites(base: String?): Set<String> = withContext(Dispatchers.IO) {
        if (base == null || !session.isLoggedIn()) return@withContext favorites()
        val ids = runCatching { api.favorites(base) }.getOrElse { return@withContext favorites() }
        db.replaceFavorites(ids)
        db.favoriteIds()
    }

    suspend fun pushFavorite(base: String?, id: String, favorite: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (base == null || !session.isLoggedIn()) return@withContext false
            api.setFavorite(base, id, favorite)
        }

    companion object {
        private const val PREFETCH_LIMIT = 24
        private const val PREFETCH_PARALLEL = 3
        private val LEVEL_UP = intArrayOf(3, 7, 12, 20, 32)
    }
}
