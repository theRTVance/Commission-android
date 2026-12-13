package com.rtvance.commission.domain

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolHoursTest {
    private val z = ZoneId.of("America/Denver")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, z)
    private fun s(json: String) = Json.parseToJsonElement(json).jsonObject
    private val blocked = s("""{"school_notifications_blocked":true,"school_windows":[{"days":[1,2,3,4,5],"start":"08:00","end":"14:30"}]}""")

    @Test fun insideAWeekdayWindowIsSchool() = assertTrue(isSchoolTime(blocked, at(2026, 11, 4, 10, 0))) // Wednesday
    @Test fun endIsExclusiveAndAfterSchoolIsFree() {
        assertFalse(isSchoolTime(blocked, at(2026, 11, 4, 14, 30)))
        assertFalse(isSchoolTime(blocked, at(2026, 11, 4, 7, 59)))
    }
    @Test fun weekendIsFree() = assertFalse(isSchoolTime(blocked, at(2026, 11, 7, 10, 0))) // Saturday
    @Test fun sundayIsDayZero() {
        val sun = s("""{"school_notifications_blocked":true,"school_windows":[{"days":[0],"start":"08:00","end":"14:30"}]}""")
        assertTrue(isSchoolTime(sun, at(2026, 11, 8, 9, 0)))
    }
    @Test fun blockingOffOrNoSettingsNeverBlocks() {
        assertFalse(isSchoolTime(s("""{"school_notifications_blocked":false,"school_windows":[{"days":[3],"start":"00:00","end":"23:59"}]}"""), at(2026, 11, 4, 10, 0)))
        assertFalse(isSchoolTime(null, at(2026, 11, 4, 10, 0)))
    }
    @Test fun noSchoolDaysAndYearEndNeverBlock() {
        val ex = s("""{"school_notifications_blocked":true,"school_exceptions":["2026-11-04"],"school_windows":[{"days":[3],"start":"08:00","end":"14:30"}]}""")
        assertFalse(isSchoolTime(ex, at(2026, 11, 4, 10, 0)))
        val ended = s("""{"school_notifications_blocked":true,"school_year_end":"2026-05-20","school_windows":[{"days":[3],"start":"08:00","end":"14:30"}]}""")
        assertFalse(isSchoolTime(ended, at(2026, 11, 4, 10, 0)))
    }
    @Test fun oldSingleWindowCountsMondayToFriday() {
        val old = s("""{"school_notifications_blocked":true,"school_start":"08:00","school_end":"14:30"}""")
        assertTrue(isSchoolTime(old, at(2026, 11, 4, 9, 0)))
        assertFalse(isSchoolTime(old, at(2026, 11, 7, 9, 0)))
    }
    @Test fun heldAlertsRoundTrip() {
        val back = decodeHeld(encodeHeld(listOf(Alert(5, "Nag", "Dishes", "nag", 42), Alert(6, "Hi", ""))))
        assertEquals(listOf(5, 6), back.map { it.id })
        assertEquals("nag", back[0].type); assertEquals(42, back[0].choreId); assertEquals("", back[1].text)
        assertTrue(decodeHeld(null).isEmpty()); assertTrue(decodeHeld("garbage").isEmpty())
    }

    @Test fun schoolEndIsWhenTheWindowCloses() {
        assertEquals(at(2026, 11, 4, 14, 30), schoolEnd(blocked, at(2026, 11, 4, 10, 17)))
        assertEquals(null, schoolEnd(blocked, at(2026, 11, 4, 15, 0)))
    }
    @Test fun schoolEndChasesBackToBackWindows() {
        val two = s("""{"school_notifications_blocked":true,"school_windows":[{"days":[3],"start":"08:00","end":"12:00"},{"days":[3],"start":"12:00","end":"15:00"}]}""")
        assertEquals(at(2026, 11, 4, 15, 0), schoolEnd(two, at(2026, 11, 4, 9, 0)))
    }
}
