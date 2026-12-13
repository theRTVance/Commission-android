package com.rtvance.commission.domain

import java.time.Instant

enum class ChoreStatus(val wire: String, val emoji: String, val label: String) {
    ASSIGNED("assigned", "💜", "Assigned"),
    SCHEDULED("scheduled", "📅", "Scheduled"),
    SUBMITTED("submitted", "🕐", "Pending Approval"),
    REJECTED("rejected", "🚫", "Rejected"),
    PAYMENT_ADJUSTED("payment_adjusted", "💲", "Payment Adjusted"),
    APPROVED("approved", "💰", "Pending Payment"),
    PAID("paid", "✅", "Paid Out"),
    DELETED("deleted", "🗑️", "Deleted");

    companion object {
        fun fromWire(s: String?): ChoreStatus = entries.firstOrNull { it.wire == s } ?: ASSIGNED
    }
}

private val OVERDUE_ELIGIBLE = setOf(ChoreStatus.ASSIGNED, ChoreStatus.REJECTED, ChoreStatus.PAYMENT_ADJUSTED)

fun isOverdue(status: ChoreStatus, due: Instant?, now: Instant): Boolean =
    due != null && due.isBefore(now) && status in OVERDUE_ELIGIBLE
