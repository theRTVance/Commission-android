package com.rtvance.commission.domain

import com.rtvance.commission.data.model.BulkProposal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BulkRulesTest {
    private fun p(name: String, img: Int, alts: List<Int> = emptyList()) =
        BulkProposal(taskName = name, notes = "n", bbox = listOf(0.1f, 0.2f, 0.3f, 0.4f), imageIndex = img, altImageIndices = alts)

    @Test fun everyCardStartsAcceptedAndAssignedToTheChosenPerson() {
        val items = bulkItemsFrom(listOf(p("A", 0), p("B", 1)), defaultAssigneeId = 2)
        assertEquals(listOf(0, 1), items.map { it.key })
        assertEquals(true, items.all { it.accepted && it.assigneeId == 2 && it.duplicateOf == null })
        assertEquals(BBox(0.1f, 0.2f, 0.3f, 0.4f), items[0].bbox)
    }

    @Test fun groupsFollowTheOrderPhotosFirstAppear() {
        val items = bulkItemsFrom(listOf(p("A", 1), p("B", 0), p("C", 1)), 2)
        val g = bulkGroups(items)
        assertEquals(listOf(listOf("A", "C"), listOf("B")), g.map { grp -> grp.map { it.taskName } })
    }

    @Test fun declinedAndLinkedCardsDoNotCountTowardCreate() {
        var items = bulkItemsFrom(listOf(p("A", 0), p("B", 1), p("C", 2)), 2)
        items = items.map { if (it.key == 1) it.copy(accepted = false) else if (it.key == 2) it.copy(duplicateOf = 0) else it }
        assertEquals(1, bulkAcceptedCount(items))
    }

    @Test fun linkedCardsAddTheirPhotoAsAnAngleOnTheirPrimary() {
        var items = bulkItemsFrom(listOf(p("A", 0, alts = listOf(5)), p("B", 3)), 2)
        items = items.map { if (it.key == 1) it.copy(duplicateOf = 0) else it }
        val out = bulkConfirmItems(items)
        assertEquals(1, out.size)
        assertEquals(listOf(5, 3), out[0].altImageIndices)
    }

    @Test fun perCardAssigneeIsSent() {
        val items = bulkItemsFrom(listOf(p("A", 0)), 2).map { it.copy(assigneeId = 7) }
        assertEquals(7, bulkConfirmItems(items)[0].assigneeId)
    }

    @Test fun hitZonesPickCornersThenInside() {
        val b = BBox(0.2f, 0.2f, 0.4f, 0.4f)
        assertEquals(BoxZone.NW, bboxHitZone(b, 0.21f, 0.19f))
        assertEquals(BoxZone.SE, bboxHitZone(b, 0.6f, 0.6f))
        assertEquals(BoxZone.MOVE, bboxHitZone(b, 0.4f, 0.4f))
        assertNull(bboxHitZone(b, 0.9f, 0.9f))
    }

    @Test fun movingKeepsTheBoxInsideThePhoto() {
        val b = bboxDrag(BoxZone.MOVE, BBox(0.5f, 0.5f, 0.4f, 0.4f), 0.5f, -0.9f)
        assertEquals(0.6f, b.x, 1e-6f); assertEquals(0f, b.y, 1e-6f)
        assertEquals(0.4f, b.w, 0f)
    }

    @Test fun resizingFromTheTopLeftMovesTheOriginAndShrinks() {
        val b = bboxDrag(BoxZone.NW, BBox(0.2f, 0.2f, 0.4f, 0.4f), 0.1f, 0.05f)
        assertEquals(0.3f, b.x, 1e-6f); assertEquals(0.25f, b.y, 1e-6f)
        assertEquals(0.3f, b.w, 1e-6f); assertEquals(0.35f, b.h, 1e-6f)
    }

    @Test fun neverSmallerThanThreePercentAndTheFarCornerStaysPut() {
        val b = bboxDrag(BoxZone.NW, BBox(0.2f, 0.2f, 0.4f, 0.4f), 0.9f, 0.9f)
        assertEquals(0.03f, b.w, 1e-6f); assertEquals(0.03f, b.h, 1e-6f)
        assertEquals(0.57f, b.x, 1e-6f); assertEquals(0.57f, b.y, 1e-6f)
    }

    @Test fun cropRegionIsTwiceTheBoxAtLeastHalfThePhotoClamped() {
        val r = bboxCropRegion(BBox(0.4f, 0.4f, 0.1f, 0.3f), 1000, 1000)
        assertEquals(200, r.vx); assertEquals(500, r.vw) // 0.5 minimum, centred on x=0.45
        assertEquals(250, r.vy); assertEquals(600, r.vh) // 2*0.3, centred on y=0.55
        assertEquals(200, r.bx); assertEquals(100, r.bw)
        val corner = bboxCropRegion(BBox(0f, 0.9f, 0.05f, 0.1f), 1000, 800)
        assertEquals(0, corner.vx); assertEquals(400, corner.vy); assertEquals(400, corner.vh)
    }

    @Test fun aVerySmallBoxCanStillBeGrabbedToMove() {
        val b = BBox(0.4f, 0.4f, 0.06f, 0.06f)
        assertEquals(BoxZone.MOVE, bboxHitZone(b, 0.43f, 0.43f))
        assertEquals(BoxZone.NW, bboxHitZone(b, 0.405f, 0.405f))
    }

    @Test fun paletteColourIsStablePerCard() {
        assertEquals(cropPaletteColor(3), cropPaletteColor(3))
        // "0" hashes to 48 -> 48 % 5 = 3 -> amber, like the PWA's string hash.
        assertEquals(0xFFF59E0B, cropPaletteColor(0))
    }

    @Test fun sharedSettingsMirrorTheCreatorForm() {
        val d = ChoreDraft(
            assigneeId = 2, units = " 3 ", rate = "1.50", paid = true, payImmediately = true,
            due = Instant.parse("2026-11-06T16:00:00Z"), repeat = RepeatType.WEEKLY, weekDays = setOf(3, 1),
        )
        val bp = bulkChoreParams(d)
        assertEquals(2, bp.assigneeId); assertEquals("3", bp.baseUnits); assertEquals("1.50", bp.ratePerUnit)
        assertEquals(dueWallClock(Instant.parse("2026-11-06T16:00:00Z")), bp.dueDate)
        assertEquals("weekly", bp.repeatType); assertEquals("[1,3]", bp.repeatDays)
        assertNull(bulkChoreParams(ChoreDraft(assigneeId = 2)).repeatDays)
    }
}
