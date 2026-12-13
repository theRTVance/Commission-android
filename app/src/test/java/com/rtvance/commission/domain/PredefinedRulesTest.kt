package com.rtvance.commission.domain

import com.rtvance.commission.data.model.PredefinedChore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PredefinedRulesTest {
    private fun c(id: Int, name: String, cat: String, units: String = "1", rate: String = "1.00") =
        PredefinedChore(id = id, taskName = name, roomCategory = cat, baseUnits = units, ratePerUnit = rate)

    @Test fun saveNeedsNameAndCategory() {
        assertFalse(canSavePredefined(PredefinedForm()))
        assertFalse(canSavePredefined(PredefinedForm(taskName = "Vacuum", roomCategory = "  ")))
        assertTrue(canSavePredefined(PredefinedForm(taskName = "Vacuum", roomCategory = "Living Room")))
    }

    @Test fun groupsSortByCategoryAndFilterOnNameOrCategory() {
        val all = listOf(c(1, "Dishes", "Kitchen"), c(2, "Vacuum", "bedroom"), c(3, "Wipe counters", "Kitchen"))
        assertEquals(listOf("bedroom", "Kitchen"), predefinedGroups(all, "").map { it.first })
        assertEquals(listOf(listOf("Vacuum")), predefinedGroups(all, "VAC").map { g -> g.second.map { it.taskName } })
        assertEquals(2, predefinedGroups(all, "kitchen").single().second.size)
        assertTrue(predefinedGroups(all, "zzz").isEmpty())
    }

    @Test fun rowShowsUnitsTimesRateToTheCent() {
        assertEquals("3.75", predefinedAmount(c(1, "x", "y", units = "2.5", rate = "1.50")).toPlainString())
    }

    @Test fun snippetCutsAtFiftyWithAnEllipsis() {
        assertEquals("a".repeat(50) + "…", notesSnippet("a".repeat(80)))
        assertNull(notesSnippet("  ")); assertNull(notesSnippet(null))
    }

    @Test fun bodyCarriesEveryFieldAsTheServerExpects() {
        val b = predefinedBody(PredefinedForm("Dishes", "🍽️", "Kitchen", "2", "0.50", advancedPay = true, payImmediately = false, defaultNotes = "Rinse", isActive = false)).toString()
        assertTrue(b.contains("\"task_name\":\"Dishes\"")); assertTrue(b.contains("\"room_category\":\"Kitchen\""))
        assertTrue(b.contains("\"base_units\":\"2\"")); assertTrue(b.contains("\"advanced_pay\":true"))
        assertTrue(b.contains("\"is_active\":false")); assertTrue(b.contains("\"pay_immediately\":false"))
    }

    @Test fun editingFillsTheFormFromTheSavedEntry() {
        val f = predefinedFormFrom(PredefinedChore(id = 1, taskName = "A", roomCategory = "B", emoji = null, baseUnits = "3", ratePerUnit = "2", isActive = false))
        assertEquals("📋", f.emoji); assertEquals("3", f.baseUnits); assertFalse(f.isActive)
    }
}
