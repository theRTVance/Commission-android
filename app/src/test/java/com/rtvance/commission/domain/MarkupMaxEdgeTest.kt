package com.rtvance.commission.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkupMaxEdgeTest {
    @Test fun aPhoneWithAFatHeapGetsTheSizeClaudeUses() {
        assertEquals(CLAUDE_MAX_EDGE, markupMaxEdge(256))
        assertEquals(CLAUDE_MAX_EDGE, markupMaxEdge(512))
    }

    @Test fun aWeakTabletGetsASmallerEditor() {
        val small = markupMaxEdge(48)
        assertTrue(small < CLAUDE_MAX_EDGE)
        assertTrue(small >= 1024)
    }

    @Test fun neverBelowTheFloorEvenOnATinyHeap() {
        assertEquals(1024, markupMaxEdge(8))
    }

    @Test fun threeCopiesStayInsideAQuarterOfTheHeap() {
        val edge = markupMaxEdge(64)
        val bytes = 3.0 * 4 * edge * (edge * 0.75)
        assertTrue(bytes <= 64 * 1024 * 1024 * 0.25 * 1.01 || edge == 1024)
    }

    @Test fun proofPhotosAreCappedAtClaudesLimit() = assertEquals(1568, PROOF_MAX_EDGE)
}
