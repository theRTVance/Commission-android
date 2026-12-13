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
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var jar: PersistentCookieJar
    private lateinit var auth: AuthRepository
    private lateinit var chores: ChoreRepository

    private val fast = Timeouts(pingMs = 400, readMs = 400, loginMs = 400)

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        jar = PersistentCookieJar(InMemoryKeyValueStore())
        val api = buildApi(buildHttpClient(settings, AuthEvents(), jar))
        auth = AuthRepository(api, jar, fast)
        chores = ChoreRepository(api, fast)
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun pingOk() = runBlocking {
        server.enqueue(json(200, """{"ok":true}"""))
        assertTrue(auth.checkReachable() is ApiResult.Ok)
    }

    @Test fun pingFailureIsUnreachable() = runBlocking {
        server.shutdown()
        assertTrue(auth.checkReachable() is ApiResult.Unreachable)
    }

    @Test fun slowServerIsUnreachableNotACrash() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertTrue(auth.checkReachable() is ApiResult.Unreachable)
    }

    @Test fun wrongPinShowsServerMessage() = runBlocking {
        server.enqueue(json(401, """{"error":"Incorrect PIN"}"""))
        val r = auth.login(3, "0000") as ApiResult.Failure
        assertEquals("Incorrect PIN", r.error.error)
        assertEquals(401, r.error.status)
    }

    @Test fun lockoutMessageSurfaced() = runBlocking {
        server.enqueue(json(429, """{"error":"Account locked. Try again in 14 minute(s)."}"""))
        val r = auth.login(3, "0000") as ApiResult.Failure
        assertTrue(r.error.error.contains("locked"))
    }

    @Test fun loginCookieIsSentOnNextRequest() = runBlocking {
        server.enqueue(
            json(200, """{"id":3,"name":"Sam","role":"child"}""")
                .addHeader("Set-Cookie", "choreboard_session=abc123; Path=/; HttpOnly; Max-Age=2592000"),
        )
        server.enqueue(json(200, """{"id":3,"name":"Sam","role":"child"}"""))
        assertTrue(auth.login(3, "1234") is ApiResult.Ok)
        server.takeRequest()
        auth.currentUser()
        assertTrue(server.takeRequest().getHeader("Cookie")!!.contains("choreboard_session=abc123"))
    }

    @Test fun currentUserIsNullOn401() = runBlocking {
        server.enqueue(json(401, """{"error":"Not authenticated"}"""))
        val r = auth.currentUser() as ApiResult.Ok
        assertNull(r.value)
    }

    @Test fun logoutClearsCookies() = runBlocking {
        server.enqueue(
            json(200, """{"id":3,"name":"Sam"}""")
                .addHeader("Set-Cookie", "choreboard_session=abc123; Path=/; HttpOnly; Max-Age=2592000"),
        )
        auth.login(3, "1234")
        server.enqueue(json(200, """{"ok":true}"""))
        auth.logout()
        server.enqueue(json(200, """{"id":3,"name":"Sam"}"""))
        server.takeRequest(); server.takeRequest()
        auth.currentUser()
        assertNull(server.takeRequest().getHeader("Cookie"))
    }

    @Test fun activeChoresSendsStatusFilter() = runBlocking {
        server.enqueue(json(200, "[]"))
        chores.activeChores()
        assertEquals(
            "assigned,scheduled,rejected,payment_adjusted",
            server.takeRequest().requestUrl!!.queryParameter("status"),
        )
    }

    @Test fun choreDetail404IsFailure() = runBlocking {
        server.enqueue(json(404, """{"error":"Chore not found"}"""))
        val r = chores.detail(9) as ApiResult.Failure
        assertEquals("Chore not found", r.error.error)
    }

    @Test fun garbageBodyIsFailureNotCrash() = runBlocking {
        server.enqueue(json(200, "<html>proxy login</html>"))
        assertTrue(chores.activeChores() is ApiResult.Failure)
    }
}
