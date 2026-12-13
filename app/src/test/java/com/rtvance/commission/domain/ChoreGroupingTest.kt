package com.rtvance.commission.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ChoreGroupingTest {
    private data class G(val id: Int, val due: Instant?, val windowEnd: LocalTime? = null, val created: Instant = Instant.parse("2026-10-01T00:00:00Z"))

    private val zone = ZoneId.of("America/Phoenix")
    private val now = Instant.parse("2026-11-04T19:00:00Z") // 12:00 local Nov 4

    private fun group(vararg c: G) =
        groupByDay(c.toList(), now, zone, { it.due }, { it.windowEnd }, { it.created })

    @Test fun lateEveningLocalIsStillToday() {
        // 2026-11-05T06:30Z is 23:30 on Nov 4 in Phoenix; a UTC reading would call it tomorrow
        val g = group(G(1, Instant.parse("2026-11-05T06:30:00Z")))
        assertEquals(listOf(1), g.today.map { it.id })
        assertEquals(emptyList<G>(), g.overdue)
    }

    @Test fun previousLocalDayIsOverdue() {
        val g = group(G(2, Instant.parse("2026-11-04T05:00:00Z"))) // Nov 3 22:00 local
        assertEquals(listOf(2), g.overdue.map { it.id })
    }

    @Test fun noDueDateIsToday() {
        assertEquals(listOf(3), group(G(3, null)).today.map { it.id })
    }

    @Test fun futureGoesInDateBucket() {
        val g = group(G(4, Instant.parse("2026-11-06T20:00:00Z")), G(5, Instant.parse("2026-11-08T20:00:00Z")))
        assertEquals(listOf(LocalDate.of(2026, 11, 6), LocalDate.of(2026, 11, 8)), g.future.keys.toList())
        assertEquals(listOf(4), g.future[LocalDate.of(2026, 11, 6)]!!.map { it.id })
    }

    @Test fun todaySortedByWindowEndThenDue() {
        val a = G(6, Instant.parse("2026-11-04T23:00:00Z"), LocalTime.of(19, 0))
        val b = G(7, Instant.parse("2026-11-04T23:00:00Z"), LocalTime.of(8, 0))
        assertEquals(listOf(7, 6), group(a, b).today.map { it.id })
    }

    @Test fun overdueIsOldestDayFirstThenTimeOfDay() {
        // Nov 3 evening, Nov 1 evening, Nov 3 morning (local Phoenix = UTC-7)
        val a = G(10, Instant.parse("2026-11-04T01:00:00Z"), LocalTime.of(18, 0)) // Nov 3 18:00
        val b = G(11, Instant.parse("2026-11-02T01:00:00Z"), LocalTime.of(18, 0)) // Nov 1 18:00
        val c = G(12, Instant.parse("2026-11-03T20:00:00Z"), LocalTime.of(9, 0))  // Nov 3 13:00
        assertEquals(listOf(11, 12, 10), group(a, b, c).overdue.map { it.id })
    }
}
