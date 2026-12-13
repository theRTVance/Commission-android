package com.rtvance.commission.data.net

import com.rtvance.commission.data.settings.KeyValueStore
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * The server session is an HttpOnly cookie, not a token (handoff section 3, T10). This jar is
 * host-scoped and survives process death, so the user stays signed in.
 */
class PersistentCookieJar(private val store: KeyValueStore) : CookieJar {
    private val lock = Any()
    private val byHost: MutableMap<String, MutableList<Cookie>> = load()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            val list = byHost.getOrPut(url.host) { ArrayList() }
            for (c in cookies) {
                list.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
                list.add(c)
            }
            persist()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val list = byHost[url.host] ?: return emptyList()
        val before = list.size
        list.removeAll { it.expiresAt < now }
        if (list.size != before) persist()
        list.filter { it.matches(url) }
    }

    fun clear() = synchronized(lock) {
        byHost.clear()
        persist()
    }

    private fun persist() {
        val sb = StringBuilder()
        for ((host, list) in byHost) for (c in list) {
            sb.append(host).append(SEP).append(c.name).append(SEP).append(c.value).append(SEP)
                .append(c.expiresAt).append(SEP).append(c.domain).append(SEP).append(c.path).append(SEP)
                .append(c.secure).append(SEP).append(c.httpOnly).append(SEP).append(c.hostOnly).append('\n')
        }
        store.put(KEY, sb.toString())
    }

    private fun load(): MutableMap<String, MutableList<Cookie>> {
        val out = HashMap<String, MutableList<Cookie>>()
        val raw = store.get(KEY) ?: return out
        for (line in raw.split('\n')) {
            val p = line.split(SEP)
            if (p.size < 9) continue
            val exp = p[3].toLongOrNull() ?: continue
            val b = Cookie.Builder().name(p[1]).value(p[2]).expiresAt(exp).path(p[5])
            if (p[8].toBoolean()) b.hostOnlyDomain(p[4]) else b.domain(p[4])
            if (p[6].toBoolean()) b.secure()
            if (p[7].toBoolean()) b.httpOnly()
            out.getOrPut(p[0]) { ArrayList() }.add(b.build())
        }
        return out
    }

    private companion object {
        const val KEY = "cookies"
        const val SEP = '\t'
    }
}
