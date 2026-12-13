package com.rtvance.commission.ui.admin

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.net.AdminLog
import com.rtvance.commission.data.net.LogType
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.Tone
import com.rtvance.commission.domain.fmtUptime
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** AdminTab.jsx — only reachable for an admin with Developer Mode on. */
@Composable
fun AdminScreen(versionName: String) {
    val c = container()
    val entries by c.log.entries.collectAsStateWithLifecycle()
    var showLog by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("🛠️ Admin Panel", fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
        VersionUptime(versionName)
        HealthChecker(c.log)
        TtsModelCard()
        DeviceManager()
        TimeOverride()
        JobTriggers()
        DevTools()
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelTitle("📋 Verbose Log")
                Pill("${entries.size}", CommissionColors.Accent)
                Row(Modifier.weight(1f)) {}
                OutlinedButton(onClick = { showLog = !showLog }) { Text(if (showLog) "⬆️ Collapse" else "⬇️ Expand", fontSize = 12.sp) }
            }
            if (showLog) LogViewer(entries, onClear = c.log::clear) else Text(
                if (entries.isEmpty()) "No log entries yet — interact with the app to see them." else "${entries.size} entries captured — tap Expand to view.",
                fontSize = 13.sp, color = dim(),
            )
        }
    }
}

// ── Version / uptime ─────────────────────────────────────────────────────────

@Composable
private fun VersionUptime(versionName: String) {
    val repo = container().admin
    var uptime by remember { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    com.rtvance.commission.ui.common.WhileStarted(Unit) {
        while (true) {
            when (val r = repo.uptime()) {
                is ApiResult.Ok -> { uptime = r.value; err = null }
                else -> err = r.errText() ?: "failed"
            }
            delay(30_000)
        }
    }
    val secs = uptime?.long("uptime_seconds")
    val justRestarted = secs != null && secs < 300
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("VERSION", fontSize = 11.sp, color = dim())
                Text("v$versionName", fontWeight = FontWeight.Bold)
            }
            Column {
                Text("BACKEND UPTIME", fontSize = 11.sp, color = dim())
                Text(
                    (err?.let { "⚠️ $it" } ?: if (uptime != null) fmtUptime(secs) else "…") + if (justRestarted) " ⚠️" else "",
                    fontWeight = FontWeight.Bold,
                    color = if (justRestarted) MaterialTheme.colorScheme.error else CommissionColors.Money,
                )
            }
        }
        uptime?.let {
            Text("pid ${it.str("pid") ?: "?"} · started ${fmt(parseInstant(it.str("started_at")), "MMM d, h:mm a")}", fontSize = 12.sp, color = dim())
        }
    }
}

// ── Health ───────────────────────────────────────────────────────────────────

@Composable
private fun ServiceBadge(svc: kotlinx.serialization.json.JsonObject?, onRestart: (() -> Unit)? = null, restarting: Boolean = false) {
    if (svc == null) return
    val label = svc.str("label") ?: "?"
    val skipped = svc.bool("skipped") == true
    val ok = svc.bool("ok") == true
    val (color, text) = when {
        skipped -> dim() to "$label N/A"
        ok -> CommissionColors.Money to (label + (svc.long("latency_ms")?.let { " · ${it}ms" } ?: "") + (svc.str("device")?.let { " · $it" } ?: ""))
        else -> MaterialTheme.colorScheme.error to "$label: ${svc.str("error") ?: "down"}"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Pill(text, color)
        if (onRestart != null && !skipped) {
            TextButton(onClick = onRestart, enabled = !restarting, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                Text(if (restarting) "⏳" else "↺", fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun HealthChecker(log: AdminLog) {
    val repo = container().admin
    val scope = rememberCoroutineScope()
    var health by remember { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
    var checking by remember { mutableStateOf(false) }
    var fetchErr by remember { mutableStateOf<String?>(null) }
    var restartingTts by remember { mutableStateOf(false) }
    var restartingTurbo by remember { mutableStateOf(false) }
    var restartingBackend by remember { mutableStateOf(false) }
    var restartMsg by remember { mutableStateOf<String?>(null) }

    suspend fun runCheck() {
        checking = true
        when (val r = repo.health()) {
            is ApiResult.Ok -> {
                health = r.value; fetchErr = null
                val s = r.value.obj("services")
                if (r.value.bool("ok") == true) log.add(LogType.LOG, "[HealthCheck] All healthy")
                else log.add(
                    LogType.WARN,
                    "[HealthCheck] Degraded — " + s?.values?.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
                        ?.filter { it.bool("ok") != true && it.bool("skipped") != true }
                        ?.joinToString(" | ") { "${it.str("label")}: ${it.str("error") ?: "down"}" },
                )
            }
            else -> { fetchErr = r.errText(); log.add(LogType.ERROR, "[HealthCheck] Check failed: $fetchErr") }
        }
        checking = false
    }

    com.rtvance.commission.ui.common.WhileStarted(Unit) { while (true) { runCheck(); delay(2 * 60 * 1000L) } }

    fun restartChatterbox(service: String, name: String, setBusy: (Boolean) -> Unit) = scope.launch {
        setBusy(true); restartMsg = null
        val r = repo.restartService(service)
        if (r is ApiResult.Ok) {
            restartMsg = "$name restarting…"
            log.add(LogType.LOG, "[HealthCheck] $name restart triggered — re-checking in 5s")
            delay(5000); runCheck()
        } else {
            restartMsg = "Restart failed: ${r.errText()}"
            log.add(LogType.ERROR, "[HealthCheck] $name restart failed: ${r.errText()}")
        }
        setBusy(false)
    }

    fun restartBackend() = scope.launch {
        restartingBackend = true
        restartMsg = "Backend restarting in 2s…"
        log.add(LogType.WARN, "[HealthCheck] Backend self-restart triggered — polling for recovery")
        repo.restartBackend() // expected to die before replying
        delay(2500)
        val deadline = System.currentTimeMillis() + 30_000
        while (true) {
            if (System.currentTimeMillis() > deadline) {
                restartMsg = "Backend did not come back within 30s — check server logs"
                log.add(LogType.ERROR, "[HealthCheck] Backend recovery timeout")
                restartingBackend = false
                return@launch
            }
            // Any answer (even an error status) means the backend is up; only silence means it is still down.
            if (repo.health() !is ApiResult.Unreachable) break
            delay(3000)
        }
        restartMsg = null
        log.add(LogType.LOG, "[HealthCheck] Backend recovered — running health check")
        restartingBackend = false
        runCheck()
    }

    val svcs = health?.obj("services")
    Panel {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (svcs != null) {
                ServiceBadge(svcs.obj("api"))
                ServiceBadge(svcs.obj("db"))
                ServiceBadge(svcs.obj("tts"), { restartChatterbox("choreboard-chatterbox", "Chatterbox") { restartingTts = it } }, restartingTts)
                ServiceBadge(svcs.obj("tts_turbo"), { restartChatterbox("choreboard-chatterbox-turbo", "Chatterbox Turbo") { restartingTurbo = it } }, restartingTurbo)
            } else if (fetchErr != null) Pill("check failed: $fetchErr", MaterialTheme.colorScheme.error)
            else Text("checking…", fontSize = 12.sp, color = dim())
        }
        restartMsg?.let { Text(it, fontSize = 12.sp, color = CommissionColors.Pending) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            health?.str("ts")?.let { Text(if (checking) "checking…" else "checked ${fmt(parseInstant(it), "HH:mm:ss")}", fontSize = 11.sp, color = dim()) }
            Row(Modifier.weight(1f)) {}
            OutlinedButton(onClick = { scope.launch { runCheck() } }, enabled = !checking && !restartingBackend) { Text(if (checking) "⏳" else "↺ Check", fontSize = 12.sp) }
            OutlinedButton(onClick = { restartBackend() }, enabled = !checking && !restartingBackend) {
                Text(if (restartingBackend) "⏳ Restarting…" else "↺ Backend", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// ── TTS model + audition ─────────────────────────────────────────────────────

@Composable
private fun TtsModelCard() {
    val repo = container().admin
    val scope = rememberCoroutineScope()
    var model by remember { mutableStateOf<String?>(null) }
    var switching by remember { mutableStateOf(false) }
    var audition by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { model = (repo.ttsModel() as? ApiResult.Ok)?.value?.str("model") ?: "standard" }
    Panel {
        PanelTitle("🎙️ TTS Model")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("standard" to "Standard (3GB)", "turbo" to "Turbo (1.5GB)").forEach { (id, label) ->
                FilterChip(
                    selected = model == id, enabled = !switching && model != null, label = { Text((if (switching && model != id) "⏳ " else "") + label) },
                    onClick = {
                        if (id == model || switching) return@FilterChip
                        switching = true; err = null
                        scope.launch {
                            val r = repo.setTtsModel(id)
                            if (r is ApiResult.Ok) model = id else err = r.errText()
                            switching = false
                        }
                    },
                )
            }
            TextButton(onClick = { audition = !audition }) { Text((if (audition) "▾" else "▸") + " Audition", fontSize = 13.sp) }
        }
        Msg(err, false)
        if (audition) AuditionPlayer()
    }
}

@Composable
private fun AuditionPlayer() {
    val c = container()
    val repo = c.admin
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val generating = remember { mutableStateListOf<String>() }
    var genAll by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        loading = true
        when (val r = repo.ttsAudition()) { is ApiResult.Ok -> { data = r.value; error = null }; else -> error = r.errText() }
        loading = false
    }
    LaunchedEffect(Unit) { load() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { c.audio.stop() } }

    suspend fun generate(text: String) {
        generating.add(text)
        repo.generateTurbo(text)
        (repo.ttsAudition() as? ApiResult.Ok)?.let { data = it.value }
        generating.remove(text)
    }

    @Composable
    fun Play(url: String?, label: String) {
        OutlinedButton(
            enabled = url != null, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            onClick = {
                val u = url ?: return@OutlinedButton
                if (playing == u) { c.audio.stop(); playing = null; return@OutlinedButton }
                playing = u
                scope.launch { if (!c.audio.play(u) { playing = null }) playing = null }
            },
        ) { Text(if (playing == url && url != null) "⏹" else "▶ $label", fontSize = 12.sp) }
    }

    when {
        loading -> Text("Loading audition data…", fontSize = 13.sp, color = dim())
        error != null -> Text("Error: $error", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        data?.bool("available") != true -> Text("TTS not available.", fontSize = 13.sp, color = dim())
        else -> {
            val rows = data!!.arr("rows")
            val missing = rows.count { it.str("turbo_url") == null }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Active model: ${data!!.str("active_model") ?: "standard"} · ${rows.size} phrases" + if (missing > 0) " · $missing turbo missing" else "",
                        fontSize = 12.sp, color = dim(),
                    )
                    if (missing > 0) OutlinedButton(enabled = !genAll, onClick = {
                        genAll = true
                        scope.launch { rows.filter { it.str("turbo_url") == null }.forEach { generate(it.str("text").orEmpty()) }; genAll = false }
                    }) { Text(if (genAll) "⏳ Generating…" else "Generate All Turbo ($missing)", fontSize = 12.sp) }
                    OutlinedButton(onClick = { scope.launch { load() } }) { Text("↺ Refresh", fontSize = 12.sp) }
                }
                rows.forEach { row ->
                    val text = row.str("text").orEmpty()
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(6.dp)).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(if (text.length > 72) text.take(72) + "…" else text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Play(row.str("standard_url"), "Std")
                        val turbo = row.str("turbo_url")
                        if (turbo != null) Play(turbo, "Turbo") else OutlinedButton(
                            enabled = text !in generating && !genAll, onClick = { scope.launch { generate(text) } },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        ) { Text(if (text in generating) "⏳" else "+ Turbo", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

// ── Time override ────────────────────────────────────────────────────────────

@Composable
private fun TimeOverride() {
    val repo = container().admin
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
    var input by remember { mutableStateOf<LocalDateTime?>(null) }
    var saving by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var prevFake by remember { mutableStateOf<String?>("\u0000") } // sentinel: not loaded yet

    com.rtvance.commission.ui.common.WhileStarted(Unit) {
        while (true) {
            (repo.adminTime() as? ApiResult.Ok)?.let { r ->
                val t = r.value
                info = t
                val fake = t.str("fake")
                if (prevFake == "\u0000") {
                    parseInstant(fake)?.let { input = LocalDateTime.ofInstant(it, ZoneId.systemDefault()) }
                } else if (prevFake != null && fake == null) {
                    input = null
                    msg = true to "Server restarted — fake time was cleared"
                }
                prevFake = fake
            }
            delay(20_000)
        }
    }

    fun pick() {
        val base = input ?: LocalDateTime.now()
        DatePickerDialog(context, { _, y, m, d ->
            TimePickerDialog(context, { _, h, min -> input = LocalDateTime.of(y, m + 1, d, h, min) }, base.hour, base.minute, false).show()
        }, base.year, base.monthValue - 1, base.dayOfMonth).show()
    }

    fun apply(iso: String?, done: String) {
        saving = true; msg = null
        scope.launch {
            when (val r = repo.setTime(iso)) {
                is ApiResult.Ok -> {
                    info = r.value
                    prevFake = r.value.str("fake")
                    if (iso == null) input = null
                    msg = true to (if (iso == null) done else done + fmt(parseInstant(r.value.str("fake")), "M/d/yyyy, h:mm a"))
                }
                else -> msg = false to (r.errText() ?: "failed")
            }
            saving = false
        }
    }

    val fake = info?.str("fake")
    val isFaked = fake != null
    Panel {
        PanelTitle("⏰ Time Override")
        info?.let {
            val pat = "M/d/yyyy, h:mm:ss a"
            Text("Real: ${fmt(parseInstant(it.str("real")), pat)}", fontSize = 13.sp, color = dim(), fontFamily = FontFamily.Monospace)
            if (isFaked) Text("Fake: ${fmt(parseInstant(fake), pat)}", fontSize = 13.sp, color = CommissionColors.Pending, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            Text(
                "Effective: ${fmt(parseInstant(it.str("effective")), pat)}" + if (isFaked) " ⚠️ OVERRIDE ACTIVE" else " ✅ Real time",
                fontSize = 13.sp, color = if (isFaked) CommissionColors.Pending else CommissionColors.Money, fontFamily = FontFamily.Monospace,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = ::pick) {
                Text(input?.let { fmt(it.atZone(ZoneId.systemDefault()).toInstant(), "MMM d yyyy, h:mm a") } ?: "Pick date & time…")
            }
            Button(enabled = !saving && input != null, onClick = {
                apply(input!!.atZone(ZoneId.systemDefault()).toInstant().toString(), "Fake time set to ")
            }) { Text(if (saving) "⏳" else "⏰ Set") }
            OutlinedButton(enabled = !saving && isFaked, onClick = { apply(null, "Restored to real time") }) { Text("Reset to Real") }
        }
        msg?.let { (ok, t) -> Msg((if (ok) "✅ " else "❌ ") + t, ok) }
    }
}

// ── Cron triggers ────────────────────────────────────────────────────────────

private val JOBS = listOf(
    "overdue" to "⏰ Run Overdue Check", "payment" to "💰 Run Payment Job", "repeat" to "🔁 Run Repeat Spawner",
    "reminders" to "🔔 Run Reminders", "tts_precache" to "🎙️ Re-cache All Audio", "statement" to "📄 Run Statement Job", "archive" to "🗄️ Run Archive Job",
)

private data class JobResult(val ts: Instant, val ok: Boolean, val job: String, val text: String)

@Composable
private fun JobTriggers() {
    val repo = container().admin
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf<String?>(null) }
    val results = remember { mutableStateListOf<JobResult>() }
    Panel {
        PanelTitle("🚀 Manual Cron Triggers")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            JOBS.forEach { (id, label) ->
                OutlinedButton(enabled = working == null, onClick = {
                    working = id
                    scope.launch {
                        val r = repo.trigger(id)
                        val entry = when (r) {
                            is ApiResult.Ok -> JobResult(Instant.now(), true, id, r.value.str("result").orEmpty())
                            else -> JobResult(Instant.now(), false, id, r.errText() ?: "failed")
                        }
                        results.add(0, entry)
                        while (results.size > 20) results.removeAt(results.lastIndex)
                        working = null
                    }
                }) { Text(if (working == id) "⏳ ${label.substringAfter(' ')}" else label, fontSize = 13.sp) }
            }
        }
        results.forEach { r ->
            Text(
                "${fmt(r.ts, "h:mm:ss a")}  ${if (r.ok) "✅" else "❌"} ${r.job}: ${r.text}", fontSize = 12.sp,
                color = if (r.ok) CommissionColors.Money else MaterialTheme.colorScheme.error,
            )
        }
    }
}

// ── Log viewer ───────────────────────────────────────────────────────────────

@Composable
private fun LogViewer(entries: List<com.rtvance.commission.data.net.LogEntry>, onClear: () -> Unit) {
    var filters by remember { mutableStateOf(setOf(LogType.LOG, LogType.WARN, LogType.ERROR, LogType.API)) }
    var autoScroll by remember { mutableStateOf(true) }
    val visible = entries.filter { it.type in filters }
    val state = rememberLazyListState()
    LaunchedEffect(visible.size, autoScroll) { if (autoScroll && visible.isNotEmpty()) state.animateScrollToItem(visible.lastIndex) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            LogType.entries.forEach { t ->
                FilterChip(
                    selected = t in filters, label = { Text("${t.icon} ${t.name.lowercase()}", fontSize = 12.sp) },
                    onClick = { filters = if (t in filters) filters - t else filters + t },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = autoScroll, onCheckedChange = { autoScroll = it })
                Text("Auto-scroll", fontSize = 12.sp)
            }
            TextButton(onClick = onClear) { Text("Clear", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        }
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxWidth().height(360.dp).background(Color(0xFF0A0A12), RoundedCornerShape(8.dp)).padding(8.dp),
        ) {
            if (visible.isEmpty()) item { Text("No log entries yet — try tapping around or making an API call.", fontSize = 12.sp, color = Color.Gray) }
            items(visible, key = { it.id }) { e ->
                val color = when (e.type) {
                    LogType.WARN -> CommissionColors.Pending
                    LogType.ERROR -> MaterialTheme.colorScheme.error
                    LogType.API -> Color(0xFF38BDF8)
                    LogType.LOG -> Color.White
                }
                Text(
                    "${fmt(Instant.ofEpochMilli(e.ts), "HH:mm:ss")} ${e.type.icon} ${e.text}",
                    fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = color, modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }
}
