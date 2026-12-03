package com.lito.brief.core.network

import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.Paragraph
import com.lito.brief.core.model.RemoteEndpoint
import com.lito.brief.core.model.WordSense
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class BriefApi(
    private val endpoints: EndpointDiscovery,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun detect(onAttempt: (String) -> Unit = {}): RemoteEndpoint? = withContext(Dispatchers.IO) {
        for (endpoint in endpoints.candidates()) {
            repeat(2) { attempt ->
                onAttempt("${endpoint.name}: попытка ${attempt + 1}/2")
                val ok = runCatching { health(endpoint.baseUrl) }.getOrDefault(false)
                if (ok) {
                    endpoints.save(endpoint)
                    return@withContext endpoint
                }
                if (attempt == 0) Thread.sleep(300)
            }
        }
        null
    }

    suspend fun isOnline(base: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { health(base) }.getOrDefault(false)
    }

    suspend fun articles(base: String): List<Article> = withContext(Dispatchers.IO) {
        val json = getJson("$base/api/articles?cat=all")
        val array = json.optJSONArray("articles") ?: JSONArray()
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.toArticle()
        }
    }

    suspend fun article(base: String, id: String): ArticleDetail = withContext(Dispatchers.IO) {
        val json = getJson("$base/api/article?id=${encode(id)}")
        val blocks = json.optJSONArray("paragraphs") ?: JSONArray()
        ArticleDetail(
            id = id,
            paragraphs = (0 until blocks.length()).mapNotNull { index ->
                blocks.optJSONObject(index)?.toParagraph()
            },
            partial = json.optBoolean("partial", false),
            fromFeed = json.optBoolean("from_feed", false),
        )
    }

    suspend fun translateWord(base: String, word: String, context: String? = null): WordSense? =
        withContext(Dispatchers.IO) {
            val ctx = if (context.isNullOrBlank()) "" else "&ctx=${encode(context)}"
            val json = getJson("$base/api/translate?mode=word&q=${encode(word)}$ctx")
            val translation = json.optString("translation", "").trim()
            if (translation.isEmpty()) return@withContext null
            val gloss = json.optString("context", "").trim().ifBlank { null }
            val alts = json.optJSONArray("alts")
            WordSense(
                word = word.lowercase(),
                translation = gloss ?: translation,
                pos = json.optString("pos", "").ifBlank { null },
                alternatives = if (alts == null) emptyList() else (0 until alts.length()).mapNotNull { alts.optString(it, null) },
                source = "remote",
            )
        }

    suspend fun translateSentence(base: String, sentence: String): String? = withContext(Dispatchers.IO) {
        val json = getJson("$base/api/translate?mode=sentence&q=${encode(sentence)}")
        json.optString("translation", "").ifBlank { null }
    }

    private fun health(base: String): Boolean {
        val json = getJson("$base/api/health")
        return json.optBoolean("ok", false) && json.optInt("articles", 0) > 0
    }

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BRIEF-Android/2.0")
            .build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} for ${response.request.url}" }
            val body = response.body?.string().orEmpty()
            check(body.isNotBlank()) { "Empty response" }
            return JSONObject(body)
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JSONObject.toArticle() = Article(
        id = optString("id", ""),
        title = optString("title", ""),
        link = optString("link", ""),
        source = optString("source", ""),
        category = optString("category", "all"),
        categoryName = optString("category_name", optString("category", "Все")),
        published = optString("published", "").ifBlank { null },
        ts = optLong("ts", 0L),
        summary = optString("summary", "").ifBlank { null },
        image = optString("image", "").ifBlank { null },
    )

    private fun JSONObject.toParagraph() = Paragraph(
        type = optString("t", "p"),
        text = optString("text", ""),
        src = optString("src", "").ifBlank { null },
        alt = optString("alt", "").ifBlank { null },
        caption = optString("caption", "").ifBlank { null },
    )
}
