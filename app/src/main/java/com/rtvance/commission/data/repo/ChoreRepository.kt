package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.CommissionApi
import com.rtvance.commission.data.model.AdjustBody
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.CommentBody
import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.data.model.RejectBody
import com.rtvance.commission.data.model.RepeatingChore
import com.rtvance.commission.domain.MarkupUpload
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** A compressed photo ready for upload. */
class PhotoFile(val name: String, val bytes: ByteArray, val mime: String = "image/jpeg")

interface ChoreSource {
    suspend fun activeChores(): ApiResult<List<Chore>>
    suspend fun detail(id: Int): ApiResult<Chore>
    suspend fun chores(statuses: String): ApiResult<List<Chore>> = error("unused")
    /** Same list limited to the last [days] days (the server ignores the limit until it supports it). */
    suspend fun recent(statuses: String, days: Int): ApiResult<List<Chore>> = chores(statuses)
    suspend fun approve(id: Int): ApiResult<Unit> = error("unused")
    suspend fun reject(id: Int, note: String): ApiResult<Unit> = error("unused")
    suspend fun adjust(id: Int, units: String, reason: String): ApiResult<Unit> = error("unused")
    suspend fun acceptAdjustment(id: Int): ApiResult<Unit> = error("unused")
    suspend fun comment(id: Int, text: String): ApiResult<Unit> = error("unused")
    suspend fun submit(
        id: Int,
        units: String,
        notes: String?,
        characterId: String?,
        images: List<PhotoFile>,
    ): ApiResult<Unit> = error("unused")
    suspend fun repeating(): ApiResult<List<RepeatingChore>> = error("unused")
    suspend fun predefined(): ApiResult<List<PredefinedChore>> = error("unused")
    suspend fun submitPredefined(predefinedId: Int, units: String, images: List<PhotoFile>): ApiResult<Unit> =
        error("unused")
    suspend fun createChore(fields: List<Pair<String, String>>, referenceImages: List<PhotoFile>): ApiResult<Unit> =
        error("unused")
    suspend fun replaceChore(id: Int, fields: List<Pair<String, String>>, images: List<PhotoFile>): ApiResult<Unit> =
        error("unused")
    suspend fun deleteChore(id: Int, reason: String, scope: String?): ApiResult<Unit> = error("unused")
    suspend fun addImage(id: Int, photo: PhotoFile, upload: MarkupUpload): ApiResult<Unit> = error("unused")
    suspend fun deleteImage(id: Int, imageId: Int): ApiResult<Unit> = error("unused")
    suspend fun examples(id: Int): ApiResult<com.rtvance.commission.data.model.ExamplesResponse> = error("unused")
    suspend fun setExamples(id: Int, keep: List<Int>, add: List<Int>): ApiResult<com.rtvance.commission.data.model.ExamplesResponse> = error("unused")
}

class ChoreRepository(
    private val api: CommissionApi,
    private val timeouts: Timeouts = Timeouts(),
    private val uploadMs: Long = 60_000,
) : ChoreSource {
    override suspend fun activeChores(): ApiResult<List<Chore>> =
        apiCall(timeouts.readMs) { api.chores(status = ACTIVE_STATUSES) }

    /** Each detail fetch writes a "viewed" audit row server-side (T11): call on open/refresh only. */
    override suspend fun detail(id: Int): ApiResult<Chore> = apiCall(timeouts.readMs) { api.chore(id) }

    override suspend fun chores(statuses: String): ApiResult<List<Chore>> =
        apiCall(timeouts.readMs) { api.chores(status = statuses.ifBlank { null }) }

    override suspend fun recent(statuses: String, days: Int): ApiResult<List<Chore>> =
        apiCall(timeouts.readMs) { api.chores(status = statuses.ifBlank { null }, sinceDays = days) }

    override suspend fun approve(id: Int): ApiResult<Unit> = apiCall(timeouts.readMs) { api.approve(id).close() }

    override suspend fun reject(id: Int, note: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.reject(id, RejectBody(note)).close() }

    override suspend fun adjust(id: Int, units: String, reason: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.adjust(id, AdjustBody(units, reason)).close() }

    override suspend fun acceptAdjustment(id: Int): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.acceptAdjustment(id).close() }

    override suspend fun comment(id: Int, text: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.comment(id, CommentBody(text)).close() }

    override suspend fun submit(
        id: Int,
        units: String,
        notes: String?,
        characterId: String?,
        images: List<PhotoFile>,
    ): ApiResult<Unit> = apiCall(uploadMs) {
        val parts = buildList {
            add(text("units", units))
            if (!notes.isNullOrBlank()) add(text("notes", notes))
            if (characterId != null) add(text("character_id", characterId))
            images.forEach { add(file(it)) }
        }
        api.submit(id, parts).close()
    }

    override suspend fun repeating(): ApiResult<List<RepeatingChore>> = apiCall(timeouts.readMs) { api.repeating() }

    override suspend fun predefined(): ApiResult<List<PredefinedChore>> =
        apiCall(timeouts.readMs) { api.predefined().flat }

    override suspend fun submitPredefined(predefinedId: Int, units: String, images: List<PhotoFile>): ApiResult<Unit> =
        apiCall(uploadMs) {
            val parts = buildList {
                add(text("predefined_id", predefinedId.toString()))
                add(text("units", units))
                images.forEach { add(file(it)) }
            }
            api.submitPredefined(parts).close()
        }

    override suspend fun createChore(fields: List<Pair<String, String>>, referenceImages: List<PhotoFile>): ApiResult<Unit> {
        val r = apiCall(uploadMs) {
            val parts = buildList {
                fields.forEach { (k, v) -> add(text(k, v)) }
                referenceImages.forEach { add(file(it)) }
            }
            api.createChore(parts).close()
        }
        // The server's 5-second duplicate guard means the first tap already created it.
        return if (r is ApiResult.Failure && r.error.status == 409 && !r.error.schoolConflict && r.error.error.startsWith("Duplicate")) ApiResult.Ok(Unit) else r
    }

    override suspend fun replaceChore(id: Int, fields: List<Pair<String, String>>, images: List<PhotoFile>): ApiResult<Unit> =
        apiCall(uploadMs) {
            val parts = buildList {
                fields.forEach { (k, v) -> add(text(k, v)) }
                images.forEach { add(file(it)) }
            }
            api.replaceChore(id, parts).close()
        }

    override suspend fun deleteChore(id: Int, reason: String, scope: String?): ApiResult<Unit> = apiCall(timeouts.readMs) {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("delete_reason", kotlinx.serialization.json.JsonPrimitive(reason.trim()))
            if (scope != null) put("scope", kotlinx.serialization.json.JsonPrimitive(scope))
        }
        api.deleteChore(id, body).close()
    }

    override suspend fun addImage(id: Int, photo: PhotoFile, upload: MarkupUpload): ApiResult<Unit> =
        apiCall(uploadMs) {
            val parts = buildList {
                add(file(photo))
                add(text("image_type", upload.imageType))
                upload.source?.let { add(text("source", it)) }
                upload.parentImageId?.let { add(text("parent_image_id", it.toString())) }
            }
            api.addImages(id, parts).close()
        }

    override suspend fun deleteImage(id: Int, imageId: Int): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.deleteImage(id, imageId).close() }

    override suspend fun examples(id: Int): ApiResult<com.rtvance.commission.data.model.ExamplesResponse> =
        apiCall(timeouts.readMs) { api.examples(id) }

    override suspend fun setExamples(id: Int, keep: List<Int>, add: List<Int>): ApiResult<com.rtvance.commission.data.model.ExamplesResponse> =
        apiCall(timeouts.readMs) { api.setExamples(id, com.rtvance.commission.data.model.ExamplesBody(keep, add)) }

    private fun text(name: String, value: String) = MultipartBody.Part.createFormData(name, value)

    private fun file(p: PhotoFile) =
        MultipartBody.Part.createFormData("images", p.name, p.bytes.toRequestBody(p.mime.toMediaType()))

    companion object {
        const val ACTIVE_STATUSES = "assigned,scheduled,rejected,payment_adjusted"
    }
}
