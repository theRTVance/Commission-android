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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BankWritesTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: BankRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        val api = buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore())))
        repo = BankRepository(api, Timeouts(readMs = 2000), uploadMs = 5000)
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun json(body: String, code: Int = 201) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private val photo = PhotoFile("r.jpg", byteArrayOf(1, 2, 3))

    @Test fun childExpensePostsMultipartAndReportsLowBalance() = runBlocking {
        server.enqueue(json("""{"id":4,"status":"pending","low_balance":true}"""))
        val r = repo.submitExpense("Lego set", "12.50", photo)
        assertEquals(true, (r as ApiResult.Ok).value)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/banking/expense", req.path)
        assertTrue(req.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
        val body = req.body.readUtf8()
        assertTrue(body.contains("name=\"description\""))
        assertTrue(body.contains("Lego set"))
        assertTrue(body.contains("name=\"amount\""))
        assertTrue(body.contains("name=\"invoice_mode\""))
        assertTrue(body.contains("name=\"receipt\""))
    }

    @Test fun childExpenseWithoutReceiptOmitsThePart() = runBlocking {
        server.enqueue(json("""{"id":4,"status":"pending"}"""))
        val r = repo.submitExpense("Candy", "1.00", null)
        assertFalse((r as ApiResult.Ok).value)
        assertFalse(server.takeRequest().body.readUtf8().contains("name=\"receipt\""))
    }

    @Test fun parentExpenseCarriesUserId() = runBlocking {
        server.enqueue(json("""{"id":5,"status":"approved"}"""))
        assertTrue(repo.parentExpense(7, "Shoes", "40", null) is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("/api/banking/expense/parent", req.path)
        assertTrue(req.body.readUtf8().contains("name=\"user_id\""))
    }

    @Test fun punishmentSendsExplanationAndImage() = runBlocking {
        server.enqueue(json("""{"id":6,"status":"pending"}"""))
        assertTrue(repo.punish(7, "5", "Lying", "Told a fib about homework", photo) is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("/api/banking/punishment", req.path)
        val body = req.body.readUtf8()
        for (n in listOf("user_id", "amount", "description", "explanation", "image")) assertTrue(n, body.contains("name=\"$n\""))
    }

    @Test fun serverRefusalMessageIsPassedThrough() = runBlocking {
        server.enqueue(json("""{"error":"Insufficient balance"}""", 400))
        val r = repo.submitExpense("Big", "999", null)
        assertEquals("Insufficient balance", (r as ApiResult.Failure).error.error)
    }

    @Test fun pendingExpensesParse() = runBlocking {
        server.enqueue(json("""[{"id":9,"user_name":"Ariya","description":"Snack","amount":"3.50","created_at":"2026-11-03T10:00:00Z","has_receipt":false}]""", 200))
        val r = repo.pendingExpenses() as ApiResult.Ok
        assertEquals("Snack", r.value[0].description)
        assertEquals("3.50", r.value[0].amount)
        assertFalse(r.value[0].hasReceipt)
        assertEquals("/api/banking/pending-expenses", server.takeRequest().path)
    }

    @Test fun statementsAndPdfUseTheRightPaths() = runBlocking {
        server.enqueue(json("""[{"year":2026,"month":10,"total_earned":"20.00","total_spent":"5","closing_balance":"15.00"}]""", 200))
        server.enqueue(json("PDFBYTES", 200))
        val st = (repo.statements(2) as ApiResult.Ok).value
        assertEquals(10, st[0].month)
        assertEquals("15.00", st[0].closingBalance)
        val pdf = (repo.statementPdf(2, 2026, 10) as ApiResult.Ok).value
        assertEquals("PDFBYTES", String(pdf))
        assertEquals("/api/banking/statements/2", server.takeRequest().path)
        assertEquals("/api/banking/statements/2/2026/10", server.takeRequest().path)
    }

    @Test fun invoiceExpenseSendsMerchantDateItemsAndTotal() = runBlocking {
        server.enqueue(json("""{"id":9}"""))
        val e = com.rtvance.commission.domain.ChildExpense(
            "Target", "", "", "2026-11-04", true,
            listOf(com.rtvance.commission.domain.ExpenseLine("Pens", "2", "1.50"), com.rtvance.commission.domain.ExpenseLine("Tape", "", "3")),
            null,
        )
        assertTrue(repo.submitChildExpense(e) is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("/api/banking/expense", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("name=\"merchant\"")); assertTrue(body.contains("Target"))
        assertTrue(body.contains("name=\"invoice_mode\"")); assertTrue(body.contains("advanced"))
        // description falls back to the merchant; like the PWA the amount is qty*price summed (a blank qty adds 0) while each item row sends qty 1
        assertEquals(2, Regex("""\r\n\r\nTarget\r\n""").findAll(body).count())
        assertTrue(body.contains("\r\n\r\n3\r\n"))
        assertTrue(body.contains("name=\"invoice_items\"")); assertTrue(body.contains("\"qty\":2"))
    }

    @Test fun parentExpenseSendsTheChosenDate() = runBlocking {
        server.enqueue(json("{}"))
        repo.parentExpense(7, "Shoes", "40", null, "2026-11-01")
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("name=\"date\"")); assertTrue(body.contains("2026-11-01"))
    }
}
