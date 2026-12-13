package com.rtvance.commission.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class AdminFormatTest {
    @Test fun uptimeUsesTheLargestTwoUnits() {
        assertEquals("—", fmtUptime(null))
        assertEquals("42s", fmtUptime(42))
        assertEquals("2m 5s", fmtUptime(125))
        assertEquals("3h 4m", fmtUptime(3 * 3600 + 4 * 60 + 9))
        assertEquals("2d 5h", fmtUptime(2 * 86400 + 5 * 3600))
    }

    private val now = Instant.parse("2026-11-05T12:00:00Z")

    @Test fun deviceExpiryBadges() {
        assertEquals(ExpiryBadge("Revoked", Tone.DANGER), deviceExpiry(true, now.plusSeconds(86400L * 30), now))
        assertEquals(ExpiryBadge("Expired", Tone.DANGER), deviceExpiry(false, now.minusSeconds(86400L * 2), now))
        assertEquals(ExpiryBadge("7d left", Tone.WARNING), deviceExpiry(false, now.plusSeconds(86400L * 7), now))
        assertEquals(ExpiryBadge("2d left", Tone.WARNING), deviceExpiry(false, now.plusSeconds(86400L + 3600), now))
        assertEquals(ExpiryBadge("30d left", Tone.SUCCESS), deviceExpiry(false, now.plusSeconds(86400L * 30), now))
    }
}
