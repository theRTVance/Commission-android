package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class NagMode(val label: String) { OFF("Off"), HOURLY("Every hour"), ESCALATE("Escalating (60→30→15→7→1 min)") }

enum class RepeatType(val id: String, val label: String) {
    NONE("none", "No Repeat"), DAILY("daily", "Daily"), WEEKLY("weekly", "Weekly"), MONTHLY("monthly", "+ Monthly")
}

/** ReminderPicker.jsx spec: a preset offset ("preset_15m" | "preset_1h" | "preset_1d") or a custom time. */
data class Reminder(val type: String, val remindAt: String? = null)

val REMINDER_PRESETS = listOf("preset_15m" to "15 min before", "preset_1h" to "1 hr before", "preset_1d" to "1 day before")

/** Everything the chore creator form edits, as the user typed it. Defaults mirror ChoreCreator.jsx. */
data class ChoreDraft(
    val name: String = "",
    val assigneeId: Int? = null,
    val notes: String = "",
    val notifyOnAssign: Boolean = true,
    val nag: NagMode = NagMode.HOURLY,
    val due: Instant? = null,
    val requireProof: Boolean = true,
    val lateUnpaid: Boolean = false,
    /** "No AI review" for a repeating chore (series-wide). */
    val skipAiReview: Boolean = false,
    val deadlineEnforced: Boolean = false,
    val autoRemoveEnabled: Boolean = false,
    val autoRemoveDays: String = "7",
    val paid: Boolean = false,
    val units: String = "1",
    val rate: String = "1.00",
    val unpaidReason: String = "",
    val payImmediately: Boolean = false,
    val windowStart: LocalTime? = null,
    val windowEnd: LocalTime? = null,
    val reminders: List<Reminder> = emptyList(),
    val repeat: RepeatType = RepeatType.NONE,
    val interval: Int = 1,
    val weekDays: Set<Int> = emptySet(),
    val monthDays: Set<Int> = setOf(1),
    val prereqIds: Set<Int> = emptySet(),
    /** Set when a parent started from a predefined task; the server keeps the link to the template. */
    val predefinedId: Int? = null,
)

/** Parents and admins are never paid for their own chores; the form shows a note instead of payment. */
fun isPaidRole(role: String) = role == "child"

fun choreDraftError(d: ChoreDraft, assigneeRole: String): String? {
    if (d.name.isBlank()) return "Task name is required"
    if (d.assigneeId == null) return "Please select who this is for"
    if (isPaidRole(assigneeRole) && d.paid) {
        if (d.units.trim().toBigDecimalOrNull()?.let { it.signum() > 0 } != true) return "Units must be a number above 0."
        if (d.rate.trim().toBigDecimalOrNull()?.let { it.signum() >= 0 } != true) return "Rate must be a number (0 or more)."
    }
    if (d.repeat == RepeatType.WEEKLY && d.weekDays.isEmpty()) return "Pick at least one day of the week."
    if (d.repeat == RepeatType.MONTHLY && d.monthDays.none { it in 1..31 }) return "Pick a day of the month."
    return null
}

internal val clock = DateTimeFormatter.ofPattern("HH:mm")

private val wallClock = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

/** The due time as the person picked it on this device, "2026-11-05T16:00": the web form sends the same and the server decides what zone it means. */
fun dueWallClock(due: Instant?): String = due?.atZone(java.time.ZoneId.systemDefault())?.format(wallClock) ?: ""

private fun reminderJson(list: List<Reminder>) = list.joinToString(",", "[", "]") { r ->
    if (r.type == "custom") "{\"type\":\"custom\",\"remind_at\":\"${r.remindAt}\"}" else "{\"type\":\"${r.type}\"}"
}

/**
 * Multipart text fields exactly as ChoreCreator.jsx sends them: POST /chores when [scope] is null and
 * [edit] is false, POST /chores/:id/replace when [edit] is true (which also always sends windows, reminders, prerequisites).
 */
fun buildChoreFields(d: ChoreDraft, edit: Boolean = false, scope: String? = null, confirmSchool: Boolean = false, sendRepeat: Boolean = true): List<Pair<String, String>> = buildList {
    if (confirmSchool && !edit) add("confirm_school" to "true")
    add("task_name" to d.name.trim())
    if (!edit) d.predefinedId?.let { add("predefined_chore_id" to it.toString()) }
    add("assigned_user_id" to d.assigneeId.toString())
    if (!edit && d.notes.isNotBlank()) add("notes" to d.notes.trim())
    add("due_date" to dueWallClock(d.due))
    add("base_units" to d.units.trim())
    add("rate_per_unit" to d.rate.trim())
    add("is_paid_chore" to d.paid.toString())
    if (!d.paid) add("unpaid_reason" to d.unpaidReason.trim())
    add("pay_immediately" to d.payImmediately.toString())
    add("deadline_enforced" to d.deadlineEnforced.toString())
    add("auto_remove_days" to if (d.autoRemoveEnabled) (d.autoRemoveDays.trim().toIntOrNull() ?: 7).toString() else "")
    add("require_proof" to d.requireProof.toString())
    add("late_unpaid" to d.lateUnpaid.toString())
    add("skip_ai_review" to d.skipAiReview.toString())
    add("nag_interval_minutes" to if (d.nag == NagMode.OFF) "off" else "60")
    add("nag_escalate" to (d.nag == NagMode.ESCALATE).toString())
    // Editing a repeating chore only sends the schedule when it was changed for the whole series (omitted = unchanged).
    if (sendRepeat) {
        add("repeat_type" to d.repeat.id)
        add("repeat_interval" to d.interval.toString())
        when (d.repeat) {
            RepeatType.WEEKLY -> add("repeat_days" to d.weekDays.sorted().joinToString(",", "[", "]"))
            RepeatType.MONTHLY -> add("repeat_days" to d.monthDays.sorted().joinToString(",", "[", "]"))
            else -> Unit
        }
    }
    if (edit) {
        add("window_start" to (d.windowStart?.format(clock) ?: ""))
        add("window_end" to (d.windowEnd?.format(clock) ?: ""))
        if (d.notes.isNotBlank()) add("notes" to d.notes.trim())
        add("reminders" to reminderJson(d.reminders))
        scope?.let { add("scope" to it) }
        add("prerequisite_chore_ids" to d.prereqIds.sorted().joinToString(",", "[", "]"))
    } else {
        d.windowStart?.let { add("window_start" to it.format(clock)) }
        d.windowEnd?.let { add("window_end" to it.format(clock)) }
        add("notification_message" to d.notifyOnAssign.toString())
        if (d.reminders.isNotEmpty()) add("reminders" to reminderJson(d.reminders))
        if (d.prereqIds.isNotEmpty()) add("prerequisite_chore_ids" to d.prereqIds.sorted().joinToString(",", "[", "]"))
    }
}

/** Fields the Reschedule screen sends to /chores/:id/replace. */
fun buildRescheduleFields(due: Instant?, deadlineEnforced: Boolean?, reminders: List<Reminder>): List<Pair<String, String>> = buildList {
    add("due_date" to dueWallClock(due))
    if (deadlineEnforced != null) add("deadline_enforced" to if (deadlineEnforced) "1" else "0")
    if (reminders.isNotEmpty()) add("reminders" to reminderJson(reminders))
}

/** Pre-fill the form from a saved chore (edit mode). */
fun draftFromChore(c: Chore): ChoreDraft = ChoreDraft(
    name = c.taskName,
    assigneeId = c.assignedUserId,
    notes = c.notes.orEmpty().firstOrNull { it.noteType == "task" }?.noteText.orEmpty(),
    nag = when {
        c.nagIntervalMinutes == null -> NagMode.OFF
        c.nagEscalate -> NagMode.ESCALATE
        else -> NagMode.HOURLY
    },
    due = c.dueInstant,
    requireProof = c.requireProof,
    lateUnpaid = c.lateUnpaid,
    skipAiReview = c.skipAiReview,
    deadlineEnforced = c.deadlineEnforced,
    autoRemoveEnabled = c.autoRemoveDays != null,
    autoRemoveDays = c.autoRemoveDays ?: "7",
    paid = c.isPaidChore,
    units = c.baseUnits ?: "1",
    rate = c.ratePerUnit ?: "1.00",
    payImmediately = c.payImmediately,
    windowStart = c.windowStartTime,
    windowEnd = c.windowEndTime,
    repeat = RepeatType.entries.firstOrNull { it.id == c.repeatType } ?: RepeatType.NONE,
    interval = c.repeatInterval?.toIntOrNull() ?: 1,
    weekDays = if (c.repeatType == "weekly") c.repeatDays.orEmpty().toSet() else emptySet(),
    monthDays = if (c.repeatType == "monthly") {
        c.repeatDays.orEmpty().takeIf { it.isNotEmpty() }?.toSet() ?: setOf(c.repeatDayOfMonth?.toIntOrNull() ?: 1)
    } else setOf(1),
    prereqIds = c.prerequisites.orEmpty().map { it.requiredChoreId }.toSet(),
)
