package com.rtvance.commission.domain

import com.rtvance.commission.data.model.ApiJson
import com.rtvance.commission.data.model.ChoreNote
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One card of a review: who speaks, what is shown, and the clip to play (contracts.md "Review chat log"). */
data class ChatEntry(val speaker: String?, val name: String?, val image: String?, val text: String, val audioUrl: String?)

/** The `ai_review` note: Grandpa's verdict and what he says about it, with optional pre-recorded clips. */
data class AiReview(
    val verdict: String,
    val speech: String,
    val characterName: String? = null,
    val confidence: String? = null,
    val reason: String? = null,
    val audioUrl: String? = null,
    val playlist: List<SpeakItem> = emptyList(),
    val chatLog: List<ChatEntry> = emptyList(),
)

/** ai_review notes carry JSON in note_text; anything malformed is simply not shown. */
fun parseAiReview(note: ChoreNote): AiReview? {
    if (note.noteType != "ai_review") return null
    return runCatching {
        val o: JsonObject = ApiJson.parseToJsonElement(note.noteText).jsonObject
        fun s(k: String) = o[k]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.contentOrNull
        AiReview(
            verdict = s("verdict") ?: "unsure",
            speech = s("speech") ?: "",
            characterName = s("character_name"),
            confidence = s("confidence")?.takeIf { it != "0" },
            reason = s("reason"),
            audioUrl = s("audio_url"),
            chatLog = (o["chat_log"] as? JsonArray).orEmpty().mapNotNull { e ->
                val item = e as? JsonObject ?: return@mapNotNull null
                fun f(k: String) = item[k]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.contentOrNull
                val text = f("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ChatEntry(f("speaker"), f("name"), f("image"), text, f("audio_url"))
            },
            playlist = (o["audio_playlist"] as? JsonArray).orEmpty().mapNotNull { e ->
                val item = e as? JsonObject ?: return@mapNotNull null
                val text = item["text"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                SpeakItem(text, item["url"]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.contentOrNull)
            },
        )
    }.getOrNull()
}
