package com.rtvance.commission.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeoutInterceptorTest {
    @Test fun aiDetectionGetsALongReadAndWriteLimit() {
        val l = limitsFor("/api/chores/bulk-detect", multipart = true)
        assertTrue(l.readMs >= 120_000)
        assertTrue(l.writeMs >= 120_000)
        assertEquals(l, limitsFor("/api/chores/bulk-confirm", multipart = false))
    }

    @Test fun photoUploadsGetALongWriteLimit() {
        val l = limitsFor("/api/chores/12/submit", multipart = true)
        assertTrue(l.writeMs >= 120_000)
    }

    @Test fun ordinaryCallsKeepAShortLimit() {
        val l = limitsFor("/api/chores", multipart = false)
        assertTrue(l.readMs <= 30_000 && l.writeMs <= 30_000)
    }
}
