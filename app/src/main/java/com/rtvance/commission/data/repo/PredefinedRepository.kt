package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.CommissionApi
import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.domain.PredefinedForm
import com.rtvance.commission.domain.predefinedBody

/** Parent/admin management of the quick-add chore list (Settings → Predefined Tasks). */
interface PredefinedAdminSource {
    suspend fun all(): ApiResult<List<PredefinedChore>> = error("unused")
    suspend fun create(form: PredefinedForm): ApiResult<Unit> = error("unused")
    suspend fun update(id: Int, form: PredefinedForm): ApiResult<Unit> = error("unused")
    suspend fun delete(id: Int): ApiResult<Unit> = error("unused")
}

class PredefinedRepository(private val api: CommissionApi, private val timeouts: Timeouts = Timeouts()) : PredefinedAdminSource {
    override suspend fun all() = apiCall(timeouts.readMs) { api.predefinedAll() }
    override suspend fun create(form: PredefinedForm): ApiResult<Unit> = apiCall(timeouts.readMs) { api.predefinedCreate(predefinedBody(form)).close() }
    override suspend fun update(id: Int, form: PredefinedForm): ApiResult<Unit> = apiCall(timeouts.readMs) { api.predefinedUpdate(id, predefinedBody(form)).close() }
    override suspend fun delete(id: Int): ApiResult<Unit> = apiCall(timeouts.readMs) { api.predefinedDelete(id).close() }
}
