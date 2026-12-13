package com.rtvance.commission.domain

import java.math.BigDecimal

/** A money amount > 0 with at most two decimals, or null. */
fun parsePositiveAmount(text: String): BigDecimal? {
    val v = text.trim().toBigDecimalOrNull() ?: return null
    return if (v.signum() > 0 && v.scale() <= 2) v else null
}

fun expenseFormError(description: String, amount: String): String? = when {
    description.isBlank() -> "Say what the money was spent on."
    parsePositiveAmount(amount) == null -> "Enter an amount above 0 (up to 2 decimals)."
    else -> null
}

const val MIN_PUNISHMENT_EXPLANATION = 25

fun punishmentFormError(amount: String, description: String, explanation: String): String? = when {
    parsePositiveAmount(amount) == null -> "Enter an amount above 0 (up to 2 decimals)."
    description.isBlank() -> "Add a short description."
    explanation.trim().length < MIN_PUNISHMENT_EXPLANATION ->
        "Explain the reason in at least $MIN_PUNISHMENT_EXPLANATION characters (${explanation.trim().length}/$MIN_PUNISHMENT_EXPLANATION)."
    else -> null
}

data class ExpenseLine(val description: String, val qty: String, val price: String)

/** ExpenseForm.jsx state: a child's spend request, either a simple amount or an itemised invoice. */
data class ChildExpense(
    val merchant: String,
    val description: String,
    val amount: String,
    val date: String,
    val invoice: Boolean,
    val items: List<ExpenseLine>,
    val receipt: com.rtvance.commission.data.repo.PhotoFile?,
) {
    private fun num(s: String) = s.trim().toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO
    val total: java.math.BigDecimal
        get() = if (invoice) items.fold(java.math.BigDecimal.ZERO) { s, l -> s + num(l.qty) * num(l.price) } else num(amount)
}

fun childExpenseError(e: ChildExpense): String? = when {
    e.merchant.isBlank() -> "Merchant name required"
    e.total.signum() <= 0 -> "Amount must be greater than 0"
    else -> null
}
