package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun day(iso: String, zone: ZoneId): LocalDate = Instant.parse(iso).atZone(zone).toLocalDate()

fun isPastDay(iso: String, now: Instant, zone: ZoneId) = day(iso, zone).isBefore(now.atZone(zone).toLocalDate())

/** KioskApp.jsx formatDue. */
fun kioskDue(iso: String?, now: Instant, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    if (iso.isNullOrBlank()) return "No due date"
    val parsed = runCatching { Instant.parse(iso).atZone(zone) }.getOrNull() ?: return "No due date"
    return when {
        parsed.toLocalDate() == now.atZone(zone).toLocalDate() -> "Today " + parsed.format(DateTimeFormatter.ofPattern("h:mm a", locale))
        parsed.toLocalDate().isBefore(now.atZone(zone).toLocalDate()) -> "Overdue · " + parsed.format(DateTimeFormatter.ofPattern("MMM d", locale))
        else -> parsed.format(DateTimeFormatter.ofPattern("EEE, MMM d, h:mm a", locale))
    }
}

/** Soonest due first; chores without a due date go last. */
fun kioskOrder(chores: List<Chore>): List<Chore> =
    chores.sortedWith(compareBy<Chore> { it.dueDate == null }.thenBy { it.dueDate?.let { d -> runCatching { Instant.parse(d) }.getOrNull() } })

fun kioskOverdue(c: Chore, now: Instant, zone: ZoneId = ZoneId.systemDefault()) =
    c.status == "assigned" && c.dueDate != null && runCatching { isPastDay(c.dueDate, now, zone) }.getOrDefault(false)

/** utils/fingerprint.js: SHA-256 of "ua|sw|sh|lang|cores|tz" as 64 hex chars. */
fun deviceFingerprint(ua: String, width: Int, height: Int, lang: String, cores: Int, tz: String): String {
    val raw = listOf(ua, width, height, lang, cores, tz).joinToString("|")
    return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
}
