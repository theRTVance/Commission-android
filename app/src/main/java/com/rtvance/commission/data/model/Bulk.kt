package com.rtvance.commission.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** GET /chores/bulk-detect/status — is AI detection set up, which quality tier, and how many images have been used. */
@Serializable
data class BulkStatus(
    val configured: Boolean = false,
    val tier: String = "mid",
    val usage: Int = 0,
    val balanceWarning: Boolean = false,
)

/** One task the AI found: where it is in which photo (bbox = fractions x,y,w,h) and which other photos show the same thing. */
@Serializable
data class BulkProposal(
    @SerialName("task_name") val taskName: String = "",
    val notes: String = "",
    val bbox: List<Float> = listOf(0f, 0f, 1f, 1f),
    @SerialName("image_index") val imageIndex: Int = 0,
    @SerialName("alt_image_indices") val altImageIndices: List<Int> = emptyList(),
    /** The name doesn't say what the object is (e.g. "green thingy"): the card asks the parent to rename it. */
    val vague: Boolean = false,
)

/** POST /chores/bulk-detect — detection only, nothing is created until bulk-confirm. */
@Serializable
data class BulkDetection(
    @SerialName("session_key") val sessionKey: String = "",
    val proposals: List<BulkProposal> = emptyList(),
    @SerialName("image_count") val imageCount: Int = 0,
)

/** One entry of the bulk-confirm reply: either a new chore, or images merged into an existing one. */
@Serializable
data class BulkConfirmResult(val merged: Boolean = false)

/** One card the server wants a decision on: [index] is its position in the `items` that were sent. [level] is "exact" or "same_noun". */
@Serializable
data class BulkConflict(
    val index: Int = 0,
    @SerialName("task_name") val taskName: String = "",
    val level: String = "",
    val existing: BulkExisting = BulkExisting(),
)

@Serializable
data class BulkExisting(val id: Int = 0, @SerialName("task_name") val taskName: String = "")

/** The 409 body of bulk-confirm when `ask_on_match` found chores that look the same. Nothing has been written yet. */
@Serializable
data class BulkDuplicatesBody(val error: String = "", val conflicts: List<BulkConflict> = emptyList())

/** What bulk-confirm came back with: chores were written, or the server wants a choice first. */
sealed interface BulkConfirmOutcome {
    data class Created(val results: List<BulkConfirmResult>) : BulkConfirmOutcome
    data class Duplicates(val conflicts: List<BulkConflict>) : BulkConfirmOutcome
}
