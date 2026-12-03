package com.lito.brief.core.network

import android.content.Context
import com.lito.brief.core.model.RemoteEndpoint

class EndpointDiscovery(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("brief_endpoints", Context.MODE_PRIVATE)

    fun cached(): RemoteEndpoint? {
        val name = prefs.getString(KEY_NAME, null) ?: return null
        val url = prefs.getString(KEY_URL, null) ?: return null
        val kind = runCatching { RemoteEndpoint.Kind.valueOf(prefs.getString(KEY_KIND, "DOMAIN")!!) }
            .getOrDefault(RemoteEndpoint.Kind.MANUAL)
        return RemoteEndpoint(name, url, kind)
    }

    fun save(endpoint: RemoteEndpoint) {
        prefs.edit()
            .putString(KEY_NAME, endpoint.name)
            .putString(KEY_URL, endpoint.baseUrl)
            .putString(KEY_KIND, endpoint.kind.name)
            .apply()
    }

    fun saveManual(baseUrl: String) {
        val normalized = baseUrl.trim().trimEnd('/')
        save(RemoteEndpoint("Ручной", normalized, RemoteEndpoint.Kind.MANUAL))
    }

    fun clear() = prefs.edit().clear().apply()

    fun candidates(): List<RemoteEndpoint> {
        val defaults = listOf(
            RemoteEndpoint("Домен", "https://brief.litoai.site", RemoteEndpoint.Kind.DOMAIN),
            RemoteEndpoint("Домашний IP", "http://192.168.1.150:8080", RemoteEndpoint.Kind.LAN),
            RemoteEndpoint("Tailscale", "http://100.83.113.123:8080", RemoteEndpoint.Kind.TAILSCALE),
            RemoteEndpoint("Tailscale Funnel", "https://servlito.tail91da29.ts.net", RemoteEndpoint.Kind.TAILSCALE),
        )
        val cached = cached() ?: return defaults
        return (listOf(cached) + defaults).distinctBy { it.baseUrl }
    }

    companion object {
        private const val KEY_NAME = "name"
        private const val KEY_URL = "url"
        private const val KEY_KIND = "kind"
    }
}
