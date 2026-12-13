package com.rtvance.commission.data.net

import com.rtvance.commission.data.settings.InMemoryKeyValueStore
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistentCookieJarTest {
    private val url = "http://192.0.2.10:3001/api/auth/login".toHttpUrl()
    private fun cookie(expires: Long = System.currentTimeMillis() + 86_400_000) =
        Cookie.Builder().name("choreboard_session").value("abc123").hostOnlyDomain(url.host)
            .path("/").httpOnly().expiresAt(expires).build()

    @Test fun survivesJarRecreation() {
        val store = InMemoryKeyValueStore()
        PersistentCookieJar(store).saveFromResponse(url, listOf(cookie()))
        val loaded = PersistentCookieJar(store).loadForRequest(url)
        assertEquals(listOf("abc123"), loaded.map { it.value })
    }

    @Test fun expiredCookieIsNotReturned() {
        val jar = PersistentCookieJar(InMemoryKeyValueStore())
        jar.saveFromResponse(url, listOf(cookie(expires = System.currentTimeMillis() - 1000)))
        assertTrue(jar.loadForRequest(url).isEmpty())
    }

    @Test fun scopedToHost() {
        val jar = PersistentCookieJar(InMemoryKeyValueStore())
        jar.saveFromResponse(url, listOf(cookie()))
        assertTrue(jar.loadForRequest("http://192.0.2.99:3001/api/x".toHttpUrl()).isEmpty())
    }

    @Test fun clearRemovesEverything() {
        val store = InMemoryKeyValueStore()
        val jar = PersistentCookieJar(store)
        jar.saveFromResponse(url, listOf(cookie()))
        jar.clear()
        assertTrue(PersistentCookieJar(store).loadForRequest(url).isEmpty())
    }
}
