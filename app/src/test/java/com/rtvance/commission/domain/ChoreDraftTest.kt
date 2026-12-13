package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreNote
import java.time.Instant
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChoreDraftTest {
    private val ok = ChoreDraft(name = "Dishes", assigneeId = 2)

    private fun fields(d: ChoreDraft, edit: Boolean = false, scope: String? = null) = buildChoreFields(d, edit, scope).toMap()

    @Test fun nameAndAssigneeAreRequired() {
        assertNull(choreDraftError(ok, "child"))
        assertNotNull(choreDraftError(ok.copy(name = "  "), "child"))
        assertNotNull(choreDraftError(ok.copy(assigneeId = null), "child"))
    }

    @Test fun unpaidReasonIsOptionalLikeThePwa() {
        assertNull(choreDraftError(ok.copy(paid = false, unpaidReason = ""), "child"))
    }

    @Test fun weeklyNeedsADayAndMonthlyNeedsADay() {
        assertNotNull(choreDraftError(ok.copy(repeat = RepeatType.WEEKLY), "child"))
        assertNull(choreDraftError(ok.copy(repeat = RepeatType.WEEKLY, weekDays = setOf(1, 3)), "child"))
        assertNotNull(choreDraftError(ok.copy(repeat = RepeatType.MONTHLY, monthDays = emptySet()), "child"))
        assertNull(choreDraftError(ok.copy(repeat = RepeatType.MONTHLY, monthDays = setOf(15)), "child"))
    }

    @Test fun paidChoresNeedValidNumbers() {
        assertNotNull(choreDraftError(ok.copy(paid = true, units = "0"), "child"))
        assertNotNull(choreDraftError(ok.copy(paid = true, rate = "abc"), "child"))
        assertNull(choreDraftError(ok.copy(paid = true, units = "2.5", rate = "0.75"), "child"))
    }

    @Test fun newChoresDefaultToUnpaidAndNeverAutoRemove() {
        val f = fields(ok)
        assertEquals("false", f["is_paid_chore"])
        assertEquals("", f["auto_remove_days"])
        assertEquals("", f["unpaid_reason"])
        assertEquals("Dishes", f["task_name"]); assertEquals("2", f["assigned_user_id"])
        assertEquals("60", f["nag_interval_minutes"]); assertEquals("false", f["nag_escalate"])
        assertEquals("true", f["require_proof"]); assertEquals("true", f["notification_message"])
        assertEquals("none", f["repeat_type"]); assertEquals("", f["due_date"])
        assertFalse(f.containsKey("notes")); assertFalse(f.containsKey("window_start")); assertFalse(f.containsKey("reminders"))
    }

    @Test fun autoRemoveSendsDaysWhenEnabled() =
        assertEquals("3", fields(ok.copy(autoRemoveEnabled = true, autoRemoveDays = "3"))["auto_remove_days"])

    @Test fun nagModesMapToServerFields() {
        assertEquals("off", fields(ok.copy(nag = NagMode.OFF))["nag_interval_minutes"])
        val esc = fields(ok.copy(nag = NagMode.ESCALATE))
        assertEquals("60", esc["nag_interval_minutes"]); assertEquals("true", esc["nag_escalate"])
    }

    @Test fun dueDateIsSentAsTheWallClockTimeThePersonPicked() {
        val zone = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Phoenix"))
        try {
            assertEquals("2026-11-05T09:00", fields(ok.copy(due = Instant.parse("2026-11-05T16:00:00Z")))["due_date"])
        } finally { java.util.TimeZone.setDefault(zone) }
    }

    @Test fun weeklyAndMonthlySendTheDayListAsJson() {
        val w = fields(ok.copy(repeat = RepeatType.WEEKLY, weekDays = setOf(5, 1, 3), interval = 2))
        assertEquals("weekly", w["repeat_type"]); assertEquals("2", w["repeat_interval"]); assertEquals("[1,3,5]", w["repeat_days"])
        assertEquals("[14,28]", fields(ok.copy(repeat = RepeatType.MONTHLY, monthDays = setOf(28, 14)))["repeat_days"])
    }

    @Test fun windowsRemindersAndPrerequisitesAreSentWhenSet() {
        val f = fields(ok.copy(
            windowStart = LocalTime.of(15, 30), windowEnd = LocalTime.of(21, 0),
            reminders = listOf(Reminder("preset_1h"), Reminder("custom", "2026-11-05T16:00:00Z")),
            prereqIds = setOf(9, 4),
        ))
        assertEquals("15:30", f["window_start"]); assertEquals("21:00", f["window_end"])
        assertEquals("""[{"type":"preset_1h"},{"type":"custom","remind_at":"2026-11-05T16:00:00Z"}]""", f["reminders"])
        assertEquals("[4,9]", f["prerequisite_chore_ids"])
    }

    @Test fun editAlwaysSendsWindowsRemindersPrereqsAndScope() {
        val f = fields(ok.copy(notes = "be nice"), edit = true, scope = "all")
        assertEquals("", f["window_start"]); assertEquals("[]", f["reminders"]); assertEquals("[]", f["prerequisite_chore_ids"])
        assertEquals("all", f["scope"]); assertEquals("be nice", f["notes"]); assertFalse(f.containsKey("notification_message"))
    }

    @Test fun rescheduleSendsDueDeadlineAndReminders() {
        val f = buildRescheduleFields(Instant.parse("2026-11-05T16:00:00Z"), true, listOf(Reminder("preset_15m"))).toMap()
        assertEquals(dueWallClock(Instant.parse("2026-11-05T16:00:00Z")), f["due_date"]); assertEquals("1", f["deadline_enforced"]); assertEquals("""[{"type":"preset_15m"}]""", f["reminders"])
        assertEquals("", buildRescheduleFields(null, null, emptyList()).toMap()["due_date"])
    }

    @Test fun draftFromChorePrefillsEveryField() {
        val c = Chore(
            id = 7, taskName = "Tubby", assignedUserId = 3, status = "assigned", dueDate = "2026-11-05T16:00:00Z",
            windowStart = "15:45:00", windowEnd = "23:59:00", isPaidChore = true, baseUnits = "2", ratePerUnit = "1.50",
            repeatType = "weekly", repeatDays = listOf(1, 3), nagIntervalMinutes = "60", nagEscalate = true,
            autoRemoveDays = "5", requireProof = false, deadlineEnforced = true, repeatInterval = "2",
            notes = listOf(ChoreNote(noteText = "scrub it", noteType = "task")),
        )
        val d = draftFromChore(c)
        assertEquals("Tubby", d.name); assertEquals(3, d.assigneeId); assertEquals("scrub it", d.notes)
        assertEquals(NagMode.ESCALATE, d.nag); assertEquals(Instant.parse("2026-11-05T16:00:00Z"), d.due)
        assertTrue(d.autoRemoveEnabled); assertEquals("5", d.autoRemoveDays); assertFalse(d.requireProof); assertTrue(d.deadlineEnforced)
        assertTrue(d.paid); assertEquals("2", d.units); assertEquals("1.50", d.rate)
        assertEquals(RepeatType.WEEKLY, d.repeat); assertEquals(setOf(1, 3), d.weekDays); assertEquals(2, d.interval)
        assertEquals(LocalTime.of(15, 45), d.windowStart); assertEquals(LocalTime.of(23, 59), d.windowEnd)
    }

    @Test fun choreWithoutNagIntervalMeansNagOff() =
        assertEquals(NagMode.OFF, draftFromChore(Chore(id = 1, taskName = "x")).nag)
}
