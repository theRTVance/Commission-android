package com.rtvance.commission.ui.bank

import com.rtvance.commission.data.model.BankTransaction
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.BankSource
import com.rtvance.commission.data.repo.MyBank
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BankActionsViewModelTest {
    private class Fake : BankSource {
        val calls = mutableListOf<String>()
        var expense: ApiResult<Boolean> = ApiResult.Ok(false)
        var other: ApiResult<Unit> = ApiResult.Ok(Unit)
        override suspend fun myBank(userId: Int): ApiResult<MyBank> = error("unused")
        override suspend fun family(): ApiResult<List<FamilyBalance>> = error("unused")
        override suspend fun ledger(userId: Int): ApiResult<List<BankTransaction>> = error("unused")
        override suspend fun submitExpense(description: String, amount: String, receipt: PhotoFile?): ApiResult<Boolean> {
            calls += "expense:$description:$amount:${receipt != null}"; return expense
        }
        override suspend fun parentExpense(userId: Int, description: String, amount: String, receipt: PhotoFile?, date: String?): ApiResult<Unit> {
            calls += "parentExpense:$userId:$amount"; return other
        }
        override suspend fun rejectExpense(id: Int, note: String): ApiResult<Unit> { calls += "reject:$id"; return other }
        override suspend fun disputePunishment(id: Int, reason: String): ApiResult<Unit> { calls += "dispute:$id"; return other }
        override suspend fun addNote(id: Int, text: String, type: String): ApiResult<Unit> { calls += "note:$id:$type"; return other }
        override suspend fun punish(userId: Int, amount: String, description: String, explanation: String, image: PhotoFile?): ApiResult<Unit> {
            calls += "punish:$userId:$amount"; return other
        }
    }

    private val fake = Fake()
    private val changes = ChoreChanges()
    private lateinit var vm: BankActionsViewModel

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()); vm = BankActionsViewModel(fake, changes) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun invalidInputNeverReachesTheServer() {
        var done = false
        vm.punish(2, "5", "Lying", "too short", null) { done = true }
        assertTrue(fake.calls.isEmpty())
        assertFalse(done)
        assertNotNull(vm.state.value.error)
    }

    @Test fun childExpenseSuccessNotifiesAndWarnsOnLowBalance() {
        fake.expense = ApiResult.Ok(true)
        var notified = 0
        changes.flow.onEach { notified++ }.launchIn(kotlinx.coroutines.CoroutineScope(Dispatchers.Main))
        var result: Boolean? = null
        vm.submitExpense("Lego", "12.50", null) { result = it }
        assertEquals(listOf("expense:Lego:12.50:false"), fake.calls)
        assertEquals(true, result)
        assertEquals(1, notified)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test fun serverRefusalIsShownAndFormStaysOpen() {
        fake.other = ApiResult.Failure(ApiException(400, "Insufficient balance"))
        var done = false
        vm.parentExpense(2, "Shoes", "40", null) { done = true }
        assertFalse(done)
        assertEquals("Insufficient balance", vm.state.value.error)
    }

    @Test fun punishSuccessCallsBackAndClearsError() {
        var done = false
        vm.punish(2, "5", "Lying", "Told a fib about homework", null) { done = true }
        assertTrue(done)
        assertEquals(listOf("punish:2:5"), fake.calls)
    }

    @Test fun unreachableServerGetsFriendlyMessage() {
        fake.other = ApiResult.Unreachable
        vm.parentExpense(2, "Shoes", "40", null) {}
        assertEquals("Can't reach server", vm.state.value.error)
    }

    @Test fun shortRejectOrDisputeReasonIsBlockedLocally() {
        vm.rejectExpense(1, "nope") {}
        vm.dispute(2, "unfair") {}
        assertTrue(fake.calls.isEmpty())
        assertNotNull(vm.state.value.error)
    }

    @Test fun validRejectAndDisputeReachTheServer() {
        var done = 0
        vm.rejectExpense(1, "not a real purchase") { done++ }
        vm.dispute(2, "I did not do that") { done++ }
        assertEquals(listOf("reject:1", "dispute:2"), fake.calls)
        assertEquals(2, done)
    }

    @Test fun noteTypeFollowsRole() {
        vm.addNote(5, "Can I get it back?", asParent = false) {}
        vm.addNote(5, "Sure, tomorrow.", asParent = true) {}
        assertEquals(listOf("note:5:kid_question", "note:5:parent_response"), fake.calls)
        vm.addNote(5, "   ", asParent = true) {}
        assertEquals(2, fake.calls.size)
    }
}
