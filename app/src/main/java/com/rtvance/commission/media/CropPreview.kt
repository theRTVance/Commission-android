package com.rtvance.commission.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.rtvance.commission.domain.BBox
import com.rtvance.commission.domain.bboxCropRegion
import com.rtvance.commission.domain.cropPaletteColor

/**
 * BboxAdjuster's saved preview, matching the server's `bulk_crop`: a roomy colour zoom around the box
 * (see [bboxCropRegion]) with the box outlined. Only shown to the parent; the server makes its own crop on confirm.
 */
fun cropPreview(src: Bitmap, box: BBox, paletteKey: Int): Bitmap {
    val r = bboxCropRegion(box, src.width, src.height)
    val out = Bitmap.createBitmap(r.vw, r.vh, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawBitmap(src, Rect(r.vx, r.vy, r.vx + r.vw, r.vy + r.vh), Rect(0, 0, r.vw, r.vh), null)
    val lw = maxOf(3, Math.round(minOf(r.vw, r.vh) * 0.012f)).toFloat()
    val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = lw; color = cropPaletteColor(paletteKey).toInt()
    }
    canvas.drawRect(r.bx + lw / 2, r.by + lw / 2, r.bx + r.bw - lw / 2, r.by + r.bh - lw / 2, outline)
    return out
}
