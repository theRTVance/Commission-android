package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.CommissionApi
import com.rtvance.commission.data.model.BulkConfirmOutcome
import com.rtvance.commission.data.model.BulkDuplicatesBody
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import com.rtvance.commission.data.model.BulkDetection
import com.rtvance.commission.data.model.BulkStatus
import com.rtvance.commission.domain.BulkChoreParams
import com.rtvance.commission.domain.BulkConfirmItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

interface BulkSource {
    suspend fun status(): ApiResult<BulkStatus> = error("unused")
    suspend fun setTier(tier: String): ApiResult<Unit> = error("unused")
    suspend fun detect(photos: List<PhotoFile>, existingImagePaths: List<String>, guideRails: String, notes: String): ApiResult<BulkDetection> = error("unused")
    suspend fun confirm(sessionKey: String, items: List<BulkConfirmItem>, params: BulkChoreParams): ApiResult<BulkConfirmOutcome> = error("unused")
}

class BulkRepository(
    private val api: CommissionApi,
    private val timeouts: Timeouts = Timeouts(),
    private val detectMs: Long = 180_000, // the server gives up after 115 s; the rest is upload time and slack
) : BulkSource {
    override suspend fun status() = apiCall(timeouts.readMs) { api.bulkStatus() }

    override suspend fun setTier(tier: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.bulkTier(buildJsonObject { put("tier", tier) }).close() }

    override suspend fun detect(photos: List<PhotoFile>, existingImagePaths: List<String>, guideRails: String, notes: String) =
        apiCall(detectMs) {
            val parts = buildList {
                photos.forEach { add(MultipartBody.Part.createFormData("images", it.name, it.bytes.toRequestBody(it.mime.toMediaType()))) }
                if (existingImagePaths.isNotEmpty()) {
                    add(MultipartBody.Part.createFormData("existing_image_paths", JsonArray(existingImagePaths.map(::JsonPrimitive)).toString()))
                }
                if (guideRails.isNotBlank()) add(MultipartBody.Part.createFormData("guide_rails", guideRails.trim()))
                if (notes.isNotBlank()) add(MultipartBody.Part.createFormData("bulk_notes", notes.trim()))
            }
            api.bulkDetect(parts)
        }

    override suspend fun confirm(sessionKey: String, items: List<BulkConfirmItem>, params: BulkChoreParams) =
        apiCall(detectMs) {
            try {
                BulkConfirmOutcome.Created(api.bulkConfirm(confirmBody(sessionKey, items, params)))
            } catch (e: HttpException) {
                // 409 = "these look like chores that already exist, choose first": nothing was written.
                val dup = if (e.code() == 409) runCatching {
                    lenientJson.decodeFromString(BulkDuplicatesBody.serializer(), e.response()?.errorBody()?.string() ?: "")
                }.getOrNull() else null
                if (dup != null && dup.conflicts.isNotEmpty()) BulkConfirmOutcome.Duplicates(dup.conflicts) else throw e
            }
        }

    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun confirmBody(sessionKey: String, items: List<BulkConfirmItem>, params: BulkChoreParams) =
            buildJsonObject {
                put("session_key", sessionKey)
                put("ask_on_match", true)
                put("items", JsonArray(items.map { i ->
                    buildJsonObject {
                        put("task_name", i.taskName)
                        put("notes", i.notes)
                        put("bbox", JsonArray(i.bbox.toList().map { JsonPrimitive(it) }))
                        put("image_index", i.imageIndex)
                        put("assigned_user_id", i.assigneeId.toString())
                        put("alt_image_indices", JsonArray(i.altImageIndices.map { JsonPrimitive(it) }))
                        i.onMatch?.let { put("on_match", it) }
                    }
                }))
                put("assigned_user_id", params.assigneeId.toString())
                put("base_units", params.baseUnits)
                put("rate_per_unit", params.ratePerUnit)
                put("is_paid_chore", params.isPaid)
                put("pay_immediately", params.payImmediately)
                put("due_date", params.dueDate?.let(::JsonPrimitive) ?: JsonNull)
                put("repeat_type", params.repeatType)
                put("repeat_days", params.repeatDays?.let(::JsonPrimitive) ?: JsonNull)
                put("window_start", params.windowStart?.let(::JsonPrimitive) ?: JsonNull)
                put("window_end", params.windowEnd?.let(::JsonPrimitive) ?: JsonNull)
            }
}
