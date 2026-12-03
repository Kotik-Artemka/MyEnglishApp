package com.lito.brief.core.model

data class Article(
    val id: String,
    val title: String,
    val link: String,
    val source: String,
    val category: String,
    val categoryName: String,
    val published: String?,
    val ts: Long,
    val summary: String?,
    val image: String?,
)

data class Paragraph(
    val type: String,
    val text: String,
    val src: String? = null,
    val alt: String? = null,
    val caption: String? = null,
)

data class ArticleDetail(
    val id: String,
    val paragraphs: List<Paragraph>,
    val partial: Boolean = false,
    val fromFeed: Boolean = false,
)

data class WordSense(
    val word: String,
    val translation: String,
    val pos: String? = null,
    val transcription: String? = null,
    val alternatives: List<String> = emptyList(),
    val past: String? = null,
    val participle: String? = null,
    val context: String? = null,
    val source: String = "offline",
)

data class RemoteUser(
    val id: String,
    val username: String,
)

data class AuthResult(
    val ok: Boolean,
    val user: RemoteUser? = null,
    val token: String? = null,
    val error: String? = null,
    val status: Int = 0,
)

data class WordEntry(
    val key: String,
    val word: String,
    val translation: String,
    val pos: String? = null,
    val alternatives: List<String> = emptyList(),
    val transcription: String? = null,
    val encounters: Int = 1,
    val taps: Int = 0,
    val bonus: Int = 0,
    val firstSeen: Long = System.currentTimeMillis(),
    val lastSeen: Long = System.currentTimeMillis(),
    val category: String? = null,
    val sentence: String? = null,
    val manual: Boolean = false,
)

data class WordStats(
    val strength: Int = 0,
    val streak: Int = 0,
    val lapses: Int = 0,
    val correct: Int = 0,
    val wrong: Int = 0,
    val due: Long = 0L,
    val last: Long = 0L,
)

data class RemoteEndpoint(
    val name: String,
    val baseUrl: String,
    val kind: Kind,
) {
    enum class Kind { DOMAIN, LAN, TAILSCALE, MANUAL }
}

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val sha256: String = "",
    val size: Long = 0L,
    val changelog: String = "",
    val published: String = "",
    val minSdk: Int = 26,
    val mandatory: Boolean = false,
)

data class InstalledVersion(
    val versionCode: Int,
    val versionName: String,
)
