package com.rtvance.commission.ui.chores

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChoreListViewModelTest {
    private class FakeChores : ChoreSource {
        var result: ApiResult<List<Chore>> = ApiResult.Ok(emptyList())
        var calls = 0
        override suspend fun activeChores(): ApiResult<List<Chore>> { calls++; return result }
        override suspend fun detail(id: Int): ApiResult<Chore> = error("unused")
    }

    private lateinit var src: FakeChores
    private val now = Instant.parse("2026-11-04T19:00:00Z")
    private val zone = ZoneId.of("America/Phoenix")

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()); src = FakeChores() }
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = ChoreListViewModel(src, { now }, zone)

    @Test fun emptyListIsEmptyState() = assertEquals(ChoreListUiState.Empty, vm().state.value)

    @Test fun serverErrorShowsServerMessage() {
        src.result = ApiResult.Failure(ApiException(500, "Database is down"))
        assertEquals(ChoreListUiState.Error("Database is down"), vm().state.value)
    }

    @Test fun unreachableShowsCantReach() {
        src.result = ApiResult.Unreachable
        assertEquals(ChoreListUiState.Error("Can't reach server"), vm().state.value)
    }

    @Test fun refreshRequeries() {
        val v = vm()
        v.refresh()
        assertEquals(2, src.calls)
    }

    @Test fun contentIsGroupedByLocalDay() {
        src.result = ApiResult.Ok(
            listOf(
                Chore(id = 1, taskName = "late", dueDate = "2026-11-03T05:00:00Z"),
                Chore(id = 2, taskName = "now", dueDate = "2026-11-05T06:30:00Z"),
                Chore(id = 3, taskName = "nodue"),
            ),
        )
        val c = vm().state.value as ChoreListUiState.Content
        assertEquals(listOf(1), c.groups.overdue.map { it.id })
        assertEquals(setOf(2, 3), c.groups.today.map { it.id }.toSet())
    }

    @Test fun failedRefreshKeepsExistingContentWithBanner() {
        src.result = ApiResult.Ok(listOf(Chore(id = 3, taskName = "a")))
        val v = vm()
        src.result = ApiResult.Unreachable
        v.refresh()
        val c = v.state.value as ChoreListUiState.Content
        assertEquals(1, c.groups.today.size)
        assertTrue(c.banner != null)
    }

    @Test fun refreshingFlagResets() {
        val v = vm()
        v.refresh()
        assertEquals(false, v.refreshing.value)
    }
}
