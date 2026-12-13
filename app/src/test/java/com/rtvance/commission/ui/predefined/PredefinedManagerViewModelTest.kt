package com.rtvance.commission.ui.predefined

import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.PredefinedAdminSource
import com.rtvance.commission.domain.PredefinedForm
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
class PredefinedManagerViewModelTest {
    private class Fake : PredefinedAdminSource {
        var items = listOf(PredefinedChore(id = 1, taskName = "Dishes", roomCategory = "Kitchen"))
        var writeResult: ApiResult<Unit> = ApiResult.Ok(Unit)
        val calls = mutableListOf<String>()
        override suspend fun all(): ApiResult<List<PredefinedChore>> = ApiResult.Ok(items)
        override suspend fun create(form: PredefinedForm): ApiResult<Unit> { calls += "create:${form.taskName}"; return writeResult }
        override suspend fun update(id: Int, form: PredefinedForm): ApiResult<Unit> { calls += "update:$id:${form.taskName}"; return writeResult }
        override suspend fun delete(id: Int): ApiResult<Unit> { calls += "delete:$id"; return writeResult }
    }

    private lateinit var src: Fake
    private lateinit var vm: PredefinedManagerViewModel
    private val ok = PredefinedForm(taskName = "Vacuum", roomCategory = "Bedroom")

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()); src = Fake(); vm = PredefinedManagerViewModel(src) }
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun loadsEveryEntryIncludingHiddenOnes() {
        assertEquals(1, vm.state.value.items.size); assertTrue(!vm.state.value.loading)
    }

    @Test fun addPostsThenReloadsAndClosesTheForm() {
        vm.edit(PredefinedEdit.New)
        src.items = src.items + PredefinedChore(id = 2, taskName = "Vacuum", roomCategory = "Bedroom")
        vm.save(ok)
        assertEquals(listOf("create:Vacuum"), src.calls)
        assertNull(vm.state.value.editing); assertEquals(2, vm.state.value.items.size)
    }

    @Test fun editPatchesTheSelectedEntry() {
        vm.edit(PredefinedEdit.Existing(1)); vm.save(ok)
        assertEquals(listOf("update:1:Vacuum"), src.calls)
    }

    @Test fun incompleteFormIsNotSent() {
        vm.edit(PredefinedEdit.New); vm.save(PredefinedForm(taskName = "x"))
        assertTrue(src.calls.isEmpty()); assertEquals(PredefinedEdit.New, vm.state.value.editing)
    }

    @Test fun failedSaveKeepsTheFormOpenWithTheMessage() {
        src.writeResult = ApiResult.Failure(ApiException(400, "task_name and room_category required"))
        vm.edit(PredefinedEdit.New); vm.save(ok)
        assertEquals("task_name and room_category required", vm.state.value.error)
        assertEquals(PredefinedEdit.New, vm.state.value.editing); assertTrue(!vm.state.value.saving)
    }

    @Test fun deleteNeedsASecondTapAndCancelBacksOut() {
        vm.askDelete(1)
        assertEquals(1, vm.state.value.confirmingDelete)
        vm.askDelete(null)
        assertTrue(src.calls.isEmpty())
        vm.askDelete(1); vm.delete(1)
        assertEquals(listOf("delete:1"), src.calls); assertNull(vm.state.value.confirmingDelete)
    }
}
