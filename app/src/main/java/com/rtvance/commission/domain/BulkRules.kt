package com.rtvance.commission.domain

import com.rtvance.commission.data.model.BulkProposal

/** A proposal on the review screen (BulkChoreResult `items`). [key] is its position in the detection, never reused. */
data class BulkItem(
    val key: Int,
    val taskName: String,
    val notes: String,
    val bbox: BBox,
    val imageIndex: Int,
    val altImageIndices: List<Int>,
    val accepted: Boolean = true,
    val assigneeId: Int,
    /** Key of the card this one was manually linked to as "another angle of the same item". */
    val duplicateOf: Int? = null,
    /** Server flagged the name as not saying what the object is; cleared as soon as the parent edits the name. */
    val vague: Boolean = false,
)

fun bulkItemsFrom(proposals: List<BulkProposal>, defaultAssigneeId: Int): List<BulkItem> =
    proposals.mapIndexed { i, p ->
        BulkItem(
            key = i, taskName = p.taskName, notes = p.notes, bbox = bboxOf(p.bbox), imageIndex = p.imageIndex,
            altImageIndices = p.altImageIndices, assigneeId = defaultAssigneeId, vague = p.vague,
        )
    }

/** Only primary (non-duplicate) accepted cards count toward the Create button. */
fun bulkAcceptedCount(items: List<BulkItem>): Int = items.count { it.accepted && it.duplicateOf == null }

/** Cards grouped by the photo they came from, in the order the photos first appear. */
fun bulkGroups(items: List<BulkItem>): List<List<BulkItem>> {
    val order = LinkedHashMap<Int, MutableList<BulkItem>>()
    items.forEach { order.getOrPut(it.imageIndex) { mutableListOf() }.add(it) }
    return order.values.toList()
}

/** What the server is told about each chore to create (bulk-confirm `items`). */
data class BulkConfirmItem(
    val taskName: String, val notes: String, val bbox: BBox, val imageIndex: Int,
    val assigneeId: Int, val altImageIndices: List<Int>,
    /** "create" or "merge", set only after the server asked about a possible duplicate. */
    val onMatch: String? = null,
)

/**
 * Accepted primary cards, each carrying the AI-detected angles plus the photo of every card the parent manually linked to it.
 */
fun bulkConfirmItems(items: List<BulkItem>): List<BulkConfirmItem> =
    items.filter { it.accepted && it.duplicateOf == null }.map { item ->
        val manualAlts = items.filter { it.duplicateOf == item.key }.map { it.imageIndex }
        BulkConfirmItem(item.taskName, item.notes, item.bbox, item.imageIndex, item.assigneeId, item.altImageIndices + manualAlts)
    }

// ── Crop box (BboxAdjuster) ────────────────────────────────────────────────

/** A box in fractions (0..1) of the photo: left, top, width, height. */
data class BBox(val x: Float, val y: Float, val w: Float, val h: Float) {
    fun toList() = listOf(x, y, w, h)
}

fun bboxOf(l: List<Float>): BBox = if (l.size == 4) BBox(l[0], l[1], l[2], l[3]) else BBox(0f, 0f, 1f, 1f)

enum class BoxZone { NW, NE, SW, SE, MOVE }

private const val HANDLE = 0.06f
private const val MIN_SIDE = 0.03f

/** Which part of the box a touch grabs: a corner (within 6% of the photo), the inside, or nothing. */
fun bboxHitZone(b: BBox, fx: Float, fy: Float): BoxZone? {
    // A third of a small box at most, so its middle third stays a MOVE zone instead of four overlapping corners.
    val hx = minOf(HANDLE, b.w / 3f)
    val hy = minOf(HANDLE, b.h / 3f)
    val nearL = kotlin.math.abs(fx - b.x) < hx
    val nearR = kotlin.math.abs(fx - (b.x + b.w)) < hx
    val nearT = kotlin.math.abs(fy - b.y) < hy
    val nearB = kotlin.math.abs(fy - (b.y + b.h)) < hy
    return when {
        nearT && nearL -> BoxZone.NW
        nearT && nearR -> BoxZone.NE
        nearB && nearL -> BoxZone.SW
        nearB && nearR -> BoxZone.SE
        fx >= b.x && fx <= b.x + b.w && fy >= b.y && fy <= b.y + b.h -> BoxZone.MOVE
        else -> null
    }
}

/** The box after dragging [zone] by ([dx],[dy]) from [start]; it stays inside the photo and at least 3% wide and tall. */
fun bboxDrag(zone: BoxZone, start: BBox, dx: Float, dy: Float): BBox {
    if (zone == BoxZone.MOVE) {
        return BBox(
            (start.x + dx).coerceIn(0f, 1f - start.w), (start.y + dy).coerceIn(0f, 1f - start.h), start.w, start.h,
        )
    }
    var x = start.x; var y = start.y; var w = start.w; var h = start.h
    val north = zone == BoxZone.NW || zone == BoxZone.NE
    val west = zone == BoxZone.NW || zone == BoxZone.SW
    if (north) { y = start.y + dy; h = start.h - dy } else { h = start.h + dy }
    if (west) { x = start.x + dx; w = start.w - dx } else { w = start.w + dx }
    if (w < MIN_SIDE) { w = MIN_SIDE; if (west) x = start.x + start.w - MIN_SIDE }
    if (h < MIN_SIDE) { h = MIN_SIDE; if (north) y = start.y + start.h - MIN_SIDE }
    x = x.coerceIn(0f, 1f - w); y = y.coerceIn(0f, 1f - h)
    return BBox(x, y, w, h)
}

/** Pixel rectangles for the cropped preview: the zoomed view in colour and the box inside it (for the outline). */
class CropRegion(val vx: Int, val vy: Int, val vw: Int, val vh: Int, val bx: Int, val by: Int, val bw: Int, val bh: Int)

/**
 * Same view the server saves as `bulk_crop`: half the photo each way at least and twice the box, centred on the box
 * and clamped inside the photo.
 */
fun bboxCropRegion(b: BBox, imgW: Int, imgH: Int): CropRegion {
    val vwF = minOf(1f, maxOf(0.5f, 2 * b.w))
    val vhF = minOf(1f, maxOf(0.5f, 2 * b.h))
    val vxF = (b.x + b.w / 2 - vwF / 2).coerceIn(0f, 1f - vwF)
    val vyF = (b.y + b.h / 2 - vhF / 2).coerceIn(0f, 1f - vhF)
    val vx = Math.round(vxF * imgW); val vy = Math.round(vyF * imgH)
    val vw = maxOf(1, minOf(imgW - vx, Math.round(vwF * imgW))); val vh = maxOf(1, minOf(imgH - vy, Math.round(vhF * imgH)))
    return CropRegion(
        vx, vy, vw, vh,
        Math.round(b.x * imgW) - vx, Math.round(b.y * imgH) - vy,
        maxOf(1, Math.round(b.w * imgW)), maxOf(1, Math.round(b.h * imgH)),
    )
}

private val CROP_PALETTE = longArrayOf(0xFF7C3AED, 0xFFA855F7, 0xFFEF4444, 0xFFF59E0B, 0xFF22C55E)

/** Same string hash as the PWA, so a card keeps the colour it would have had there. */
fun cropPaletteColor(key: Int): Long {
    var h = 0L
    for (ch in key.toString()) h = (h * 31 + ch.code) and 0xFFFFFFFFL
    return CROP_PALETTE[(h % CROP_PALETTE.size).toInt()]
}

// ── Chore settings applied to every created chore ──────────────────────────

/** `choreParams` in ChoreCreator: the shared settings sent with bulk-confirm. */
class BulkChoreParams(
    val assigneeId: Int, val baseUnits: String, val ratePerUnit: String, val isPaid: Boolean, val payImmediately: Boolean,
    val dueDate: String?, val repeatType: String, val repeatDays: String?, val windowStart: String?, val windowEnd: String?,
)

fun bulkChoreParams(d: ChoreDraft): BulkChoreParams = BulkChoreParams(
    assigneeId = d.assigneeId ?: 0,
    baseUnits = d.units.trim(), ratePerUnit = d.rate.trim(), isPaid = d.paid, payImmediately = d.payImmediately,
    dueDate = d.due?.let { dueWallClock(it) },
    repeatType = d.repeat.id,
    repeatDays = when (d.repeat) {
        RepeatType.WEEKLY -> d.weekDays.sorted().joinToString(",", "[", "]")
        RepeatType.MONTHLY -> d.monthDays.sorted().joinToString(",", "[", "]")
        else -> null
    },
    windowStart = d.windowStart?.format(clock), windowEnd = d.windowEnd?.format(clock),
)

val BULK_TIERS = listOf(Triple("low", "Low", "Haiku ~\$0.002"), Triple("mid", "Mid", "Sonnet ~\$0.02"), Triple("god", "God", "Opus ~\$0.10"))
