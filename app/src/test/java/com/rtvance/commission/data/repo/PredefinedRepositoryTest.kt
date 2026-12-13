package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.buildApi
import com.rtvance.commission.data.net.AuthEvents
import com.rtvance.commission.data.net.PersistentCookieJar
import com.rtvance.commission.data.net.buildHttpClient
import com.rtvance.commission.data.settings.InMemoryKeyValueStore
import com.rtvance.commission.data.settings.ServerSettings
import com.rtvance.commission.domain.PredefinedForm
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PredefinedRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: PredefinedRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        repo = PredefinedRepository(buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore()))), Timeouts(readMs = 2000))
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun json(body: String) = MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun allReadsEveryEntryWithNumericFieldsAsNumbersOrText() = runBlocking {
        server.enqueue(json("""[{"id":1,"task_name":"Dishes","emoji":"/icons/d.png","room_category":"Kitchen","base_units":1,"rate_per_unit":"0.50","advanced_pay":true,"pay_immediately":false,"is_active":false}]"""))
        val l = (repo.all() as ApiResult.Ok).value
        assertEquals("/api/predefined/all", server.takeRequest().path)
        assertEquals("1", l[0].baseUnits); assertEquals("0.50", l[0].ratePerUnit); assertTrue(!l[0].isActive)
    }

    @Test fun createUpdateDeleteHitTheRightRoutes() = runBlocking {
        server.enqueue(json("""{"id":9}""")); server.enqueue(json("""{"id":9}""")); server.enqueue(json("""{"ok":true}"""))
        val form = PredefinedForm("Vacuum", "🧹", "Bedroom")
        assertTrue(repo.create(form) is ApiResult.Ok); assertTrue(repo.update(9, form) is ApiResult.Ok); assertTrue(repo.delete(9) is ApiResult.Ok)
        val a = server.takeRequest(); val b = server.takeRequest(); val c = server.takeRequest()
        assertEquals("POST /api/predefined", "${a.method} ${a.path}")
        assertEquals("PATCH /api/predefined/9", "${b.method} ${b.path}")
        assertEquals("DELETE /api/predefined/9", "${c.method} ${c.path}")
        assertTrue(a.body.readUtf8().contains("\"room_category\":\"Bedroom\""))
    }
}
