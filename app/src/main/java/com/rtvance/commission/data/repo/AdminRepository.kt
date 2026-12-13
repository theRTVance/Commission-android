package com.rtvance.commission.data.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.rtvance.commission.data.api.CommissionApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Settings-screen server tools (payday, storage, devices, AI detection). Responses stay loosely typed like the PWA's. */
class AdminRepository(private val api: CommissionApi, private val timeouts: Timeouts = Timeouts()) {
    suspend fun userDetail(id: Int): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.userDetail(id) }
    suspend fun defaultPayday(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.defaultPayday() }
    suspend fun setDefaultPayday(day: Int): ApiResult<JsonObject> =
        apiCall(timeouts.readMs) { api.setDefaultPayday(buildJsonObject { put("day", JsonPrimitive(day)) }) }
    suspend fun runPayday(): ApiResult<JsonObject> =
        apiCall(120_000) { api.triggerJob(buildJsonObject { put("job", JsonPrimitive("payment")) }) }
    suspend fun storageStats(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.storageStats() }
    suspend fun purge(days: Int): ApiResult<JsonObject> = apiCall(120_000) { api.purgeOldData(days) }
    suspend fun chatterbox(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.chatterboxStatus() }
    suspend fun setChatterbox(installed: Boolean): ApiResult<JsonObject> =
        apiCall(timeouts.readMs) { api.chatterboxToggle(buildJsonObject { put("installed", JsonPrimitive(installed)) }) }
    suspend fun notificationSummary(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.notificationSummary() }
    suspend fun registerDeviceToken(token: String, deviceName: String): ApiResult<Unit> = apiCall(timeouts.readMs) {
        api.registerDeviceToken(buildJsonObject { put("token", JsonPrimitive(token)); put("deviceName", JsonPrimitive(deviceName)) }).close()
    }
    suspend fun testPush(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.testPush(buildJsonObject { }) }
    suspend fun unregisterDeviceToken(token: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.unregisterDeviceToken(buildJsonObject { put("token", JsonPrimitive(token)) }).close() }
    suspend fun uptime(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.uptime() }
    suspend fun devices(admin: Boolean): ApiResult<JsonArray> = apiCall(timeouts.readMs) { if (admin) api.devices() else api.myDevices() }
    suspend fun renameDevice(id: Int, name: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.renameDevice(id, buildJsonObject { put("nickname", JsonPrimitive(name)) }).close() }
    suspend fun revokeDevice(id: Int): ApiResult<Unit> = apiCall(timeouts.readMs) { api.revokeDevice(id).close() }
    suspend fun detectStatus(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.detectStatus() }
    suspend fun setDetectTier(tier: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.setDetectTier(buildJsonObject { put("tier", JsonPrimitive(tier)) }).close() }
    suspend fun resetDetectUsage(): ApiResult<Unit> = apiCall(timeouts.readMs) { api.resetDetectUsage().close() }

    // ── Admin tab ──────────────────────────────────────────────────────────────
    private fun obj(vararg kv: Pair<String, kotlinx.serialization.json.JsonElement>) = buildJsonObject { kv.forEach { (k, v) -> put(k, v) } }

    suspend fun health(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.health() }
    suspend fun restartService(service: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.restartService(obj("service" to JsonPrimitive(service))).close() }
    /** The backend may die before it answers, so any transport failure here is expected, not an error. */
    suspend fun restartBackend(): ApiResult<Unit> = apiCall(timeouts.readMs) { api.restartBackend(obj()).close() }
    suspend fun ttsModel(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.ttsModel() }
    suspend fun setTtsModel(model: String): ApiResult<Unit> =
        apiCall(120_000) { api.setTtsModel(obj("model" to JsonPrimitive(model))).close() }
    suspend fun ttsAudition(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.ttsAudition() }
    suspend fun generateTurbo(text: String): ApiResult<Unit> =
        apiCall(180_000) { api.generateTurbo(obj("text" to JsonPrimitive(text))).close() }
    suspend fun adminTime(): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.adminTime() }
    /** [fakeNowIso] null restores real time. */
    suspend fun setTime(fakeNowIso: String?): ApiResult<JsonObject> =
        apiCall(timeouts.readMs) { api.setTime(obj("fakeNow" to (fakeNowIso?.let { JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull))) }
    suspend fun trigger(job: String): ApiResult<JsonObject> = apiCall(120_000) { api.triggerJob(obj("job" to JsonPrimitive(job))) }
    suspend fun simulatePayday(): ApiResult<JsonObject> = apiCall(120_000) { api.simulatePayday() }
    suspend fun deleteTestData(): ApiResult<JsonObject> = apiCall(120_000) { api.deleteTestData() }
    suspend fun runArchive(): ApiResult<JsonObject> = apiCall(120_000) { api.runArchive(obj()) }
    suspend fun generateStatement(userId: Int, year: Int, month: Int): ApiResult<Unit> =
        apiCall(120_000) { api.generateStatement(obj("userId" to JsonPrimitive(userId), "year" to JsonPrimitive(year), "month" to JsonPrimitive(month))).close() }
    suspend fun seedTestData(opts: Map<String, Boolean>, childId: Int?): ApiResult<JsonObject> = apiCall(120_000) {
        api.seedTestData(buildJsonObject {
            opts.forEach { (k, v) -> put(k, JsonPrimitive(v)) }
            if (childId != null) put("childId", JsonPrimitive(childId))
        })
    }
    suspend fun export(format: String): ApiResult<ByteArray> = apiCall(120_000) { api.export(format).use { b -> withContext(Dispatchers.IO) { b.bytes() } } }
    suspend fun deviceRequests(): ApiResult<JsonArray> = apiCall(timeouts.readMs) { api.deviceRequests() }
    /** Clears a pending request (e.g. its device is gone). Grants nothing, so no step-up. */
    suspend fun dismissDeviceRequest(id: Int): ApiResult<Unit> = apiCall(timeouts.readMs) { api.dismissDeviceRequest(id).close() }
    suspend fun approveDevice(id: Int, nickname: String): ApiResult<JsonObject> =
        apiCall(timeouts.readMs) { api.approveDevice(id, obj("nickname" to JsonPrimitive(nickname))) }
    /** DeviceExpiredOverlay.jsx "Request access": returns the poll token to wait on. */
    suspend fun requestDevice(fingerprint: String, nickname: String): ApiResult<JsonObject> =
        apiCall(timeouts.readMs) { api.requestDevice(obj("fingerprint" to JsonPrimitive(fingerprint), "nickname" to JsonPrimitive(nickname))) }
    suspend fun pollDevice(token: String): ApiResult<JsonObject> = apiCall(timeouts.readMs) { api.pollDevice(token) }
    suspend fun fetchBytes(url: String): ApiResult<ByteArray> = apiCall(120_000) { api.raw(url).use { b -> withContext(Dispatchers.IO) { b.bytes() } } }
}
