package com.rtvance.commission.domain

import com.rtvance.commission.data.model.ApiJson
import com.rtvance.commission.data.model.ChoreNote
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A `character_comment` note (Catcha commenting on a chore Timber assigned): the JSON in `note_text`, never shown raw. */
data class CharacterComment(val speaker: String?, val name: String?, val image: String?, val text: String, val audioUrl: String?)

fun parseCharacterComment(note: ChoreNote): CharacterComment? = runCatching {
    val o: JsonObject = ApiJson.parseToJsonElement(note.noteText).jsonObject
    fun s(k: String) = o[k]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull
    val text = s("text")?.takeIf { it.isNotBlank() } ?: return null
    CharacterComment(s("speaker"), s("name") ?: note.authorName, s("image"), text, s("audio_url"))
}.getOrNull()

/** One line of a note for the small notes box on a card. A Catcha note shows his words, never the JSON it is stored as; unreadable ones are hidden. */
fun noteLine(n: ChoreNote): String? = when (n.noteType) {
    "character_comment" -> parseCharacterComment(n)?.let { "${it.name ?: "Catcha"}: ${it.text}" }
    "rejection" -> n.noteText.takeIf { it.isNotBlank() }?.let { "🚫 Rejected: $it" }
    else -> n.noteText.takeIf { it.isNotBlank() }
}

/** The comment writer's first name: the server's `author_name`, else the assignee when the note is theirs. */
fun writerFirstName(n: ChoreNote, assigneeId: Int?, assigneeName: String?): String? =
    (n.authorName?.takeIf { it.isNotBlank() } ?: assigneeName?.takeIf { n.userId != null && n.userId == assigneeId })
        ?.substringBefore(' ')

/** Comments, rejection reasons and character comments share one list, oldest first. */
fun commentThread(notes: List<ChoreNote>): List<ChoreNote> =
    notes.filter { it.noteType == "comment" || it.noteType == "rejection" || it.noteType == "character_comment" }
        .sortedBy { it.createdAt ?: "" }
