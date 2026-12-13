package com.rtvance.commission.domain

import com.rtvance.commission.data.model.BankTransaction
import com.rtvance.commission.data.model.Chore
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class MonthGroup(val key: String, val label: String, val archived: Boolean, val transactions: List<BankTransaction>)

data class LedgerGroups(val needsAttention: List<BankTransaction>, val months: List<MonthGroup>)

fun isDebit(type: String) = type == "expense" || type == "punishment"

fun signedAmount(tx: BankTransaction): String =
    (if (isDebit(tx.type)) "−" else "+") + formatMoney(parseMoney(tx.amount))

/** Pending and disputed rows float to the top; the rest group by calendar month, newest first (PWA parity). */
fun groupLedger(
    transactions: List<BankTransaction>,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): LedgerGroups {
    val (attention, rest) = transactions.partition { it.status == "pending" || it.status == "disputed" }
    fun whenOf(tx: BankTransaction): Instant? =
        (tx.choreDueDate ?: tx.createdAt)?.let { runCatching { Instant.parse(it) }.getOrNull() }

    val months = rest.groupBy { tx ->
        whenOf(tx)?.atZone(zone)?.let { "%04d-%02d".format(it.year, it.monthValue) } ?: "0000-00"
    }.toSortedMap(reverseOrder()).map { (key, list) ->
        val label = if (key == "0000-00") "Undated" else {
            val y = key.substring(0, 4).toInt()
            val m = key.substring(5).toInt()
            "${java.time.Month.of(m).getDisplayName(TextStyle.FULL, locale)} $y"
        }
        MonthGroup(key, label, list.any { it.archived }, list)
    }
    return LedgerGroups(attention, months)
}

/** Pending chore earnings (submitted or approved but unpaid), same formula as the PWA. */
fun pendingEarnings(chores: List<Chore>): BigDecimal =
    chores.fold(BigDecimal.ZERO) { acc, c -> acc + choreAmount(c) }

fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString("") { it.first().uppercase() }.take(2)

/** First error for the Add/Edit user form, or null. PINs are 4 digits; a blank PIN on edit keeps the old one. */
fun validateUserForm(name: String, pin: String, confirmPin: String, isEdit: Boolean): String? = when {
    name.isBlank() -> "Name is required"
    !isEdit && pin.length < 4 -> "PIN must be 4 digits"
    pin.isNotEmpty() && pin.length < 4 -> "PIN must be 4 digits"
    pin.isNotEmpty() && pin.any { !it.isDigit() } -> "PIN must be digits only"
    pin != confirmPin -> "PINs do not match"
    else -> null
}
