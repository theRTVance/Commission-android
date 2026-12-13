package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalTime
import java.time.ZonedDateTime

const val MIN_REASON = 10

/** Null when the text is acceptable, else the message to show. Trimmed length is what the server counts. */
fun validateReason(text: String, min: Int = MIN_REASON): String? =
    if (text.trim().length >= min) null else "Minimum $min characters required"

fun adjustedAmount(units: BigDecimal, rate: BigDecimal): BigDecimal =
    units.multiply(rate).setScale(2, RoundingMode.HALF_UP)

/** Quick-pick unit values around what the child submitted: floor, round, ceil (distinct, > 0). */
fun quickPicks(submitted: BigDecimal): List<BigDecimal> =
    listOf(
        submitted.setScale(0, RoundingMode.FLOOR),
        submitted.setScale(0, RoundingMode.HALF_UP),
        submitted.setScale(0, RoundingMode.CEILING),
    ).filter { it.signum() > 0 }.distinct()

/** Units sent to the server: plain decimal text, no exponent, no trailing zeros noise. */
fun unitsText(units: BigDecimal): String = units.stripTrailingZeros().toPlainString()

/** True if any required chore is not yet approved or paid (parent warning before approving). */
fun unmetPrerequisites(c: Chore): Int =
    c.prerequisites.orEmpty().count { it.status != "approved" && it.status != "paid" }

val SUBMITTABLE_STATUSES = setOf("assigned", "rejected", "payment_adjusted")

/** Where "now" sits against a chore's submit window. The window is the on-time period: late is still submittable. */
enum class SubmitWindow {
    /** Inside the window, or no window applies. On time. */
    OPEN,

    /** After the window ended (or a later day). It can still be submitted, but it is late and is not paid. */
    LATE,

    /** On the due day but before the window opens. Not allowed yet. */
    NOT_YET,
}

/** The window only applies on the due day; overnight windows (end < start) are supported. */
fun submitWindow(c: Chore, now: ZonedDateTime): SubmitWindow {
    val start = c.windowStartTime ?: return SubmitWindow.OPEN
    val end = c.windowEndTime ?: return SubmitWindow.OPEN
    val dueDay = c.dueInstant?.atZone(now.zone)?.toLocalDate() ?: return SubmitWindow.OPEN
    val today = now.toLocalDate()
    if (dueDay.isBefore(today)) return SubmitWindow.LATE
    if (dueDay.isAfter(today)) return SubmitWindow.OPEN // a future day is handled by isFutureDay
    val t: LocalTime = now.toLocalTime()
    return if (end >= start) when {
        t < start -> SubmitWindow.NOT_YET
        t <= end -> SubmitWindow.OPEN
        else -> SubmitWindow.LATE
    } else if (t >= start || t <= end) SubmitWindow.OPEN else SubmitWindow.NOT_YET
}

/** Submitting is allowed unless the window has not opened yet; being late does not block it. */
fun inWindow(c: Chore, now: ZonedDateTime): Boolean = submitWindow(c, now) != SubmitWindow.NOT_YET

fun isFutureDay(c: Chore, now: ZonedDateTime): Boolean {
    val due = c.dueInstant ?: return false
    return due.atZone(now.zone).toLocalDate().isAfter(now.toLocalDate())
}

fun canSubmit(c: Chore, photoCount: Int, inWindow: Boolean, busy: Boolean): Boolean =
    !busy && inWindow && (photoCount > 0 || !c.requireProof)

/** The longest side Claude reads at full detail; anything bigger is shrunk on its side, so editing larger only costs memory. */
const val CLAUDE_MAX_EDGE = 1568

/**
 * Longest side of the markup editor's bitmap for a device whose app heap is [memoryClassMb]. The editor holds about three
 * ARGB copies (original, working, undo) of a roughly 4:3 picture, and may use a quarter of the heap. Never above what
 * Claude uses, never below 1024.
 */
/** Long edge, in pixels, of every proof photo sent to the server (1568 is the most the AI reviewer reads; a 1568x1176 bitmap is only ~7 MB). */
const val PROOF_MAX_EDGE = 1568

fun markupMaxEdge(memoryClassMb: Int): Int {
    val budgetBytes = memoryClassMb * 1024.0 * 1024.0 * 0.25
    val pixels = budgetBytes / (3 * 4)
    return kotlin.math.sqrt(pixels / 0.75).toInt().coerceIn(1024, CLAUDE_MAX_EDGE)
}

/** Power-of-two decode sample so the long edge stays at or above [maxEdge]; exact scaling happens after decode. */
fun sampleSize(width: Int, height: Int, maxEdge: Int = 1600): Int {
    var long = maxOf(width, height)
    var s = 1
    while (long / 2 >= maxEdge) { long /= 2; s *= 2 }
    return s
}
