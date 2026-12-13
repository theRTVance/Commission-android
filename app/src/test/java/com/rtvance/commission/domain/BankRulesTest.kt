package com.rtvance.commission.domain

import com.rtvance.commission.data.model.BankTransaction
import com.rtvance.commission.data.model.Chore
import java.math.BigDecimal
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankRulesTest {
    private val zone = ZoneId.of("America/Denver")

    private fun tx(id: Int, status: String = "approved", due: String? = null, created: String? = "2026-11-03T22:00:00Z", type: String = "earnings", archived: Boolean = false) =
        BankTransaction(id = id, status = status, choreDueDate = due, createdAt = created, type = type, archived = archived, amount = "1.50")

    @Test fun pendingAndDisputedFloatToTop() {
        val g = groupLedger(listOf(tx(1), tx(2, "pending"), tx(3, "disputed")), zone, Locale.US)
        assertEquals(listOf(2, 3), g.needsAttention.map { it.id })
        assertEquals(listOf(1), g.months.single().transactions.map { it.id })
    }

    @Test fun monthsAreNewestFirstAndLabelled() {
        val g = groupLedger(
            listOf(tx(1, created = "2026-09-15T18:00:00Z"), tx(2, created = "2026-11-03T18:00:00Z"), tx(3, created = "2026-10-01T18:00:00Z")),
            zone, Locale.US,
        )
        assertEquals(listOf("November 2026", "October 2026", "September 2026"), g.months.map { it.label })
    }

    @Test fun dueDateWinsOverCreatedAndUsesLocalMonth() {
        // 2026-11-01 05:00Z is still Oct 31 in Denver.
        val g = groupLedger(listOf(tx(1, due = "2026-11-01T05:00:00Z", created = "2026-11-20T00:00:00Z")), zone, Locale.US)
        assertEquals("October 2026", g.months.single().label)
    }

    @Test fun archivedFlagSurfacesOnMonth() {
        val g = groupLedger(listOf(tx(1, archived = true)), zone, Locale.US)
        assertTrue(g.months.single().archived)
    }

    @Test fun undatedRowsDoNotCrash() {
        val g = groupLedger(listOf(tx(1, created = null)), zone, Locale.US)
        assertEquals("Undated", g.months.single().label)
    }

    @Test fun debitsGetMinusSign() {
        assertEquals("−₢1.50", signedAmount(tx(1, type = "expense")))
        assertEquals("+₢1.50", signedAmount(tx(1)))
    }

    @Test fun pendingEarningsSumsTheServersPayAmounts() {
        val a = Chore(id = 1, payAmount = 3.0)
        val b = Chore(id = 2, payAmount = 3.0)
        assertEquals(BigDecimal("6.00"), pendingEarnings(listOf(a, b)).setScale(2))
    }

    @Test fun initialsTakeFirstTwoWords() {
        assertEquals("RV", initials("RT Vance"))
        assertEquals("K", initials("Kiosk"))
        assertEquals("AB", initials("Anna Beth Carter"))
    }

    @Test fun userFormValidation() {
        assertEquals("Name is required", validateUserForm(" ", "1234", "1234", false))
        assertEquals("PIN must be 4 digits", validateUserForm("A", "12", "12", false))
        assertEquals("PINs do not match", validateUserForm("A", "1234", "4321", false))
        assertNull(validateUserForm("A", "1234", "1234", false))
        assertNull(validateUserForm("A", "", "", true))
        assertEquals("PIN must be 4 digits", validateUserForm("A", "12", "12", true))
        assertEquals("PIN must be digits only", validateUserForm("A", "12ab", "12ab", true))
    }
}
