package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.CommissionApi
import java.io.IOException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a stamp check found. */
sealed interface StampResult {
    /** One entry per user (a child gets only their own): the last time something about that person changed. */
    data class Stamps(val byUser: Map<String, String>) : StampResult

    /** The server asked us to slow down (429 / 503); [retryAfterMs] is its Retry-After when it sent one. */
    data class Busy(val retryAfterMs: Long?) : StampResult

    /** The endpoint is missing or failed in some other way; callers fall back to the old full-list comparison. */
    data object Unavailable : StampResult

    data object Unreachable : StampResult
}

fun interface StampSource {
    suspend fun stamps(): StampResult
}

/**
 * GET /sync/stamps: a few hundred bytes saying when each person's data last changed. It remembers the ETag and sends it
 * back as If-None-Match, so an unchanged answer is a 304 with no body (the server keeps the stamps in memory).
 */
class SyncRepository(private val api: CommissionApi, private val timeouts: Timeouts = Timeouts()) : StampSource {
    private var etag: String? = null
    private var last: Map<String, String> = emptyMap()

    override suspend fun stamps(): StampResult = try {
        val r = withTimeout(timeouts.readMs) { api.syncStamps(etag) }
        when {
            r.code() == 304 -> StampResult.Stamps(last)
            r.isSuccessful -> {
                val fresh = r.body()?.entries
                    ?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }?.toMap().orEmpty()
                etag = r.headers()["ETag"]
                last = fresh
                StampResult.Stamps(fresh)
            }
            r.code() == 429 || r.code() == 503 -> StampResult.Busy(r.headers()["Retry-After"]?.trim()?.toLongOrNull()?.times(1000))
            else -> StampResult.Unavailable
        }
    } catch (e: TimeoutCancellationException) {
        StampResult.Unreachable
    } catch (e: IOException) {
        StampResult.Unreachable
    } catch (e: SerializationException) {
        StampResult.Unavailable
    }
}
