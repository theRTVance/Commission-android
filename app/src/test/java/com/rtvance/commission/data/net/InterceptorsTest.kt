package com.rtvance.commission.data.net

import com.rtvance.commission.data.settings.InMemoryKeyValueStore
import com.rtvance.commission.data.settings.ServerSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InterceptorsTest {
    private lateinit var server: MockWebServer
    private lateinit var settings: ServerSettings
    private lateinit var events: AuthEvents
    private lateinit var client: OkHttpClient

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        events = AuthEvents()
        client = buildHttpClient(settings, events, PersistentCookieJar(InMemoryKeyValueStore()))
    }

    @After fun tearDown() = server.shutdown()

    private fun call(): okhttp3.Response =
        client.newCall(Request.Builder().url("http://placeholder.invalid/api/auth/me").build()).execute()

    @Test fun deviceKeyHeaderOnlyWhenSet() {
        server.enqueue(MockResponse().setBody("{}")); call().close()
        assertNull(server.takeRequest().getHeader("X-Device-Key"))
        settings.deviceKey = "k".repeat(64)
        server.enqueue(MockResponse().setBody("{}")); call().close()
        assertEquals("k".repeat(64), server.takeRequest().getHeader("X-Device-Key"))
    }

    @Test fun hostIsRewrittenToConfiguredServer() {
        server.enqueue(MockResponse().setBody("{}")); call().close()
        assertEquals("/api/auth/me", server.takeRequest().path)
    }

    @Test fun sessionExpiredEmitsEvent() = runTest {
        val got = mutableListOf<AuthEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.flow.toList(got) }
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Session expired"}"""))
        call().close()
        assertEquals(listOf<AuthEvent>(AuthEvent.SessionExpired), got)
    }

    @Test fun deviceRequiredEmitsEvent() = runTest {
        val got = mutableListOf<AuthEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.flow.toList(got) }
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Device not authorized","code":"DEVICE_REQUIRED"}"""))
        call().close()
        assertEquals(listOf<AuthEvent>(AuthEvent.DeviceRequired), got)
    }

    @Test fun otherErrorsEmitNothing() = runTest {
        val got = mutableListOf<AuthEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { events.flow.toList(got) }
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Incorrect PIN"}"""))
        call().close()
        assertEquals(emptyList<AuthEvent>(), got)
    }

    @Test fun normalizeServerInput() {
        assertEquals("http://192.168.1.10:3001/api/", ServerSettings.normalize("192.168.1.10:3001")) // home network stays http
        assertEquals("http://localhost:8080/api/", ServerSettings.normalize("http://localhost:8080"))
        assertEquals("https://commissionboard.example/api/", ServerSettings.normalize("commissionboard.example")) // bare host -> https
        assertEquals("https://commissionboard.example/api/", ServerSettings.normalize("http://commissionboard.example")) // http upgraded
        assertEquals("https://commissionboard.example:3001/api/", ServerSettings.normalize("http://commissionboard.example:3001"))
        assertEquals("https://192.0.2.10:3001/api/", ServerSettings.normalize("192.0.2.10:3001")) // public address -> https
        assertEquals("http://172.20.0.5/api/", ServerSettings.normalize("172.20.0.5"))
        assertEquals("https://172.32.0.5/api/", ServerSettings.normalize("172.32.0.5"))
        assertEquals("https://example.test/api/", ServerSettings.normalize("https://example.test/anything/"))
        assertNull(ServerSettings.normalize("   "))
    }
}
