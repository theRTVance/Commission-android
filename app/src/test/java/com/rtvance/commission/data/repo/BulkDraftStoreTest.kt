package com.rtvance.commission.data.repo

import com.rtvance.commission.domain.BBox
import com.rtvance.commission.domain.BulkItem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BulkDraftStoreTest {
    private fun store() = BulkDraftStore(File.createTempFile("bulk", ".json").also { it.delete() })

    @Test fun roundTripKeepsEdits() {
        val s = store()
        val items = listOf(
            BulkItem(0, "Toy", "n", BBox(.1f, .2f, .3f, .4f), 2, listOf(3), accepted = false, assigneeId = 7, duplicateOf = null),
            BulkItem(1, "Sock", "", BBox(0f, 0f, 1f, 1f), 0, emptyList(), assigneeId = 7, duplicateOf = 0),
        )
        s.save("sess", items)
        val d = s.load()!!
        assertEquals("sess", d.sessionKey)
        assertEquals(items, d.items)
    }

    @Test fun missingOrClearedIsNull() {
        val s = store()
        assertNull(s.load())
        s.save("sess", listOf(BulkItem(0, "A", "", BBox(0f, 0f, 1f, 1f), 0, emptyList(), assigneeId = 1)))
        s.clear()
        assertNull(s.load())
    }

    @Test fun corruptFileIsIgnored() {
        val f = File.createTempFile("bulk", ".json").also { it.writeText("{not json") }
        assertNull(BulkDraftStore(f).load())
        assertFalse(f.name.isEmpty())
    }
}
