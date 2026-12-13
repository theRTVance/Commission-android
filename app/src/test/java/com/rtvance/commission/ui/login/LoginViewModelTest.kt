package com.rtvance.commission.ui.login

import com.rtvance.commission.data.model.LoginResponse
import com.rtvance.commission.data.model.MeResponse
import com.rtvance.commission.data.model.PublicUser
import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.AuthSource
import kotlinx.coroutines.CompletableDeferred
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
class LoginViewModelTest {
    private class FakeAuth : AuthSource {
        var reachable: ApiResult<Unit> = ApiResult.Ok(Unit)
        var me: ApiResult<MeResponse?> = ApiResult.Ok(null)
        var users: ApiResult<List<PublicUser>> = ApiResult.Ok(listOf(PublicUser(3, "Sam", "child", "#abc")))
        var loginResult: ApiResult<LoginResponse> = ApiResult.Ok(LoginResponse(3, "Sam", "child"))
        var loginGate: CompletableDeferred<Unit>? = null
        val loginCalls = mutableListOf<Pair<Int, String>>()
        override suspend fun checkReachable() = reachable
        override suspend fun currentUser() = me
        override suspend fun profiles() = users
        override suspend fun login(userId: Int, pin: String): ApiResult<LoginResponse> {
            loginCalls += userId to pin
            loginGate?.await()
            return loginResult
        }
        override suspend fun logout() {}
    }

    private val sam = PublicUser(3, "Sam", "child", "#abc")
    private lateinit var auth: FakeAuth

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        auth = FakeAuth()
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = LoginViewModel(auth)

    @Test fun showsProfilesWhenSignedOut() {
        val v = vm()
        assertEquals(LoginUiState.Profiles(listOf(sam)), v.state.value)
    }

    @Test fun emptyProfileListIsStillProfilesState() {
        auth.users = ApiResult.Ok(emptyList())
        assertEquals(LoginUiState.Profiles(emptyList()), vm().state.value)
    }

    @Test fun unreachableThenRetry() {
        auth.reachable = ApiResult.Unreachable
        val v = vm()
        assertEquals(LoginUiState.Unreachable, v.state.value)
        auth.reachable = ApiResult.Ok(Unit)
        v.retry()
        assertTrue(v.state.value is LoginUiState.Profiles)
    }

    @Test fun existingSessionGoesStraightIn() {
        auth.me = ApiResult.Ok(MeResponse(3, "Sam", null, "parent"))
        val st = vm().state.value as LoginUiState.SignedIn
        assertEquals("parent", st.user.role)
        assertTrue(st.user.isParent)
    }

    @Test fun fourthDigitTriggersLoginExactlyOnce() {
        val v = vm()
        v.selectUser(sam)
        "1234".forEach(v::pressDigit)
        v.pressDigit('5')
        assertEquals(listOf(3 to "1234"), auth.loginCalls)
        assertTrue(v.state.value is LoginUiState.SignedIn)
    }

    @Test fun wrongPinShowsMessageAndClearsDigits() {
        auth.loginResult = ApiResult.Failure(ApiException(401, "Incorrect PIN"))
        val v = vm()
        v.selectUser(sam)
        "0000".forEach(v::pressDigit)
        val s = v.state.value as LoginUiState.Pin
        assertEquals("Incorrect PIN", s.error)
        assertEquals("", s.digits)
        assertEquals(false, s.busy)
    }

    @Test fun lockoutMessageIsShown() {
        auth.loginResult = ApiResult.Failure(ApiException(429, "Account locked. Try again in 14 minute(s)."))
        val v = vm()
        v.selectUser(sam)
        "1111".forEach(v::pressDigit)
        assertTrue((v.state.value as LoginUiState.Pin).error!!.contains("locked"))
    }

    @Test fun keysIgnoredWhileBusy() {
        auth.loginGate = CompletableDeferred()
        val v = vm()
        v.selectUser(sam)
        "1234".forEach(v::pressDigit)
        assertTrue((v.state.value as LoginUiState.Pin).busy)
        v.pressDigit('9'); v.backspace()
        assertEquals("1234", (v.state.value as LoginUiState.Pin).digits)
        auth.loginGate!!.complete(Unit)
        assertEquals(1, auth.loginCalls.size)
    }

    @Test fun networkFailureDuringLoginShowsCantReach() {
        auth.loginResult = ApiResult.Unreachable
        val v = vm()
        v.selectUser(sam)
        "1234".forEach(v::pressDigit)
        val s = v.state.value as LoginUiState.Pin
        assertEquals("Can't reach server. Try again.", s.error)
    }

    @Test fun backReturnsToProfiles() {
        val v = vm()
        v.selectUser(sam)
        v.back()
        assertTrue(v.state.value is LoginUiState.Profiles)
    }

    @Test fun backspaceRemovesLastDigit() {
        val v = vm()
        v.selectUser(sam)
        v.pressDigit('1'); v.pressDigit('2'); v.backspace()
        assertEquals("1", (v.state.value as LoginUiState.Pin).digits)
    }
}
