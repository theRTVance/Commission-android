package com.rtvance.commission.data.net

import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.Response

enum class LogType(val icon: String) { LOG("📝"), WARN("⚠️"), ERROR("❌"), API("🌐") }

data class LogEntry(val id: Long, val type: LogType, val text: String, val ts: Long)

/**
 * useAdminLogger.js: a 1000-entry circular buffer of what the app did, shown in the Admin tab.
 * The PWA hooks console/fetch/clicks; natively there is no console, so we record API calls plus
 * the messages the Admin tools write themselves. Nothing is recorded unless Developer Mode is on.
 */
class AdminLog(private val enabled: () -> Boolean = { true }, private val now: () -> Long = System::currentTimeMillis) {
    private var nextId = 0L
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun add(type: LogType, text: String) {
        if (!enabled()) return
        synchronized(this) {
            val next = _entries.value + LogEntry(nextId++, type, text, now())
            _entries.value = if (next.size > MAX_ENTRIES) next.takeLast(MAX_ENTRIES) else next
        }
    }

    fun clear() { _entries.value = emptyList() }

    companion object { const val MAX_ENTRIES = 1000 }
}

/** fetch interception: "→ GET /path" then "← 200 GET /path (12ms)", or an error line when the call dies. */
class LogInterceptor(private val log: AdminLog) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val short = req.url.encodedPath.removePrefix("/api").let { if (req.url.encodedQuery != null) "$it?${req.url.encodedQuery}" else it }
        log.add(LogType.API, "→ ${req.method} $short")
        val start = System.currentTimeMillis()
        try {
            val res = chain.proceed(req)
            log.add(LogType.API, "← ${res.code} ${req.method} $short (${System.currentTimeMillis() - start}ms)")
            return res
        } catch (e: IOException) {
            log.add(LogType.ERROR, "✗ ${req.method} $short failed (${System.currentTimeMillis() - start}ms): ${e.message}")
            throw e
        }
    }
}
