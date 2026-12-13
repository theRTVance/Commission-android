package com.rtvance.commission.ui.hub

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.repo.StampResult
import com.rtvance.commission.data.repo.StampSource
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.data.session.SessionUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Hub's change detection through the small stamps check (replaces comparing the full lists). */
@OptIn(ExperimentalCoroutinesApi::class)
class HubStampsTest {
    private class Chores : ChoreSource {
        var calls = 0
        var data = listOf(Chore(id = 1, status = "submitted", updatedAt = "t1"))
        override suspend fun activeChores(): ApiResult<List<Chore>> = error("unused")
        override suspend fun detail(id: Int): ApiResult<Chore> = error("unused")
        override suspend fun chores(statuses: String): ApiResult<List<Chore>> { calls++; return ApiResult.Ok(if (statuses == "submitted") data else emptyList()) }
        override suspend fun approve(id: Int): ApiResult<Unit> = error("unused")
        override suspend fun repeating() = ApiResult.Ok(emptyList<com.rtvance.commission.data.model.RepeatingChore>())
    }

    private class Stamps(var next: StampResult) : StampSource {
        var calls = 0
        override suspend fun stamps(): StampResult { calls++; return next }
    }

    private val sched = TestCoroutineScheduler()
    private val chores = Chores()
    private val parent = SessionUser(1, "RT", "admin")

    private fun hub(stamps: Stamps): HubViewModel {
        Dispatchers.setMain(UnconfinedTestDispatcher(sched))
        return HubViewModel(chores, parent, ChoreChanges(), pollMs = 30_000, stamps = stamps)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun at(ms: Long) { sched.advanceTimeBy(ms); sched.runCurrent() }
    private fun st(vararg p: Pair<String, String>) = StampResult.Stamps(mapOf(*p))

    @Test fun firstCheckOnlySetsTheBaselineAndLaterChangeFlagsNewDataWithoutDownloadingLists() {
        val stamps = Stamps(st("2" to "a"))
        val vm = hub(stamps)
        val loaded = chores.calls
        vm.startPolling()
        at(30_001)
        assertFalse(vm.state.value.hasNewData) // baseline only
        at(30_000)
        assertFalse(vm.state.value.hasNewData) // same stamps

        stamps.next = st("2" to "b")
        at(30_000)
        assertTrue(vm.state.value.hasNewData)
        assertEquals(loaded, chores.calls) // the check itself never fetched the chore lists
        vm.stopPolling()
    }

    @Test fun reloadingTakesTheCurrentStampsAsTheNewBaselineSoItDoesNotFlagAgain() {
        val stamps = Stamps(st("2" to "a"))
        val vm = hub(stamps)
        vm.startPolling()
        at(30_001)
        stamps.next = st("2" to "b")
        at(30_000)
        assertTrue(vm.state.value.hasNewData)

        vm.refresh()
        assertFalse(vm.state.value.hasNewData)
        at(30_000)
        assertFalse(vm.state.value.hasNewData) // "b" is now the baseline
        vm.stopPolling()
    }

    @Test fun aBusyOrUnreachableServerIsAskedLessOftenAndRecoversAfterOneGoodAnswer() {
        val stamps = Stamps(st("2" to "a"))
        val vm = hub(stamps)
        vm.startPolling()
        at(30_001)
        val base = stamps.calls

        stamps.next = StampResult.Unreachable
        at(30_000) // fails; next wait doubles to 60s
        assertEquals(base + 1, stamps.calls)
        at(30_000) // only 30s later: not asked yet
        assertEquals(base + 1, stamps.calls)
        at(30_000) // 60s since the failure
        assertEquals(base + 2, stamps.calls)

        stamps.next = st("2" to "a")
        at(120_000) // waits 120s after the second failure, then succeeds
        assertEquals(base + 3, stamps.calls)
        at(30_000) // back to the normal 30s
        assertEquals(base + 4, stamps.calls)
        vm.stopPolling()
    }

    @Test fun retryAfterFromTheServerIsHonouredWhenItIsLongerThanOurBackoff() {
        val stamps = Stamps(st("2" to "a"))
        val vm = hub(stamps)
        vm.startPolling()
        at(30_001)
        val base = stamps.calls

        stamps.next = StampResult.Busy(retryAfterMs = 200_000)
        at(30_000)
        assertEquals(base + 1, stamps.calls)
        at(199_000)
        assertEquals(base + 1, stamps.calls)
        at(2_000)
        assertEquals(base + 2, stamps.calls)
        vm.stopPolling()
    }

    @Test fun aServerWithoutStampsFallsBackToComparingTheLists() {
        val stamps = Stamps(StampResult.Unavailable)
        val vm = hub(stamps)
        vm.startPolling()
        at(30_001)
        assertFalse(vm.state.value.hasNewData)
        chores.data = listOf(Chore(id = 1, status = "submitted", updatedAt = "t2"))
        at(30_000)
        assertTrue(vm.state.value.hasNewData)
        vm.stopPolling()
    }
}
