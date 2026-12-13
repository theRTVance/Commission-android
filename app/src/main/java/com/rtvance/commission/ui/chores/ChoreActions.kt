package com.rtvance.commission.ui.chores

import com.rtvance.commission.ui.common.rememberTtsAvailable
import com.rtvance.commission.ui.common.appContainer
import com.rtvance.commission.domain.SpeakItem
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.domain.SUBMITTABLE_STATUSES
import com.rtvance.commission.domain.adjustedAmount
import com.rtvance.commission.domain.canSubmit
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.inWindow
import com.rtvance.commission.domain.isFutureDay
import com.rtvance.commission.domain.parseMoney
import com.rtvance.commission.domain.quickPicks
import com.rtvance.commission.domain.unitsText
import com.rtvance.commission.domain.unmetPrerequisites
import com.rtvance.commission.domain.validateReason
import com.rtvance.commission.media.ImageDownscaler
import com.rtvance.commission.ui.theme.CommissionColors
import java.io.File
import java.math.BigDecimal
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val STEP = BigDecimal("0.5")
private val dayFormat = DateTimeFormatter.ofPattern("EEE, MMM d")

/** Everything the signed-in person can DO on a chore: submit, review, accept an adjustment, comment. */
@Composable
fun ActionsPanel(chore: Chore, user: SessionUser, vm: ChoreDetailViewModel) {
    val action by vm.action.collectAsStateWithLifecycle()
    val mine = chore.assignedUserId == user.id
    val zonedNow = ZonedDateTime.now(ZoneId.systemDefault())

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        action.error?.let { Message(it, MaterialTheme.colorScheme.error, vm::dismissMessage) }
        action.notice?.let { Message(it, CommissionColors.Money, vm::dismissMessage) }

        if (mine && chore.status == "payment_adjusted") AcceptAdjustment(chore, action.busy, vm::acceptAdjustment)

        if (mine && chore.status in SUBMITTABLE_STATUSES) {
            if (!user.isParent && isFutureDay(chore, zonedNow)) {
                val day = chore.dueInstant?.atZone(zonedNow.zone)?.format(dayFormat).orEmpty()
                Text("⏳ Available on $day", color = CommissionColors.Pending, fontSize = 16.sp)
            } else {
                SubmitPanel(chore, vm, action.busy, inWindow(chore, zonedNow))
            }
        }

        if (user.isParent && chore.status == "submitted") ParentReview(chore, vm, action.busy)
        if (user.isParent && chore.status == "rejected") {
            Button(
                onClick = vm::approve, enabled = !action.busy,
                colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money),
                modifier = Modifier.fillMaxWidth().testTag("override_approve"),
            ) { Text("✓ Override & Approve") }
        }

        CommentBox(action.busy, vm::comment)
    }
}

@Composable
private fun Message(text: String, color: androidx.compose.ui.graphics.Color, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = color, modifier = Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text("OK") }
    }
}

@Composable
private fun AcceptAdjustment(c: Chore, busy: Boolean, onAccept: () -> Unit) {
    val rate = parseMoney(c.ratePerUnit)
    val old = formatMoney(adjustedAmount(parseMoney(c.baseUnits), rate))
    val new = formatMoney(adjustedAmount(parseMoney(c.adjustedUnits), rate))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("💲 Payment adjusted: $old → $new", color = CommissionColors.Pending, fontSize = 16.sp)
        c.adjustmentReason?.takeIf { it.isNotBlank() }?.let { Text("“$it”") }
        Button(onClick = onAccept, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("accept_adjustment")) {
            Text("Accept $new")
        }
    }
}

@Composable
private fun UnitsStepper(value: BigDecimal, rate: BigDecimal, onChange: (BigDecimal) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { if (value > STEP) onChange(value - STEP) }) { Text("−") }
        Text(unitsText(value), fontSize = 20.sp, modifier = Modifier.testTag("units_value"))
        OutlinedButton(onClick = { onChange(value + STEP) }) { Text("+") }
        Text("= ${formatMoney(adjustedAmount(value, rate))}", color = CommissionColors.Money)
    }
}

@Composable
internal fun SubmitPanel(c: Chore, vm: ChoreDetailViewModel, busy: Boolean, inWindow: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val rate = parseMoney(c.ratePerUnit)
    var units by remember { mutableStateOf(parseMoney(c.baseUnits).let { if (it.signum() > 0) it else BigDecimal.ONE }) }
    var notes by rememberSaveable { mutableStateOf("") }
    var cameraOpen by remember { mutableStateOf(false) }
    var pendingShot by rememberSaveable { mutableStateOf<String?>(null) }
    // Tablets (600 dp+) use the in-app camera; phones hand off to the system camera app.
    val tablet = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    var photoError by remember { mutableStateOf<String?>(null) }

    val one = remember { (context.applicationContext as com.rtvance.commission.CommissionApp).container.prefs.onePhoto }

    fun ingest(uri: Uri, shot: File? = null, camera: Boolean = false) {
        scope.launch {
            val p = ImageDownscaler.load(context, uri, "proof-${System.currentTimeMillis()}.jpg", com.rtvance.commission.domain.PROOF_MAX_EDGE)
            shot?.delete() // the full-size camera file is no longer needed
            if (p != null) { if (one && !camera) vm.setPhoto(p) else vm.addPhoto(p) } else photoError = "Couldn't read that photo"
        }
    }

    val camera = com.rtvance.commission.ui.common.rememberCameraLauncher { ok ->
        pendingShot?.let { path -> if (ok) File(path).let { f -> ingest(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f), f) } }
        pendingShot = null
    }
    // The in-app camera keeps the app on screen: the system camera app gets the whole task killed on low-memory tablets.
    if (cameraOpen) com.rtvance.commission.ui.create.RapidCameraDialog(
        taken = photos.size,
        max = 5,
        onShot = { f -> ingest(Uri.fromFile(f), f, camera = true) },
        onDone = { cameraOpen = false },
        cooldownMs = 2000L,
    )
    // Gallery photos only count when the camera stamped them today; the in-app and system cameras are fresh by definition.
    fun ingestGallery(uri: Uri) {
        scope.launch {
            val stamp = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        val e = androidx.exifinterface.media.ExifInterface(it)
                        val t = e.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL)
                            ?: e.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED)
                        t to e.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_ORIGINAL)
                    }
                }.getOrNull()
            }
            if (com.rtvance.commission.domain.takenToday(stamp?.first, stamp?.second, java.time.ZonedDateTime.now())) {
                photoError = null
                ingest(uri)
            } else photoError = "Only photos taken today can be used. Take a new photo instead."
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        uris.forEach(::ingestGallery)
    }
    val galleryOne = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::ingestGallery) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("📤 Submit", fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
        val windowState = com.rtvance.commission.domain.submitWindow(c, java.time.ZonedDateTime.now())
        val clock12 = java.time.format.DateTimeFormatter.ofPattern("h:mm a")
        val opens = c.windowStartTime?.format(clock12).orEmpty()
        val closes = c.windowEndTime?.format(clock12).orEmpty()
        when {
            !inWindow -> Text("⏰ Only available $opens – $closes", color = CommissionColors.Overdue)
            windowState == com.rtvance.commission.domain.SubmitWindow.LATE ->
                Text("⏰ Late — the time window ended${if (closes.isNotEmpty()) " at $closes" else ""}. You can still submit it${if (c.lateUnpaid) ", but this chore will not be paid if it is late" else ""}.", color = CommissionColors.Pending)
        }
        if (c.isPaidChore) UnitsStepper(units, rate) { units = it }

        if (!c.requireProof) {
            Text("✋ No photo required")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    modifier = Modifier.testTag("take_photo"),
                    onClick = {
                        if (tablet) cameraOpen = true else {
                            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                            val f = File(dir, "shot-${System.currentTimeMillis()}.jpg")
                            pendingShot = f.absolutePath
                            camera(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f))
                        }
                    },
                ) { Text("📷 Take Photo") }
                OutlinedButton(
                    modifier = Modifier.testTag("pick_photo"),
                    onClick = { (if (one) galleryOne else gallery).launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                ) { Text("🖼️ Gallery") }
            }
            if (photos.isEmpty()) Text("At least one photo required", color = CommissionColors.Pending)
        }
        photoError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        if (photos.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(photos) { i, p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(p.bytes, "photo ${i + 1}", Modifier.size(96.dp), contentScale = ContentScale.Crop)
                        TextButton(onClick = { vm.removePhoto(i) }) { Text("Remove") }
                    }
                }
            }
        }

        OutlinedTextField(
            value = notes, onValueChange = { notes = it },
            label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth(),
        )
        val ttsAvailable = rememberTtsAvailable()
        val phrase = c.submitPhraseText?.takeIf { ttsAvailable && it.isNotBlank() }
        // Green dot once the server has the phrase recorded; checked every 5 s for up to a minute.
        var phraseReady by remember(c.id) { mutableStateOf(c.submitPhraseReady || !c.submitPhraseUrl.isNullOrBlank()) }
        val tts = appContainer().tts
        LaunchedEffect(phrase, phraseReady) {
            if (phrase == null || phraseReady) return@LaunchedEffect
            repeat(12) { if (tts.submitPhraseReady(phrase)) { phraseReady = true; return@LaunchedEffect }; delay(5000) }
        }
        val speaker = appContainer().speaker
        Button(
            onClick = {
                // The PWA speaks the chore's own phrase as the child submits (falls back to the phone voice if it isn't cached yet).
                if (phrase != null) speaker.speak("submit-${c.id}", listOf(SpeakItem(phrase, c.submitPhraseUrl)))
                vm.submit(units, notes)
            },
            enabled = canSubmit(c, photos.size, inWindow, busy),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_button"),
        ) {
            if (phrase != null) Box(
                Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(if (phraseReady) Color(0xFF10B981) else Color(0xFF64748B)),
            )
            Text(if (busy) "Sending…" else if (c.requireProof) "📤 Submit for Approval" else "✓ Mark Done")
        }
    }
}

@Composable
internal fun ParentReview(c: Chore, vm: ChoreDetailViewModel, busy: Boolean) {
    val rate = parseMoney(c.ratePerUnit)
    val submittedUnits = parseMoney(c.submittedUnits ?: c.baseUnits).let { if (it.signum() > 0) it else BigDecimal.ONE }
    var mode by rememberSaveable { mutableStateOf("none") } // none | adjust | reject
    var units by remember { mutableStateOf(submittedUnits) }
    var reason by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    val unmet = unmetPrerequisites(c)
    // Marking up a proof photo drops the parent straight into the rejection form (ChoreDetail handleMarkupSave).
    val wantsReject by vm.rejectRequested.collectAsStateWithLifecycle()
    LaunchedEffect(wantsReject) { if (wantsReject) { mode = "reject"; tried = false; vm.consumeRejectRequest() } }
    // Quick Reject on the Hub opens this chore with the reason box already open and focused.
    val container = appContainer()
    val quickRejectId by container.rejectOnOpen.collectAsStateWithLifecycle()
    var focusReason by remember { mutableStateOf(false) }
    val reasonFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(quickRejectId) {
        if (quickRejectId == c.id) { mode = "reject"; tried = false; focusReason = true; container.rejectOnOpen.value = null }
    }
    LaunchedEffect(focusReason, mode) {
        if (focusReason && mode != "none") { kotlinx.coroutines.yield(); runCatching { reasonFocus.requestFocus() }; focusReason = false }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Review", fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
        if (unmet > 0) {
            Text("⚠️ $unmet required chore${if (unmet == 1) "" else "s"} not yet done", color = CommissionColors.Pending)
        }
        // Approve and Reject are the same size side by side; Adjust Payment is the smaller secondary action.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = vm::approve, enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money),
                modifier = Modifier.weight(1f).height(52.dp).testTag("approve_button"),
            ) { Text(if (busy) "Working…" else "✓ Approve") }
            Button(
                onClick = { mode = if (mode == "reject") "none" else "reject"; tried = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (mode == "reject") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.error.copy(alpha = 0.55f),
                ),
                modifier = Modifier.weight(1f).height(52.dp).testTag("reject_button"),
            ) { Text("🚫 Reject") }
        }
        FilterChip(selected = mode == "adjust", onClick = { mode = if (mode == "adjust") "none" else "adjust"; tried = false }, label = { Text("💲 Adjust Payment") })

        if (mode != "none") {
            if (mode == "adjust") {
                UnitsStepper(units, rate) { units = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickPicks(submittedUnits).forEach { q -> OutlinedButton(onClick = { units = q }) { Text(unitsText(q)) } }
                }
            }
            OutlinedTextField(
                value = reason, onValueChange = { reason = it },
                label = { Text(if (mode == "adjust") "Reason (min 10 characters)" else "Why is it rejected? (min 10 characters)") },
                supportingText = { Text("${reason.trim().length}/10 min characters") },
                isError = tried && validateReason(reason) != null,
                modifier = Modifier.fillMaxWidth().focusRequester(reasonFocus).testTag("reason_field"),
            )
            Button(
                enabled = !busy,
                onClick = {
                    tried = true
                    if (validateReason(reason) == null) {
                        if (mode == "adjust") vm.adjust(units, reason) else vm.reject(reason)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("confirm_review"),
            ) { Text(if (mode == "adjust") "Send Adjustment" else "Send Rejection") }
        }
    }
}

@Composable
internal fun CommentBox(busy: Boolean, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    // Back closes the keyboard but leaves the field focused (cursor blinking, nothing to type with); drop focus when it hides.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeBottom = androidx.compose.foundation.layout.WindowInsets.ime
    LaunchedEffect(Unit) {
        var wasUp = false
        androidx.compose.runtime.snapshotFlow { imeBottom.getBottom(density) > 0 }.collect { up ->
            if (wasUp && !up) focus.clearFocus()
            wasUp = up
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            label = { Text("Add Comment") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() }),
        )
        OutlinedButton(
            enabled = !busy && text.isNotBlank(),
            onClick = { onSend(text); text = ""; focus.clearFocus() },
            modifier = Modifier.padding(bottom = 8.dp),
        ) { Text("Send comment") }
    }
}
