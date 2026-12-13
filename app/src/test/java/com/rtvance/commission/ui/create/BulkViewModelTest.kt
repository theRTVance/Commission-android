package com.rtvance.commission.ui.create

import com.rtvance.commission.data.model.BulkConfirmOutcome
import com.rtvance.commission.data.model.BulkConfirmResult
import com.rtvance.commission.data.model.BulkConflict
import com.rtvance.commission.data.model.BulkExisting
import com.rtvance.commission.data.model.BulkDetection
import com.rtvance.commission.data.model.BulkProposal
import com.rtvance.commission.data.model.BulkStatus
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.BulkSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.domain.BBox
import com.rtvance.commission.domain.BulkChoreParams
import com.rtvance.commission.domain.BulkConfirmItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BulkViewModelTest {
    private class Fake : BulkSource {
        var status: ApiResult<BulkStatus> = ApiResult.Ok(BulkStatus(configured = true, tier = "mid", usage = 3))
        var detectResult: ApiResult<BulkDetection> = ApiResult.Ok(BulkDetection("sess1", listOf(
            BulkProposal("Toy", "n", listOf(0f, 0f, .5f, .5f), 0), BulkProposal("Sock", "", listOf(.1f, .1f, .2f, .2f), 1),
        ), 2))
        var confirmResult: ApiResult<BulkConfirmOutcome> = ApiResult.Ok(BulkConfirmOutcome.Created(listOf(BulkConfirmResult(false), BulkConfirmResult(true))))
        var confirmCalls = mutableListOf<List<BulkConfirmItem>>()
        var detects = 0
        var tiers = mutableListOf<String>()
        var confirmed: List<BulkConfirmItem> = emptyList()
        override suspend fun status() = status
        override suspend fun setTier(tier: String): ApiResult<Unit> { tiers += tier; return ApiResult.Ok(Unit) }
        override suspend fun detect(photos: List<PhotoFile>, existingImagePaths: List<String>, guideRails: String, notes: String): ApiResult<BulkDetection> {
            detects++; return detectResult
        }
        override suspend fun confirm(sessionKey: String, items: List<BulkConfirmItem>, params: BulkChoreParams): ApiResult<BulkConfirmOutcome> {
            confirmed = items; confirmCalls += items; return confirmResult
        }
    }

    private lateinit var src: Fake
    private var changed = 0
    private lateinit var vm: BulkViewModel
    private val photo = PhotoFile("a.jpg", byteArrayOf(1))
    private val params = BulkChoreParams(2, "1", "1.00", false, false, null, "none", null, null, null)

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        src = Fake()
        val ch = ChoreChanges()
        vm = BulkViewModel(src, ch)
        changed = 0
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun optionAppearsOnlyWhenTheServerSaysItIsConfigured() {
        vm.loadStatus()
        assertEquals("mid", vm.state.value.status?.tier)
        src.status = ApiResult.Ok(BulkStatus(configured = false))
        vm.loadStatus()
        assertNull(vm.state.value.status)
        src.status = ApiResult.Unreachable
        vm.loadStatus()
        assertNull(vm.state.value.status)
    }

    @Test fun changingQualitySavesItAndUpdatesTheButton() {
        vm.loadStatus()
        vm.setTier("god")
        assertEquals(listOf("god"), src.tiers)
        assertEquals("god", vm.state.value.status?.tier)
        vm.setTier("god") // already selected: no second request
        assertEquals(1, src.tiers.size)
    }

    @Test fun needsAPersonAndAPhotoBeforeSpendingCredits() {
        vm.detect(null, listOf(photo), emptyList(), "", "")
        assertEquals("Please select who this is for", vm.state.value.error)
        vm.detect(2, emptyList(), emptyList(), "", "")
        assertEquals("Add at least one photo to detect chores", vm.state.value.error)
        assertEquals(0, src.detects)
    }

    @Test fun existingSavedPhotosAloneAreEnough() {
        vm.detect(2, emptyList(), listOf("5/reference/a.webp"), "", "")
        assertEquals(1, src.detects)
        assertTrue(vm.state.value.reviewing)
    }

    @Test fun detectionOpensReviewWithEveryCardAcceptedForTheChosenPerson() {
        vm.detect(2, listOf(photo), emptyList(), "stuffed animals", "")
        val s = vm.state.value
        assertTrue(s.reviewing); assertEquals("sess1", s.sessionKey)
        assertEquals(2, s.acceptedCount)
        assertTrue(s.items.all { it.assigneeId == 2 })
    }

    @Test fun serverRefusalsShowTheirMessageAndKeepTheForm() {
        src.detectResult = ApiResult.Failure(ApiException(429, "Too many detection requests. Please wait a minute."))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        assertEquals("Too many detection requests. Please wait a minute.", vm.state.value.error)
        assertTrue(!vm.state.value.reviewing)
        src.detectResult = ApiResult.Failure(ApiException(503, "autodetect_not_configured"))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        assertEquals("AI detection isn't set up on the server", vm.state.value.error)
    }

    @Test fun editingACardOnlyTouchesThatCard() {
        vm.detect(2, listOf(photo), emptyList(), "", "")
        vm.rename(0, "Pick up toys"); vm.toggle(1); vm.assign(0, 9); vm.setBbox(1, BBox(.2f, .2f, .3f, .3f))
        val items = vm.state.value.items
        assertEquals("Pick up toys", items[0].taskName); assertEquals(9, items[0].assigneeId); assertTrue(items[0].accepted)
        assertTrue(!items[1].accepted); assertEquals(.2f, items[1].bbox.x, 0f)
        assertEquals(1, vm.state.value.acceptedCount)
    }

    @Test fun confirmSendsOnlyAcceptedPrimaryCardsAndCountsCreatedAndMerged() {
        vm.detect(2, listOf(photo), emptyList(), "", "")
        vm.linkAsAngleOf(1, 0)
        vm.confirm(params)
        assertEquals(1, src.confirmed.size)
        assertEquals(listOf(1), src.confirmed[0].altImageIndices)
        val sum = vm.state.value.summary!!
        assertEquals(1, sum.created); assertEquals(1, sum.merged)
    }

    @Test fun nothingAcceptedMeansNothingSent() {
        vm.detect(2, listOf(photo), emptyList(), "", "")
        vm.toggle(0); vm.toggle(1)
        vm.confirm(params)
        assertEquals("Accept at least one task", vm.state.value.error)
        assertTrue(src.confirmed.isEmpty())
    }

    @Test fun failedConfirmKeepsTheReviewSoNothingIsLost() {
        src.confirmResult = ApiResult.Failure(ApiException(400, "Invalid or expired detection session"))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        vm.confirm(params)
        val s = vm.state.value
        assertEquals("Invalid or expired detection session", s.error)
        assertTrue(s.reviewing); assertNull(s.summary); assertTrue(!s.confirming)
    }

    @Test fun backingOutOfReviewDropsTheProposals() {
        vm.detect(2, listOf(photo), emptyList(), "", "")
        vm.closeReview()
        assertTrue(!vm.state.value.reviewing); assertTrue(vm.state.value.items.isEmpty())
        assertNotNull(vm.state.value) // form is still there to try again
    }

    @Test fun failedDetectShowsTheServerTextAndAllowsARetry() {
        src.detectResult = ApiResult.Failure(ApiException(502, "Detection failed. The AI service took too long. Nothing was created. Try again."))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        val s = vm.state.value
        assertEquals("Detection failed. The AI service took too long. Nothing was created. Try again.", s.error)
        assertTrue(s.detectFailed); assertTrue(!s.reviewing)
        src.detectResult = ApiResult.Ok(BulkDetection("s2", listOf(BulkProposal("Toy", "", listOf(0f, 0f, 1f, 1f), 0)), 1))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        assertTrue(vm.state.value.reviewing); assertTrue(!vm.state.value.detectFailed)
    }

    @Test fun vagueFlagClearsWhenTheNameIsEdited() {
        src.detectResult = ApiResult.Ok(BulkDetection("s", listOf(BulkProposal("Pick up green thingy", "", listOf(0f, 0f, 1f, 1f), 0, vague = true)), 1))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        assertTrue(vm.state.value.items[0].vague)
        vm.rename(0, "Pick up green block")
        assertTrue(!vm.state.value.items[0].vague)
    }

    @Test fun duplicatesAreAskedAboutThenResentWithTheChoices() {
        val conflicts = listOf(BulkConflict(1, "Sock", "same_noun", BulkExisting(812, "Pick up socks")))
        src.confirmResult = ApiResult.Ok(BulkConfirmOutcome.Duplicates(conflicts))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        vm.confirm(params)
        assertEquals(conflicts, vm.state.value.conflicts); assertNull(vm.state.value.summary)
        assertEquals("create", vm.state.value.matchChoices[1])
        vm.chooseMatch(1, "merge")
        src.confirmResult = ApiResult.Ok(BulkConfirmOutcome.Created(listOf(BulkConfirmResult(false), BulkConfirmResult(true))))
        vm.resolveConflicts(params)
        assertEquals(listOf(null, "merge"), src.confirmCalls.last().map { it.onMatch })
        assertTrue(vm.state.value.conflicts.isEmpty()); assertEquals(1, vm.state.value.summary!!.merged)
    }

    @Test fun cancellingTheDuplicatesListWritesNothingMoreAndKeepsTheReview() {
        src.confirmResult = ApiResult.Ok(BulkConfirmOutcome.Duplicates(listOf(BulkConflict(0, "Toy", "exact", BulkExisting(1, "Toy")))))
        vm.detect(2, listOf(photo), emptyList(), "", "")
        vm.confirm(params)
        vm.cancelConflicts()
        assertEquals(1, src.confirmCalls.size)
        assertTrue(vm.state.value.reviewing); assertTrue(vm.state.value.conflicts.isEmpty())
    }
}
