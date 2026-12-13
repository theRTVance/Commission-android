package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import java.math.BigDecimal

/** What a chore pays is worked out by the server (`pay_amount`, 0 when unpaid); the app only shows it. */
fun choreAmount(c: Chore): BigDecimal = BigDecimal.valueOf(c.payAmount ?: 0.0)

fun amountLabel(c: Chore): String =
    if (!c.isPaidChore) "Unpaid" else "Pays ${formatMoney(choreAmount(c))}"
