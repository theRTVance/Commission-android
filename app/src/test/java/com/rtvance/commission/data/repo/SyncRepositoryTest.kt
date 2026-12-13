package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.buildApi
import com.rtvance.commission.data.net.AuthEvents
import com.rtvance.commission.data.net.PersistentCookieJar
import com.rtvance.commission.data.net.buildHttpClient
import com.rtvance.commission.data.settings.InMemoryKeyValueStore
import com.rtvance.commission.data.settings.ServerSettings
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SyncRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: SyncRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        repo = SyncRepository(buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore()))), Timeouts(readMs = 2000))
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun ok(body: String, etag: String) =
        MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setHeader("ETag", etag).setBody(body)

    @Test fun readsTheStampsAndSendsTheEtagBackSoAnUnchangedAnswerIs304() = runBlocking {
        server.enqueue(ok("""{"2":"2026-11-05T10:00:00Z","3":"2026-11-05T11:00:00Z"}""", "W/\"abc\""))
        server.enqueue(MockResponse().setResponseCode(304))
        val first = repo.stamps() as StampResult.Stamps
        assertEquals(mapOf("2" to "2026-11-05T10:00:00Z", "3" to "2026-11-05T11:00:00Z"), first.byUser)

        val a = server.takeRequest()
        assertEquals("/api/sync/stamps", a.path)
        assertNull(a.getHeader("If-None-Match")) // nothing to send the first time

        val second = repo.stamps() as StampResult.Stamps
        assertEquals(first.byUser, second.byUser) // the 304 reuses what we already have
        assertEquals("W/\"abc\"", server.takeRequest().getHeader("If-None-Match"))
        assertNull(server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS)) // nothing extra
    }

    @Test fun aChangedAnswerReplacesTheStoredEtag() = runBlocking {
        server.enqueue(ok("""{"2":"a"}""", "W/\"1\""))
        server.enqueue(ok("""{"2":"b"}""", "W/\"2\""))
        server.enqueue(MockResponse().setResponseCode(304))
        repo.stamps(); repo.stamps(); repo.stamps()
        server.takeRequest(); server.takeRequest()
        assertEquals("W/\"2\"", server.takeRequest().getHeader("If-None-Match"))
    }

    @Test fun busyAnswersCarryRetryAfterInMilliseconds() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "30"))
        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals(StampResult.Busy(30_000), repo.stamps())
        assertEquals(StampResult.Busy(null), repo.stamps())
    }

    @Test fun aMissingEndpointIsUnavailableAndADeadServerIsUnreachable() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(StampResult.Unavailable, repo.stamps())
        server.shutdown()
        assertTrue(repo.stamps() is StampResult.Unreachable)
    }
}
