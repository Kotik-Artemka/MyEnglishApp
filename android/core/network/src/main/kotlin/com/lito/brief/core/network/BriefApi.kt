package com.lito.brief.core.network

import com.lito.brief.core.model.Article
import com.lito.brief.core.model.ArticleDetail
import com.lito.brief.core.model.AuthResult
import com.lito.brief.core.model.Paragraph
import com.lito.brief.core.model.RemoteEndpoint
import com.lito.brief.core.model.RemoteUser
import com.lito.brief.core.model.UpdateInfo
import com.lito.brief.core.model.WordSense
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class BriefApi(
    private val endpoints: EndpointDiscovery,
    private val session: SessionStore,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val probe = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun detect(onAttempt: (String) -> Unit = {}): RemoteEndpoint? = withContext(Dispatchers.IO) {
        for (endpoint in endpoints.candidates()) {
            onAttempt(endpoint.name)
            val ok = runCatching { health(endpoint.baseUrl) }.getOrDefault(false)
            if (ok) {
                endpoints.save(endpoint)
                return@withContext endpoint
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

    suspend fun hooks(base: String, ids: List<String>): Map<String, String> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext emptyMap()
            val query = ids.take(30).joinToString(",") { encode(it) }
            val json = getJson("$base/api/hooks?ids=$query")
            val hooks = json.optJSONObject("hooks") ?: return@withContext emptyMap()
            buildMap {
                hooks.keys().forEach { key ->
                    val value = hooks.optString(key, "").trim()
                    if (value.isNotEmpty()) put(key, value)
                }
            }
        }

    suspend fun translateWord(base: String, word: String, context: String? = null): WordSense? =
        withContext(Dispatchers.IO) {
            val ctx = if (context.isNullOrBlank()) "" else "&ctx=${encode(context)}"
            val json = getJson("$base/api/translate?mode=word&q=${encode(word)}$ctx")
            val translation = json.optString("translation", "").trim()
            val gloss = json.optString("context", "").trim()
            val chosen = gloss.ifBlank { translation }
            if (chosen.isEmpty()) return@withContext null
            val alts = json.optJSONArray("alts")
            val variants = buildList {
                if (gloss.isNotBlank() && translation.isNotBlank()) add(translation)
                if (alts != null) {
                    for (i in 0 until alts.length()) {
                        alts.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }.distinct()
            WordSense(
                word = word.lowercase(),
                translation = chosen,
                pos = json.optString("pos", "").ifBlank { null },
                alternatives = variants.take(8),
                context = gloss.ifBlank { null },
                source = "remote",
            )
        }

    suspend fun translateSentence(base: String, sentence: String): String? =
        withContext(Dispatchers.IO) {
            val json = getJson("$base/api/translate?mode=sentence&q=${encode(sentence)}")
            json.optString("translation", "").ifBlank { null }
        }

    suspend fun register(base: String, username: String, password: String): AuthResult =
        withContext(Dispatchers.IO) {
            authRequest("$base/api/register", username, password)
        }

    suspend fun login(base: String, username: String, password: String): AuthResult =
        withContext(Dispatchers.IO) {
            authRequest("$base/api/login", username, password)
        }

    suspend fun logout(base: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val (_, json) = postJson("$base/api/logout", JSONObject())
            json.optBoolean("ok", true)
        }.getOrDefault(false)
    }

    suspend fun me(base: String): RemoteUser? = withContext(Dispatchers.IO) {
        runCatching {
            val json = getJson("$base/api/me")
            json.optJSONObject("user")?.toUser()
        }.getOrNull()
    }

    suspend fun favorites(base: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = getJson("$base/api/favorites")
            val array = json.optJSONArray("article_ids") ?: JSONArray()
            (0 until array.length()).mapNotNull { array.optString(it, null) }
        }.getOrDefault(emptyList())
    }

    suspend fun setFavorite(base: String, articleId: String, favorite: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject()
                    .put("article_id", articleId)
                    .put("favorite", favorite)
                val (code, json) = postJson("$base/api/favorite", body)
                code in 200..299 && json.optBoolean("ok", true)
            }.getOrDefault(false)
        }

    suspend fun updateInfo(base: String): UpdateInfo = withContext(Dispatchers.IO) {
        val json = getJson("$base/api/update")
        val code = json.optInt("version_code", json.optInt("versionCode", 0))
        val name = json.optString("version_name", json.optString("versionName", "")).trim()
        val rawUrl = json.optString("url", "").trim()
        val url = when {
            rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
            rawUrl.startsWith("/") -> base.trimEnd('/') + rawUrl
            rawUrl.isNotEmpty() -> base.trimEnd('/') + "/" + rawUrl
            else -> ""
        }
        check(code > 0 && name.isNotEmpty() && url.isNotEmpty()) {
            "Bad update response"
        }
        UpdateInfo(
            versionCode = code,
            versionName = name,
            url = url,
            sha256 = json.optString("sha256", "").trim(),
            size = json.optLong("size", 0L),
            changelog = json.optString("changelog", "").trim(),
            published = json.optString("published", "").trim(),
            minSdk = json.optInt("min_sdk", 26),
            mandatory = json.optBoolean("mandatory", false),
        )
    }

    private fun authRequest(url: String, username: String, password: String): AuthResult {
        return try {
            val body = JSONObject()
                .put("username", username)
                .put("password", password)
            val (code, json) = postJson(url, body)
            val ok = code in 200..299 && json.optBoolean("ok", true)
            if (!ok) {
                AuthResult(
                    ok = false,
                    error = json.optString("error", "").ifBlank { "HTTP $code" },
                    status = code,
                )
            } else {
                val user = json.optJSONObject("user")?.toUser()
                AuthResult(
                    ok = true,
                    user = user,
                    token = json.optString("token", "").ifBlank { null },
                    status = code,
                )
            }
        } catch (error: Exception) {
            AuthResult(ok = false, error = "network", status = 0)
        }
    }

    private fun health(base: String): Boolean {
        val request = Request.Builder()
            .url("$base/api/health")
            .header("User-Agent", "BRIEF-Android/2.2")
            .build()
        probe.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return false
            val body = response.body?.string().orEmpty()
            return runCatching { JSONObject(body).optBoolean("ok", false) }.getOrDefault(false)
        }
    }

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BRIEF-Android/2.2")
            .apply {
                session.token()?.let { header("Authorization", "Bearer $it") }
            }
            .build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} for ${response.request.url}" }
            val body = response.body?.string().orEmpty()
            check(body.isNotBlank()) { "Empty response" }
            return JSONObject(body)
        }
    }

    private fun postJson(url: String, body: JSONObject): Pair<Int, JSONObject> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BRIEF-Android/2.2")
            .apply {
                session.token()?.let { header("Authorization", "Bearer $it") }
            }
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
            return response.code to json
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JSONObject.toUser(): RemoteUser? {
        val name = optString("username", "").trim()
        if (name.isEmpty()) return null
        return RemoteUser(
            id = optString("id", ""),
            username = name,
        )
    }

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
