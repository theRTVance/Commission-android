package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ChoreSectionsTest {
    private val zone = ZoneId.of("America/Denver")
    private val now = Instant.parse("2026-11-04T18:00:00Z") // Nov 4, 11:00 local

    private fun c(id: Int, status: String, user: Int, name: String, units: String = "1", due: String? = null) =
        Chore(
            id = id, status = status, assignedUserId = user, assignedUserName = name,
            baseUnits = units, ratePerUnit = "1.00", payAmount = units.toDouble(), dueDate = due,
        )

    private val all = listOf(
        c(1, "submitted", 2, "Ariya"),
        c(2, "approved", 2, "Ariya", "5"),
        c(3, "submitted", 1, "RT"),
        c(4, "approved", 3, "Ben", "2"),
    )

    @Test fun childSeesTwoStatusSections() {
        val s = progressSections(all.filter { it.assignedUserId == 2 }, SortMode.DATE, 2, isParent = false)
        assertEquals(listOf("🕐 Pending Approval", "💰 Approved — Awaiting Payment"), s.map { it.title })
    }

    @Test fun emptySectionsAreOmitted() {
        val s = progressSections(listOf(c(1, "submitted", 2, "Ariya")), SortMode.DATE, 2, isParent = false)
        assertEquals(1, s.size)
    }

    @Test fun parentSeesOwnTasksFirstThenOthersAlphabetically() {
        val s = progressSections(all, SortMode.DATE, currentUserId = 1, isParent = true)
        val users = s.map { it.title.substringBefore(" · ") }.distinct()
        assertEquals(listOf("👤 My Tasks", "👤 Ariya", "👤 Ben"), users)
    }

    @Test fun amountSortIsDescending() {
        val s = progressSections(all, SortMode.PAID, 1, isParent = true).single()
        assertEquals(listOf(2, 4), s.chores.take(2).map { it.id })
    }

    @Test fun sortChipsDependOnRole() {
        assertEquals(listOf(SortMode.DATE, SortMode.PAID), sortModesFor(false))
        assertEquals(3, sortModesFor(true).size)
    }

    @Test fun hubDateSectionsSplitOverdueTodayFuture() {
        val list = listOf(
            c(1, "assigned", 2, "A", due = "2026-11-02T20:00:00Z"),
            c(2, "assigned", 2, "A", due = "2026-11-04T20:00:00Z"),
            c(3, "assigned", 2, "A", due = "2026-11-07T20:00:00Z"),
        )
        val s = hubSections(list, SortMode.DATE, 1, now, zone)
        assertEquals(listOf("⚠️ Overdue", "📅 Today", "11/7/26"), s.map { it.title })
        assertEquals(listOf(false, false, true), s.map { it.collapsed })
    }

    @Test fun repeatLabels() {
        assertEquals("Daily", repeatLabel("daily", null, null))
        assertEquals("Weekly (Mon, Wed)", repeatLabel("weekly", listOf(3, 1), null))
        assertEquals("Monthly (day 15)", repeatLabel("monthly", null, 15))
        assertEquals("Once", repeatLabel(null, null, null))
    }
}
