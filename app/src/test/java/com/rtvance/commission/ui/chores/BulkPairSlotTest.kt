package com.rtvance.commission.ui.chores

import com.rtvance.commission.data.model.ChoreImage
import org.junit.Test
import org.junit.Assert.assertEquals

class BulkPairSlotTest {
    private fun img(id: Int, name: String?) = ChoreImage(id = id, originalFilename = name)

    @Test fun cropAndFullShareOneSlotCropFirst() {
        val slots = groupBulkPairs(listOf(img(1, "other.jpg"), img(2, "bulk_crop.webp"), img(3, "bulk_full_boxed.webp")))
        assertEquals(listOf(listOf(1), listOf(2, 3)), slots.map { s -> s.map { it.id } })
    }

    @Test fun olderFullWithoutBoxStillPairs() {
        val slots = groupBulkPairs(listOf(img(3, "bulk_full.webp"), img(2, "bulk_crop.webp")))
        assertEquals(listOf(listOf(2, 3)), slots.map { s -> s.map { it.id } })
    }

    @Test fun aLoneImageStaysStill() {
        assertEquals(1, groupBulkPairs(listOf(img(2, "bulk_crop.webp"))).single().size)
        assertEquals(2, groupBulkPairs(listOf(img(2, "bulk_full.webp"), img(3, null))).size)
    }
}
