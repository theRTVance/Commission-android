package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KioskRulesTest {
    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-11-05T12:00:00Z")
    private fun due(iso: String?) = kioskDue(iso, now, zone, Locale.US)

    @Test fun dueTextMatchesThePwa() {
        assertEquals("No due date", due(null))
        assertEquals("Today 5:00 PM", due("2026-11-05T17:00:00Z"))
        assertEquals("Today 9:00 AM", due("2026-11-05T09:00:00Z")) // earlier today is still "Today", not overdue
        assertEquals("Overdue · Nov 3", due("2026-11-03T08:00:00Z"))
        assertEquals("Sat, Nov 7, 9:00 AM", due("2026-11-07T09:00:00Z"))
    }

    private fun chore(id: Int, due: String?, status: String = "assigned") = Chore(id = id, dueDate = due, status = status)

    @Test fun soonestFirstAndUndatedLast() {
        val order = kioskOrder(listOf(chore(1, null), chore(2, "2026-11-09T00:00:00Z"), chore(3, "2026-11-06T00:00:00Z")))
        assertEquals(listOf(3, 2, 1), order.map { it.id })
    }

    @Test fun onlyAssignedChoresFromEarlierDaysAreOverdue() {
        assertTrue(kioskOverdue(chore(1, "2026-11-04T23:00:00Z"), now, zone))
        assertFalse(kioskOverdue(chore(2, "2026-11-05T01:00:00Z"), now, zone))
        assertFalse(kioskOverdue(chore(3, "2026-11-01T00:00:00Z", "rejected"), now, zone))
        assertFalse(kioskOverdue(chore(4, null), now, zone))
    }

    @Test fun fingerprintIs64HexAndStable() {
        val a = deviceFingerprint("Commission/1.0", 1200, 800, "en-US", 8, "America/Phoenix")
        assertEquals(64, a.length)
        assertTrue(a.all { it in "0123456789abcdef" })
        assertEquals(a, deviceFingerprint("Commission/1.0", 1200, 800, "en-US", 8, "America/Phoenix"))
        assertFalse(a == deviceFingerprint("Commission/1.0", 1200, 801, "en-US", 8, "America/Phoenix"))
    }
}
