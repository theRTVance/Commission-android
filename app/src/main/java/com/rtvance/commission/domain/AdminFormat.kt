package com.rtvance.commission.domain

import java.time.Instant
import kotlin.math.ceil

/** AdminTab.jsx fmtUptime. */
fun fmtUptime(secs: Long?): String {
    if (secs == null) return "—"
    if (secs < 60) return "${secs}s"
    val m = secs / 60
    if (m < 60) return "${m}m ${secs % 60}s"
    val h = m / 60
    if (h < 24) return "${h}h ${m % 60}m"
    return "${h / 24}d ${h % 24}h"
}

enum class Tone { DANGER, WARNING, SUCCESS }

data class ExpiryBadge(val label: String, val tone: Tone)

/** DeviceManager.jsx expiryBadge: revoked / expired are red, a week or less is amber. */
fun deviceExpiry(revoked: Boolean, expiresAt: Instant?, now: Instant): ExpiryBadge {
    if (revoked) return ExpiryBadge("Revoked", Tone.DANGER)
    val days = expiresAt?.let { ceil((it.toEpochMilli() - now.toEpochMilli()) / 86_400_000.0).toInt() } ?: return ExpiryBadge("No expiry", Tone.SUCCESS)
    return when {
        days < 0 -> ExpiryBadge("Expired", Tone.DANGER)
        days <= 7 -> ExpiryBadge("${days}d left", Tone.WARNING)
        else -> ExpiryBadge("${days}d left", Tone.SUCCESS)
    }
}

/** The "Test Data" seed options, in the order the PWA lists them; all but the aged ones start on. */
val SEED_DEFAULTS: Map<String, Boolean> = linkedMapOf(
    "assigned" to true, "submitted" to true, "approved" to true, "paid" to true,
    "expenses" to true, "punishments" to true, "aged91" to false, "aged181" to false,
)
