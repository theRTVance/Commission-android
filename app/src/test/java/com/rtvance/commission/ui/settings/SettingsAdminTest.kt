package com.rtvance.commission.ui.settings

import com.rtvance.commission.data.api.buildApi
import com.rtvance.commission.data.net.AuthEvents
import com.rtvance.commission.data.net.PersistentCookieJar
import com.rtvance.commission.data.net.buildHttpClient
import com.rtvance.commission.data.repo.AdminRepository
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.settings.InMemoryKeyValueStore
import com.rtvance.commission.data.settings.ServerSettings
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SettingsAdminTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: AdminRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        repo = AdminRepository(buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore()))))
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun json(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    @Test fun fridayAfterThursdayAndTodayOnlyBeforeFivePm() {
        val thu = LocalDateTime.parse("2026-11-05T12:00:00")
        assertEquals(LocalDate.parse("2026-11-06"), nextPayoutDate(5, thu))
        val friMorning = LocalDateTime.parse("2026-11-06T09:00:00")
        assertEquals(LocalDate.parse("2026-11-06"), nextPayoutDate(5, friMorning))
        val friEvening = LocalDateTime.parse("2026-11-06T18:00:00")
        assertEquals(LocalDate.parse("2026-11-13"), nextPayoutDate(5, friEvening))
        assertEquals(LocalDate.parse("2026-11-08"), nextPayoutDate(0, thu))
    }

    @Test fun runPaydayPostsTriggerJobPayment() = runBlocking {
        server.enqueue(json("""{"result":"Paid 2"}"""))
        assertTrue(repo.runPayday() is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/api/admin/trigger-job", req.path)
        assertEquals("""{"job":"payment"}""", req.body.readUtf8())
    }

    @Test fun purgeAndDefaultPaydayUseTheAdminEndpoints() = runBlocking {
        server.enqueue(json("""{"txPurged":1}""")); server.enqueue(json("""{"day":3}"""))
        repo.purge(90); repo.setDefaultPayday(3)
        val purge = server.takeRequest()
        assertEquals("DELETE", purge.method); assertEquals("/api/admin/purge-old-data/90", purge.path)
        val pay = server.takeRequest()
        assertEquals("PUT", pay.method); assertEquals("""{"day":3}""", pay.body.readUtf8())
    }

    @Test fun devicesListUsesMineForNonAdmins() = runBlocking {
        server.enqueue(json("[]")); server.enqueue(json("[]"))
        repo.devices(false); repo.devices(true)
        assertEquals("/api/devices/mine", server.takeRequest().path)
        assertEquals("/api/devices", server.takeRequest().path)
    }
}
