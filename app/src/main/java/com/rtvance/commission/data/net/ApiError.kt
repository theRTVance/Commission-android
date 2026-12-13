package com.rtvance.commission.data.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Server errors are {error, code?, field?}; "error" is user-facing and shown verbatim. */
class ApiException(
    val status: Int,
    val error: String,
    val code: String? = null,
    val field: String? = null,
    /** POST /chores: a due or reminder time falls in the child's school windows ([schoolTimes], ISO). */
    val schoolConflict: Boolean = false,
    val schoolTimes: List<String> = emptyList(),
    /** POST /notifications/test: the server sends nothing during the user's school windows. */
    val school: Boolean = false,
) : Exception(error)

@Serializable
data class ApiErrorBody(val error: String? = null, val code: String? = null, val field: String? = null,
    @kotlinx.serialization.SerialName("school_conflict") val schoolConflict: Boolean = false,
    val times: List<String> = emptyList(),
    val school: Boolean = false,
)

private val errJson = Json { ignoreUnknownKeys = true; isLenient = true }

fun parseApiError(status: Int, body: String?): ApiException {
    val parsed = runCatching { errJson.decodeFromString(ApiErrorBody.serializer(), body ?: "") }.getOrNull()
    return ApiException(status, parsed?.error ?: "Request failed ($status)", parsed?.code, parsed?.field, parsed?.schoolConflict == true, parsed?.times.orEmpty(), parsed?.school == true)
}
