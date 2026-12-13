package com.rtvance.commission.ui.chores

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreImage
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChoreDetailActionsTest {
    private class Fake(var chore: Chore) : ChoreSource {
        val calls = mutableListOf<String>()
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)
        var gate: CompletableDeferred<Unit>? = null
        var submitted: List<PhotoFile> = emptyList()
        var characterId: String? = "unset"
        override suspend fun activeChores(): ApiResult<List<Chore>> = error("unused")
        override suspend fun detail(id: Int): ApiResult<Chore> = ApiResult.Ok(chore)
        override suspend fun approve(id: Int): ApiResult<Unit> { calls += "approve"; gate?.await(); return result }
        override suspend fun reject(id: Int, note: String): ApiResult<Unit> { calls += "reject:$note"; return result }
        override suspend fun adjust(id: Int, units: String, reason: String): ApiResult<Unit> { calls += "adjust:$units:$reason"; return result }
        override suspend fun replaceChore(id: Int, fields: List<Pair<String, String>>, images: List<PhotoFile>): ApiResult<Unit> {
            calls += "replace:" + fields.joinToString(",") { it.first + "=" + it.second }; return result
        }
        override suspend fun deleteChore(id: Int, reason: String, scope: String?): ApiResult<Unit> { calls += "delete:$reason:$scope"; return result }
        override suspend fun addImage(id: Int, photo: PhotoFile, upload: com.rtvance.commission.domain.MarkupUpload): ApiResult<Unit> {
            calls += "markup:${upload.imageType}:${upload.source}:${upload.parentImageId}"; return result
        }
        override suspend fun comment(id: Int, text: String): ApiResult<Unit> { calls += "comment:$text"; return result }
        override suspend fun submit(id: Int, units: String, notes: String?, characterId: String?, images: List<PhotoFile>): ApiResult<Unit> {
            calls += "submit:$units:$notes"; this.characterId = characterId; submitted = images; return result
        }
    }

    private val noon = LocalDateTime.parse("2026-11-04T12:00:00").atZone(ZoneId.of("America/Denver"))
    private lateinit var changes: ChoreChanges

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        changes = ChoreChanges()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(src: Fake) = ChoreDetailViewModel(5, src, changes) { noon }
    private val submitted = Chore(id = 5, status = "submitted")

    @Test fun approveSuccessNotifiesAndReloads() {
        val src = Fake(submitted)
        var seen = false
        val scope = CoroutineScope(Dispatchers.Unconfined)
        scope.launch { changes.flow.collect { seen = true } }
        val v = vm(src)
        v.approve()
        assertEquals(listOf("approve"), src.calls)
        assertEquals("Approved ✓", v.action.value.notice)
        assertTrue(seen)
        scope.cancel()
    }

    @Test fun doubleTapSendsOneRequest() {
        val src = Fake(submitted).also { it.gate = CompletableDeferred() }
        val v = vm(src)
        v.approve()
        v.approve()
        assertEquals(1, src.calls.size)
        assertTrue(v.action.value.busy)
        src.gate!!.complete(Unit)
        assertTrue(!v.action.value.busy)
    }

    @Test fun failureShowsServerMessageAndStaysUsable() {
        val src = Fake(submitted).also { it.result = ApiResult.Failure(ApiException(400, "Cannot approve a chore with status 'paid'")) }
        val v = vm(src)
        v.approve()
        assertEquals("Cannot approve a chore with status 'paid'", v.action.value.error)
        assertTrue(!v.action.value.busy)
        src.result = ApiResult.Ok(Unit)
        v.approve()
        assertEquals(2, src.calls.size)
    }

    @Test fun shortRejectionNeverReachesServer() {
        val src = Fake(submitted)
        val v = vm(src)
        v.reject("too short")
        assertTrue(src.calls.isEmpty())
        assertEquals("Minimum 10 characters required", v.action.value.error)
        v.reject("  not clean enough  ")
        assertEquals(listOf("reject:not clean enough"), src.calls)
    }

    @Test fun adjustValidatesReasonAndUnits() {
        val src = Fake(submitted)
        val v = vm(src)
        v.adjust(BigDecimal("2"), "short")
        v.adjust(BigDecimal.ZERO, "a long enough reason")
        assertTrue(src.calls.isEmpty())
        v.adjust(BigDecimal("2.50"), "only half was done")
        assertEquals(listOf("adjust:2.5:only half was done"), src.calls)
    }

    @Test fun blankCommentIgnored() {
        val src = Fake(submitted)
        val v = vm(src)
        v.comment("   ")
        assertTrue(src.calls.isEmpty())
        v.comment(" hi ")
        assertEquals(listOf("comment:hi"), src.calls)
    }

    @Test fun submitNeedsPhotoWhenProofRequired() {
        val src = Fake(Chore(id = 5, status = "assigned", requireProof = true))
        val v = vm(src)
        v.submit(BigDecimal.ONE, "")
        assertTrue(src.calls.isEmpty())
        v.addPhoto(PhotoFile("a.jpg", byteArrayOf(1)))
        v.submit(BigDecimal.ONE, "done")
        assertEquals(listOf("submit:1:done"), src.calls)
        assertTrue(v.photos.value.isEmpty())
    }

    @Test fun submitWithoutProofRequirementNeedsNoPhoto() {
        val src = Fake(Chore(id = 5, status = "assigned", requireProof = false))
        val v = vm(src)
        v.submit(BigDecimal.ONE, "  ")
        assertEquals(listOf("submit:1:null"), src.calls)
    }

    @Test fun failedSubmitKeepsPhotosForRetry() {
        val src = Fake(Chore(id = 5, status = "assigned")).also { it.result = ApiResult.Unreachable }
        val v = vm(src)
        v.addPhoto(PhotoFile("a.jpg", byteArrayOf(1)))
        v.submit(BigDecimal.ONE, "")
        assertEquals(1, v.photos.value.size)
        assertEquals("Can't reach server", v.action.value.error)
    }

    @Test fun onePhotoModeReplacesTheOldPicture() {
        val v = vm(Fake(Chore(id = 5, status = "assigned")))
        v.setPhoto(PhotoFile("a.jpg", byteArrayOf(1)))
        v.setPhoto(PhotoFile("b.jpg", byteArrayOf(2)))
        assertEquals(listOf("b.jpg"), v.photos.value.map { it.name })
    }

    @Test fun lostAnswerButServerHasItCountsAsSubmitted() {
        val src = Fake(Chore(id = 5, status = "assigned")).also { it.result = ApiResult.Unreachable }
        val v = vm(src)
        v.addPhoto(PhotoFile("a.jpg", byteArrayOf(1)))
        src.chore = Chore(id = 5, status = "submitted") // what the server now says: it did get the submit
        v.submit(BigDecimal.ONE, "")
        assertNull(v.action.value.error)
        assertEquals("Submitted for approval ✓", v.action.value.notice)
        assertTrue(v.photos.value.isEmpty())
    }

    @Test fun theAppNeverPicksAReviewCharacterTheServerDoes() {
        val withRef = Fake(Chore(id = 5, status = "assigned", requireProof = false, images = listOf(ChoreImage(imageType = "reference"))))
        vm(withRef).submit(BigDecimal.ONE, "")
        assertNull(withRef.characterId)
    }

    @Test fun outsideWindowBlocksSubmit() {
        val c = Chore(id = 5, status = "assigned", requireProof = false, dueDate = "2026-11-04T19:00:00Z", windowStart = "14:00:00", windowEnd = "15:00:00")
        val src = Fake(c)
        vm(src).submit(BigDecimal.ONE, "")
        assertTrue(src.calls.isEmpty())
    }

    @Test fun rescheduleSendsDueDeadlineAndRemindersViaReplace() {
        val src = Fake(Chore(id = 5, status = "assigned"))
        val v = vm(src)
        v.reschedule(java.time.Instant.parse("2026-11-05T16:00:00Z"), true, emptyList())
        assertEquals(1, src.calls.size)
        assertTrue(src.calls[0].startsWith("replace:due_date=" + com.rtvance.commission.domain.dueWallClock(java.time.Instant.parse("2026-11-05T16:00:00Z"))))
        assertEquals("Rescheduled ✓", v.action.value.notice)
    }

    @Test fun deleteNeedsTenCharactersThenCallsBackWithoutReloading() {
        val src = Fake(Chore(id = 5, status = "assigned"))
        val v = vm(src)
        var gone = false
        v.delete("too short", null) { gone = true }
        assertTrue(src.calls.isEmpty()); assertTrue(!gone); assertTrue(v.action.value.error != null)
        v.delete("not needed anymore", "one") { gone = true }
        assertEquals(listOf("delete:not needed anymore:one"), src.calls)
        assertTrue(gone)
    }

    @Test fun markingUpProofSavesThenAsksForTheRejectionForm() {
        val src = Fake(Chore(id = 5, status = "submitted"))
        val v = vm(src)
        v.saveMarkup(byteArrayOf(1), 3, fromProof = true)
        assertEquals(listOf("markup:reference:proof_markup:3"), src.calls)
        assertTrue(v.rejectRequested.value)
        v.consumeRejectRequest()
        assertTrue(!v.rejectRequested.value)
    }

    @Test fun markingUpAReferenceDoesNotOpenTheRejectionForm() {
        val src = Fake(Chore(id = 5, status = "assigned"))
        val v = vm(src)
        v.saveMarkup(byteArrayOf(1), 4, fromProof = false)
        assertEquals(listOf("markup:markup:null:4"), src.calls)
        assertTrue(!v.rejectRequested.value)
        assertEquals("Markup saved ✓", v.action.value.notice)
    }
}
