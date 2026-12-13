package com.rtvance.commission.data.repo

import com.rtvance.commission.data.api.CommissionApi
import com.rtvance.commission.domain.trustedTtsUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** The server-side voice ("Grandpa Choragous"): ask for a cached MP3 URL for some text, then fetch the bytes. */
class TtsRepository(private val api: CommissionApi) {
    /**
     * utils/api.js resolveTtsUrl: use the clip the server already gave us if it looks sound, otherwise ask for one.
     * The server may be slow to wake its voice model, so after 2 s we nudge it, and give up after 5 s (the caller
     * then falls back to the phone's own voice so the child hears something right away).
     */
    suspend fun resolveUrl(text: String, known: String?, scope: CoroutineScope, speaker: String? = null): String? {
        trustedTtsUrl(known)?.let { return it }
        val wake = scope.launch(Dispatchers.IO) { delay(2000); runCatching { api.ttsWake().close() } }
        try {
            val r = apiCall(5000) { api.tts(buildJsonObject { put("text", JsonPrimitive(text)); speaker?.let { put("speaker", JsonPrimitive(it)) } }) }
            if (r !is ApiResult.Ok) return null
            if (r.value["error"]?.jsonPrimitive?.contentOrNull == "tts_unavailable") return null
            return r.value["url"]?.jsonPrimitive?.contentOrNull
        } finally { wake.cancel() }
    }

    suspend fun bytes(url: String): ByteArray? = (apiCall(60_000) { api.raw(url).use { b -> withContext(Dispatchers.IO) { b.bytes() } } } as? ApiResult.Ok)?.value

    suspend fun status(): JsonObject? = (apiCall(8000) { api.ttsStatus() } as? ApiResult.Ok)?.value

    suspend fun submitPhraseReady(text: String): Boolean =
        (apiCall(8000) { api.submitPhraseStatus(text) } as? ApiResult.Ok)?.value?.get("ready")?.jsonPrimitive?.contentOrNull == "true"

    /** Fire-and-forget: ask the server to render the chore scripts now so they are ready when tapped. */
    suspend fun preCache(texts: List<String>) {
        // Only the first few, and stop at the first failure or busy answer: this must never pile work on a struggling server.
        for (t in texts.take(PRECACHE_LIMIT)) {
            if (apiCall(5000) { api.tts(buildJsonObject { put("text", JsonPrimitive(t)) }) } !is ApiResult.Ok) return
        }
    }

    private companion object { const val PRECACHE_LIMIT = 5 }
}
