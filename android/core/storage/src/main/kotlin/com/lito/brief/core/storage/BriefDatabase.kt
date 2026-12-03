package com.lito.brief.core.storage

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.Paragraph
import com.lito.brief.core.model.WordEntry
import com.lito.brief.core.model.WordStats
import org.json.JSONArray

class BriefDatabase private constructor(context: Context) : SQLiteOpenHelper(context, "brief.db", null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE articles (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                link TEXT NOT NULL,
                source TEXT NOT NULL,
                category TEXT NOT NULL,
                category_name TEXT NOT NULL,
                published TEXT,
                ts INTEGER NOT NULL,
                summary TEXT,
                image TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_articles_ts ON articles(ts DESC)")
        db.execSQL("CREATE INDEX idx_articles_category ON articles(category)")
        db.execSQL(
            """
            CREATE TABLE paragraphs (
                article_id TEXT NOT NULL,
                ordinal INTEGER NOT NULL,
                type TEXT NOT NULL,
                text TEXT NOT NULL,
                src TEXT,
                alt TEXT,
                caption TEXT,
                PRIMARY KEY (article_id, ordinal)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE words (
                key TEXT PRIMARY KEY,
                word TEXT NOT NULL,
                translation TEXT NOT NULL,
                pos TEXT,
                alternatives TEXT,
                transcription TEXT,
                encounters INTEGER NOT NULL DEFAULT 1,
                taps INTEGER NOT NULL DEFAULT 0,
                bonus INTEGER NOT NULL DEFAULT 0,
                first_seen INTEGER NOT NULL,
                last_seen INTEGER NOT NULL,
                category TEXT,
                sentence TEXT,
                manual INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE word_stats (
                key TEXT PRIMARY KEY,
                strength INTEGER NOT NULL DEFAULT 0,
                streak INTEGER NOT NULL DEFAULT 0,
                lapses INTEGER NOT NULL DEFAULT 0,
                correct INTEGER NOT NULL DEFAULT 0,
                wrong INTEGER NOT NULL DEFAULT 0,
                due INTEGER NOT NULL DEFAULT 0,
                last INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT)")
        db.execSQL(
            """
            CREATE TABLE favorites (
                article_id TEXT PRIMARY KEY,
                ts INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS favorites (
                    article_id TEXT PRIMARY KEY,
                    ts INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    fun replaceArticles(articles: List<Article>) {
        writableDatabase.let { db ->
            db.beginTransaction()
            try {
                // Keep older rows: they are the offline archive and may still be
                // referenced by favorites. Fresh rows replace their previous copy.
                articles.forEach { article ->
                    db.insertWithOnConflict("articles", null, article.toValues(), SQLiteDatabase.CONFLICT_REPLACE)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun articles(category: String = "all", query: String? = null): List<Article> {
        val args = mutableListOf<String>()
        var where = "1=1"
        if (category != "all") {
            where += " AND category = ?"
            args += category
        }
        if (!query.isNullOrBlank()) {
            where += " AND (title LIKE ? OR summary LIKE ? OR source LIKE ?)"
            val like = "%${query.trim()}%"
            args += like
            args += like
            args += like
        }
        val sql = "SELECT * FROM articles WHERE $where ORDER BY ts DESC LIMIT 400"
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            return mutableListOf<Article>().also { list ->
                while (cursor.moveToNext()) list += cursor.toArticle()
            }
        }
    }

    fun article(id: String): Article? =
        readableDatabase.rawQuery("SELECT * FROM articles WHERE id = ?", arrayOf(id)).use { cursor ->
            if (cursor.moveToNext()) cursor.toArticle() else null
        }

    fun articlesByIds(ids: Collection<String>): List<Article> {
        if (ids.isEmpty()) return emptyList()
        val placeholders = ids.joinToString(",") { "?" }
        readableDatabase.rawQuery(
            "SELECT * FROM articles WHERE id IN ($placeholders) ORDER BY ts DESC",
            ids.toTypedArray(),
        ).use { cursor ->
            return mutableListOf<Article>().also { list ->
                while (cursor.moveToNext()) list += cursor.toArticle()
            }
        }
    }

    fun saveDetail(detail: ArticleDetail) {
        writableDatabase.let { db ->
            db.beginTransaction()
            try {
                db.delete("paragraphs", "article_id = ?", arrayOf(detail.id))
                detail.paragraphs.forEachIndexed { index, paragraph ->
                    val values = android.content.ContentValues().apply {
                        put("article_id", detail.id)
                        put("ordinal", index)
                        put("type", paragraph.type)
                        put("text", paragraph.text)
                        put("src", paragraph.src)
                        put("alt", paragraph.alt)
                        put("caption", paragraph.caption)
                    }
                    db.insert("paragraphs", null, values)
                }
                val origin = if (detail.partial) "partial" else if (detail.fromFeed) "feed" else "full"
                val metaValues = android.content.ContentValues().apply {
                    put("key", "detail:${detail.id}")
                    put("value", origin)
                }
                db.insertWithOnConflict("meta", null, metaValues, SQLiteDatabase.CONFLICT_REPLACE)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun detail(id: String): ArticleDetail? {
        val article = article(id) ?: return null
        val paragraphs = readableDatabase.rawQuery(
            "SELECT * FROM paragraphs WHERE article_id = ? ORDER BY ordinal",
            arrayOf(id),
        ).use { cursor ->
            mutableListOf<Paragraph>().also { list ->
                while (cursor.moveToNext()) {
                    list += Paragraph(
                        type = cursor.getString(cursor.getColumnIndexOrThrow("type")),
                        text = cursor.getString(cursor.getColumnIndexOrThrow("text")),
                        src = cursor.getString(cursor.getColumnIndexOrThrow("src")),
                        alt = cursor.getString(cursor.getColumnIndexOrThrow("alt")),
                        caption = cursor.getString(cursor.getColumnIndexOrThrow("caption")),
                    )
                }
            }
        }
        if (paragraphs.isEmpty()) return null
        val origin = getMeta("detail:$id")
        return ArticleDetail(
            id = id,
            paragraphs = paragraphs,
            partial = origin == "partial",
            fromFeed = origin == "feed",
        )
    }

    fun word(key: String): WordEntry? =
        readableDatabase.rawQuery("SELECT * FROM words WHERE key = ?", arrayOf(key)).use { cursor ->
            if (cursor.moveToNext()) cursor.toWord() else null
        }

    fun words(): List<WordEntry> =
        readableDatabase.rawQuery("SELECT * FROM words ORDER BY last_seen DESC", null).use { cursor ->
            mutableListOf<WordEntry>().also { list ->
                while (cursor.moveToNext()) list += cursor.toWord()
            }
        }

    fun upsertWord(word: WordEntry) {
        writableDatabase.let { db ->
            db.insertWithOnConflict("words", null, word.toValues(), SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun touchWord(key: String, encounter: Boolean, tap: Boolean) {
        writableDatabase.let { db ->
            db.execSQL(
                "UPDATE words SET encounters = encounters + ?, taps = taps + ?, last_seen = ? WHERE key = ?",
                arrayOf<Any>(if (encounter) 1 else 0, if (tap) 1 else 0, System.currentTimeMillis(), key),
            )
        }
    }

    fun deleteWord(key: String) {
        writableDatabase.let { db ->
            db.delete("words", "key = ?", arrayOf(key))
            db.delete("word_stats", "key = ?", arrayOf(key))
        }
    }

    fun setWordBonus(key: String, bonus: Int) {
        writableDatabase.let { db ->
            db.execSQL(
                "UPDATE words SET bonus = ?, last_seen = ? WHERE key = ?",
                arrayOf<Any>(bonus, System.currentTimeMillis(), key),
            )
        }
    }

    fun setWordManual(key: String, manual: Boolean) {
        writableDatabase.let { db ->
            db.execSQL(
                "UPDATE words SET manual = ? WHERE key = ?",
                arrayOf<Any>(if (manual) 1 else 0, key),
            )
        }
    }

    fun wordCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM words", null).use { cursor ->
            if (cursor.moveToNext()) cursor.getInt(0) else 0
        }

    fun favoriteIds(): Set<String> =
        readableDatabase.rawQuery("SELECT article_id FROM favorites ORDER BY ts DESC", null).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }

    fun isFavorite(id: String): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM favorites WHERE article_id = ? LIMIT 1",
            arrayOf(id),
        ).use { it.moveToNext() }

    fun setFavorite(id: String, favorite: Boolean) {
        writableDatabase.let { db ->
            if (favorite) {
                val values = android.content.ContentValues().apply {
                    put("article_id", id)
                    put("ts", System.currentTimeMillis())
                }
                db.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            } else {
                db.delete("favorites", "article_id = ?", arrayOf(id))
            }
        }
    }

    fun replaceFavorites(ids: Collection<String>) {
        writableDatabase.let { db ->
            db.beginTransaction()
            try {
                db.delete("favorites", null, null)
                val now = System.currentTimeMillis()
                ids.forEachIndexed { index, id ->
                    val values = android.content.ContentValues().apply {
                        put("article_id", id)
                        put("ts", now - index)
                    }
                    db.insertWithOnConflict("favorites", null, values, SQLiteDatabase.CONFLICT_REPLACE)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun clearFavorites() {
        writableDatabase.let { it.delete("favorites", null, null) }
    }

    fun stats(key: String): WordStats? =
        readableDatabase.rawQuery("SELECT * FROM word_stats WHERE key = ?", arrayOf(key)).use { cursor ->
            if (cursor.moveToNext()) {
                WordStats(
                    strength = cursor.getInt(cursor.getColumnIndexOrThrow("strength")),
                    streak = cursor.getInt(cursor.getColumnIndexOrThrow("streak")),
                    lapses = cursor.getInt(cursor.getColumnIndexOrThrow("lapses")),
                    correct = cursor.getInt(cursor.getColumnIndexOrThrow("correct")),
                    wrong = cursor.getInt(cursor.getColumnIndexOrThrow("wrong")),
                    due = cursor.getLong(cursor.getColumnIndexOrThrow("due")),
                    last = cursor.getLong(cursor.getColumnIndexOrThrow("last")),
                )
            } else null
        }

    fun saveStats(key: String, stats: WordStats) {
        writableDatabase.let { db ->
            val values = android.content.ContentValues().apply {
                put("key", key)
                put("strength", stats.strength)
                put("streak", stats.streak)
                put("lapses", stats.lapses)
                put("correct", stats.correct)
                put("wrong", stats.wrong)
                put("due", stats.due)
                put("last", stats.last)
            }
            db.insertWithOnConflict("word_stats", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getMeta(key: String): String? =
        readableDatabase.rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use { cursor ->
            if (cursor.moveToNext()) cursor.getString(0) else null
        }

    fun setMeta(key: String, value: String) {
        writableDatabase.let { db ->
            val values = android.content.ContentValues().apply {
                put("key", key)
                put("value", value)
            }
            db.insertWithOnConflict("meta", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    private fun Article.toValues() = android.content.ContentValues().apply {
        put("id", id)
        put("title", title)
        put("link", link)
        put("source", source)
        put("category", category)
        put("category_name", categoryName)
        put("published", published)
        put("ts", ts)
        put("summary", summary)
        put("image", image)
    }

    private fun WordEntry.toValues() = android.content.ContentValues().apply {
        put("key", key)
        put("word", word)
        put("translation", translation)
        put("pos", pos)
        put("alternatives", JSONArray(alternatives).toString())
        put("transcription", transcription)
        put("encounters", encounters)
        put("taps", taps)
        put("bonus", bonus)
        put("first_seen", firstSeen)
        put("last_seen", lastSeen)
        put("category", category)
        put("sentence", sentence)
        put("manual", if (manual) 1 else 0)
    }

    private fun Cursor.toArticle() = Article(
        id = getString(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        link = getString(getColumnIndexOrThrow("link")),
        source = getString(getColumnIndexOrThrow("source")),
        category = getString(getColumnIndexOrThrow("category")),
        categoryName = getString(getColumnIndexOrThrow("category_name")),
        published = getString(getColumnIndexOrThrow("published")),
        ts = getLong(getColumnIndexOrThrow("ts")),
        summary = getString(getColumnIndexOrThrow("summary")),
        image = getString(getColumnIndexOrThrow("image")),
    )

    private fun Cursor.toWord(): WordEntry {
        val alts = mutableListOf<String>()
        val raw = getString(getColumnIndexOrThrow("alternatives"))
        if (!raw.isNullOrBlank()) {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) alts += array.optString(i)
        }
        return WordEntry(
            key = getString(getColumnIndexOrThrow("key")),
            word = getString(getColumnIndexOrThrow("word")),
            translation = getString(getColumnIndexOrThrow("translation")),
            pos = getString(getColumnIndexOrThrow("pos")),
            alternatives = alts,
            transcription = getString(getColumnIndexOrThrow("transcription")),
            encounters = getInt(getColumnIndexOrThrow("encounters")),
            taps = getInt(getColumnIndexOrThrow("taps")),
            bonus = getInt(getColumnIndexOrThrow("bonus")),
            firstSeen = getLong(getColumnIndexOrThrow("first_seen")),
            lastSeen = getLong(getColumnIndexOrThrow("last_seen")),
            category = getString(getColumnIndexOrThrow("category")),
            sentence = getString(getColumnIndexOrThrow("sentence")),
            manual = getInt(getColumnIndexOrThrow("manual")) == 1,
        )
    }

    companion object {
        private const val DB_VERSION = 2

        @Volatile
        private var instance: BriefDatabase? = null

        fun get(context: Context): BriefDatabase =
            instance ?: synchronized(this) {
                instance ?: BriefDatabase(context.applicationContext).also { instance = it }
            }
    }
}
