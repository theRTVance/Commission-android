package com.rtvance.commission.ui.create

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.domain.ChoreDraft
import com.rtvance.commission.domain.NagMode
import com.rtvance.commission.domain.REMINDER_PRESETS
import com.rtvance.commission.domain.Reminder
import com.rtvance.commission.domain.RepeatType
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.isPaidRole
import com.rtvance.commission.media.ImageDownscaler
import com.rtvance.commission.ui.chores.LocalChoreImages
import com.rtvance.commission.ui.theme.CommissionColors
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val DAYS = listOf("S", "M", "T", "W", "T", "F", "S")
private val DAYS_FULL = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
private val dueFormat = DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a")
private val remindFormat = DateTimeFormatter.ofPattern("MMM d, h:mm a")
private val timeLabel = DateTimeFormatter.ofPattern("h:mm a")
private val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
private val number = KeyboardOptions(keyboardType = KeyboardType.Number)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateChoreScreen(vm: CreateChoreViewModel, bulk: BulkViewModel, onClose: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val bs by bulk.state.collectAsStateWithLifecycle()
    val d = s.draft
    // "Create multiple chores from images": AI finds the tasks in the photos, the parent reviews, the server creates them.
    var bulkOn by rememberSaveable { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf("") }
    var bulkNotes by rememberSaveable { mutableStateOf("") }
    var bulkFlash by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { bulk.loadStatus() }
    LaunchedEffect(bulkFlash) { if (bulkFlash) { kotlinx.coroutines.delay(5000); bulkFlash = false } }
    val savedRefPaths = s.editing?.images.orEmpty().filter { it.imageType == "reference" }.map { it.imagePath }
    val role = s.assignee?.role ?: "child"
    var confirmDiscard by remember { mutableStateOf(false) }
    var schedule by remember { mutableStateOf(false) }
    var prereqs by remember { mutableStateOf(false) }
    val hasWork = s.photos.isNotEmpty() || d.name.isNotBlank() || d.notes.isNotBlank() || d.assigneeId != null || guide.isNotBlank() || bulkNotes.isNotBlank()
    val back = { if (hasWork && !s.isEdit) confirmDiscard = true else onClose() }
    BackHandler(onBack = back)
    var markup by remember { mutableStateOf<MarkupTarget?>(null) }
    val imgEnv = com.rtvance.commission.ui.chores.LocalChoreImages.current
    markup?.let { target ->
        val ctx = LocalContext.current
        BackHandler { markup = null }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("✏️ Markup Image", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 18.sp)
            com.rtvance.commission.ui.common.MarkupEditor(
                load = {
                    when (target) {
                        is MarkupTarget.Saved -> imgEnv?.let { com.rtvance.commission.media.MarkupBitmaps.fromUrl(ctx, it.loader, "${it.apiBase}chores/image/${target.image.imagePath}") }
                        is MarkupTarget.New -> com.rtvance.commission.media.MarkupBitmaps.fromBytes(target.photo.bytes)
                    }
                },
                onSave = { bytes ->
                    if (target is MarkupTarget.Saved) vm.saveExistingMarkup(bytes) else vm.addMarkup(bytes)
                    markup = null
                },
                onCancel = { markup = null },
                modifier = Modifier.weight(1f),
            )
        }
        return
    }

    if (bs.reviewing) {
        BulkReview(bulk, bs, s.photos, s.users, com.rtvance.commission.domain.bulkChoreParams(d)) { bulk.closeReview(); onClose() }
        return
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this chore?") },
            text = { Text("You'll lose everything you've entered.") },
            confirmButton = { TextButton(onClick = onClose) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep Editing") } },
        )
    }
    if (s.askScope) {
        AlertDialog(
            onDismissRequest = vm::dismissScope,
            title = { Text("Edit repeating chore") },
            text = { Text("Apply changes to just this instance or all future instances in the series?") },
            confirmButton = { TextButton(onClick = { vm.save("all", onDone = onClose) }) { Text("All future") } },
            dismissButton = { TextButton(onClick = { vm.save("one", onDone = onClose) }) { Text("Just this one") } },
        )
    }
    if (s.schoolStep > 0) {
        val times = s.schoolTimes.mapNotNull { runCatching { java.time.Instant.parse(it).atZone(java.time.ZoneId.systemDefault()) }.getOrNull() }
            .joinToString("\n") { it.format(java.time.format.DateTimeFormatter.ofPattern("EEE MMM d, h:mm a")) }
        AlertDialog(
            onDismissRequest = vm::cancelSchool,
            title = { Text(if (s.schoolStep == 1) "During school hours" else "Are you sure?") },
            text = {
                Text(
                    if (s.schoolStep == 1) "This chore is due or reminds at a time when the child is in school:\n\n$times\n\nThey could get detention for using a device in class. Continue?"
                    else "Last check: the child may be in class at that time and could get detention. Create it anyway?",
                )
            },
            confirmButton = { TextButton(onClick = { vm.nextSchoolStep(onClose) }) { Text(if (s.schoolStep == 1) "Continue" else "Create anyway") } },
            dismissButton = { TextButton(onClick = vm::cancelSchool) { Text("Cancel") } },
        )
    }
    if (schedule) {
        SchedulePicker(d.due, showDeadline = true, onSelect = { due, enf -> vm.edit { it.copy(due = due, deadlineEnforced = enf) } }, onClose = { schedule = false })
    }
    if (prereqs) {
        PrereqPicker(s.prereqCandidates, d.assigneeId, d.repeat != RepeatType.NONE, d.prereqIds,
            onToggle = { ids, all -> vm.edit { it.copy(prereqIds = if (all) it.prereqIds - ids.toSet() else it.prereqIds + ids) } },
            onClose = { prereqs = false })
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("✕") }
            Text(if (s.isEdit) "✏️ Edit Chore" else "New Chore", fontSize = 18.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
            if (bulkOn) Button(
                onClick = { bulk.detect(d.assigneeId, s.photos, savedRefPaths, guide, bulkNotes) }, enabled = !bs.detecting,
            ) { Text(if (bs.detecting) "⏳ Detecting…" else "🔍 Detect & Create") }
            else Button(onClick = { vm.save(onDone = onClose) }, enabled = !s.saving && !s.loadingEdit) { Text(if (s.saving) "…" else if (s.isEdit) "✓ Save" else "✓ Create") }
        }
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (bs.detecting) Text("Looking at your photos… this can take a minute or two.", color = MaterialTheme.colorScheme.onBackground)
            (bs.error ?: s.error)?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error) }
            if (bulkOn && bs.detectFailed && !bs.detecting) OutlinedButton(
                onClick = { bulk.detect(d.assigneeId, s.photos, savedRefPaths, guide, bulkNotes) },
            ) { Text("Retry") }

            // 1. Images
            Heading("📷 Reference Photos")
            ReferencePhotos(s.editing, s.photos, onAdd = vm::addPhoto, onRemove = vm::removePhoto, onMarkup = { markup = it }, onDeleteSaved = vm::deleteSavedPhoto)

            if (s.photos.isNotEmpty() || savedRefPaths.isNotEmpty()) BulkOptions(
                bs, bulkOn, flash = bulkFlash, onTier = bulk::setTier,
                onToggle = { on ->
                    bulkOn = on
                    if (on) bulkFlash = true // the person you picked stays picked
                },
            )

            // 2. Task name (bulk mode asks what to look for instead)
            if (!bulkOn) OutlinedTextField(d.name, { v -> vm.edit { it.copy(name = v) } }, label = { Text("Task Name *") }, placeholder = { Text("e.g. Clean Bedroom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            else BulkGuideFields(guide, { guide = it }, bulkNotes, { bulkNotes = it })

            // 3. Assigned to
            Heading("ASSIGNED TO *")
            if (s.usersError != null) {
                Text("Couldn't load people: ${s.usersError}", color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = vm::loadUsers) { Text("Retry") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.users.forEach { u ->
                    FilterChip(selected = d.assigneeId == u.id, onClick = { vm.edit { it.copy(assigneeId = u.id) } }, label = { Text("${u.name} (${u.role})") })
                }
            }

            // 4. Notes
            if (!bulkOn) OutlinedTextField(d.notes, { v -> vm.edit { it.copy(notes = v) } }, label = { Text("Notes / Instructions") }, placeholder = { Text("Optional instructions, tips, or expectations…") }, minLines = 3, modifier = Modifier.fillMaxWidth())

            // 5. Notifications
            Heading("🔔 Notifications")
            ToggleRow("Notify child on assignment", d.notifyOnAssign) { v -> vm.edit { it.copy(notifyOnAssign = v) } }
            Text("🔁 Nag until submitted", fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(NagMode.HOURLY, NagMode.ESCALATE, NagMode.OFF).forEach { m ->
                    FilterChip(selected = d.nag == m, onClick = { vm.edit { it.copy(nag = m) } }, label = { Text(m.label) })
                }
            }
            Text("Starts at the due time. Stops when the chore is submitted.", fontSize = 12.sp, color = dim())

            // 6. Schedule
            Heading("📅 Schedule")
            OutlinedButton(onClick = { schedule = true }, Modifier.fillMaxWidth()) {
                Text("🕐  " + (d.due?.let { it.atZone(ZoneId.systemDefault()).format(dueFormat) } ?: "Tap to set date & time…"), Modifier.weight(1f))
                Text("›")
            }
            if (d.due != null && d.deadlineEnforced) Text("⚠️ Payment forfeited if deadline missed", color = CommissionColors.Pending, fontSize = 13.sp)
            CheckRow(
                "⏰ Late submissions are not paid", d.lateUnpaid,
                if (isPaidRole(role) && d.paid) "(only matters when the chore has a time window: submitting after it ends on the due day pays nothing)"
                else "(only applies to paid chores assigned to a child)",
            ) { v -> vm.edit { it.copy(lateUnpaid = v) } }
            CheckRow("📷 Require photo proof", d.requireProof, "(off = simple \"Mark Done\" button — for shower, school, etc.)") { v -> vm.edit { it.copy(requireProof = v) } }
            CheckRow("🗑️ Auto-remove if not done", d.autoRemoveEnabled, null) { v -> vm.edit { it.copy(autoRemoveEnabled = v) } }
            if (d.autoRemoveEnabled) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 30.dp)) {
                Text("Remove", fontSize = 13.sp, color = dim())
                OutlinedTextField(d.autoRemoveDays, { v -> vm.edit { it.copy(autoRemoveDays = v.filter(Char::isDigit).take(2)) } }, singleLine = true, keyboardOptions = number, modifier = Modifier.widthIn(max = 90.dp))
                Text("day(s) after due date if still unsubmitted", fontSize = 13.sp, color = dim())
            }

            // 6b. Time window
            if (d.due != null || d.repeat != RepeatType.NONE) {
                Heading("⏰ Time Window (optional)")
                Text("Child can only submit during this window. Leave blank for no restriction.", fontSize = 13.sp, color = dim())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TimeField("From", d.windowStart, Modifier.weight(1f)) { t -> vm.edit { it.copy(windowStart = t) } }
                    TimeField("To", d.windowEnd, Modifier.weight(1f)) { t -> vm.edit { it.copy(windowEnd = t) } }
                    if (d.windowStart != null || d.windowEnd != null) TextButton(onClick = { vm.edit { it.copy(windowStart = null, windowEnd = null) } }) { Text("✕ Clear") }
                }
            }

            // 6c. Reminders
            Heading("🔔 Reminders")
            ReminderPicker(d.due, d.reminders) { list -> vm.edit { it.copy(reminders = list) } }

            // 7. Payment
            Heading("💰 Payment")
            if (!isPaidRole(role)) {
                Text("👨‍👩‍👧 Parent Chore — no payment", color = dim(), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF16213E)).padding(12.dp))
            } else {
                ToggleRow(if (d.paid) "Paid Chore" else "Unpaid Chore", d.paid) { v -> vm.edit { it.copy(paid = v) } }
                if (!d.paid) OutlinedTextField(d.unpaidReason, { v -> vm.edit { it.copy(unpaidReason = v) } }, label = { Text("Reason (optional, not shown to child)") }, placeholder = { Text("Minimum 10 characters…") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (d.paid) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                        Stepper("Units", d.units, Modifier.weight(1f), min = BigDecimal.ONE, plain = true) { v -> vm.edit { it.copy(units = v) } }
                        Stepper("Rate per Unit (₢)", d.rate, Modifier.weight(1f), min = BigDecimal.ZERO, plain = false) { v -> vm.edit { it.copy(rate = v) } }
                    }
                    val total = (d.units.toBigDecimalOrNull() ?: BigDecimal.ZERO) * (d.rate.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                    Text("Total ${formatMoney(total)}", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = CommissionColors.Money)
                    ToggleRow("Pay immediately (hourly) instead of weekly", d.payImmediately) { v -> vm.edit { it.copy(payImmediately = v) } }
                }
            }

            // 8. Repeat
            Heading("🔁 Repeat")
            if (s.scheduleChanged) Text("You will be asked whether this applies to just this one or all of them. For all of them, unticked days are stopped and their open chores removed. Submitted and paid ones stay.", fontSize = 12.sp, color = dim())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatType.entries.forEach { t ->
                    FilterChip(selected = d.repeat == t, onClick = { vm.edit { it.copy(repeat = t) } }, label = { Text(t.label) })
                }
            }
            if (d.repeat != RepeatType.NONE) CheckRow(
                "🚫 No AI review", d.skipAiReview,
                "(proof photos for this repeating chore are never sent to the AI; applies to every repeat)",
            ) { v -> vm.edit { it.copy(skipAiReview = v) } }
            if (d.repeat != RepeatType.NONE && !d.skipAiReview && s.editing != null) CompletedExamples(s.examples, s.examplesBusy) { keep, add -> vm.setExamples(keep, add) }
            if (d.repeat == RepeatType.WEEKLY) {
                Text("Repeat on:", fontSize = 13.sp, color = dim())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAYS.forEachIndexed { i, name ->
                        FilterChip(
                            selected = i in d.weekDays,
                            onClick = { vm.edit { it.copy(weekDays = if (i in it.weekDays) it.weekDays - i else it.weekDays + i) } },
                            label = { Text(name) },
                        )
                    }
                }
                Text(d.weekDays.sorted().joinToString(", ") { DAYS_FULL[it] }, fontSize = 12.sp, color = dim())
            }
            if (d.repeat == RepeatType.MONTHLY) {
                Text("Every:", fontSize = 13.sp, color = dim())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3, 4, 5, 6, 12).forEach { n ->
                        FilterChip(selected = d.interval == n, onClick = { vm.edit { it.copy(interval = n) } }, label = { Text(if (n == 1) "1 mo" else if (n == 12) "1 yr" else "$n mo") })
                    }
                }
                Text("On day(s) of month:", fontSize = 13.sp, color = dim())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..31).forEach { day ->
                        FilterChip(
                            selected = day in d.monthDays,
                            onClick = {
                                vm.edit {
                                    if (day in it.monthDays) (if (it.monthDays.size > 1) it.copy(monthDays = it.monthDays - day) else it)
                                    else it.copy(monthDays = it.monthDays + day)
                                }
                            },
                            label = { Text("$day", fontSize = 12.sp) },
                        )
                    }
                }
                val days = d.monthDays.sorted()
                Text(
                    when (d.interval) {
                        1 -> "Repeats monthly on the ${days.joinToString(", ")}"
                        12 -> "Repeats annually on the ${days.first()}"
                        else -> "Repeats every ${d.interval} months on the ${days.first()}"
                    },
                    fontSize = 13.sp, color = CommissionColors.Accent,
                )
            }

            // 9. Prerequisites
            Heading("🔗 Required Chores")
            Text("This chore won't pay out until all required chores are done. The whole group pays together or not at all.", fontSize = 13.sp, color = dim())
            if (d.prereqIds.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                d.prereqIds.sorted().forEach { pid ->
                    val name = s.prereqCandidates.firstOrNull { it.id == pid }?.taskName ?: s.editing?.prerequisites?.firstOrNull { it.requiredChoreId == pid }?.taskName ?: "#$pid"
                    FilterChip(selected = true, onClick = { vm.edit { it.copy(prereqIds = it.prereqIds - pid) } }, label = { Text("$name ✕") })
                }
            }
            OutlinedButton(onClick = { vm.loadPrereqCandidates(); prereqs = true }) { Text("+ Add requirement") }

            Box(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun dim() = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)

@Composable
private fun Heading(t: String) = Text(t, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        Switch(
            value, onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = CommissionColors.Money, checkedThumbColor = Color.White, checkedBorderColor = CommissionColors.Money,
                uncheckedTrackColor = CommissionColors.Pending, uncheckedThumbColor = Color.White, uncheckedBorderColor = CommissionColors.Pending,
            ),
        )
    }
}

@Composable
private fun CheckRow(label: String, value: Boolean, hint: String?, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(value, onChange)
        Column {
            Text(label)
            hint?.let { Text(it, fontSize = 12.sp, color = dim()) }
        }
    }
}

/** Integer +/− with a tap-to-type field (ChoreCreator.jsx stepper). */
@Composable
private fun Stepper(label: String, value: String, modifier: Modifier, min: BigDecimal, plain: Boolean, onChange: (String) -> Unit) {
    var typing by remember { mutableStateOf(false) }
    val v = value.toBigDecimalOrNull() ?: min
    fun fmt(x: BigDecimal) = if (plain) x.stripTrailingZeros().toPlainString() else x.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label.uppercase(), fontSize = 12.sp, color = dim())
        if (typing) {
            OutlinedTextField(value, { onChange(it) }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.fillMaxWidth(), trailingIcon = { TextButton(onClick = { typing = false; onChange(fmt(v.coerceAtLeast(min))) }) { Text("OK") } })
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { onChange(fmt((v.setScale(0, java.math.RoundingMode.HALF_UP) - BigDecimal.ONE).coerceAtLeast(min))) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.size(38.dp)) { Text("−", fontSize = 18.sp) }
            Text(
                (if (plain) "" else "₢") + fmt(v), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 16.sp,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF16213E)).clickable { typing = true }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
            OutlinedButton(onClick = { onChange(fmt(v.setScale(0, java.math.RoundingMode.HALF_UP) + BigDecimal.ONE)) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.size(38.dp)) { Text("+", fontSize = 18.sp) }
        }
    }
}

private fun BigDecimal.coerceAtLeast(min: BigDecimal) = if (this < min) min else this

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(label: String, value: LocalTime?, modifier: Modifier, onChange: (LocalTime?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, fontSize = 12.sp, color = dim())
        OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth()) { Text(value?.format(timeLabel) ?: "--:--", maxLines = 1) }
    }
    if (open) {
        val st = rememberTimePickerState(initialHour = value?.hour ?: 12, initialMinute = value?.minute ?: 0, is24Hour = false)
        AlertDialog(
            onDismissRequest = { open = false }, title = { Text(label) }, text = { TimePicker(st) },
            confirmButton = { TextButton(onClick = { onChange(LocalTime.of(st.hour, st.minute)); open = false }) { Text("Set") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

/** ReminderPicker.jsx: preset offsets plus custom times. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderPicker(due: Instant?, value: List<Reminder>, onChange: (List<Reminder>) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    if (custom) SchedulePicker(due, showDeadline = false, onSelect = { t, _ -> t?.let { onChange(value + Reminder("custom", it.toString())) } }, onClose = { custom = false })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        REMINDER_PRESETS.forEach { (type, label) ->
            val active = value.any { it.type == type }
            FilterChip(
                selected = active, enabled = due != null,
                onClick = { onChange(if (active) value.filter { it.type != type } else value + Reminder(type)) },
                label = { Text((if (active) "✓ " else "") + label) },
            )
        }
        OutlinedButton(onClick = { custom = true }) { Text("+ Custom") }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        value.filter { it.type == "custom" }.forEach { r ->
            val label = runCatching { Instant.parse(r.remindAt).atZone(zone).format(remindFormat) }.getOrDefault(r.remindAt.orEmpty())
            FilterChip(selected = true, onClick = { onChange(value - r) }, label = { Text("🔔 $label ✕") })
        }
    }
    if (due == null) Text("Set a due date to enable preset reminders.", fontSize = 12.sp, color = dim())
}

/** Grouped by series so a multi-weekday chore appears once and links all its templates (ChoreCreator.jsx). */
@Composable
private fun PrereqPicker(
    all: List<Chore>, assigneeId: Int?, repeating: Boolean, selected: Set<Int>,
    onToggle: (List<Int>, Boolean) -> Unit, onClose: () -> Unit,
) {
    val filtered = all.filter { c ->
        (assigneeId == null || c.assignedUserId == assigneeId) && (!repeating || (!c.repeatType.isNullOrBlank() && c.repeatType != "none"))
    }
    val groups = LinkedHashMap<String, Pair<Chore, MutableList<Int>>>()
    for (c in filtered) {
        val key = c.seriesId ?: "nos:${c.id}"
        val g = groups.getOrPut(key) { c to mutableListOf() }
        val root = c.parentChoreId?.toIntOrNull() ?: c.id
        if (root !in g.second) g.second.add(root)
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Select Required Chores") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (groups.isEmpty()) Text("No eligible chores found for this user", color = dim())
                groups.values.forEach { (rep, ids) ->
                    val allChecked = ids.all { it in selected }
                    Row(Modifier.fillMaxWidth().clickable { onToggle(ids, allChecked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(allChecked, { onToggle(ids, allChecked) })
                        Column {
                            Text(rep.taskName)
                            Text((if (!rep.repeatType.isNullOrBlank() && rep.repeatType != "none") "🔁 ${rep.repeatType}" else "One-time") + if (ids.size > 1) " · ${ids.size} days/week" else "", fontSize = 12.sp, color = dim())
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
}

/** What the markup editor was opened on: a photo already on the chore, or one picked in this form. */
private sealed interface MarkupTarget {
    class Saved(val image: com.rtvance.commission.data.model.ChoreImage) : MarkupTarget
    class New(val photo: com.rtvance.commission.data.repo.PhotoFile) : MarkupTarget
}

@Composable
private fun MarkupChip(modifier: Modifier, onClick: () -> Unit) {
    Text(
        "✏️", fontSize = 12.sp, color = Color.White,
        modifier = modifier.padding(3.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xD97C3AED)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun ReferencePhotos(
    editing: Chore?,
    photos: List<com.rtvance.commission.data.repo.PhotoFile>,
    onAdd: (com.rtvance.commission.data.repo.PhotoFile) -> Unit,
    onRemove: (Int) -> Unit,
    onMarkup: (MarkupTarget) -> Unit,
    onDeleteSaved: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<Int?>(null) }
    val repeatingChore = editing?.repeatType?.let { it.isNotBlank() && it != "none" } == true
    confirmDelete?.let { imageId ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = null },
            text = { Text(if (repeatingChore) "Remove this photo from the whole repeating chore?" else "Remove this photo?") },
            confirmButton = { TextButton(onClick = { onDeleteSaved(imageId); confirmDelete = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Keep") } },
        )
    }
    var cameraOpen by remember { mutableStateOf(false) }
    fun ingest(uri: Uri, shot: File? = null) {
        scope.launch {
            ImageDownscaler.load(context, uri, "ref-${System.currentTimeMillis()}.jpg")?.let(onAdd)
            shot?.delete()
        }
    }
    if (cameraOpen) RapidCameraDialog(photos.size, MAX_REFERENCE_PHOTOS, onShot = { f -> ingest(Uri.fromFile(f), f) }, onDone = { cameraOpen = false })
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_REFERENCE_PHOTOS)) { it.forEach(::ingest) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { cameraOpen = true }, Modifier.weight(1f)) { Text("📷 Take Photos", maxLines = 1) }
        OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f)) { Text("🖼️ Gallery", maxLines = 1) }
    }
    val env = LocalChoreImages.current
    val saved = editing?.images.orEmpty().filter { it.imageType == "reference" }
    if (saved.isNotEmpty() && env != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        saved.forEach { img ->
            Box {
                AsyncImage(model = "${env.apiBase}chores/image/${img.imagePath}", imageLoader = env.loader, contentDescription = "saved reference", modifier = Modifier.size(88.dp).clip(RoundedCornerShape(6.dp)).border(1.dp, Color(0xFF2A2A4A), RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                MarkupChip(Modifier.align(Alignment.BottomEnd)) { onMarkup(MarkupTarget.Saved(img)) }
                Text(
                    "✕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).clip(CircleShape).background(Color.Black.copy(alpha = .65f))
                        .clickable { confirmDelete = img.id }.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
    if (photos.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEachIndexed { i, p ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        AsyncImage(p.bytes, "reference ${i + 1}", Modifier.size(88.dp))
                        MarkupChip(Modifier.align(Alignment.BottomEnd)) { onMarkup(MarkupTarget.New(p)) }
                    }
                    TextButton(onClick = { onRemove(i) }) { Text("Remove") }
                }
            }
        }
    }
}

/**
 * "Completed examples": up to 3 approved proof photos the AI review compares against. Tapping a selected photo removes it,
 * tapping a candidate adds it; each change is saved to the server straight away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompletedExamples(ex: com.rtvance.commission.data.model.ExamplesResponse?, busy: Boolean, onChange: (keep: List<Int>, add: List<Int>) -> Unit) {
    val env = LocalChoreImages.current
    Text("🖼️ Completed examples", fontSize = 14.sp)
    if (ex == null || env == null) { Text("Loading…", fontSize = 12.sp, color = dim()); return }
    Text("Up to ${ex.max} approved photos the AI compares new proof against. Tap a photo to add or remove it.", fontSize = 12.sp, color = dim())
    @Composable fun tile(path: String, on: Boolean, onTap: () -> Unit) = Box {
        AsyncImage(
            model = "${env.apiBase}chores/image/$path", imageLoader = env.loader, contentDescription = "example",
            modifier = Modifier.size(80.dp).clip(RoundedCornerShape(6.dp)).border(if (on) 3.dp else 1.dp, if (on) CommissionColors.Money else Color(0xFF2A2A4A), RoundedCornerShape(6.dp))
                .clickable(enabled = !busy, onClick = onTap),
            contentScale = ContentScale.Crop,
        )
        if (on) Text("✓", color = Color.White, fontSize = 12.sp, modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).clip(CircleShape).background(CommissionColors.Money).padding(horizontal = 5.dp))
    }
    if (ex.selected.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ex.selected.forEach { p -> tile(p.imagePath, true) { onChange(ex.selected.map { it.id } - p.id, emptyList()) } }
    }
    if (ex.candidates.isEmpty()) Text("No approved photos to pick from yet.", fontSize = 12.sp, color = dim())
    else if (ex.selected.size >= ex.max) Text("Remove one to pick another.", fontSize = 12.sp, color = dim())
    else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ex.candidates.forEach { c -> tile(c.imagePath, false) { onChange(ex.selected.map { it.id }, listOf(c.imageId)) } }
    }
}
