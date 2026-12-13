package com.rtvance.commission.ui.admin

import com.rtvance.commission.data.api.buildApi
import com.rtvance.commission.data.net.AdminLog
import com.rtvance.commission.data.net.AuthEvents
import com.rtvance.commission.data.net.LogType
import com.rtvance.commission.data.net.PersistentCookieJar
import com.rtvance.commission.data.net.buildHttpClient
import com.rtvance.commission.data.repo.AdminRepository
import com.rtvance.commission.data.repo.ApiResult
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

class AdminToolsTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: AdminRepository
    private val log = AdminLog()

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        repo = AdminRepository(buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore()), log)))
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun setTimeSendsIsoOrNullToRestoreRealTime() = runBlocking {
        server.enqueue(json("""{"fake":"2026-12-25T10:00:00.000Z"}""")); server.enqueue(json("""{"fake":null}"""))
        repo.setTime("2026-12-25T10:00:00Z"); repo.setTime(null)
        val a = server.takeRequest(); val b = server.takeRequest()
        assertEquals("/api/admin/set-time", a.path)
        assertEquals("""{"fakeNow":"2026-12-25T10:00:00Z"}""", a.body.readUtf8())
        assertEquals("""{"fakeNow":null}""", b.body.readUtf8())
    }

    @Test fun seedSendsTheOptionsAndOptionalChild() = runBlocking {
        server.enqueue(json("""{"child":"Fake Kid","counts":{"assigned":5}}"""))
        val r = repo.seedTestData(mapOf("assigned" to true, "paid" to false), 7) as ApiResult.Ok
        assertEquals("Fake Kid", r.value.str("child"))
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/api/admin/seed-test-data", req.path)
        assertEquals("""{"assigned":true,"paid":false,"childId":7}""", req.body.readUtf8())
    }

    @Test fun testDataDeleteIsDeleteOnTheAdminPath() = runBlocking {
        server.enqueue(json("""{"deleted":{"chores":2,"transactions":3},"balancesRecalculated":["Fake Kid"]}"""))
        val r = repo.deleteTestData() as ApiResult.Ok
        assertEquals(2, r.value.obj("deleted")?.int("chores"))
        val req = server.takeRequest()
        assertEquals("DELETE", req.method); assertEquals("/api/admin/test-data", req.path)
    }

    @Test fun serviceRestartAndJobTriggerBodies() = runBlocking {
        server.enqueue(json("{}")); server.enqueue(json("""{"result":"ok"}"""))
        repo.restartService("choreboard-chatterbox"); repo.trigger("overdue")
        assertEquals("""{"service":"choreboard-chatterbox"}""", server.takeRequest().body.readUtf8())
        assertEquals("""{"job":"overdue"}""", server.takeRequest().body.readUtf8())
    }

    @Test fun approveDeviceStepUpRequirementComesBackAsTheServerCode() = runBlocking {
        server.enqueue(json("""{"error":"Step-up required","code":"STEP_UP_REQUIRED"}""", 401))
        val r = repo.approveDevice(4, "Tablet") as ApiResult.Failure
        assertEquals("STEP_UP_REQUIRED", r.error.code)
        assertEquals("/api/devices/approve/4", server.takeRequest().path)
    }

    @Test fun exportAndStatementPathsAreExact() = runBlocking {
        server.enqueue(json("""{"a":1}""")); server.enqueue(json("{}"))
        assertEquals("""{"a":1}""", String((repo.export("json") as ApiResult.Ok).value))
        repo.generateStatement(2, 2026, 10)
        assertEquals("/api/admin/export?format=json", server.takeRequest().path)
        val g = server.takeRequest()
        assertEquals("/api/admin/generate-statement", g.path)
        assertEquals("""{"userId":2,"year":2026,"month":10}""", g.body.readUtf8())
    }

    @Test fun apiCallsAreLoggedWithTheStatusAndPath() = runBlocking {
        server.enqueue(json("{}"))
        repo.uptime()
        val lines = log.entries.value.map { it.text }
        assertEquals("→ GET /admin/uptime", lines[0])
        assertTrue(lines[1].startsWith("← 200 GET /admin/uptime ("))
    }

    @Test fun logKeepsOnlyTheLast1000AndHonoursTheEnabledFlag() {
        val l = AdminLog()
        repeat(AdminLog.MAX_ENTRIES + 25) { l.add(LogType.LOG, "m$it") }
        assertEquals(AdminLog.MAX_ENTRIES, l.entries.value.size)
        assertEquals("m25", l.entries.value.first().text)
        var on = false
        val off = AdminLog(enabled = { on })
        off.add(LogType.LOG, "ignored"); assertTrue(off.entries.value.isEmpty())
        on = true; off.add(LogType.LOG, "kept"); assertEquals(1, off.entries.value.size)
    }

    @Test fun deviceAccessRequestThenPollUntilApproved() = runBlocking {
        server.enqueue(json("""{"poll_token":"abc"}""")); server.enqueue(json("""{"status":"approved","key":"K-1"}"""))
        val r = repo.requestDevice("f".repeat(64), "Kitchen") as ApiResult.Ok
        assertEquals("abc", r.value.str("poll_token"))
        val p = repo.pollDevice("abc") as ApiResult.Ok
        assertEquals("K-1", p.value.str("key"))
        val req = server.takeRequest()
        assertEquals("/api/devices/request", req.path)
        assertEquals("""{"fingerprint":"${"f".repeat(64)}","nickname":"Kitchen"}""", req.body.readUtf8())
        assertEquals("/api/devices/poll/abc", server.takeRequest().path)
    }
}
