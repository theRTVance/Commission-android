package com.rtvance.commission.ui.chores

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import com.rtvance.commission.domain.commentThread
import com.rtvance.commission.domain.writerFirstName
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreImage
import com.rtvance.commission.data.model.Prerequisite
import com.rtvance.commission.data.model.parseInstant
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.domain.parseAiReview
import com.rtvance.commission.domain.SpeakItem
import com.rtvance.commission.domain.aiPlaylist
import com.rtvance.commission.domain.choreDetailPlaylist
import com.rtvance.commission.domain.prereqSpeech
import com.rtvance.commission.ui.common.SpeakButton
import com.rtvance.commission.domain.ChoreStatus
import com.rtvance.commission.domain.Reminder
import com.rtvance.commission.domain.SUBMITTABLE_STATUSES
import com.rtvance.commission.domain.choreAmount
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.inWindow
import com.rtvance.commission.domain.isFutureDay
import com.rtvance.commission.domain.isOverdue
import com.rtvance.commission.ui.create.ReminderPicker
import com.rtvance.commission.ui.create.SchedulePicker
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private val fullDate = DateTimeFormatter.ofPattern("M/d/yyyy, h:mm:ss a", Locale.US)
private val longWhen = DateTimeFormatter.ofPattern("EEEE, MMMM d, h:mm a", Locale.US)
private val shortWhen = DateTimeFormatter.ofPattern("EEE, MMM d, h:mm a", Locale.US)
private val historyWhen = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
private val CARD_BG = Color(0xFF1A1A2E)
private val SURFACE2 = Color(0xFF16213E)

@Composable
fun ChoreDetailScreen(
    viewModel: ChoreDetailViewModel,
    apiBase: String,
    imageLoader: ImageLoader,
    user: SessionUser?,
    onBack: () -> Unit,
    onEdit: (Int) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val s = state) {
        ChoreDetailUiState.Loading -> Column(Modifier.fillMaxSize()) {
            TextButton(onClick = onBack, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)) { Text("← Back") }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        is ChoreDetailUiState.Error -> Column(Modifier.fillMaxSize()) {
            TextButton(onClick = onBack, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)) { Text("← Back") }
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(s.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 12.dp))
                Button(onClick = viewModel::refresh) { Text("Retry") }
            }
        }
        is ChoreDetailUiState.Content -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            DetailBody(s.chore, apiBase, imageLoader, user, viewModel, onBack, onEdit)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailBody(
    c: Chore, apiBase: String, imageLoader: ImageLoader, user: SessionUser?, vm: ChoreDetailViewModel,
    onBack: () -> Unit, onEdit: (Int) -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val now = Instant.now()
    val status = ChoreStatus.fromWire(c.status)
    val overdue = isOverdue(status, c.dueInstant, now)
    val action by vm.action.collectAsStateWithLifecycle()
    val isParent = user?.isParent == true
    val isOwner = user != null && c.assignedUserId == user.id
    val images = c.images.orEmpty()
    val refImages = images.filter { it.imageType == "reference" }
    val proofImages = images.filter { it.imageType == "proof" }
    val markups = images.filter { it.imageType == "markup" }
    // Show the latest markup in place of the reference it annotates; originals are kept underneath.
    val markupByRef = markups.filter { it.parentImageId != null }.groupBy { it.parentImageId }.mapValues { (_, v) -> v.maxBy { it.id } }
    val displayRefs = refImages.map { markupByRef[it.id] ?: it }
    val markedUpOriginals = refImages.filter { markupByRef.containsKey(it.id) }
    val notes = c.notes.orEmpty()
    val taskNotes = notes.filter { it.noteType == "task" }
    val thread = commentThread(notes)
    val aiReview = notes.firstOrNull { it.noteType == "ai_review" }?.let { parseAiReview(it) }
    val history = c.history.orEmpty().sortedByDescending { it["created_at"]?.jsonPrimitive?.contentOrNull ?: "" }
    val repeating = !c.repeatType.isNullOrBlank() && c.repeatType != "none"
    val zoned = ZonedDateTime.now(zone)
    var rescheduling by remember { mutableStateOf(false) }
    // Photo being marked up, and whether it came from the proof (true) or reference (false) section.
    var markup by remember { mutableStateOf<Pair<ChoreImage, Boolean>?>(null) }
    markup?.let { (img, fromProof) ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        androidx.activity.compose.BackHandler { markup = null }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Markup Image", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            com.rtvance.commission.ui.common.MarkupEditor(
                load = { com.rtvance.commission.media.MarkupBitmaps.fromUrl(ctx, imageLoader, choreImageUrl(apiBase, img)) },
                onSave = { bytes -> vm.saveMarkup(bytes, img.id, fromProof); markup = null },
                onCancel = { markup = null },
                modifier = Modifier.weight(1f),
            )
            if (fromProof) Text(
                "💾 Save will promote this proof image to Reference Photo (thumbnail) — existing refs move to end",
                fontSize = 13.sp, color = CommissionColors.Accent, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }
    var reminders by remember { mutableStateOf<List<Reminder>>(emptyList()) }

    if (rescheduling) {
        SchedulePicker(
            initial = c.dueInstant, showDeadline = true,
            onSelect = { due, enf -> vm.reschedule(due, enf, reminders); reminders = emptyList() },
            onClose = { rescheduling = false; reminders = emptyList() },
            extra = { currentDue ->
                Text("🔔 Reminders", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                ReminderPicker(currentDue, reminders) { reminders = it }
            },
        )
    }

    Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
        // Header
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.Top) {
            TextButton(onClick = onBack) { Text("✕") }
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Text(c.taskName, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { StatusBadge(status, overdue); LateUnpaidBadge(c) }
                if (isParent && c.assignedUserName != null) Text("Assigned to ${c.assignedUserName}", fontSize = 13.sp, color = dim())
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 12.dp, top = 10.dp)) {
                Text(
                    if (c.isPaidChore) formatMoney(choreAmount(c)) else "Unpaid", fontWeight = FontWeight.Bold, fontSize = 18.sp,
                    color = if (c.isPaidChore) CommissionColors.Money else dim(),
                )
                c.dueInstant?.let {
                    Text(
                        if (overdue) "⏰ Overdue" else "📅 Due ${it.atZone(zone).format(fullDate)}", fontSize = 12.sp,
                        color = if (overdue) CommissionColors.Overdue else dim(),
                    )
                }
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            action.error?.let { MessageRow(it, MaterialTheme.colorScheme.error, vm::dismissMessage) }
            action.notice?.let { MessageRow(it, CommissionColors.Money, vm::dismissMessage) }

            // Read Aloud
            SpeakButton(
                "detail-${c.id}", { choreDetailPlaylist(c, formatMoney(choreAmount(c)), status.label) },
                label = "Read Aloud", playingLabel = "Stop", size = 15.sp,
            )

            // Reference images — accordion
            if (displayRefs.isNotEmpty()) Accordion(
                "📷 Reference Images (${displayRefs.size})" + if (markedUpOriginals.isNotEmpty()) "   ✏️ marked up" else "",
                startOpen = true,
            ) {
                PhotoGrid(displayRefs, apiBase, imageLoader, onMarkup = if (isParent) ({ img -> markup = img to false }) else null)
                if (markedUpOriginals.isNotEmpty()) Accordion("📁 Original versions before markup (${markedUpOriginals.size})", startOpen = false) {
                    PhotoGrid(markedUpOriginals, apiBase, imageLoader)
                }
            }

            // Instructions
            if (taskNotes.isNotEmpty()) Block("📝 Instructions") {
                taskNotes.forEach { n ->
                    DetailCard { Text(n.noteText, fontSize = 15.sp); Text("— ${n.noteType}", fontSize = 12.sp, color = dim()) }
                }
            }

            // Prerequisites
            c.prerequisites.orEmpty().takeIf { it.isNotEmpty() }?.let { pre ->
                Block(
                    "🔗 Required Before Payout",
                    trailing = if (user?.ttsAvailable == true) ({ SpeakButton("prereq-${c.id}", { listOf(SpeakItem(prereqSpeech(pre))) }, size = 15.sp) }) else null,
                ) { pre.forEach { PrereqCard(it) } }
            }

            // Payment adjustment
            if (c.status == "payment_adjusted") Block("💲 Payment Adjustment", CommissionColors.Pending) {
                AdjustmentInfo(c, isOwner, !action.busy, vm::acceptAdjustment)
            }

            // AI review
            aiReview?.let { ai ->
                Block("🤖 AI Review", trailing = { SpeakButton("ai-${c.id}", { aiPlaylist(ai) }, size = 15.sp) }) {
                    DetailCard {
                        if (ai.chatLog.isEmpty() && user?.ttsAvailable == true && ai.characterName != null) Text(ai.characterName, fontWeight = FontWeight.Bold, color = CommissionColors.Accent)
                        val (txt, bg) = when (ai.verdict) {
                            "done" -> "✓ Done" to CommissionColors.Money
                            "partial" -> "◐ Partly Done" to CommissionColors.Pending
                            "not_done" -> "✗ Not Done" to CommissionColors.Overdue
                            "location_blocked" -> "📷 Unclear" to CommissionColors.Pending
                            "wrong_scene" -> "🔍 Wrong Scene" to CommissionColors.Pending
                            else -> "? Unsure" to CommissionColors.Pending
                        }
                        Text(txt + (ai.confidence?.let { " $it%" } ?: ""), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp))
                        if (ai.chatLog.isNotEmpty()) ChatLogCards("${c.id}", "ai-${c.id}", ai.chatLog)
                        else if (ai.speech.isNotBlank()) Text(ai.speech, fontSize = 14.sp, fontStyle = FontStyle.Italic, color = dim())
                        ai.reason?.takeIf { it.isNotBlank() }?.let { Text("AI reason: $it", fontSize = 12.sp, color = dim()) }
                    }
                }
            }

            // Comments, rejection reasons and Catcha's comments in one list, oldest first
            if (thread.isNotEmpty()) Block("💬 Comments") {
                thread.forEach { n ->
                    CommentItem(n, writerFirstName(n, c.assignedUserId, c.assignedUserName), user?.ttsAvailable == true, whenText(n.createdAt, zone), dim())
                }
            }
            CommentBox(action.busy, vm::comment)

            if (user != null) {
                // Submission form (assigned person)
                if (isOwner && c.status in SUBMITTABLE_STATUSES) {
                    if (!isParent && isFutureDay(c, zoned)) {
                        val day = c.dueInstant?.atZone(zone)?.format(longWhen).orEmpty()
                        Text(
                            "⏳ Available on $day", color = dim(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CommissionColors.Accent.copy(alpha = .1f)).padding(16.dp),
                        )
                    } else SubmitPanel(c, vm, action.busy, inWindow(c, zoned))
                }
                if (isParent && c.status == "submitted") ParentReview(c, vm, action.busy)
                if (isParent && c.status == "rejected") Block("👨‍👩‍👧 Override Decision") {
                    Text("This chore was rejected. You can approve it directly without requiring resubmission.", fontSize = 14.sp, color = dim())
                    Button(
                        onClick = vm::approve, enabled = !action.busy,
                        colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("✓ Override & Approve") }
                }
                if (isParent && c.status != "deleted") ManageBlock(c, repeating, action.busy, onEdit = { onEdit(c.id) }, onReschedule = { rescheduling = true }) { reason, scope ->
                    vm.delete(reason, scope, onBack)
                }
            }

            // Proof images — accordion
            if (proofImages.isNotEmpty()) Accordion(
                "✅ Proof of Work (${proofImages.size})" + (c.submittedUnits?.let { "   $it unit${if (it != "1") "s" else ""} submitted" } ?: ""),
                startOpen = true,
            ) { PhotoGrid(proofImages, apiBase, imageLoader, onMarkup = if (isParent) ({ img -> markup = img to true }) else null) }

            // History
            Accordion("History (${history.size})", startOpen = false) {
                history.forEach { h ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(historyTime(h, zone), fontSize = 12.sp, color = dim())
                            Text(h["user_name"]?.jsonPrimitive?.contentOrNull.orEmpty(), fontSize = 12.sp, color = CommissionColors.Accent)
                        }
                        Text(h["description"]?.jsonPrimitive?.contentOrNull ?: h["action"]?.jsonPrimitive?.contentOrNull.orEmpty(), fontSize = 13.sp)
                    }
                }
            }
            Box(Modifier.height(24.dp))
        }
    }
}

private fun whenText(iso: String?, zone: ZoneId): String =
    parseInstant(iso)?.atZone(zone)?.format(fullDate).orEmpty()

private fun historyTime(o: JsonObject, zone: ZoneId): String =
    parseInstant(o["created_at"]?.jsonPrimitive?.contentOrNull)?.atZone(zone)?.format(historyWhen).orEmpty()

@Composable
private fun MessageRow(text: String, color: Color, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = color, modifier = Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text("OK") }
    }
}

@Composable
private fun Block(title: String, titleColor: Color = Color.Unspecified, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 15.sp, color = titleColor, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun DetailCard(border: Color = Color(0xFF2A2A4A), bg: Color = CARD_BG, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).border(1.dp, border, RoundedCornerShape(12.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun Accordion(title: String, startOpen: Boolean, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(startOpen) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${if (open) "▼" else "▶"} $title", fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp))
        if (open) content()
    }
}

@Composable
private fun PrereqCard(p: Prerequisite) {
    fun done(s: String) = s == "approved" || s == "paid"
    DetailCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (done(p.status)) "✅" else "⏳")
            Text(p.taskName, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(if (done(p.status)) "Done" else p.status, fontSize = 12.sp, color = dim())
        }
        p.subPrereqs.orEmpty().forEach { sp ->
            Text("└ ${if (done(sp.status)) "✅" else "⏳"} ${sp.taskName}", fontSize = 13.sp, color = dim(), modifier = Modifier.padding(start = 24.dp))
        }
    }
}

@Composable
private fun AdjustmentInfo(c: Chore, isOwner: Boolean, enabled: Boolean, onAccept: () -> Unit) {
    val rate = com.rtvance.commission.domain.parseMoney(c.ratePerUnit)
    val orig = com.rtvance.commission.domain.adjustedAmount(com.rtvance.commission.domain.parseMoney(c.submittedUnits ?: c.baseUnits), rate)
    val adj = com.rtvance.commission.domain.adjustedAmount(com.rtvance.commission.domain.parseMoney(c.adjustedUnits), rate)
    DetailCard(border = CommissionColors.Pending) {
        Text("Original: ${formatMoney(orig)}")
        Text("Adjusted: ${formatMoney(adj)}", fontWeight = FontWeight.Bold)
        c.adjustmentReason?.takeIf { it.isNotBlank() }?.let { Text(it, color = dim(), modifier = Modifier.padding(top = 6.dp)) }
    }
    if (isOwner) Button(
        onClick = onAccept, enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth(),
    ) { Text("✓ Accept ${formatMoney(adj)}") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageBlock(
    c: Chore, repeating: Boolean, busy: Boolean,
    onEdit: () -> Unit, onReschedule: () -> Unit, onDelete: (reason: String, scope: String?) -> Unit,
) {
    var deleting by remember { mutableStateOf(false) }
    var scope by remember { mutableStateOf("one") }
    var reason by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    Block("🔧 Manage Chore") {
        if (!deleting) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEdit) { Text("✏️ Edit", maxLines = 1) }
            OutlinedButton(onClick = onReschedule) { Text("📅 Reschedule", maxLines = 1) }
            OutlinedButton(onClick = { deleting = true }) { Text("🗑️ Delete", color = CommissionColors.Overdue, maxLines = 1) }
        } else DetailCard(border = CommissionColors.Overdue) {
            Text("⚠️ Delete \"${c.taskName}\"?", fontWeight = FontWeight.SemiBold, color = CommissionColors.Overdue)
            if (repeating) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                OutlinedButton(onClick = { scope = "one" }, colors = if (scope == "one") ButtonDefaults.outlinedButtonColors(containerColor = CommissionColors.Overdue.copy(alpha = .25f)) else ButtonDefaults.outlinedButtonColors()) { Text("Just this one", maxLines = 1) }
                OutlinedButton(onClick = { scope = "all" }, colors = if (scope == "all") ButtonDefaults.outlinedButtonColors(containerColor = CommissionColors.Overdue.copy(alpha = .25f)) else ButtonDefaults.outlinedButtonColors()) { Text("All repeating", maxLines = 1) }
            }
            Text(
                if (repeating && scope == "all") "All pending and future repeating instances will be archived."
                else "This chore will be archived. It can be viewed in Complete History. Proof of work is preserved.",
                fontSize = 13.sp, color = dim(),
            )
            OutlinedTextField(
                reason, { reason = it; tried = false }, Modifier.fillMaxWidth(), minLines = 2,
                label = { Text("Reason for deletion *") }, placeholder = { Text("Minimum 10 characters…") },
                isError = tried && reason.trim().length < 10,
                supportingText = if (tried && reason.trim().length < 10) ({ Text("⚠️ Minimum 10 characters required") }) else null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { deleting = false; scope = "one" }) { Text("Cancel") }
                Button(
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Overdue, contentColor = Color.White),
                    onClick = { tried = true; if (reason.trim().length >= 10) onDelete(reason, if (repeating) scope else null) },
                ) { Text("Confirm Delete") }
            }
        }
    }
}

@Composable
private fun dim() = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
