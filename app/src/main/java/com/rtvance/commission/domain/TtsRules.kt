package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreNote
import com.rtvance.commission.data.model.Prerequisite
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** One spoken clip: [url] is a cached MP3 when the server already has one, otherwise [text] is sent for synthesis. */
data class SpeakItem(val text: String, val url: String? = null, val speaker: String? = null)


/** utils/api.js ttsText: the system voice reads the currency symbol as "Daddy Dollars". */
fun ttsText(text: String): String = text
    .replace(Regex("""₢(\d+)\.00"""), "$1 Daddy Dollars")
    .replace(Regex("""₢(\d+\.\d+)"""), "$1 Daddy Dollars")
    .replace(Regex("""₢(\d+)"""), "$1 Daddy Dollars")

private val LEGACY_HASH_URL = Regex("chc-[0-9a-f]{64}")

/** Legacy SHA-256 style URLs point at files that never existed; ask the server for a fresh one instead. */
fun trustedTtsUrl(url: String?): String? = url?.takeIf { it.isNotBlank() && !LEGACY_HASH_URL.containsMatchIn(it) }

private fun taskNotesText(c: Chore) = c.notes.orEmpty().filter { it.noteType == "task" && it.noteText.isNotBlank() }.joinToString(". ") { it.noteText }

/** The main track, then a separate notes track so editing a note doesn't invalidate the cached main clip. */
private fun mainAndNotes(c: Chore, mainFallback: String): MutableList<SpeakItem> {
    val list = mutableListOf(SpeakItem(c.taskAudioText?.takeIf { it.isNotBlank() } ?: mainFallback, c.taskAudioUrl))
    val notesText = c.notesAudioText?.takeIf { it.isNotBlank() } ?: taskNotesText(c)
    if (notesText.isNotBlank()) list += SpeakItem(notesText, c.notesAudioUrl)
    return list
}

/** ChoreCard.jsx buildPlaylist: chore audio, notes, AI review (three clips), then other notes. */
fun choreCardPlaylist(c: Chore, amount: String, zone: ZoneId = ZoneId.systemDefault()): List<SpeakItem> {
    val due = c.dueInstant?.atZone(zone)?.dayOfWeek?.getDisplayName(TextStyle.FULL, Locale.US)
    val fallback = listOfNotNull(c.taskName, if (c.isPaidChore) "Pays $amount" else "Unpaid", due?.let { "Due $it" }).joinToString(". ")
    val list = mainAndNotes(c, fallback)
    val notes = c.notes.orEmpty()
    notes.firstOrNull { it.noteType == "ai_review" }?.let { n -> parseAiReview(n)?.let { list += aiPlaylist(it) } }
    list += threadPlaylist(notes)
    return list
}

/**
 * Comments, rejection reasons and Catcha's comments as clips, oldest first. Each comment is read by the reader the server
 * chose (`read_by`), Catcha's own recording is played as is, and the raw JSON of his note is never read.
 */
fun threadPlaylist(notes: List<ChoreNote>): List<SpeakItem> = commentThread(notes).mapNotNull { n ->
    if (n.noteType == "character_comment") parseCharacterComment(n)?.let { SpeakItem(it.text, it.audioUrl) }
    else n.noteText.takeIf { it.isNotBlank() }?.let { SpeakItem(if (n.noteType == "rejection") "Rejected: $it" else it, n.audioUrl, n.readBy?.speaker) }
}

/** The top button of the detail screen: the chore, its notes, the review, then every comment, each with its own recording. */
fun choreDetailPlaylist(c: Chore, payAmount: String, statusLabel: String): List<SpeakItem> {
    val fallback = listOfNotNull(c.taskName, if (c.isPaidChore) "Payment: $payAmount" else null, "Status: $statusLabel").joinToString(". ")
    val list = mainAndNotes(c, fallback)
    val notes = c.notes.orEmpty()
    notes.firstOrNull { it.noteType == "ai_review" }?.let { n -> parseAiReview(n)?.let { list += aiPlaylist(it) } }
    list += threadPlaylist(notes)
    return list
}

/** Grandpa's review is up to three clips; reviews from before that carry one combined `speech`. */
fun aiPlaylist(ai: AiReview): List<SpeakItem> =
    if (ai.chatLog.isNotEmpty()) ai.chatLog.map { SpeakItem(it.text, it.audioUrl) }
    else if (ai.playlist.isNotEmpty()) ai.playlist else if (ai.speech.isNotBlank()) listOf(SpeakItem(ai.speech, ai.audioUrl)) else emptyList()

fun prereqSpeech(prereqs: List<Prerequisite>): String {
    val done = { p: Prerequisite -> p.status == "approved" || p.status == "paid" }
    val parts = prereqs.joinToString(", ") { "${it.taskName} — ${if (done(it)) "done" else "not yet done"}" }
    return if (prereqs.all(done)) "All required chores are complete. This chore required: $parts." else "This chore requires $parts."
}

/** TtsStatusBadge.jsx: null means "show nothing" (idle server). */
fun ttsBadgeLabel(available: Boolean, starting: Boolean, busy: Boolean, queueDepth: Int, pct: Int): String? {
    if (!available) return null
    val isStarting = starting && !busy
    val total = queueDepth + if (busy) 1 else 0
    if (!isStarting && !busy && total == 0) return null
    return when {
        isStarting -> "Grandpa warming up…"
        busy -> "$pct%" + if (total > 1) " +${total - 1}" else ""
        else -> "+$total"
    }
}

/** utils/api.js preCacheUserAudio: the scripts to render ahead of time for the child's open chores. */
fun preCacheTexts(chores: List<Chore>): List<String> = chores.flatMap { c ->
    listOfNotNull(c.taskAudioText?.takeIf { it.isNotBlank() } ?: c.taskName.takeIf { it.isNotBlank() }, c.notesAudioText?.takeIf { it.isNotBlank() })
}
