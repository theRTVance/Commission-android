package com.rtvance.commission.data.repo

import com.rtvance.commission.data.net.ApiException
import com.rtvance.commission.data.net.parseApiError
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    /** The server answered with an error; [error].error is user-facing text. */
    data class Failure(val error: ApiException) : ApiResult<Nothing>
    /** No usable answer: offline, refused, or too slow. */
    data object Unreachable : ApiResult<Nothing>
}

/** Per-call caps from the handoff (slow VPN/dynamic-DNS links caused false "unreachable"). */
data class Timeouts(val pingMs: Long = 15_000, val readMs: Long = 20_000, val loginMs: Long = 8_000)

private const val TAG = "CommissionApi"

suspend fun <T> apiCall(timeoutMs: Long, block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Ok(withTimeout(timeoutMs) { block() })
} catch (e: TimeoutCancellationException) {
    Log.w(TAG, "timed out after ${timeoutMs}ms")
    ApiResult.Unreachable
} catch (e: HttpException) {
    val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
    ApiResult.Failure(parseApiError(e.code(), body))
} catch (e: IOException) {
    Log.w(TAG, "network failure: $e")
    ApiResult.Unreachable
} catch (e: SerializationException) {
    ApiResult.Failure(ApiException(0, "Unexpected response from server"))
} catch (e: IllegalArgumentException) {
    ApiResult.Failure(ApiException(0, "Unexpected response from server"))
}

inline fun <T, R> ApiResult<T>.map(f: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Ok -> ApiResult.Ok(f(value))
    is ApiResult.Failure -> this
    ApiResult.Unreachable -> ApiResult.Unreachable
}
