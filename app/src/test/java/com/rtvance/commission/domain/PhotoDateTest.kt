package com.rtvance.commission.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PhotoDateTest {
    private val denver = ZoneId.of("America/Denver")
    private val now = ZonedDateTime.of(2026, 11, 14, 10, 20, 0, 0, denver)

    @Test fun samedayIsAccepted() = assertTrue(takenToday("2026:11:14 07:05:00", null, now))
    @Test fun yesterdayIsRefused() = assertFalse(takenToday("2026:11:13 23:59:59", null, now))
    @Test fun missingOrGarbageStampIsRefused() {
        assertFalse(takenToday(null, null, now))
        assertFalse(takenToday("", null, now))
        assertFalse(takenToday("not a date", null, now))
    }
    @Test fun offsetIsConvertedToLocalDay() {
        // 02:00 UTC on the 15th is 19:00 on the 14th in Denver (UTC-7).
        assertTrue(takenToday("2026:11:15 02:00:00", "+00:00", now))
        assertFalse(takenToday("2026:11:14 23:00:00", "-12:00", now)) // 06:00 on the 15th in Denver
    }
}
