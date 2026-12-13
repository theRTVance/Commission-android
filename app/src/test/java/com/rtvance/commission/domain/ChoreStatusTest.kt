package com.rtvance.commission.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChoreStatusTest {
    private val now = Instant.parse("2026-11-04T18:00:00Z")
    private val past = Instant.parse("2026-11-01T18:00:00Z")

    @Test fun submittedPastDueIsNotOverdue() = assertFalse(isOverdue(ChoreStatus.SUBMITTED, past, now))
    @Test fun noDueDateIsNotOverdue() = assertFalse(isOverdue(ChoreStatus.ASSIGNED, null, now))
    @Test fun rejectedPastDueIsOverdue() = assertTrue(isOverdue(ChoreStatus.REJECTED, past, now))
    @Test fun assignedFutureIsNotOverdue() =
        assertFalse(isOverdue(ChoreStatus.ASSIGNED, Instant.parse("2026-11-09T00:00:00Z"), now))
    @Test fun paymentAdjustedPastDueIsOverdue() = assertTrue(isOverdue(ChoreStatus.PAYMENT_ADJUSTED, past, now))
    @Test fun parsesWire() = assertEquals(ChoreStatus.PAYMENT_ADJUSTED, ChoreStatus.fromWire("payment_adjusted"))
    @Test fun unknownWireFallsBackToAssigned() = assertEquals(ChoreStatus.ASSIGNED, ChoreStatus.fromWire("zzz"))
    @Test fun labels() {
        assertEquals("Pending Approval", ChoreStatus.SUBMITTED.label)
        assertEquals("Pending Payment", ChoreStatus.APPROVED.label)
        assertEquals("Paid Out", ChoreStatus.PAID.label)
    }
}
