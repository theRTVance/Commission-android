package com.rtvance.commission.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkupTest {
    @Test fun strokeScalesWithImageButNeverBelowFour() {
        assertEquals(4f, markupStrokeWidth(300), 0f)
        assertEquals(4f, markupStrokeWidth(600), 0f)
        assertEquals(10f, markupStrokeWidth(1500), 0f)
    }

    @Test fun ellipseIsInscribedInTheDraggedBox() {
        val e = markupEllipse(10f, 20f, 110f, 80f, MARKUP_PREVIEW_MIN_RADIUS)
        assertEquals(60f, e.cx, 0f); assertEquals(50f, e.cy, 0f)
        assertEquals(50f, e.rx, 0f); assertEquals(30f, e.ry, 0f)
    }

    @Test fun draggingUpAndLeftGivesTheSameEllipse() {
        val e = markupEllipse(110f, 80f, 10f, 20f, MARKUP_PREVIEW_MIN_RADIUS)
        assertEquals(60f, e.cx, 0f); assertEquals(50f, e.cy, 0f)
        assertEquals(50f, e.rx, 0f); assertEquals(30f, e.ry, 0f)
    }

    @Test fun aTapStillLeavesAVisibleRingWhenCommitted() {
        val e = markupEllipse(5f, 5f, 5f, 5f, MARKUP_FINAL_MIN_RADIUS)
        assertEquals(20f, e.rx, 0f); assertEquals(20f, e.ry, 0f)
        assertEquals(1f, markupEllipse(5f, 5f, 5f, 5f, MARKUP_PREVIEW_MIN_RADIUS).rx, 0f)
    }

    @Test fun viewPositionsMapToImagePixels() {
        val (x, y) = markupToImage(50f, 100f, 100f, 200f, 2000, 1000)
        assertEquals(1000f, x, 0f); assertEquals(500f, y, 0f)
    }

    @Test fun markingUpAProofPhotoPromotesItToReference() {
        val u = markupUploadFor(fromProof = true, imageId = 9)
        assertEquals("reference", u.imageType); assertEquals("proof_markup", u.source); assertEquals(9, u.parentImageId)
    }

    @Test fun markingUpAReferencePhotoAddsAnOverlay() {
        val u = markupUploadFor(fromProof = false, imageId = 4)
        assertEquals("markup", u.imageType); assertNull(u.source); assertEquals(4, u.parentImageId)
    }

    @Test fun noParentWhenTheImageHasNoId() {
        assertNull(markupUploadFor(false, 0).parentImageId)
    }

    @Test fun sevenSwatchesRedFirst() {
        assertEquals(7, MARKUP_COLORS.size); assertEquals("Red", MARKUP_COLORS.first().first)
    }
}
