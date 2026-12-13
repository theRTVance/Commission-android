package com.rtvance.commission.ui.settings

import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.settings.FontStyle
import com.rtvance.commission.data.settings.Preferences
import com.rtvance.commission.domain.Tab
import com.rtvance.commission.domain.barTabsFor
import com.rtvance.commission.ui.theme.CommissionColors
import com.rtvance.commission.ui.theme.fontFamilyFor

@Composable
fun SettingsScreen(
    prefs: Preferences,
    role: String,
    userId: Int,
    versionName: String,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
) {
    val font by prefs.fontStyle.collectAsStateWithLifecycle()
    val defaultTab by prefs.defaultTab.collectAsStateWithLifecycle()
    val devMode by prefs.devMode.collectAsStateWithLifecycle()
    val grandpa by prefs.grandpaVoice.collectAsStateWithLifecycle()
    val alerts by prefs.bgAlerts.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var testNote by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val askPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        prefs.setBgAlerts(granted)
        com.rtvance.commission.media.Alerts.sync(ctx, granted)
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)) { Text("← Back") }
            Text("⚙️ Settings", fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsCard("Font Style", "OpenDyslexic is recommended for readers with dyslexia. Saved on this device.") {
                FontStyle.entries.forEach { f ->
                    Card(
                        onClick = { prefs.setFontStyle(f) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                        border = BorderStroke(if (f == font) 2.dp else 1.dp, if (f == font) CommissionColors.Accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = f == font, onClick = { prefs.setFontStyle(f) })
                            Column {
                                Text(f.label, fontSize = 16.sp, style = TextStyle(fontFamily = fontFamilyFor(f)))
                                Text(f.sample, fontSize = 13.sp, style = TextStyle(fontFamily = fontFamilyFor(f)), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                        }
                    }
                }
            }
            SettingsCard("🏠 Default Tab", "Which tab opens when you sign in.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    barTabsFor(role, devMode).forEach { t: Tab ->
                        FilterChip(selected = t == defaultTab, onClick = { prefs.setDefaultTab(t) }, label = { Text("${t.emoji} ${t.label}") })
                    }
                }
            }
            SettingsCard("🔔 Push Notifications", "Get a notification when a chore is assigned to you or waiting for approval, even when the app is closed.") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.rtvance.commission.ui.common.ColorSwitch(alerts) { on ->
                        if (on && !com.rtvance.commission.media.Alerts.canNotify(ctx)) askPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else { prefs.setBgAlerts(on); com.rtvance.commission.media.Alerts.sync(ctx, on) }
                    }
                    Text(if (alerts) "ON" else "OFF")
                }
                if (alerts) {
                    OutlinedButton(onClick = {
                        if (!com.rtvance.commission.media.Alerts.canNotify(ctx)) askPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else if (prefs.pushRegistered) scope.launch {
                            // Real push path: the server sends it through Firebase.
                            val c = (ctx.applicationContext as com.rtvance.commission.CommissionApp).container
                            val r = c.admin.testPush()
                            testNote = when {
                                r is com.rtvance.commission.data.repo.ApiResult.Ok -> "Test sent by the server. It should arrive in a moment."
                                r is com.rtvance.commission.data.repo.ApiResult.Failure && r.error.school -> "It's school time, so notifications are off right now. Try again after school."
                                else -> "The server could not send the test."
                            }
                        } else if (com.rtvance.commission.media.Alerts.inSchoolNow(prefs)) testNote = "It's school time, so notifications are off right now. Try again after school."
                        else com.rtvance.commission.media.Alerts.notify(ctx, listOf(com.rtvance.commission.domain.Alert(7001, "Commission test", "If you can read this, notifications work on this device.")))
                    }) { Text("Send Test Notification") }
                    testNote?.let { Text(it, fontSize = 12.sp) }
                }
                Text(if (alerts && prefs.pushRegistered) "✅ Active — the server pushes alerts to this device." else "Not instant yet: the app checks about every 15 minutes while the phone can reach the server (real push needs a server update). Android may delay it further in battery saver.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
            if (role != "child") {
                var onePhoto by remember { mutableStateOf(prefs.onePhoto) }
                SettingsCard("📷 One photo per chore (this device)", "Limits proof photos to one on this device. Use it on a tablet that runs low on memory.") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        com.rtvance.commission.ui.common.ColorSwitch(onePhoto) { on -> onePhoto = on; prefs.onePhoto = on }
                        Text(if (onePhoto) "ON" else "OFF")
                    }
                }
            }
            SettingsCard("🎙️ Voice", "Choose the voice used when reading chores aloud.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(true to "Grandpa Choragous\nCustom AI voice", false to "System Voice\nThis phone's voice").forEach { (isGrandpa, text) ->
                        FilterChip(
                            selected = grandpa == isGrandpa, onClick = { prefs.setGrandpaVoice(isGrandpa) },
                            label = { Text(text, fontSize = 13.sp) },
                        )
                    }
                }
            }
            if (role == "child") ChildPaydayCard(userId)
            if (role != "child") RunPaydayCard()
            if (role == "admin") GlobalPaydayCard()
            if (role == "admin") ChatterboxCard()
            DevicesCard(isAdmin = role == "admin")
            if (role != "child") AiDetectionCard()
            if (role != "child") PredefinedTasksCard()
            if (role == "admin") SettingsCard("🛠️ Developer Mode — Enables Admin Tab", "Shows the Admin tab with data export, time override, job triggers, and verbose logging.") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.rtvance.commission.ui.common.ColorSwitch(devMode) { prefs.setDevMode(it) }
                    Text(if (devMode) "ON" else "OFF")
                }
                if (devMode) Text("⚠️ Dev mode active — the Admin tab is in the bottom bar.", fontSize = 12.sp, color = CommissionColors.Pending)
            }
            if (role != "child") StorageCard()
            OutlinedButton(onClick = onSignOut, Modifier.fillMaxWidth()) { Text("🚪 Sign Out") }
            Text(
                "Commission v$versionName" + UptimeText(), fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SettingsCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 18.sp)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            content()
        }
    }
}

/** SettingsTab CollapsiblePredefinedChores: tap the header to show the add/edit/delete list. */
@Composable
private fun PredefinedTasksCard() {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                Text("📋 Predefined Tasks", fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text(if (open) "▲" else "▼")
            }
            if (open) {
                val container = com.rtvance.commission.ui.common.appContainer()
                val vm: com.rtvance.commission.ui.predefined.PredefinedManagerViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                    factory = androidx.lifecycle.viewmodel.viewModelFactory {
                        addInitializer(com.rtvance.commission.ui.predefined.PredefinedManagerViewModel::class) { com.rtvance.commission.ui.predefined.PredefinedManagerViewModel(container.predefined) }
                    },
                )
                com.rtvance.commission.ui.predefined.PredefinedManager(vm)
            }
        }
    }
}
