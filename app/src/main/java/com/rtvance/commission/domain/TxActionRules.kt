package com.rtvance.commission.domain

import com.rtvance.commission.data.model.BankTransaction
import java.time.Instant

enum class TxAction { APPROVE_EXPENSE, REJECT_EXPENSE, REVERSE_EXPENSE, APPROVE_PUNISHMENT, CANCEL_PUNISHMENT, DISPUTE }

/** What the signed-in person may do to one ledger row (server stays the authority; this only hides dead buttons). */
fun txActions(tx: BankTransaction, isParent: Boolean, now: Instant): Set<TxAction> = when {
    isParent && tx.type == "expense" -> when (tx.status) {
        "pending" -> setOf(TxAction.APPROVE_EXPENSE, TxAction.REJECT_EXPENSE)
        "approved" -> setOf(TxAction.REVERSE_EXPENSE)
        else -> emptySet()
    }
    isParent && tx.type == "punishment" -> when (tx.status) {
        "pending", "disputed" -> setOf(TxAction.APPROVE_PUNISHMENT, TxAction.CANCEL_PUNISHMENT)
        "approved" -> setOf(TxAction.CANCEL_PUNISHMENT)
        else -> emptySet()
    }
    !isParent && tx.type == "punishment" && tx.status == "pending" && withinWindow(tx.disputeWindowEnd, now) ->
        setOf(TxAction.DISPUTE)
    else -> emptySet()
}

private fun withinWindow(end: String?, now: Instant): Boolean =
    end?.let { runCatching { Instant.parse(it) }.getOrNull() }?.isAfter(now) == true

/** Reject reasons, dispute reasons and notes all share the server's 10-character minimum. */
fun reasonError(text: String): String? =
    if (text.trim().length < 10) "Please write at least 10 characters (${text.trim().length}/10)." else null
