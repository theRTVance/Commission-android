package com.rtvance.commission.data.settings

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Runtime config only; the real server address is never hardcoded (handoff T16). */
class ServerSettings(private val store: KeyValueStore) {
    /** Always `scheme://host[:port]/api/`, or null if not configured. */
    val baseUrl: String? get() = store.get(KEY_BASE)
    val baseHttpUrl: HttpUrl? get() = baseUrl?.toHttpUrlOrNull()

    var deviceKey: String?
        get() = store.get(KEY_DEVICE)
        set(v) = store.put(KEY_DEVICE, v)

    /** Returns false if the input is not a usable address. */
    fun setBaseUrlFromInput(input: String): Boolean {
        val n = normalize(input) ?: return false
        store.put(KEY_BASE, n)
        return true
    }

    companion object {
        private const val KEY_BASE = "base_url"
        private const val KEY_DEVICE = "device_key"

        fun normalize(input: String): String? {
            val t = input.trim()
            if (t.isEmpty()) return null
            val withScheme = if (t.contains("://")) t else "http://$t"
            val parsed = withScheme.toHttpUrlOrNull() ?: return null
            // Anything outside the home network is upgraded to https (also when typed as http://); only private
            // addresses may stay plain http, because a server on the LAN often has no certificate.
            val scheme = if (isPrivateHost(parsed.host)) parsed.scheme else "https"
            val url = if (scheme == parsed.scheme) parsed else withScheme.replaceFirst(Regex("^[a-zA-Z]+://"), "https://").toHttpUrlOrNull() ?: return null
            val explicitPort = !(parsed.port == HttpUrl.defaultPort(parsed.scheme))
            val port = if (explicitPort && url.port != HttpUrl.defaultPort(url.scheme)) ":${url.port}" else ""
            return "$scheme://${url.host}$port/api/"
        }

        /** localhost, .local names, loopback, 10.x, 192.168.x, 172.16-31.x, 169.254.x. */
        fun isPrivateHost(host: String): Boolean {
            val h = host.lowercase()
            if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) return true
            val p = h.split('.').mapNotNull { it.toIntOrNull() }
            if (p.size != 4 || h.split('.').size != 4) return false
            return p[0] == 10 || p[0] == 127 || (p[0] == 192 && p[1] == 168) ||
                (p[0] == 172 && p[1] in 16..31) || (p[0] == 169 && p[1] == 254)
        }
    }
}
