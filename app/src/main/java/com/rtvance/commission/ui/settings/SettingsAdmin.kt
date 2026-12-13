package com.rtvance.commission.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.data.repo.AdminRepository
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private val DAY_NAMES = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

@Composable
private fun admin(): AdminRepository = (LocalContext.current.applicationContext as CommissionApp).container.admin

@Composable
private fun dim() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)

private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull
private fun JsonObject.int(k: String) = this[k]?.jsonPrimitive?.intOrNull
private fun JsonObject.long(k: String) = this[k]?.jsonPrimitive?.longOrNull

private fun <T> ApiResult<T>.errorText(): String? = when (this) {
    is ApiResult.Ok -> null
    is ApiResult.Failure -> error.error
    ApiResult.Unreachable -> "Can't reach server"
}

@Composable
private fun AdminCard(title: String, subtitle: String? = null, borderless: Boolean = true, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            subtitle?.let { Text(it, fontSize = 13.sp, color = dim()) }
            content()
        }
    }
}

@Composable
private fun StatusLine(text: String?, ok: Boolean) {
    if (text != null) Text(text, fontSize = 13.sp, color = if (ok) CommissionColors.Money else MaterialTheme.colorScheme.error)
}

// ── Run Payday Now (parent/admin) ────────────────────────────────────────────

@Composable
fun RunPaydayCard() {
    val repo = admin()
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(true) }
    AdminCard("Run Payday Now", "Missed the automatic 5 PM payout? Run it manually to pay all approved chores due today.") {
        Button(enabled = !running, onClick = {
            running = true; msg = null
            scope.launch {
                when (val r = repo.runPayday()) {
                    is ApiResult.Ok -> { ok = true; msg = "✅ " + (r.value.str("result") ?: "Payday complete.") }
                    else -> { ok = false; msg = "⚠️ " + (r.errorText() ?: "Something went wrong.") }
                }
                running = false
            }
        }) { Text(if (running) "⏳ Running…" else "💰 Run Payday Now") }
        StatusLine(msg, ok)
    }
}

// ── Global pay day (admin) ───────────────────────────────────────────────────

@Composable
fun GlobalPaydayCard() {
    val repo = admin()
    val scope = rememberCoroutineScope()
    var day by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { (repo.defaultPayday() as? ApiResult.Ok)?.let { day = it.value.int("day") ?: 5 } }
    AdminCard("Weekly Pay Day (Global Default)", "Sets the default payday for all family members. Individual children can set their own.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DAY_NAMES.forEachIndexed { i, d ->
                FilterChip(selected = day == i, enabled = !saving && day != null, label = { Text(d.take(3)) }, onClick = {
                    saving = true; err = null
                    scope.launch {
                        when (val r = repo.setDefaultPayday(i)) {
                            is ApiResult.Ok -> day = r.value.int("day") ?: i
                            else -> err = r.errorText()
                        }
                        saving = false
                    }
                })
            }
        }
        day?.let { Text("Currently: ${DAY_NAMES[it]}", fontSize = 13.sp, color = dim()) }
        Text("🕔 Payouts run automatically at 5:00 PM on each user's payday", fontSize = 13.sp, color = CommissionColors.Accent, fontWeight = FontWeight.SemiBold)
        StatusLine(err?.let { "❌ $it" }, false)
    }
}

// ── My pay day (child, read-only) ────────────────────────────────────────────

/** Next date that falls on [dow] (0 = Sunday); today only counts while it's still before the 5 PM payout. */
fun nextPayoutDate(dow: Int, now: LocalDateTime = LocalDateTime.now()): LocalDate {
    val target = if (dow == 0) DayOfWeek.SUNDAY else DayOfWeek.of(dow)
    var d = now.toLocalDate()
    if (d.dayOfWeek == target && now.hour < 17) return d
    do { d = d.plusDays(1) } while (d.dayOfWeek != target)
    return d
}

@Composable
fun ChildPaydayCard(userId: Int) {
    val repo = admin()
    var dow by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(userId) { dow = (repo.userDetail(userId) as? ApiResult.Ok)?.value?.int("preferred_payday") ?: 5 }
    AdminCard("💰 My Pay Day") {
        val d = dow
        if (d == null) Text("Loading…", color = dim()) else {
            Text("${DAY_NAMES[d]}s at 5:00 PM", fontWeight = FontWeight.SemiBold, color = CommissionColors.Accent)
            Text("Next payday: " + nextPayoutDate(d).format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())), fontSize = 13.sp, color = dim())
            Text("Ask a parent to change your payday in the Users tab.", fontSize = 12.sp, color = dim())
        }
    }
}

// ── Chatterbox TTS (admin) ───────────────────────────────────────────────────

@Composable
fun ChatterboxCard() {
    val repo = admin()
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { installed = (repo.chatterbox() as? ApiResult.Ok)?.value?.get("installed")?.jsonPrimitive?.booleanOrNull }
    val on = installed ?: return
    AdminCard("Chatterbox TTS", "When off, falls back to device TTS") {
        Button(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                (repo.setChatterbox(!on) as? ApiResult.Ok)?.let { installed = it.value["installed"]?.jsonPrimitive?.booleanOrNull ?: !on }
                busy = false
            }
        }, colors = if (on) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()) { Text(if (busy) "…" else if (on) "ON" else "OFF") }
    }
}

// ── Devices ──────────────────────────────────────────────────────────────────

@Composable
fun DevicesCard(isAdmin: Boolean) {
    val repo = admin()
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<JsonArray?>(null) }
    val tick = remember { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf<JsonObject?>(null) }
    var revoking by remember { mutableStateOf<JsonObject?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { tick.intValue++; onPauseOrDispose { } } // reload when the screen comes back
    LaunchedEffect(tick.intValue) { (repo.devices(isAdmin) as? ApiResult.Ok)?.let { devices = it.value } }
    val list = devices?.map { it.jsonObject }.orEmpty()
    if (list.isEmpty()) return

    fun daysLeft(d: JsonObject): Long? =
        d.str("expires_at")?.let { runCatching { Instant.parse(it) }.getOrNull() }?.let { (it.toEpochMilli() - System.currentTimeMillis()) / 86_400_000 + 1 }

    AdminCard(if (isAdmin) "📱 Registered Devices" else "📱 My Registered Devices") {
        // Admins see every device grouped under the people who use it.
        val groups: List<Pair<String?, List<JsonObject>>> = if (isAdmin) {
            val m = LinkedHashMap<String, MutableList<JsonObject>>()
            list.forEach { d ->
                val users = (d["users"] as? JsonArray)?.map { it.jsonObject.str("name").orEmpty() }.orEmpty().ifEmpty { listOf("(unassigned)") }
                users.forEach { m.getOrPut(it) { mutableListOf() }.add(d) }
            }
            m.map { it.key to it.value }
        } else listOf(null to list)
        groups.forEach { (who, ds) ->
            who?.let { Text(it.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = dim()) }
            ds.forEach { d ->
                val revoked = d["revoked"]?.jsonPrimitive?.booleanOrNull == true
                val days = daysLeft(d)
                val expiring = !revoked && days != null && days <= 7
                val tint = if (revoked) MaterialTheme.colorScheme.error else if (expiring) CommissionColors.Pending else CommissionColors.Money
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(d.str("nickname").orEmpty(), fontWeight = FontWeight.SemiBold)
                        Text(
                            if (revoked) "🚫 Revoked" else if (days != null && days < 0) "⚠️ Expired" else "${days ?: "?"}d remaining",
                            fontSize = 12.sp, color = tint, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (isAdmin && !revoked) {
                        TextButton(onClick = { renaming = d }) { Text("✏️ Rename", fontSize = 12.sp, maxLines = 1) }
                        TextButton(onClick = { revoking = d }) { Text("Revoke", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, maxLines = 1) }
                    }
                }
            }
        }
        StatusLine(err?.let { "❌ $it" }, false)
        TextButton(onClick = { tick.intValue++ }) { Text("↻ Refresh", fontSize = 12.sp) }
    }

    renaming?.let { d ->
        var name by remember(d) { mutableStateOf(d.str("nickname").orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("New device name") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val id = d.int("id") ?: return@TextButton
                    renaming = null
                    scope.launch { err = repo.renameDevice(id, name.trim()).errorText(); tick.intValue++ }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    revoking?.let { d ->
        AlertDialog(
            onDismissRequest = { revoking = null },
            title = { Text("Revoke \"${d.str("nickname").orEmpty()}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    val id = d.int("id") ?: return@TextButton
                    revoking = null
                    scope.launch { err = repo.revokeDevice(id).errorText(); tick.intValue++ }
                }) { Text("Revoke", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { revoking = null }) { Text("Cancel") } },
        )
    }
}

// ── AI chore detection (parent/admin) ────────────────────────────────────────

@Composable
fun AiDetectionCard() {
    val repo = admin()
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JsonObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { data = (repo.detectStatus() as? ApiResult.Ok)?.value }
    val d = data ?: return
    val tier = d.str("tier")
    val usage = d.int("usage") ?: 0
    val warn = d["balanceWarning"]?.jsonPrimitive?.booleanOrNull == true
    AdminCard("🤖 AI Chore Detection", "Controls the Claude model used for bulk image detection. Higher tiers are more accurate but cost more.") {
        if (d["configured"]?.jsonPrimitive?.booleanOrNull == false) {
            Text("⚠️ ANTHROPIC_API_KEY not set in backend/.env — detection is disabled.", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("low", "Low", "Haiku ~\$0.002/photo"), Triple("mid", "Mid", "Sonnet ~\$0.02/photo"), Triple("god", "God", "Opus ~\$0.10/photo")).forEach { (id, label, sub) ->
                val sel = tier == id
                OutlinedButton(
                    enabled = !busy, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp),
                    colors = if (sel) ButtonDefaults.outlinedButtonColors(containerColor = CommissionColors.Accent.copy(alpha = .25f)) else ButtonDefaults.outlinedButtonColors(),
                    onClick = {
                        busy = true
                        scope.launch {
                            if (repo.setDetectTier(id) is ApiResult.Ok) data = JsonObject(d + ("tier" to kotlinx.serialization.json.JsonPrimitive(id)))
                            busy = false
                        }
                    },
                ) { Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { Text(label, fontWeight = FontWeight.Bold); Text(sub, fontSize = 10.sp, maxLines = 2) } }
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$usage image${if (usage != 1) "s" else ""} processed", fontWeight = FontWeight.SemiBold)
                Text(if (warn) "⚠️ Check your API balance (Anthropic Console)" else "Warning at 400 images", fontSize = 12.sp, color = if (warn) MaterialTheme.colorScheme.error else dim())
            }
            TextButton(enabled = !busy && usage > 0, onClick = { confirmReset = true }) { Text("↺ Reset") }
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset usage counter?") },
        text = { Text("Reset the usage counter to 0? This does not affect your actual API balance.") },
        confirmButton = {
            TextButton(onClick = {
                confirmReset = false; busy = true
                scope.launch {
                    if (repo.resetDetectUsage() is ApiResult.Ok) data = JsonObject(d + mapOf("usage" to kotlinx.serialization.json.JsonPrimitive(0), "balanceWarning" to kotlinx.serialization.json.JsonPrimitive(false)))
                    busy = false
                }
            }) { Text("Reset") }
        },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
}

// ── Storage usage / purge (parent/admin) ─────────────────────────────────────

private fun fmtBytes(b: Long): String {
    if (b <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var v = b.toDouble(); var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return (if (v % 1.0 == 0.0) v.toLong().toString() else "%.1f".format(v)) + " " + units[i]
}

@Composable
fun StorageCard() {
    val repo = admin()
    val scope = rememberCoroutineScope()
    var stats by remember { mutableStateOf<JsonObject?>(null) }
    val tick = remember { mutableIntStateOf(0) }
    var working by remember { mutableStateOf<Int?>(null) }
    var confirm by remember { mutableStateOf<Int?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(true) }
    LaunchedEffect(tick.intValue) { stats = (repo.storageStats() as? ApiResult.Ok)?.value }
    fun bytes(k: String) = stats?.get(k)?.jsonObject?.long("bytes") ?: 0L
    fun count(group: String, k: String) = stats?.get(group)?.jsonObject?.int(k) ?: 0
    AdminCard("🗄️ Storage Usage", "PDF statements are always kept. Purging removes archived transaction records and chore photos beyond the selected age.") {
        if (stats != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Chore Images" to bytes("uploads"), "Archives" to bytes("archives"), "Statements" to bytes("statements")).forEach { (l, b) ->
                    Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Text(l, fontSize = 11.sp, color = dim(), maxLines = 1); Text(fmtBytes(b), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
            Text("Total on disk: ${fmtBytes(bytes("total"))}", fontSize = 13.sp, color = dim())
            listOf(90 to ("beyond90"), 180 to ("beyond180")).forEach { (days, key) ->
                val tx = count("archivedTx", key); val img = count("choreImages", key)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Older than $days days", fontWeight = FontWeight.SemiBold)
                        Text("$tx archived transaction${if (tx != 1) "s" else ""} · $img chore image${if (img != 1) "s" else ""}", fontSize = 12.sp, color = dim())
                    }
                    OutlinedButton(enabled = working == null && tx + img > 0, onClick = { confirm = days }) {
                        Text(if (working == days) "⏳ Purging…" else "🗑️ Purge ${days}d", color = if (tx + img == 0) Color.Gray else MaterialTheme.colorScheme.error, maxLines = 1)
                    }
                }
            }
        } else Text("Loading…", color = dim())
        StatusLine(result, ok)
    }
    confirm?.let { days ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Purge data older than $days days?") },
            text = { Text("Permanently delete archived transaction records and chore images older than $days days?\n\nPDF statements are kept. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null; working = days; result = null
                    scope.launch {
                        when (val r = repo.purge(days)) {
                            is ApiResult.Ok -> {
                                ok = true
                                result = "✅ Purged ${days}d+ data — ${r.value.int("txPurged") ?: 0} transactions, ${r.value.int("imagesPurged") ?: 0} image records, ${r.value.int("filesPurged") ?: 0} files removed"
                                tick.intValue++
                            }
                            else -> { ok = false; result = "❌ " + (r.errorText() ?: "Failed") }
                        }
                        working = null
                    }
                }) { Text("Purge", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

// ── Uptime footer ────────────────────────────────────────────────────────────

private fun fmtUptime(s: Long): String = when {
    s < 60 -> "${s}s"
    s / 60 < 60 -> "${s / 60}m"
    s / 3600 < 24 -> "${s / 3600}h ${(s / 60) % 60}m"
    else -> "${s / 86400}d ${(s / 3600) % 24}h"
}

@Composable
fun UptimeText(): String {
    val repo = admin()
    var up by remember { mutableStateOf<Long?>(null) }
    com.rtvance.commission.ui.common.WhileStarted(Unit) {
        while (true) {
            (repo.uptime() as? ApiResult.Ok)?.let { up = it.value.long("uptime_seconds") }
            kotlinx.coroutines.delay(30_000)
        }
    }
    val s = up ?: return ""
    return " · server up ${fmtUptime(s)}" + if (s < 300) " ⚠️" else ""
}
