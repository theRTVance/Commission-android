package com.rtvance.commission.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertRulesTest {
    private fun c(p: Int = 0, g: Int = 0, u: Int = 0, a: Int? = null) = AlertCounts(p, g, u, a)

    @Test fun firstCheckOnlyRecordsABaseline() {
        assertTrue(alertsFor(null, c(p = 5, a = 3)).isEmpty())
    }

    @Test fun nothingNewMeansNoAlert() {
        assertTrue(alertsFor(c(2, 1, 0, 3), c(2, 1, 0, 3)).isEmpty())
        // counts going DOWN (work got done) never alert
        assertTrue(alertsFor(c(2, 1, 1, 3), c(1, 2, 0, 2)).isEmpty())
    }

    @Test fun parentsHearAboutNewSubmissions() {
        val a = alertsFor(c(a = 1), c(a = 3)).single()
        assertEquals("📥 Waiting for approval", a.title); assertEquals("3 chores waiting for your approval", a.text)
        assertEquals("1 chore waiting for your approval", alertsFor(c(a = 0), c(a = 1)).single().text)
    }

    @Test fun childrenHearAboutNewAssignments() {
        val a = alertsFor(c(p = 1), c(p = 2)).single()
        assertEquals("🧹 New chore", a.title); assertEquals("You have 2 chores to do", a.text)
    }

    @Test fun deductionsAlert() {
        assertEquals("⚠️ Deduction to review", alertsFor(c(u = 0), c(u = 1)).single().title)
    }

    @Test fun severalThingsAtOnceGiveSeparateNotificationsWithDistinctIds() {
        val out = alertsFor(c(0, 0, 0, 0), c(1, 0, 1, 2))
        assertEquals(3, out.size); assertEquals(3, out.map { it.id }.toSet().size)
    }

    @Test fun aParentWhoGainsTheApprovalCountForTheFirstTimeIsAlerted() {
        // prev had no awaiting figure (e.g. role changed): treat as zero
        assertEquals(1, alertsFor(c(), c(a = 2)).size)
    }

    @Test fun countsSurviveBeingStoredAsText() {
        val x = c(2, 3, 4, 5)
        assertEquals(x, AlertCounts.decode(x.encode()))
        assertNull(AlertCounts.decode(c(1, 1, 1, null).encode())?.awaiting)
        assertNull(AlertCounts.decode(null)); assertNull(AlertCounts.decode("junk")); assertNull(AlertCounts.decode("1,2"))
    }

    @Test fun parsesTheServerSummaryForChildrenAndParents() {
        val child = AlertCounts.from(Json.parseToJsonElement("""{"pending":2,"progress":1,"punishments":0}""").jsonObject)
        assertEquals(c(2, 1, 0, null), child)
        val parent = AlertCounts.from(Json.parseToJsonElement("""{"pending":0,"progress":0,"punishments":0,"awaiting_approval":4}""").jsonObject)
        assertEquals(4, parent.awaiting)
    }
}
