package com.rtvance.commission.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Server money fields are strings ("1.00"); never use Double (handoff T9). */
fun parseMoney(s: String?): BigDecimal {
    if (s.isNullOrBlank()) return BigDecimal.ZERO
    return s.trim().toBigDecimalOrNull() ?: BigDecimal.ZERO
}

fun formatMoney(v: BigDecimal): String = "₢" + v.setScale(2, RoundingMode.HALF_UP).toPlainString()
