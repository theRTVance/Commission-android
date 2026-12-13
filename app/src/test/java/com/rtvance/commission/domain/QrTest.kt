package com.rtvance.commission.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrTest {
    @Test fun originDropsTheApiSuffix() {
        assertEquals("https://commission.example.com", serverOrigin("https://commission.example.com/api/"))
        assertEquals("http://192.168.1.10:3001", serverOrigin("http://192.168.1.10:3001/api/"))
        assertEquals("", serverOrigin(null))
    }

    @Test fun matrixIsSquareWithAQuietZoneAndFinderPattern() {
        val m = qrModules("https://commission.example.com")
        assertEquals(m.size, m[0].size)
        assertTrue(m.size >= 25)
        assertFalse(m[0].any { it }) // quiet zone: first row is all light
        assertTrue(m[2][2]) // the top-left finder pattern's corner module, just inside the 2-module margin
    }

    @Test fun aGeneratedCodeReadsBackThroughTheScannerDecoder() {
        val text = "https://commission.example.com"
        val m = qrModules(text)
        val scale = 8
        val w = m.size * scale
        val luma = ByteArray(w * w) { i -> if (m[i / w / scale][i % w / scale]) 0 else 255.toByte() }
        assertEquals(text, decodeQr(luma, w, w, w))
    }

    @Test fun noCodeInThePictureGivesNull() {
        val blank = ByteArray(200 * 200) { 255.toByte() }
        assertEquals(null, decodeQr(blank, 200, 200, 200))
    }
}
