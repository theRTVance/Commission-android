package com.rtvance.commission.domain

import com.rtvance.commission.data.model.PredefinedChore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftFromTemplateTest {
    @Test fun parentChoreIsNamedLikeTheTemplateWithNoExtraPrefix() {
        val d = draftFromTemplate(PredefinedChore(id = 3, taskName = "Dishes", defaultNotes = "Rinse first", baseUnits = "2", ratePerUnit = "0.50", payImmediately = true))
        assertEquals("Dishes", d.name)
        assertEquals("Rinse first", d.notes)
        assertEquals("2", d.units); assertEquals("0.50", d.rate)
        assertTrue(d.paid); assertTrue(d.payImmediately)
        assertNull(d.assigneeId) // the parent chooses the child in the form
    }

    @Test fun zeroRateTemplateIsUnpaid() {
        assertFalse(draftFromTemplate(PredefinedChore(id = 4, taskName = "Make bed", ratePerUnit = "0")).paid)
    }

    @Test fun missingUnitsAndRateFallBackToTheFormDefaults() {
        val d = draftFromTemplate(PredefinedChore(id = 5, taskName = "Trash"))
        assertEquals("1", d.units); assertEquals("1.00", d.rate)
    }

    @Test fun templateLinkIsSentOnCreateButNotOnEdit() {
        val d = draftFromTemplate(PredefinedChore(id = 9, taskName = "Dishes")).copy(assigneeId = 2)
        assertTrue(buildChoreFields(d).contains("predefined_chore_id" to "9"))
        assertFalse(buildChoreFields(d, edit = true).any { it.first == "predefined_chore_id" })
        assertFalse(buildChoreFields(ChoreDraft(name = "x", assigneeId = 2)).any { it.first == "predefined_chore_id" })
    }
}
