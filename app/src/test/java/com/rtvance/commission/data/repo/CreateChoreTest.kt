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

class CreateChoreTest {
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

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun createPostsFieldsAndReferenceImages() = runBlocking {
        server.enqueue(json(201, """{"id":50}"""))
        val r = repo.createChore(listOf("task_name" to "Dishes", "assigned_user_id" to "2"), listOf(PhotoFile("a.jpg", byteArrayOf(1)), PhotoFile("b.jpg", byteArrayOf(2))))
        assertTrue(r is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/api/chores", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("name=\"task_name\"")); assertTrue(body.contains("Dishes"))
        assertEquals(2, Regex("name=\"images\"").findAll(body).count())
    }

    @Test fun duplicateWithinFiveSecondsCountsAsSuccess() = runBlocking {
        server.enqueue(json(409, """{"error":"Duplicate create within 5s window","existing_chore_id":50}"""))
        assertTrue(repo.createChore(listOf("task_name" to "Dishes"), emptyList()) is ApiResult.Ok)
    }

    @Test fun otherRefusalsKeepTheServerMessage() = runBlocking {
        server.enqueue(json(400, """{"error":"Kiosk users cannot be assigned chores"}"""))
        val r = repo.createChore(listOf("task_name" to "x"), emptyList())
        assertEquals("Kiosk users cannot be assigned chores", (r as ApiResult.Failure).error.error)
    }

    @Test fun replacePostsToReplaceEndpointWithFields() = runBlocking {
        server.enqueue(json(200, """{"id":51}"""))
        val r = repo.replaceChore(50, listOf("task_name" to "Dishes", "scope" to "all"), emptyList())
        assertTrue(r is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/api/chores/50/replace", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("name=\"scope\"")); assertTrue(body.contains("all"))
    }

    @Test fun deleteSendsReasonAndOptionalScopeInJsonBody() = runBlocking {
        server.enqueue(json(200, "{}")); server.enqueue(json(200, "{}"))
        assertTrue(repo.deleteChore(50, "no longer needed", null) is ApiResult.Ok)
        val one = server.takeRequest()
        assertEquals("DELETE", one.method); assertEquals("/api/chores/50", one.path)
        assertEquals("""{"delete_reason":"no longer needed"}""", one.body.readUtf8())
        repo.deleteChore(50, "no longer needed", "all")
        assertEquals("""{"delete_reason":"no longer needed","scope":"all"}""", server.takeRequest().body.readUtf8())
    }

    @Test fun markupPostsWebpWithTypeAndParent() = runBlocking {
        server.enqueue(json(201, """{"images":[{"id":9}]}"""))
        val r = repo.addImage(7, PhotoFile("markup_1.webp", byteArrayOf(1, 2), "image/webp"), com.rtvance.commission.domain.markupUploadFor(false, 4))
        assertTrue(r is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/api/chores/7/images", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("name=\"images\"")); assertTrue(body.contains("image/webp"))
        assertTrue(body.contains("name=\"image_type\"") && body.contains("markup"))
        assertTrue(body.contains("name=\"parent_image_id\"") && !body.contains("name=\"source\""))
    }

    @Test fun markedUpProofIsSentAsReferenceWithProofMarkupSource() = runBlocking {
        server.enqueue(json(201, """{"images":[{"id":10}]}"""))
        repo.addImage(7, PhotoFile("m.webp", byteArrayOf(1), "image/webp"), com.rtvance.commission.domain.markupUploadFor(true, 3))
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("proof_markup")); assertTrue(body.contains("name=\"image_type\""))
    }
}
