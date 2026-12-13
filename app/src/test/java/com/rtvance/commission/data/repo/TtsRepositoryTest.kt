package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.buildApi
import com.rtvance.commission.data.net.AuthEvents
import com.rtvance.commission.data.net.PersistentCookieJar
import com.rtvance.commission.data.net.buildHttpClient
import com.rtvance.commission.data.settings.InMemoryKeyValueStore
import com.rtvance.commission.data.settings.ServerSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class TtsRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: TtsRepository
    private val scope = CoroutineScope(Dispatchers.IO)

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        repo = TtsRepository(buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore()))))
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun json(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    @Test fun aKnownGoodUrlIsUsedWithoutAskingTheServer() = runBlocking {
        assertEquals("/api/tts/dishes.mp3", repo.resolveUrl("Dishes", "/api/tts/dishes.mp3", scope))
        assertEquals(0, server.requestCount)
    }

    @Test fun aLegacyHashUrlIsReplacedByAFreshOne() = runBlocking {
        server.enqueue(json("""{"url":"/api/tts/fresh.mp3"}"""))
        assertEquals("/api/tts/fresh.mp3", repo.resolveUrl("Dishes", "/x/chc-" + "a".repeat(64) + ".mp3", scope))
        val req = server.takeRequest()
        assertEquals("/api/tts", req.path)
        assertEquals("""{"text":"Dishes"}""", req.body.readUtf8())
    }

    @Test fun unavailableOrFailedVoiceMeansNullSoThePhoneVoiceTakesOver() = runBlocking {
        server.enqueue(json("""{"error":"tts_unavailable"}""")); server.enqueue(MockResponse().setResponseCode(500))
        assertNull(repo.resolveUrl("a", null, scope))
        assertNull(repo.resolveUrl("b", null, scope))
    }

    @Test fun submitPhraseReadyReadsTheServerFlag() = runBlocking {
        server.enqueue(json("""{"ready":true}""")); server.enqueue(json("""{"ready":false}"""))
        assertEquals(true, repo.submitPhraseReady("Go go go"))
        assertEquals(false, repo.submitPhraseReady("Go go go"))
        assertEquals("/api/tts/submit-phrase-status?text=Go%20go%20go", server.takeRequest().path)
    }
}
