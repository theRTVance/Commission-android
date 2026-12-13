package com.rtvance.commission.ui.bank

import com.rtvance.commission.data.model.BankTransaction
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.BankSource
import com.rtvance.commission.data.repo.MyBank
import com.rtvance.commission.data.repo.UserSource
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.ui.users.UserForm
import com.rtvance.commission.ui.users.UsersViewModel
import com.rtvance.commission.ui.users.buildUserBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BankAndUsersViewModelTest {
    private class FakeBank : BankSource {
        var calls = mutableListOf<String>()
        var familyResult: ApiResult<List<FamilyBalance>> = ApiResult.Ok(listOf(FamilyBalance(2, "Ariya", balance = "-19.50")))
        var mineResult: ApiResult<MyBank> = ApiResult.Ok(MyBank("5.00", "9", "4", emptyList(), emptyList()))
        override suspend fun myBank(userId: Int): ApiResult<MyBank> { calls += "mine:$userId"; return mineResult }
        override suspend fun family(): ApiResult<List<FamilyBalance>> { calls += "family"; return familyResult }
        override suspend fun ledger(userId: Int): ApiResult<List<BankTransaction>> { calls += "ledger:$userId"; return ApiResult.Ok(emptyList()) }
    }

    private class FakeUsers : UserSource {
        val created = mutableListOf<JsonObject>()
        val updated = mutableListOf<Pair<Int, JsonObject>>()
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)
        override suspend fun users(): ApiResult<List<ManagedUser>> = ApiResult.Ok(listOf(ManagedUser(1, "RT")))
        override suspend fun create(body: JsonObject): ApiResult<ManagedUser> {
            created += body
            return when (val r = result) {
                is ApiResult.Ok -> ApiResult.Ok(ManagedUser(9, "New"))
                is ApiResult.Failure -> r
                ApiResult.Unreachable -> ApiResult.Unreachable
            }
        }
        override suspend fun update(id: Int, body: JsonObject): ApiResult<Unit> { updated += id to body; return result }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun childLoadsOwnBankNotFamily() {
        val src = FakeBank()
        val vm = BankViewModel(src, SessionUser(2, "Ariya", "child"), ChoreChanges())
        assertTrue(vm.state.value is BankUiState.Mine)
        assertEquals(listOf("mine:2"), src.calls)
    }

    @Test fun parentLoadsFamily() {
        val src = FakeBank()
        val vm = BankViewModel(src, SessionUser(1, "RT", "admin"), ChoreChanges())
        assertEquals("-19.50", (vm.state.value as BankUiState.Family).kids.single().balance)
    }

    @Test fun firstLoadFailureShowsErrorButLaterFailureKeepsNumbers() {
        val src = FakeBank().also { it.familyResult = ApiResult.Unreachable }
        val vm = BankViewModel(src, SessionUser(1, "RT", "admin"), ChoreChanges())
        assertEquals(BankUiState.Error("Can't reach server"), vm.state.value)
        src.familyResult = ApiResult.Ok(listOf(FamilyBalance(2, "A")))
        vm.refresh()
        src.familyResult = ApiResult.Failure(ApiException(500, "down"))
        vm.refresh()
        assertTrue(vm.state.value is BankUiState.Family)
    }

    @Test fun bankRefreshesOnChoreChanges() {
        val src = FakeBank()
        val changes = ChoreChanges()
        BankViewModel(src, SessionUser(2, "A", "child"), changes)
        changes.notifyChanged()
        assertEquals(2, src.calls.size)
    }

    @Test fun userBodyOmitsBlankPinAndNullsEmail() {
        val b = buildUserBody(UserForm(name = " Sam ", email = "", role = "child", preferredPayday = 6))
        assertEquals("Sam", b["name"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, b["email"])
        assertEquals(6, b["preferred_payday"]!!.jsonPrimitive.content.toInt())
        assertFalse(b.containsKey("pin"))
        assertTrue(b["is_active"]!!.jsonPrimitive.boolean)
    }

    @Test fun paydayOnlyForChildren() {
        val b = buildUserBody(UserForm(name = "P", role = "parent", preferredPayday = 3, pin = "1234", confirmPin = "1234"))
        assertEquals(JsonNull, b["preferred_payday"])
        assertEquals(JsonPrimitive("1234"), b["pin"])
    }

    @Test fun invalidFormNeverReachesServer() {
        val src = FakeUsers()
        val vm = UsersViewModel(src)
        var done = false
        vm.save(null, UserForm(name = "A", pin = "12", confirmPin = "12")) { done = true }
        assertTrue(src.created.isEmpty())
        assertFalse(done)
        assertEquals("PIN must be 4 digits", vm.state.value.formError)
    }

    @Test fun createAndEditGoToTheRightCalls() {
        val src = FakeUsers()
        val vm = UsersViewModel(src)
        var done = 0
        vm.save(null, UserForm(name = "New", pin = "1234", confirmPin = "1234")) { done++ }
        vm.save(1, UserForm(name = "RT")) { done++ }
        assertEquals(1, src.created.size)
        assertEquals(listOf(1), src.updated.map { it.first })
        assertEquals(2, done)
    }

    @Test fun serverRefusalIsShownAndNotDone() {
        val src = FakeUsers().also { it.result = ApiResult.Failure(ApiException(409, "Email already in use")) }
        val vm = UsersViewModel(src)
        var done = false
        vm.save(null, UserForm(name = "X", pin = "1234", confirmPin = "1234")) { done = true }
        assertEquals("Email already in use", vm.state.value.formError)
        assertFalse(done)
        assertFalse(vm.state.value.saving)
        assertNull(vm.state.value.error)
    }
}
