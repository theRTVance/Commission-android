package com.rtvance.commission.ui.hub

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.RepeatingChore
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.ui.progress.ProgressUiState
import com.rtvance.commission.ui.progress.ProgressViewModel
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
class HubAndProgressViewModelTest {
    private class Fake : ChoreSource {
        val queries = mutableListOf<String>()
        val approved = mutableListOf<Int>()
        var approveResult: ApiResult<Unit> = ApiResult.Ok(Unit)
        var byStatus: Map<String, List<Chore>> = emptyMap()
        var repeatingResult: ApiResult<List<RepeatingChore>> = ApiResult.Ok(emptyList())
        override suspend fun activeChores(): ApiResult<List<Chore>> = error("unused")
        override suspend fun detail(id: Int): ApiResult<Chore> = error("unused")
        override suspend fun chores(statuses: String): ApiResult<List<Chore>> {
            queries += statuses
            return ApiResult.Ok(byStatus[statuses].orEmpty())
        }
        override suspend fun approve(id: Int): ApiResult<Unit> { approved += id; return approveResult }
        override suspend fun repeating() = repeatingResult
    }

    private lateinit var src: Fake
    private lateinit var changes: ChoreChanges
    private val parent = SessionUser(1, "RT", "admin")
    private val child = SessionUser(2, "Ariya", "child")

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        src = Fake()
        changes = ChoreChanges()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun hubQueriesExactStatusStringsAndSkipsPaidUntilSelected() {
        HubViewModel(src, parent, changes)
        assertEquals(listOf("assigned,rejected,payment_adjusted", "submitted", "approved"), src.queries)
    }

    @Test fun selectingPaidLoadsItOnce() {
        val vm = HubViewModel(src, parent, changes)
        vm.select(HubTab.PAID)
        vm.select(HubTab.ASSIGNED)
        vm.select(HubTab.PAID)
        assertEquals(1, src.queries.count { it == "paid" })
        assertEquals(0, vm.state.value.count(HubTab.PAID))
    }

    @Test fun selectingRepeatingLoadsRepeatingList() {
        src.repeatingResult = ApiResult.Ok(listOf(RepeatingChore(taskName = "Dishes", isStale = true)))
        val vm = HubViewModel(src, parent, changes)
        vm.select(HubTab.REPEATING)
        assertTrue(vm.state.value.repeating!!.single().isStale)
    }

    @Test fun quickApproveSendsOneRequestPerChoreAndNotifies() {
        var notified = 0
        val vm = HubViewModel(src, parent, changes, onChanged = { notified++ })
        vm.quickApprove(Chore(id = 5, status = "submitted"))
        assertEquals(listOf(5), src.approved)
        assertEquals(1, notified)
        assertTrue(vm.state.value.busy.isEmpty())
    }

    @Test fun failedApproveShowsServerMessage() {
        src.approveResult = ApiResult.Failure(ApiException(400, "Cannot approve a chore with status 'paid'"))
        val vm = HubViewModel(src, parent, changes)
        vm.quickApprove(Chore(id = 5, status = "submitted"))
        assertEquals("Cannot approve a chore with status 'paid'", vm.state.value.error)
        vm.dismissError()
        assertNull(vm.state.value.error)
    }

    @Test fun changeEventReloadsLoadedTabs() {
        HubViewModel(src, parent, changes)
        src.queries.clear()
        changes.notifyChanged()
        assertTrue("submitted" in src.queries)
    }

    @Test fun progressLoadsSubmittedAndApproved() {
        src.byStatus = mapOf("submitted,approved" to listOf(Chore(id = 1, status = "submitted", assignedUserId = 2)))
        val vm = ProgressViewModel(src, child, changes)
        assertTrue(vm.state.value is ProgressUiState.Content)
        assertEquals(listOf("submitted,approved"), src.queries)
    }

    @Test fun progressEmptyAndRefreshOnChange() {
        val vm = ProgressViewModel(src, child, changes)
        assertEquals(ProgressUiState.Empty, vm.state.value)
        changes.notifyChanged()
        assertEquals(2, src.queries.size)
    }

    @Test fun pollingFlagsNewDataOnlyWhenSomethingChangedAndRefreshClearsIt() {
        val sched = kotlinx.coroutines.test.TestCoroutineScheduler()
        Dispatchers.setMain(UnconfinedTestDispatcher(sched))
        src.byStatus = mapOf("submitted" to listOf(Chore(id = 1, status = "submitted", updatedAt = "t1")))
        val vm = HubViewModel(src, parent, changes, pollMs = 30_000)
        vm.startPolling()
        sched.advanceTimeBy(30_001); sched.runCurrent()
        assertEquals(false, vm.state.value.hasNewData) // nothing changed

        src.byStatus = mapOf("submitted" to listOf(Chore(id = 1, status = "submitted", updatedAt = "t2")))
        sched.advanceTimeBy(30_000); sched.runCurrent()
        assertEquals(true, vm.state.value.hasNewData)

        vm.refresh()
        assertEquals(false, vm.state.value.hasNewData)
        vm.stopPolling()
    }

    @Test fun newDataLeftWaitingTwoMinutesIsPulledAutomatically() {
        val sched = kotlinx.coroutines.test.TestCoroutineScheduler()
        Dispatchers.setMain(UnconfinedTestDispatcher(sched))
        src.byStatus = mapOf("submitted" to listOf(Chore(id = 1, status = "submitted", updatedAt = "t1")))
        val vm = HubViewModel(src, parent, changes, pollMs = 30_000, autoPullMs = 120_000)
        vm.startPolling()
        src.byStatus = mapOf("submitted" to listOf(Chore(id = 1, status = "submitted", updatedAt = "t2")))
        sched.advanceTimeBy(30_001); sched.runCurrent()
        assertEquals(true, vm.state.value.hasNewData) // flagged, still waiting
        sched.advanceTimeBy(90_000); sched.runCurrent()
        assertEquals(true, vm.state.value.hasNewData) // under two minutes
        sched.advanceTimeBy(30_000); sched.runCurrent()
        assertEquals(false, vm.state.value.hasNewData) // pulled on its own
        vm.stopPolling()
    }

    @Test fun nothingPollsUntilTheScreenAsksFor() {
        val sched = kotlinx.coroutines.test.TestCoroutineScheduler()
        Dispatchers.setMain(UnconfinedTestDispatcher(sched))
        HubViewModel(src, parent, changes, pollMs = 30_000)
        val after = src.queries.size
        sched.advanceTimeBy(120_000); sched.runCurrent()
        assertEquals(after, src.queries.size)
    }

    @Test fun wideScreenLoadsAllFourColumnsOnce() {
        val vm = HubViewModel(src, parent, changes)
        vm.loadColumns(); vm.loadColumns()
        assertEquals(1, src.queries.count { it == "paid" })
        assertEquals(1, src.queries.count { it == "approved" })
    }
}
