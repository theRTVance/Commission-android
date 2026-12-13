package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.buildApi
import com.rtvance.commission.data.net.AuthEvents
import com.rtvance.commission.data.net.PersistentCookieJar
import com.rtvance.commission.data.net.buildHttpClient
import com.rtvance.commission.data.settings.InMemoryKeyValueStore
import com.rtvance.commission.data.settings.ServerSettings
import com.rtvance.commission.data.model.BulkConfirmOutcome
import com.rtvance.commission.domain.BBox
import com.rtvance.commission.domain.BulkChoreParams
import com.rtvance.commission.domain.BulkConfirmItem
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BulkRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var repo: BulkRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        val settings = ServerSettings(InMemoryKeyValueStore())
        settings.setBaseUrlFromInput(server.url("/").toString())
        val api = buildApi(buildHttpClient(settings, AuthEvents(), PersistentCookieJar(InMemoryKeyValueStore())))
        repo = BulkRepository(api, Timeouts(readMs = 2000), detectMs = 5000)
    }

    @After fun tearDown() { runCatching { server.shutdown() } }

    private fun json(body: String) = MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun statusReadsConfiguredTierAndUsage() = runBlocking {
        server.enqueue(json("""{"configured":true,"tier":"god","tierInfo":{"label":"God"},"usage":12,"balanceWarning":false}"""))
        val s = (repo.status() as ApiResult.Ok).value
        assertEquals("/api/chores/bulk-detect/status", server.takeRequest().path)
        assertTrue(s.configured); assertEquals("god", s.tier); assertEquals(12, s.usage)
    }

    @Test fun tierIsSentAsJson() = runBlocking {
        server.enqueue(json("""{"tier":"low"}"""))
        assertTrue(repo.setTier("low") is ApiResult.Ok)
        val req = server.takeRequest()
        assertEquals("PUT", req.method); assertEquals("/api/chores/bulk-detect/tier", req.path)
        assertTrue(req.body.readUtf8().contains("\"tier\":\"low\""))
    }

    @Test fun detectUploadsPhotosSavedPathsAndOnlyTheNonBlankHints() = runBlocking {
        server.enqueue(json("""{"session_key":"u_1_x","image_count":2,"proposals":[{"task_name":"Toy","notes":"","bbox":[0.1,0.2,0.3,0.4],"image_index":1,"alt_image_indices":[0]}]}"""))
        val r = repo.detect(listOf(PhotoFile("a.jpg", byteArrayOf(1))), listOf("5/reference/a.webp"), " stuffed ", "")
        val d = (r as ApiResult.Ok).value
        val body = server.takeRequest().body.readUtf8()
        assertEquals("u_1_x", d.sessionKey); assertEquals(1, d.proposals.size)
        assertEquals(listOf(0.1f, 0.2f, 0.3f, 0.4f), d.proposals[0].bbox); assertEquals(listOf(0), d.proposals[0].altImageIndices)
        assertTrue(body.contains("name=\"images\"")); assertTrue(body.contains("name=\"existing_image_paths\""))
        assertTrue(body.contains("[\"5/reference/a.webp\"]"))
        assertTrue(body.contains("name=\"guide_rails\"") && body.contains("stuffed"))
        assertFalse(body.contains("name=\"bulk_notes\""))
    }

    @Test fun confirmSendsSessionItemsAndSharedSettings() = runBlocking {
        server.enqueue(json("""[{"id":9,"merged":false},{"id":4,"merged":true}]"""))
        val items = listOf(BulkConfirmItem("Toy", "n", BBox(.1f, .2f, .3f, .4f), 1, 7, listOf(0, 2)))
        val params = BulkChoreParams(2, "1", "1.00", true, false, null, "weekly", "[1,3]", null, null)
        val r = ((repo.confirm("sess", items, params) as ApiResult.Ok).value as BulkConfirmOutcome.Created).results
        assertEquals(listOf(false, true), r.map { it.merged })
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/api/chores/bulk-confirm", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"session_key\":\"sess\""))
        assertTrue(body.contains("\"bbox\":[0.1,0.2,0.3,0.4]"))
        assertTrue(body.contains("\"alt_image_indices\":[0,2]"))
        assertTrue(body.contains("\"assigned_user_id\":\"7\"") && body.contains("\"assigned_user_id\":\"2\""))
        assertTrue(body.contains("\"is_paid_chore\":true") && body.contains("\"pay_immediately\":false"))
        assertTrue(body.contains("\"repeat_type\":\"weekly\"") && body.contains("\"repeat_days\":\"[1,3]\""))
        assertTrue(body.contains("\"due_date\":null"))
        assertTrue(body.contains("\"ask_on_match\":true"))
        assertFalse(body.contains("on_match\":\"")) // no choice made yet
    }

    @Test fun a409ListsTheConflictsAndAChoiceIsSentBack() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json").setBody(
            """{"error":"possible_duplicates","conflicts":[{"index":0,"task_name":"Pick up pink shoes","level":"same_noun","existing":{"id":812,"task_name":"Pick up shoes"}}]}"""))
        val params = BulkChoreParams(2, "1", "1.00", true, false, null, "none", null, null, null)
        val item = BulkConfirmItem("Pick up pink shoes", "", BBox(0f, 0f, 1f, 1f), 0, 7, emptyList())
        val d = (repo.confirm("sess", listOf(item), params) as ApiResult.Ok).value as BulkConfirmOutcome.Duplicates
        assertEquals(0, d.conflicts[0].index); assertEquals("same_noun", d.conflicts[0].level); assertEquals("Pick up shoes", d.conflicts[0].existing.taskName)
        server.takeRequest()
        server.enqueue(json("""[{"id":9,"merged":false}]"""))
        repo.confirm("sess", listOf(item.copy(onMatch = "create")), params)
        assertTrue(server.takeRequest().body.readUtf8().contains("\"on_match\":\"create\""))
    }

    @Test fun a502OnDetectKeepsTheServerSentence() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(502).setHeader("Content-Type", "application/json").setBody("""{"error":"Detection failed. The AI service took too long. Nothing was created. Try again."}"""))
        val r = repo.detect(listOf(PhotoFile("a.jpg", byteArrayOf(1))), emptyList(), "", "")
        assertEquals("Detection failed. The AI service took too long. Nothing was created. Try again.", (r as ApiResult.Failure).error.error)
    }

    @Test fun vagueFlagIsRead() = runBlocking {
        server.enqueue(json("""{"session_key":"s","image_count":1,"proposals":[{"task_name":"Pick up green thingy","notes":"","bbox":[0,0,1,1],"image_index":0,"alt_image_indices":[],"vague":true}]}"""))
        val d = (repo.detect(listOf(PhotoFile("a.jpg", byteArrayOf(1))), emptyList(), "", "") as ApiResult.Ok).value
        assertTrue(d.proposals[0].vague)
    }

    @Test fun serverMessageSurvivesARefusal() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Content-Type", "application/json").setBody("""{"error":"Too many detection requests. Please wait a minute."}"""))
        val r = repo.detect(listOf(PhotoFile("a.jpg", byteArrayOf(1))), emptyList(), "", "")
        assertEquals("Too many detection requests. Please wait a minute.", (r as ApiResult.Failure).error.error)
    }
}
