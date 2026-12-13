package com.rtvance.commission.ui.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.SEED_DEFAULTS
import com.rtvance.commission.domain.deviceExpiry
import com.rtvance.commission.ui.theme.CommissionColors
import java.io.File
import java.time.Instant
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

// ── Device manager (DeviceManager.jsx) ───────────────────────────────────────

private const val STEP_UP_NOTE =
    "This action needs passkey verification (device PIN / fingerprint). The app can't do that yet — approve or revoke it from the web app."

@Composable
fun DeviceManager() {
    val repo = container().admin
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var requests by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var devices by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf<Int?>(null) }
    var newKey by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<JsonObject?>(null) }
    var revoking by remember { mutableStateOf<JsonObject?>(null) }
    val tick = remember { mutableIntStateOf(0) }

    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { tick.intValue++; onPauseOrDispose { } } // reload when the screen comes back
    LaunchedEffect(tick.intValue) {
        loading = true
        (repo.deviceRequests() as? ApiResult.Ok)?.let { requests = it.value.objects() }
        (repo.devices(true) as? ApiResult.Ok)?.let { devices = it.value.objects() }
        loading = false
    }

    /** STEP_UP_REQUIRED / 401 means the server wants a fresh WebAuthn check, which this app can't perform. */
    fun <T> handle(r: ApiResult<T>, onOk: (T) -> Unit) {
        when {
            r is ApiResult.Ok -> onOk(r.value)
            r is ApiResult.Failure && (r.error.code == "STEP_UP_REQUIRED" || r.error.status == 401) -> note = STEP_UP_NOTE
            else -> note = r.errText()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelTitle("📨 Pending Device Requests")
                if (requests.isNotEmpty()) Pill("${requests.size}", CommissionColors.Accent)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                TextButton(onClick = { tick.intValue++ }) { Text("↻ Refresh", fontSize = 12.sp) }
            }
            if (!loading && requests.isEmpty()) Text("No pending requests.", fontSize = 13.sp, color = dim())
            requests.forEach { req ->
                val id = req.int("id") ?: return@forEach
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(req.str("nickname") ?: "(no name)", fontWeight = FontWeight.SemiBold)
                        Text(
                            (req.str("requested_by_name")?.let { "Requested by $it · " } ?: "") + fmt(parseInstant(req.str("created_at")), "MMM d"),
                            fontSize = 12.sp, color = dim(),
                        )
                    }
                    Button(enabled = working == null, onClick = {
                        working = id; note = null
                        scope.launch {
                            handle(repo.approveDevice(id, req.str("nickname") ?: "Device $id")) { r ->
                                newKey = r.str("key"); tick.intValue++
                            }
                            working = null
                        }
                    }) { Text(if (working == id) "⏳" else "✓ Approve") }
                    // Dismiss really clears the request on the server (POST /devices/requests/:id/dismiss).
                    OutlinedButton(enabled = working == null, onClick = {
                        working = id; note = null
                        scope.launch {
                            val r = repo.dismissDeviceRequest(id)
                            if (r is ApiResult.Ok) tick.intValue++ else note = r.errText()
                            working = null
                        }
                    }) { Text("Dismiss", color = MaterialTheme.colorScheme.error) }
                }
            }
        }

        newKey?.let { key ->
            Panel(border = BorderStroke(1.dp, CommissionColors.Money.copy(alpha = 0.4f))) {
                Text("✅ Device approved — key generated", fontWeight = FontWeight.Bold, color = CommissionColors.Money)
                Text("Share this key with the user. It will NOT be shown again.", fontSize = 13.sp, color = dim())
                Text(key, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.background(MaterialTheme.colorScheme.background, RoundedCornerShape(6.dp)).padding(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("device key", key))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }) { Text("📋 Copy Key") }
                    TextButton(onClick = { newKey = null }) { Text("Dismiss") }
                }
            }
        }

        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { PanelTitle("📱 Registered Devices") }
                TextButton(onClick = { tick.intValue++ }) { Text("↺ Refresh", fontSize = 13.sp) }
            }
            Msg(note, false)
            if (!loading && devices.isEmpty()) Text("No registered devices.", fontSize = 13.sp, color = dim())
            // A device with several users shows under each of them.
            val byUser = linkedMapOf<String, Pair<String, MutableList<JsonObject>>>()
            devices.forEach { d ->
                val users = d.arr("users").ifEmpty { listOf(kotlinx.serialization.json.buildJsonObject { put("id", kotlinx.serialization.json.JsonPrimitive("_none")); put("name", kotlinx.serialization.json.JsonPrimitive("(unassigned)")) }) }
                users.forEach { u -> byUser.getOrPut(u.str("id") ?: "_none") { (u.str("name") ?: "(unassigned)") to mutableListOf() }.second.add(d) }
            }
            byUser.values.forEach { (name, list) ->
                Text(name.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = dim(), modifier = Modifier.padding(top = 4.dp))
                list.forEach { d ->
                    val revoked = d.bool("revoked") == true
                    val badge = deviceExpiry(revoked, parseInstant(d.str("expires_at")), Instant.now())
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(d.str("nickname").orEmpty(), fontWeight = FontWeight.SemiBold)
                                Pill(badge.label, toneColor(badge.tone))
                            }
                            d.str("last_seen")?.let { Text("Last seen ${fmt(parseInstant(it), "MMM d, h:mm a")}", fontSize = 11.sp, color = dim()) }
                        }
                        TextButton(enabled = working == null && !revoked, onClick = { renaming = d }) { Text("✏️ Rename", fontSize = 12.sp) }
                        if (!revoked) OutlinedButton(enabled = working == null, onClick = { revoking = d }) {
                            Text(if (working == d.int("id")) "⏳" else "Revoke", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    renaming?.let { d ->
        var name by remember(d) { mutableStateOf(d.str("nickname").orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null }, title = { Text("New device name") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val id = d.int("id") ?: return@TextButton
                    renaming = null
                    if (name.trim() != d.str("nickname")) scope.launch {
                        handle(repo.renameDevice(id, name.trim())) { tick.intValue++ }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    revoking?.let { d ->
        AlertDialog(
            onDismissRequest = { revoking = null }, title = { Text("Revoke access?") },
            text = { Text("Revoke access for \"${d.str("nickname")}\"?\n\nThis immediately blocks the device.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = d.int("id") ?: return@TextButton
                    revoking = null; working = id; note = null
                    scope.launch { handle(repo.revokeDevice(id)) { tick.intValue++ }; working = null }
                }) { Text("Revoke", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { revoking = null }) { Text("Cancel") } },
        )
    }
}

// ── Test data tools (AdminTab.jsx DevTools) ──────────────────────────────────

private val SEED_LABELS = listOf(
    "Chores (5 each):" to listOf(
        "assigned" to "Assigned — waiting to be done", "submitted" to "Submitted — waiting for approval",
        "approved" to "Approved — pending payment (pays out with Simulate Payday)", "paid" to "Paid — completed + earnings transaction",
    ),
    "Banking (5 each: 3 pending, 2 approved):" to listOf("expenses" to "Expenses", "punishments" to "Punishments (with dispute window)"),
    "⏰ Aged archived data (for testing storage/purge):" to listOf(
        "aged91" to "91-day-old records — shows in \"beyond 90 days\" bucket", "aged181" to "181-day-old records — shows in \"beyond 180 days\" bucket",
    ),
)

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

@Composable
fun DevTools() {
    val c = container()
    val repo = c.admin
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showSeed by remember { mutableStateOf(false) }
    var family by remember { mutableStateOf<List<FamilyBalance>>(emptyList()) }
    var seedChild by remember { mutableStateOf<Int?>(null) }
    val seedOpts = remember { mutableStateMapOf<String, Boolean>().apply { putAll(SEED_DEFAULTS) } }
    val today = remember { java.time.LocalDate.now() }
    var stmtUser by remember { mutableStateOf<Int?>(null) }
    var stmtMonth by remember { mutableIntStateOf(today.monthValue) }
    var stmtYear by remember { mutableStateOf(today.year.toString()) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun loadFamily() = scope.launch { (c.bank.family() as? ApiResult.Ok)?.let { family = it.value } }
    LaunchedEffect(Unit) { loadFamily() }

    fun run(block: suspend () -> Unit) {
        working = true; result = null
        scope.launch { block(); working = false }
    }

    fun export(format: String) = run {
        when (val r = repo.export(format)) {
            is ApiResult.Ok -> {
                val f = File(File(context.cacheDir, "exports").apply { mkdirs() }, "commission-export.$format").apply { writeBytes(r.value) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                val send = Intent(Intent.ACTION_SEND).setType(if (format == "csv") "text/csv" else "application/json")
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, "Export $format").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else -> result = false to (r.errText() ?: "Export failed")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = { open = !open; result = null }, Modifier.fillMaxWidth()) {
            Text("${if (open) "▾" else "▸"} 🔧 Test Data Tools", color = dim(), modifier = Modifier.fillMaxWidth(), fontSize = 15.sp)
        }
        if (open) Panel(border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))) {
            Text("⚠️ Test Data Utilities", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(modifier = Modifier.weight(1f), enabled = !working, onClick = {
                    run {
                        when (val r = repo.simulatePayday()) {
                            is ApiResult.Ok -> {
                                val paid = r.value.int("paid") ?: 0; val closed = r.value.int("closed") ?: 0
                                result = true to "💰 Paid $paid chore${if (paid != 1) "s" else ""}, closed $closed unpaid" + if (paid == 0 && closed == 0) " — no approved chores found" else ""
                                loadFamily()
                            }
                            else -> result = false to (r.errText() ?: "failed")
                        }
                    }
                }) { Text(if (working && result == null) "⏳ Paying…" else "💰 Simulate Payday", fontSize = 13.sp) }
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !working, onClick = {
                    run {
                        when (val r = repo.runArchive()) {
                            is ApiResult.Ok -> { val n = r.value.int("archived") ?: 0; result = true to "⏰ Archive job ran — $n transaction${if (n != 1) "s" else ""} archived" }
                            else -> result = false to (r.errText() ?: "failed")
                        }
                    }
                }) { Text("⏰ Run Archive Job", fontSize = 13.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !working, onClick = { export("json") }) { Text("📥 Export JSON", fontSize = 13.sp) }
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !working, onClick = { export("csv") }) { Text("📥 Export CSV", fontSize = 13.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !working, onClick = { showSeed = !showSeed; result = null }) { Text(if (showSeed) "✕ Cancel" else "➕ Add TEST Data", fontSize = 13.sp) }
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !working, onClick = { confirmDelete = true }) {
                    Text(if (working && result == null) "⏳ Deleting…" else "🗑️ Delete TEST Data", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }

            // Statement generator
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("📄 Generate Statement PDF", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Picker(family.firstOrNull { it.id == (stmtUser ?: family.firstOrNull()?.id) }?.name ?: "User", family.map { it.id to it.name }) { stmtUser = it }
                    Picker(MONTHS[stmtMonth - 1], MONTHS.mapIndexed { i, m -> (i + 1) to m }) { stmtMonth = it }
                    OutlinedTextField(stmtYear, { stmtYear = it.filter(Char::isDigit).take(4) }, singleLine = true, modifier = Modifier.padding(0.dp).fillMaxWidth(0.3f))
                    OutlinedButton(enabled = !working, onClick = {
                        val uid = stmtUser ?: family.firstOrNull()?.id
                        val year = stmtYear.toIntOrNull()
                        if (uid == null || year == null) { result = false to "Select a user first (still loading?)"; return@OutlinedButton }
                        run {
                            when (val r = repo.generateStatement(uid, year, stmtMonth)) {
                                is ApiResult.Ok -> result = true to "✅ Statement generated — open it from that person's Bank → Statements."
                                else -> result = false to (r.errText() ?: "failed")
                            }
                        }
                    }) { Text("📄 Generate", fontSize = 13.sp) }
                }
            }

            if (showSeed) Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Select what to create:", fontWeight = FontWeight.SemiBold)
                if (family.size > 1) {
                    Text("For child:", fontSize = 13.sp, color = dim())
                    Picker(family.firstOrNull { it.id == seedChild }?.name ?: "First child (default)", listOf(0 to "First child (default)") + family.map { it.id to it.name }) { seedChild = it.takeIf { id -> id != 0 } }
                }
                SEED_LABELS.forEach { (heading, items) ->
                    Text(heading, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (heading.startsWith("⏰")) CommissionColors.Pending else dim(), modifier = Modifier.padding(top = 6.dp))
                    items.forEach { (key, label) ->
                        Row(Modifier.fillMaxWidth().clickable { seedOpts[key] = seedOpts[key] != true }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = seedOpts[key] == true, onCheckedChange = { seedOpts[key] = it })
                            Text(label, fontSize = 14.sp)
                        }
                    }
                }
                Button(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !working && seedOpts.values.any { it }, onClick = {
                    run {
                        when (val r = repo.seedTestData(seedOpts.toMap(), seedChild)) {
                            is ApiResult.Ok -> {
                                val counts = r.value.obj("counts")
                                val parts = listOf("assigned", "submitted", "approved", "paid", "expenses", "punishments", "aged91", "aged181").mapNotNull { k ->
                                    counts?.int(k)?.takeIf { it > 0 }?.let { "$it ${k.replace("aged91", "aged-91d").replace("aged181", "aged-181d")}" }
                                }
                                result = true to "✅ Seeded for ${r.value.str("child") ?: "child"} — ${parts.joinToString(" ")}"
                                showSeed = false; loadFamily()
                            }
                            else -> result = false to (r.errText() ?: "failed")
                        }
                    }
                }) { Text(if (working) "⏳ Seeding…" else "➕ Create Selected") }
            }

            result?.let { (ok, t) -> Msg(t, ok) }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, title = { Text("Delete TEST data?") },
        text = { Text("Delete ALL records prefixed \"TEST:\" from chores and banking?\n\nThis cannot be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                run {
                    when (val r = repo.deleteTestData()) {
                        is ApiResult.Ok -> {
                            val del = r.value.obj("deleted")
                            val recalced = (r.value["balancesRecalculated"] as? kotlinx.serialization.json.JsonArray)?.map { it.toString().trim('"') }.orEmpty()
                            result = true to "✅ Deleted — chores: ${del?.int("chores") ?: 0}, transactions: ${del?.int("transactions") ?: 0}" +
                                if (recalced.isNotEmpty()) " · recalculated: ${recalced.joinToString(", ")}" else ""
                            loadFamily()
                        }
                        else -> result = false to (r.errText() ?: "failed")
                    }
                }
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

/** A compact dropdown standing in for the PWA's <select>. */
@Composable
private fun Picker(label: String, options: List<Pair<Int, String>>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { open = true }) { Text("$label ▾", fontSize = 13.sp) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onPick(id) }) }
        }
    }
}
