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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BankTxActionsTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: BankRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        val api = buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore())))
        repo = BankRepository(api, Timeouts(readMs = 2000), uploadMs = 5000)
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("{}"))
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun sent() = server.takeRequest().let { Triple(it.method, it.path, it.body.readUtf8()) }

    @Test fun approveExpenseSendsPenaltyFlag() = runBlocking {
        assertTrue(repo.approveExpense(3, true) is ApiResult.Ok)
        val (m, p, b) = sent()
        assertEquals("PUT", m); assertEquals("/api/banking/expense/3/approve", p); assertTrue(b.contains("\"apply_penalty\":true"))
    }

    @Test fun rejectExpenseSendsNote() = runBlocking {
        repo.rejectExpense(3, "not a real purchase")
        val (m, p, b) = sent()
        assertEquals("PUT", m); assertEquals("/api/banking/expense/3/reject", p); assertTrue(b.contains("\"note\":\"not a real purchase\""))
    }

    @Test fun reverseExpensePath() = runBlocking {
        repo.reverseExpense(3)
        val (m, p, _) = sent(); assertEquals("PUT", m); assertEquals("/api/banking/expense/3/reverse", p)
    }

    @Test fun punishmentApproveCancelDispute() = runBlocking {
        repo.approvePunishment(4); assertEquals("/api/banking/punishment/4/approve", sent().second)
        server.enqueue(MockResponse().setBody("{}")); repo.cancelPunishment(4); assertEquals("/api/banking/punishment/4/cancel", sent().second)
        server.enqueue(MockResponse().setBody("{}")); repo.disputePunishment(4, "I did not do it")
        val (m, p, b) = sent()
        assertEquals("PUT", m); assertEquals("/api/banking/punishment/4/dispute", p); assertTrue(b.contains("\"reason\":\"I did not do it\""))
    }

    @Test fun addNoteSendsTextAndType() = runBlocking {
        repo.addNote(9, "Can I get this back?", "kid_question")
        val (m, p, b) = sent()
        assertEquals("POST", m); assertEquals("/api/banking/note/9", p)
        assertTrue(b.contains("\"note_text\":\"Can I get this back?\"")); assertTrue(b.contains("\"note_type\":\"kid_question\""))
    }
}
