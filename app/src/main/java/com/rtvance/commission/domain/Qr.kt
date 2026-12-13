package com.rtvance.commission.domain

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** The stored base is ".../api/"; the invite points at the site itself (window.location.origin in the PWA). */
fun serverOrigin(base: String?): String = base.orEmpty().trimEnd('/').removeSuffix("/api")

/** Reads a QR from an 8-bit brightness image (rows [rowStride] bytes apart). Null when there is no readable QR in it. */
fun decodeQr(luma: ByteArray, rowStride: Int, width: Int, height: Int): String? = try {
    val source = com.google.zxing.PlanarYUVLuminanceSource(luma, rowStride, height, 0, 0, width, height, false)
    val hints = mapOf(
        com.google.zxing.DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        com.google.zxing.DecodeHintType.TRY_HARDER to true,
    )
    // Screens and cheap tablet cameras give uneven light, so try both binarizers and the inverted picture too.
    listOf(
        com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source)),
        com.google.zxing.BinaryBitmap(com.google.zxing.common.GlobalHistogramBinarizer(source)),
        com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source.invert())),
    ).firstNotNullOfOrNull { bmp ->
        try { com.google.zxing.qrcode.QRCodeReader().decode(bmp, hints).text } catch (e: com.google.zxing.ReaderException) { null }
    }
} catch (e: IllegalArgumentException) {
    null
}

/** QR modules as rows of booleans (true = dark), with a 2-module quiet zone like the PWA's `margin: 2`. */
fun qrModules(text: String): List<BooleanArray> {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2))
    return List(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y) } }
}
