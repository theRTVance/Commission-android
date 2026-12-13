package com.rtvance.commission.data.net

import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.MultipartBody
import okhttp3.Response

/** Read and write limits in milliseconds for one request. */
data class CallLimits(val readMs: Int, val writeMs: Int)

private const val DEFAULT_MS = 30_000
private const val SLOW_MS = 150_000

/**
 * OkHttp's own default is 10 s of silence, which cut off AI detection (30-60 s with several photos) and slow photo
 * uploads and showed "can't reach server". Photo uploads get a long write limit, and the AI calls a long read limit.
 * The per-call timeouts in [com.rtvance.commission.data.repo.apiCall] still cap the whole call.
 */
fun limitsFor(path: String, multipart: Boolean): CallLimits = when {
    path.contains("/bulk-detect") || path.contains("/bulk-confirm") -> CallLimits(SLOW_MS, SLOW_MS)
    multipart -> CallLimits(DEFAULT_MS * 2, SLOW_MS)
    else -> CallLimits(DEFAULT_MS, DEFAULT_MS)
}

class TimeoutInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val limits = limitsFor(req.url.encodedPath, req.body is MultipartBody)
        return chain
            .withReadTimeout(limits.readMs, TimeUnit.MILLISECONDS)
            .withWriteTimeout(limits.writeMs, TimeUnit.MILLISECONDS)
            .proceed(req)
    }
}
