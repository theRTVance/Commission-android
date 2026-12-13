package com.rtvance.commission.ui.chores

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreImage
import com.rtvance.commission.data.model.parseInstant
import com.rtvance.commission.domain.parseAiReview
import com.rtvance.commission.domain.aiPlaylist
import com.rtvance.commission.domain.choreCardPlaylist
import com.rtvance.commission.domain.noteLine
import com.rtvance.commission.ui.common.SpeakButton
import com.rtvance.commission.ui.common.rememberTtsAvailable
import com.rtvance.commission.domain.ChoreStatus
import com.rtvance.commission.domain.choreAmount
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.isOverdue
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dueFormat = DateTimeFormatter.ofPattern("M/d h:mm a", Locale.getDefault())
private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val longDate = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)

fun dueText(c: Chore, zone: ZoneId): String? =
    c.dueInstant?.atZone(zone)?.format(dueFormat)

fun windowText(start: LocalTime?, end: LocalTime?): String? =
    if (start == null || end == null) null else "${start.format(timeFormat)}–${end.format(timeFormat)}"

// ── PWA ChoreCard.jsx helpers ───────────────────────────────────────────────

private val NEW_LAYOUT = setOf("assigned", "submitted", "rejected", "payment_adjusted", "scheduled")
private val DAY_ABBRS = listOf("S", "M", "T", "W", "Th", "F", "S")

/** formatDue(): "Today 6:00 PM" / "Tomorrow 6:00 PM" / "Nov 3, 6:00 PM". */
fun formatDue(iso: Instant?, zone: ZoneId, now: Instant): String {
    if (iso == null) return ""
    val d = iso.atZone(zone)
    val today = now.atZone(zone).toLocalDate()
    return when (d.toLocalDate()) {
        today -> "Today ${d.format(clockFormat)}"
        today.plusDays(1) -> "Tomorrow ${d.format(clockFormat)}"
        else -> d.format(longDate)
    }
}

private fun compactDate(iso: Instant?, zone: ZoneId): String =
    iso?.atZone(zone)?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: ""

/** getStatusDate(): which timestamp the compact meta row shows. */
private fun statusDate(c: Chore): Pair<String, Instant?> = when {
    c.status == "submitted" && c.submittedAt != null -> "Submitted" to parseInstant(c.submittedAt)
    c.status == "rejected" && c.updatedAt != null -> "Reassigned" to parseInstant(c.updatedAt)
    c.status == "payment_adjusted" && c.updatedAt != null -> "Adjusted" to parseInstant(c.updatedAt)
    else -> "Assigned" to parseInstant(c.createdAt)
}

/** .badge-* colours from global.css. */
private fun badgeColors(status: ChoreStatus, overdue: Boolean): Pair<Color, Color> {
    fun pair(bg: Long, fg: Long, a: Float) = Color(0xFF000000 or bg).copy(alpha = a) to Color(0xFF000000 or fg)
    if (overdue && (status == ChoreStatus.ASSIGNED || status == ChoreStatus.REJECTED)) return pair(0xEF4444, 0xF87171, .2f)
    return when (status) {
        ChoreStatus.ASSIGNED, ChoreStatus.SCHEDULED -> pair(0x7C3AED, 0xA78BFA, .25f)
        ChoreStatus.SUBMITTED -> pair(0xF59E0B, 0xFBBF24, .2f)
        ChoreStatus.REJECTED, ChoreStatus.DELETED -> pair(0xEF4444, 0xF87171, .2f)
        ChoreStatus.PAYMENT_ADJUSTED -> pair(0xF97316, 0xFB923C, .2f)
        ChoreStatus.APPROVED, ChoreStatus.PAID -> pair(0x22C55E, 0x4ADE80, .2f)
    }
}

/** "Late - unpaid": the parent turned the late rule on for this chore and the child submitted after the window. */
@Composable
internal fun LateUnpaidBadge(chore: Chore) {
    if (chore.submittedLate && chore.lateUnpaid) {
        Text("⏰ Late - unpaid", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF87171),
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFEF4444).copy(alpha = .2f)).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
internal fun StatusBadge(status: ChoreStatus, overdue: Boolean) {
    val (bg, fg) = badgeColors(status, overdue)
    val showOverdue = overdue && (status == ChoreStatus.ASSIGNED || status == ChoreStatus.REJECTED)
    val text = if (showOverdue) "⏰ Overdue" else "${status.emoji} ${status.label}"
    Text(
        text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 9.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatBadge(type: String?, days: List<Int>?) {
    if (type.isNullOrBlank() || type == "none") return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text("🔁", fontSize = 12.sp)
        when (type) {
            "daily" -> Text("Daily", fontSize = 11.sp, color = dim())
            "monthly" -> Text("Monthly", fontSize = 11.sp, color = dim())
            "weekly" -> {
                Text("Weekly", fontSize = 11.sp, color = dim())
                DAY_ABBRS.forEachIndexed { i, abbr ->
                    val active = days?.contains(i) == true
                    Text(
                        abbr, fontSize = 11.sp,
                        color = if (active) CommissionColors.Accent else dim().copy(alpha = .45f),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
            else -> Text(type.replaceFirstChar { it.uppercase() }, fontSize = 11.sp, color = dim())
        }
    }
}

private fun amountOf(c: Chore): String = if (c.isPaidChore) formatMoney(choreAmount(c)) else "Unpaid"

@Composable
private fun Thumb(slot: List<ChoreImage>, size: Int) {
    val env = LocalChoreImages.current
    val shown = rememberShownIndex(slot)
    val shape = RoundedCornerShape(6.dp)
    val mod = Modifier.size(size.dp).clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape)
    if (env == null) { Box(mod); return }
    RotatingImage(slot, shown, env.apiBase, env.loader, mod)
}

@Composable
private fun ImgRow(label: String, imgs: List<ChoreImage>) {
    if (imgs.isEmpty()) return
    // Image sizes: 1 = 140, 2 = 120, 3 = 100, 4+ = 90 (square, scrollable)
    val slots = groupBulkPairs(imgs)
    val sz = when (slots.size) { 1 -> 140; 2 -> 120; 3 -> 100; else -> 90 }
    Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = dim())
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(slots) { _, slot -> Thumb(slot, sz) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoreCard(
    chore: Chore,
    now: Instant,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onQuickApprove: (() -> Unit)? = null,
    onQuickReject: (() -> Unit)? = null,
    approving: Boolean = false,
) {
    val status = ChoreStatus.fromWire(chore.status)
    val overdue = isOverdue(status, chore.dueInstant, now)
    val border = BorderStroke(if (overdue) 2.dp else 1.dp, if (overdue) CommissionColors.Overdue else Color(0xFF2A2A4A))
    val showOverdueIcon = overdue && (status == ChoreStatus.ASSIGNED || status == ChoreStatus.REJECTED)
    val icon = if (showOverdueIcon) "⏰" else status.emoji
    val images = chore.images.orEmpty()
    val notes = chore.notes.orEmpty()
    val due = chore.dueInstant
    val window = windowText(chore.windowStartTime, chore.windowEndTime)

    Card(
        onClick = onClick, modifier = modifier.fillMaxWidth(), border = border,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        if (chore.status in NEW_LAYOUT) {
            val (dateLabel, dateIso) = statusDate(chore)
            val aiReview = notes.firstOrNull { it.noteType == "ai_review" }?.let { parseAiReview(it) }
            val taskNotes = notes.filter { it.noteType == "task" }
            val userNotes = notes.filter { it.noteType != "ai_review" && it.noteType != "task" }.mapNotNull { noteLine(it) }
            val firstName = chore.assignedUserName?.substringBefore(' ')
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Row 1: icon · user — amount, title on line 2
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpeakButton("card-${chore.id}", { choreCardPlaylist(chore, amountOf(chore), zone) })
                    CharacterPicture(chore.assignerImage, chore.assignerName, 28.dp)
                    Text(icon, fontSize = 18.sp)
                    Box(Modifier.weight(1f))
                    if (firstName != null) Text(
                        firstName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CommissionColors.Accent,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(CommissionColors.Accent.copy(alpha = .12f)).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    if (chore.isPaidChore) Text(amountOf(chore), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CommissionColors.Money)
                    else Text("Unpaid", fontSize = 13.sp, color = dim())
                }
                Text(chore.taskName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

                // Row 2: status · repeat · date · created-by
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(status, overdue)
                    LateUnpaidBadge(chore)
                    RepeatBadge(chore.repeatType, chore.repeatDays)
                    Text("$dateLabel ${compactDate(dateIso, zone)}", fontSize = 11.sp, color = dim())
                    (chore.assignerName ?: chore.createdByName)?.takeIf { it.isNotBlank() }?.let { Text("by ${it.substringBefore(' ')}", fontSize = 11.sp, color = dim()) }
                    if (chore.aiAssisted) Text("🤖", fontSize = 11.sp)
                    if (chore.prereqCount > 0) Text("🔗 ${chore.prereqCount} required", fontSize = 11.sp, color = CommissionColors.Accent)
                }

                // Row 3: due / window
                if (due != null || window != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (due != null) Text(
                            "${if (overdue) "⏰" else "📅"} Due ${formatDue(due, zone, now)}", fontSize = 13.sp,
                            color = if (overdue) CommissionColors.Overdue else dim(),
                        )
                        window?.let { Text("🕐 $it", fontSize = 13.sp, color = dim()) }
                    }
                }

                ImgRow("Assigned:", images.filter { it.imageType == "reference" })
                ImgRow("Proof of Work:", images.filter { it.imageType == "proof" })

                if (taskNotes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("NOTES:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = dim())
                        taskNotes.forEach { Text(it.noteText, fontSize = 13.sp, color = dim()) }
                    }
                }

                aiReview?.let { ai ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF16213E)).padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        val (txt, bg) = when (ai.verdict) {
                            "done" -> "✓ Done" to CommissionColors.Money
                            "not_done" -> "✗ Not Done" to CommissionColors.Overdue
                            "location_blocked" -> "📷 Unclear" to CommissionColors.Pending
                            "wrong_scene" -> "🔍 Wrong Scene" to CommissionColors.Pending
                            else -> "? Unsure" to CommissionColors.Pending
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (rememberTtsAvailable() && ai.characterName != null) Text(ai.characterName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CommissionColors.Accent)
                            Text(txt + (ai.confidence?.let { " $it%" } ?: ""), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(bg).padding(horizontal = 5.dp, vertical = 1.dp))
                            Box(Modifier.weight(1f))
                            SpeakButton("ai-card-${chore.id}", { aiPlaylist(ai) }, size = 15.sp)
                        }
                        if (ai.speech.isNotBlank()) Text(ai.speech, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = dim())
                    }
                }

                if (userNotes.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .12f)).padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) { userNotes.forEach { Text(it, fontSize = 13.sp, color = dim()) } }
                }

                if (onQuickApprove != null && chore.status == "submitted") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onQuickApprove, enabled = !approving,
                            colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
                        ) { Text(if (approving) "Approving…" else "✓ Quick Approve", fontSize = 13.sp) }
                        if (onQuickReject != null) Button(
                            onClick = onQuickReject, enabled = !approving,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
                        ) { Text("🚫 Quick Reject", fontSize = 13.sp) }
                    }
                }
            }
        } else {
            // ORIGINAL layout: approved / paid
            val refs = images.filter { it.imageType == "reference" }
            val proofs = images.filter { it.imageType == "proof" }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(icon, fontSize = 20.sp)
                    Column(Modifier.weight(1f)) {
                        Text(chore.taskName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        chore.assignedUserName?.let { Text("· $it", fontSize = 14.sp, color = dim()) }
                    }
                    if (chore.isPaidChore) Text(amountOf(chore), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CommissionColors.Money)
                }
                RepeatBadge(chore.repeatType, chore.repeatDays)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(status, overdue)
                    LateUnpaidBadge(chore)
                    if (due != null) Text("${if (overdue) "⏰" else "📅"} ${formatDue(due, zone, now)}", fontSize = 13.sp, color = if (overdue) CommissionColors.Overdue else dim())
                    window?.let { Text("⏰ $it", fontSize = 13.sp, color = dim()) }
                    parseInstant(chore.submittedAt)?.let { s ->
                        if (chore.status == "approved") Text("📤 Submitted ${formatDue(s, zone, now)}", fontSize = 13.sp, color = dim())
                    }
                }
                ImgStrip(refs)
                ImgStrip(proofs)
                SpeakButton("card-${chore.id}", { choreCardPlaylist(chore, amountOf(chore), zone) }, label = "Read", playingLabel = "Read", size = 14.sp)
            }
        }
    }
}

/** .thumb-strip: up to 4 thumbnails, "+N" tile when there are more (refs show 3 + overflow tile). */
@Composable
private fun ImgStrip(imgs: List<ChoreImage>) {
    if (imgs.isEmpty()) return
    val slots = groupBulkPairs(imgs)
    val overflow = if (slots.size > 4) slots.size - 3 else 0
    val visible = if (overflow > 0) slots.take(3) else slots.take(4)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(visible) { _, slot -> Thumb(slot, 120) }
        if (overflow > 0) item {
            Box(Modifier.size(120.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF16213E)), contentAlignment = Alignment.Center) {
                Text("+$overflow", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = CommissionColors.Accent)
            }
        }
    }
}

@Composable
private fun dim(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
