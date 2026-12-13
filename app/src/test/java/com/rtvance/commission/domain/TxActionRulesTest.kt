package com.rtvance.commission.domain

import com.rtvance.commission.data.model.BankTransaction
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class TxActionRulesTest {
    private val now = Instant.parse("2026-11-04T12:00:00Z")
    private fun tx(type: String, status: String, windowEnd: String? = null) =
        BankTransaction(1, type = type, status = status, disputeWindowEnd = windowEnd)

    @Test fun parentCanApproveOrRejectPendingExpense() =
        assertEquals(setOf(TxAction.APPROVE_EXPENSE, TxAction.REJECT_EXPENSE), txActions(tx("expense", "pending"), true, now))

    @Test fun parentCanReverseApprovedExpense() =
        assertEquals(setOf(TxAction.REVERSE_EXPENSE), txActions(tx("expense", "approved"), true, now))

    @Test fun parentResolvesDisputedPunishment() =
        assertEquals(setOf(TxAction.APPROVE_PUNISHMENT, TxAction.CANCEL_PUNISHMENT), txActions(tx("punishment", "disputed"), true, now))

    @Test fun parentCanCancelAppliedPunishment() =
        assertEquals(setOf(TxAction.CANCEL_PUNISHMENT), txActions(tx("punishment", "approved"), true, now))

    @Test fun nothingForParentOnEarnings() = assertEquals(emptySet<TxAction>(), txActions(tx("earnings", "approved"), true, now))

    @Test fun childCanDisputeOnlyInsideWindow() {
        assertEquals(setOf(TxAction.DISPUTE), txActions(tx("punishment", "pending", "2026-11-05T00:00:00Z"), false, now))
        assertEquals(emptySet<TxAction>(), txActions(tx("punishment", "pending", "2026-11-04T11:00:00Z"), false, now))
        assertEquals(emptySet<TxAction>(), txActions(tx("punishment", "pending", null), false, now))
        assertEquals(emptySet<TxAction>(), txActions(tx("punishment", "approved", "2026-11-05T00:00:00Z"), false, now))
    }

    @Test fun childHasNoExpenseActions() = assertEquals(emptySet<TxAction>(), txActions(tx("expense", "pending"), false, now))

    @Test fun noteTextAndReasonNeedTenCharacters() {
        assertEquals(null, reasonError("long enough text"))
        assertEquals(true, reasonError("short") != null)
    }
}
