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

class ChoreActionsTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: ChoreRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        val api = buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore())))
        repo = ChoreRepository(api, Timeouts(readMs = 2000), uploadMs = 5000)
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun ok(body: String = "{}") =
        MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun approvePostsToApprovePath() = runBlocking {
        server.enqueue(ok())
        assertTrue(repo.approve(5) is ApiResult.Ok)
        val r = server.takeRequest()
        assertEquals("POST", r.method)
        assertEquals("/api/chores/5/approve", r.path)
    }

    @Test fun rejectSendsNote() = runBlocking {
        server.enqueue(ok())
        repo.reject(5, "not clean enough")
        assertTrue(server.takeRequest().body.readUtf8().contains("\"rejection_note\":\"not clean enough\""))
    }

    @Test fun adjustSendsUnitsAndReason() = runBlocking {
        server.enqueue(ok())
        repo.adjust(5, "2.5", "only half done")
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"adjusted_units\":\"2.5\""))
        assertTrue(body.contains("\"adjustment_reason\":\"only half done\""))
    }

    @Test fun acceptAdjustmentAndCommentPaths() = runBlocking {
        server.enqueue(ok())
        server.enqueue(ok())
        repo.acceptAdjustment(7)
        repo.comment(7, "hi")
        assertEquals("/api/chores/7/accept-adjustment", server.takeRequest().path)
        val c = server.takeRequest()
        assertEquals("/api/chores/7/comment", c.path)
        assertTrue(c.body.readUtf8().contains("\"note_text\":\"hi\""))
    }

    @Test fun submitIsMultipartWithAllParts() = runBlocking {
        server.enqueue(ok())
        val photos = listOf(PhotoFile("a.jpg", byteArrayOf(1, 2, 3)), PhotoFile("b.jpg", byteArrayOf(4, 5)))
        assertTrue(repo.submit(9, "2", "done!", "grandpa_choreous", photos) is ApiResult.Ok)
        val r = server.takeRequest()
        assertEquals("/api/chores/9/submit", r.path)
        assertTrue(r.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
        val body = r.body.readUtf8()
        assertTrue(body.contains("name=\"units\""))
        assertTrue(body.contains("name=\"notes\""))
        assertTrue(body.contains("name=\"character_id\""))
        assertEquals(2, Regex("name=\"images\"").findAll(body).count())
    }

    @Test fun submitOmitsEmptyOptionalParts() = runBlocking {
        server.enqueue(ok())
        repo.submit(9, "1", "  ", null, emptyList())
        val body = server.takeRequest().body.readUtf8()
        assertTrue(!body.contains("name=\"notes\""))
        assertTrue(!body.contains("name=\"character_id\""))
        assertTrue(!body.contains("name=\"images\""))
    }

    @Test fun serverRefusalMessageIsPassedThrough() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(400).setHeader("Content-Type", "application/json")
                .setBody("{\"error\":\"Cannot approve a chore with status 'paid'\"}"),
        )
        val r = repo.approve(5) as ApiResult.Failure
        assertEquals("Cannot approve a chore with status 'paid'", r.error.error)
    }

    @Test fun statusFilterIsSent() = runBlocking {
        server.enqueue(ok("[]"))
        repo.chores("submitted")
        assertEquals("/api/chores?status=submitted", server.takeRequest().path)
    }

    @Test fun repeatingParsesStaleFlag() = runBlocking {
        server.enqueue(
            ok("[{\"task_name\":\"Dishes\",\"repeat_type\":\"weekly\",\"repeat_days\":[1,3],\"is_stale\":true}]"),
        )
        val r = (repo.repeating() as ApiResult.Ok).value
        assertTrue(r.single().isStale)
        assertEquals(listOf(1, 3), r.single().repeatDays)
    }

    @Test fun predefinedSubmitSendsIdUnitsAndImages() = runBlocking {
        server.enqueue(ok())
        repo.submitPredefined(4, "1", listOf(PhotoFile("a.jpg", byteArrayOf(1))))
        val r = server.takeRequest()
        assertEquals("/api/chores/predefined", r.path)
        val body = r.body.readUtf8()
        assertTrue(body.contains("name=\"predefined_id\""))
        assertTrue(body.contains("name=\"images\""))
    }
}
