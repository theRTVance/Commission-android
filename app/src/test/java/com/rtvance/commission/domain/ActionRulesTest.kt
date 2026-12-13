package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreImage
import com.rtvance.commission.data.model.Prerequisite
import java.math.BigDecimal
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionRulesTest {
    private val zone = ZoneId.of("America/Denver")
    private fun at(iso: String) = java.time.LocalDateTime.parse(iso).atZone(zone)

    // 2026-11-04 local. Due 12:00 local = 19:00Z.
    private fun chore(start: String? = null, end: String? = null, due: String? = "2026-11-04T19:00:00Z", proof: Boolean = true) =
        Chore(id = 1, dueDate = due, windowStart = start, windowEnd = end, requireProof = proof)

    @Test fun reasonNeedsTenTrimmedChars() {
        assertNotNull(validateReason("123456789"))
        assertNull(validateReason("1234567890"))
        assertNotNull(validateReason("   12345   "))
        assertEquals("Minimum 10 characters required", validateReason(""))
    }

    @Test fun adjustedAmountRoundsHalfUp() {
        assertEquals(BigDecimal("2.50"), adjustedAmount(BigDecimal("2.5"), BigDecimal("1.00")))
        assertEquals(BigDecimal("0.67"), adjustedAmount(BigDecimal("2"), BigDecimal("0.333")))
    }

    @Test fun quickPicksAreFloorRoundCeilDistinct() {
        assertEquals(listOf(BigDecimal("2"), BigDecimal("3")), quickPicks(BigDecimal("2.5")))
        assertEquals(1, quickPicks(BigDecimal("3")).size)
        assertTrue(quickPicks(BigDecimal("0.2")).all { it.signum() > 0 })
    }

    @Test fun unitsTextIsPlain() {
        assertEquals("2.5", unitsText(BigDecimal("2.50")))
        assertEquals("3", unitsText(BigDecimal("3.0")))
        assertEquals("100", unitsText(BigDecimal("1E+2")))
    }

    @Test fun unmetPrerequisitesCountsOnlyUnfinished() {
        val c = Chore(id = 1, prerequisites = listOf(Prerequisite(status = "paid"), Prerequisite(status = "approved"), Prerequisite(status = "assigned")))
        assertEquals(1, unmetPrerequisites(c))
    }

    @Test fun noWindowAlwaysOpen() = assertTrue(inWindow(chore(), at("2026-11-04T03:00:00")))

    @Test fun windowInsideAndOutsideOnDueDay() {
        val c = chore("09:00:00", "17:00:00")
        assertTrue(inWindow(c, at("2026-11-04T12:00:00")))
        assertFalse(inWindow(c, at("2026-11-04T08:59:00"))) // not open yet
        assertEquals(SubmitWindow.NOT_YET, submitWindow(c, at("2026-11-04T08:59:00")))
        assertEquals(SubmitWindow.OPEN, submitWindow(c, at("2026-11-04T17:00:00")))
    }

    @Test fun afterTheWindowOnTheDueDayIsLateButStillSubmittable() {
        val c = chore("09:00:00", "17:00:00")
        assertEquals(SubmitWindow.LATE, submitWindow(c, at("2026-11-04T18:00:00")))
        assertTrue(inWindow(c, at("2026-11-04T18:00:00")))
        assertTrue(canSubmit(c, 1, inWindow(c, at("2026-11-04T23:59:00")), false))
    }

    @Test fun anOverdueDayIsLate() {
        val c = chore("09:00:00", "10:00:00", due = "2026-11-03T19:00:00Z")
        assertEquals(SubmitWindow.LATE, submitWindow(c, at("2026-11-04T12:00:00")))
    }

    @Test fun overnightWindow() {
        val c = chore("22:00:00", "06:00:00")
        assertTrue(inWindow(c, at("2026-11-04T23:30:00")))
        assertTrue(inWindow(c, at("2026-11-04T03:00:00")))
        assertFalse(inWindow(c, at("2026-11-04T12:00:00")))
    }

    @Test fun windowOnlyAppliesOnDueDay() {
        val c = chore("09:00:00", "10:00:00", due = "2026-11-03T19:00:00Z")
        assertTrue(inWindow(c, at("2026-11-04T18:00:00")))
    }

    @Test fun futureDayDetection() {
        assertTrue(isFutureDay(chore(due = "2026-11-05T19:00:00Z"), at("2026-11-04T12:00:00")))
        assertFalse(isFutureDay(chore(), at("2026-11-04T12:00:00")))
        assertFalse(isFutureDay(chore(due = null), at("2026-11-04T12:00:00")))
        // 23:30 local on the 4th is already the 5th in UTC: must still count as today.
        assertFalse(isFutureDay(chore(due = "2026-11-05T06:30:00Z"), at("2026-11-04T23:45:00")))
    }

    @Test fun canSubmitRules() {
        val needs = chore()
        assertFalse(canSubmit(needs, 0, inWindow = true, busy = false))
        assertTrue(canSubmit(needs, 1, true, false))
        assertTrue(canSubmit(chore(proof = false), 0, true, false))
        assertFalse(canSubmit(needs, 1, true, busy = true))
        assertFalse(canSubmit(needs, 1, inWindow = false, busy = false))
    }

    @Test fun characterOnlyWithReferenceImages() {
    }

    @Test fun sampleSizeKeepsAtLeastMaxEdge() {
        assertEquals(2, sampleSize(4000, 3000))
        assertEquals(1, sampleSize(1200, 800))
        assertEquals(1, sampleSize(3199, 2000))
        assertEquals(4, sampleSize(6400, 4800))
    }
}
