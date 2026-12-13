package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import org.junit.Assert.assertEquals
import org.junit.Test

class ChoreDisplayTest {
    private fun chore(pay: Double? = 0.5, paid: Boolean = true) = Chore(id = 1, taskName = "x", payAmount = pay, isPaidChore = paid)

    @Test fun theServersPayAmountIsShown() = assertEquals("Pays ₢1.00", amountLabel(chore(pay = 1.0)))
    @Test fun centsAreShownExactly() = assertEquals("Pays ₢0.30", amountLabel(chore(pay = 0.3)))
    @Test fun unpaidChore() = assertEquals("Unpaid", amountLabel(chore(paid = false)))
    @Test fun missingPayAmountIsZeroNotCrash() = assertEquals("Pays ₢0.00", amountLabel(chore(pay = null)))
    @Test fun theAppNeverMultipliesUnitsByRate() = assertEquals("Pays ₢0.00", amountLabel(Chore(id = 1, baseUnits = "3", ratePerUnit = "2.00", isPaidChore = true)))
}
