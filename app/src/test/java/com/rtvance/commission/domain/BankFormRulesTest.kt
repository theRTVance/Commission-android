package com.rtvance.commission.domain

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BankFormRulesTest {
    @Test fun amountMustBePositiveNumber() {
        assertEquals(BigDecimal("12.50"), parsePositiveAmount(" 12.50 "))
        assertNull(parsePositiveAmount(""))
        assertNull(parsePositiveAmount("0"))
        assertNull(parsePositiveAmount("-3"))
        assertNull(parsePositiveAmount("abc"))
        assertNull(parsePositiveAmount("1.234"))
    }

    @Test fun expenseNeedsDescriptionAndAmount() {
        assertNull(expenseFormError("Lego", "5"))
        assertNotNull(expenseFormError("  ", "5"))
        assertNotNull(expenseFormError("Lego", "x"))
    }

    @Test fun punishmentExplanationNeeds25Characters() {
        assertNull(punishmentFormError("5", "Lying", "x".repeat(25)))
        assertNotNull(punishmentFormError("5", "Lying", "x".repeat(24)))
        assertNotNull(punishmentFormError("5", "", "x".repeat(30)))
        assertNotNull(punishmentFormError("0", "Lying", "x".repeat(30)))
    }

    @Test fun childExpenseNeedsMerchantAndPositiveTotal() {
        val ok = ChildExpense("Target", "", "5", "2026-11-04", false, emptyList(), null)
        assertNull(childExpenseError(ok))
        assertNotNull(childExpenseError(ok.copy(merchant = " ")))
        assertNotNull(childExpenseError(ok.copy(amount = "0")))
        val inv = ok.copy(invoice = true, items = listOf(ExpenseLine("a", "2", "1.25")))
        assertEquals(java.math.BigDecimal("2.50"), inv.total)
        assertNotNull(childExpenseError(inv.copy(items = listOf(ExpenseLine("a", "2", "")))))
    }
}
