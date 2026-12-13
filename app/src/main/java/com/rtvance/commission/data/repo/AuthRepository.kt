package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.CommissionApi
import com.rtvance.commission.data.model.LoginRequest
import com.rtvance.commission.data.model.LoginResponse
import com.rtvance.commission.data.model.MeResponse
import com.rtvance.commission.data.model.PublicUser
import com.rtvance.commission.data.net.PersistentCookieJar

interface AuthSource {
    suspend fun checkReachable(): ApiResult<Unit>
    suspend fun currentUser(): ApiResult<MeResponse?>
    suspend fun profiles(): ApiResult<List<PublicUser>>
    suspend fun login(userId: Int, pin: String): ApiResult<LoginResponse>
    suspend fun logout()
}

class AuthRepository(
    private val api: CommissionApi,
    private val jar: PersistentCookieJar,
    private val timeouts: Timeouts = Timeouts(),
) : AuthSource {
    override suspend fun checkReachable(): ApiResult<Unit> =
        apiCall(timeouts.pingMs) { api.ping() }.map { }

    /** Ok(null) means "reachable but not signed in". */
    override suspend fun currentUser(): ApiResult<MeResponse?> {
        val r: ApiResult<MeResponse?> = apiCall(timeouts.readMs) { api.me() }
        return if (r is ApiResult.Failure && r.error.status == 401) ApiResult.Ok(null) else r
    }

    override suspend fun profiles(): ApiResult<List<PublicUser>> = apiCall(timeouts.readMs) { api.users() }

    override suspend fun login(userId: Int, pin: String): ApiResult<LoginResponse> =
        apiCall(timeouts.loginMs) { api.login(LoginRequest(userId, pin)) }

    /** Best-effort server logout, then always drop the local session. */
    override suspend fun logout() {
        apiCall(timeouts.loginMs) { api.logout() }
        jar.clear()
    }
}
