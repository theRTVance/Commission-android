package com.rtvance.commission.domain

import kotlin.math.abs
import kotlin.math.max

/** MarkupCanvas.jsx COLORS, in the same order (ARGB). */
val MARKUP_COLORS: List<Pair<String, Long>> = listOf(
    "Red" to 0xFFEF4444, "Orange" to 0xFFF97316, "Yellow" to 0xFFEAB308, "Green" to 0xFF22C55E,
    "Blue" to 0xFF3B82F6, "White" to 0xFFFFFFFF, "Black" to 0xFF000000,
)

/** `Math.max(4, canvas.width / 150)` — marker thickness scales with the image so photos of any size look alike. */
fun markupStrokeWidth(imageWidth: Int): Float = max(4f, imageWidth / 150f)

class MarkupEllipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float)

/**
 * The circle tool drags a bounding box from [startX],[startY] to [endX],[endY]; the ellipse is inscribed in it.
 * The live preview floors the radii at 1, the committed circle at 20 so a tap still leaves a visible ring.
 */
fun markupEllipse(startX: Float, startY: Float, endX: Float, endY: Float, minRadius: Float): MarkupEllipse =
    MarkupEllipse(
        cx = startX + (endX - startX) / 2,
        cy = startY + (endY - startY) / 2,
        rx = max(abs(endX - startX) / 2, minRadius),
        ry = max(abs(endY - startY) / 2, minRadius),
    )

const val MARKUP_PREVIEW_MIN_RADIUS = 1f
const val MARKUP_FINAL_MIN_RADIUS = 20f

/** Screen position -> image pixel (getPos): the canvas is drawn scaled to the view width. */
fun markupToImage(viewX: Float, viewY: Float, viewW: Float, viewH: Float, imgW: Int, imgH: Int): Pair<Float, Float> =
    Pair(viewX * imgW / viewW, viewY * imgH / viewH)

/** What the Save button sends: ChoreDetail on a proof photo promotes it to the thumbnail, on a reference photo it overlays. */
class MarkupUpload(val imageType: String, val source: String?, val parentImageId: Int?)

fun markupUploadFor(fromProof: Boolean, imageId: Int): MarkupUpload =
    MarkupUpload(
        imageType = if (fromProof) "reference" else "markup",
        source = if (fromProof) "proof_markup" else null,
        parentImageId = imageId.takeIf { it != 0 },
    )
