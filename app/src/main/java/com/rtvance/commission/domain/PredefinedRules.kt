package com.rtvance.commission.domain

import com.rtvance.commission.data.model.PredefinedChore
import java.math.BigDecimal
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** PredefinedChoresManager EMPTY_FORM: every value is text or a switch exactly as typed. */
data class PredefinedForm(
    val taskName: String = "",
    val emoji: String = "📋",
    val roomCategory: String = "",
    val baseUnits: String = "1",
    val ratePerUnit: String = "1.00",
    val advancedPay: Boolean = false,
    val payImmediately: Boolean = false,
    val defaultNotes: String = "",
    val isActive: Boolean = true,
)

fun predefinedFormFrom(c: PredefinedChore) = PredefinedForm(
    taskName = c.taskName, emoji = c.emoji ?: "📋", roomCategory = c.roomCategory.orEmpty(),
    baseUnits = c.baseUnits ?: "1", ratePerUnit = c.ratePerUnit ?: "1.00",
    advancedPay = c.advancedPay, payImmediately = c.payImmediately, defaultNotes = c.defaultNotes.orEmpty(), isActive = c.isActive,
)

/** Save needs a name and a category (the server refuses without them). */
fun canSavePredefined(f: PredefinedForm) = f.taskName.isNotBlank() && f.roomCategory.isNotBlank()

/** The JSON the PWA PATCHes/POSTs. */
fun predefinedBody(f: PredefinedForm): JsonObject = buildJsonObject {
    put("task_name", JsonPrimitive(f.taskName))
    put("emoji", JsonPrimitive(f.emoji))
    put("room_category", JsonPrimitive(f.roomCategory))
    put("base_units", JsonPrimitive(f.baseUnits))
    put("rate_per_unit", JsonPrimitive(f.ratePerUnit))
    put("advanced_pay", JsonPrimitive(f.advancedPay))
    put("pay_immediately", JsonPrimitive(f.payImmediately))
    put("default_notes", JsonPrimitive(f.defaultNotes))
    put("is_active", JsonPrimitive(f.isActive))
}

/** Rows grouped by category (A→Z) after filtering on name or category, case-insensitively. */
fun predefinedGroups(all: List<PredefinedChore>, filter: String): List<Pair<String, List<PredefinedChore>>> {
    val q = filter.trim().lowercase()
    return all
        .filter { q.isEmpty() || it.taskName.lowercase().contains(q) || it.roomCategory.orEmpty().lowercase().contains(q) }
        .groupBy { it.roomCategory.orEmpty() }
        .toList()
        .sortedBy { it.first.lowercase() }
}

/** What one completion pays: units × rate to the cent. */
fun predefinedAmount(c: PredefinedChore): BigDecimal =
    (parseMoney(c.baseUnits) * parseMoney(c.ratePerUnit)).setScale(2, java.math.RoundingMode.HALF_UP)

/** The picker's list line: the first 50 characters of the instructions, then an ellipsis. */
fun notesSnippet(notes: String?): String? = notes?.takeIf { it.isNotBlank() }?.let { it.take(50) + "…" }

/**
 * A parent picking a predefined task makes an ordinary chore: named exactly as the template (no "Extra:" prefix, that is
 * only for a child who chooses extra work), paid at the template's rate, assigned later by choosing a child.
 */
fun draftFromTemplate(p: com.rtvance.commission.data.model.PredefinedChore): ChoreDraft {
    val units = p.baseUnits?.takeIf { it.isNotBlank() } ?: "1"
    val rate = p.ratePerUnit?.takeIf { it.isNotBlank() } ?: "1.00"
    return ChoreDraft(
        name = p.taskName,
        notes = p.defaultNotes.orEmpty(),
        paid = (rate.toBigDecimalOrNull()?.signum() ?: 0) > 0,
        units = units,
        rate = rate,
        payImmediately = p.payImmediately,
        predefinedId = p.id,
    )
}
