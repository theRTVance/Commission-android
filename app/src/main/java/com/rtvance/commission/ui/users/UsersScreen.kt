package com.rtvance.commission.ui.users

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.ui.bank.Avatar
import com.rtvance.commission.ui.bank.parseColor
import com.rtvance.commission.ui.common.CenteredMessage
import com.rtvance.commission.ui.theme.CommissionColors

private val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(viewModel: UsersViewModel, isAdmin: Boolean) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // null = list; -1 = adding; otherwise editing that user id.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }

    editing?.let { id ->
        BackHandler { editing = null; viewModel.clearFormError() }
        val user = state.users.firstOrNull { it.id == id }
        UserFormScreen(
            existing = user, isAdmin = isAdmin, saving = state.saving, error = state.formError,
            onSave = { form -> viewModel.save(user?.id, form) { editing = null } },
            onCancel = { editing = null; viewModel.clearFormError() },
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Family Members", fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
            if (isAdmin) Button(onClick = { editing = -1 }) { Text("+ Add User") }
        }
        PullToRefreshBox(isRefreshing = state.loading, onRefresh = viewModel::refresh, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                when {
                    state.loading && state.users.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    state.error != null && state.users.isEmpty() -> CenteredMessage("Couldn't load users", state.error.orEmpty()) {
                        Button(onClick = viewModel::refresh) { Text("Retry") }
                    }
                    else -> LazyColumn(
                        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.users, key = { it.id }) { u -> UserCard(u, isAdmin) { editing = u.id } }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserCard(u: ManagedUser, isAdmin: Boolean, onEdit: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(u.name, u.avatarColor, 48)
            Column(Modifier.weight(1f)) {
                Text(u.name + if (!u.isActive) "  (Disabled)" else "", fontWeight = FontWeight.SemiBold)
                Text("${u.role.replaceFirstChar { it.uppercase() }} · ${u.activeChores ?: "0"} active chore(s)", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                u.email?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            }
            if (isAdmin) TextButton(onClick = onEdit) { Text("Edit") }
        }
    }
}

@Composable
private fun UserFormScreen(
    existing: ManagedUser?,
    isAdmin: Boolean,
    saving: Boolean,
    error: String?,
    onSave: (UserForm) -> Unit,
    onCancel: () -> Unit,
) {
    val isEdit = existing != null
    var form by remember { mutableStateOf(formFor(existing)) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("✕ Cancel") }
            Text(if (isEdit) "Edit User" else "Add User", fontSize = 18.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
            Button(onClick = { onSave(form) }, enabled = !saving && isAdmin) { Text(if (saving) "…" else "✓ Save") }
        }
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            error?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error) }

            Text("Avatar color", color = MaterialTheme.colorScheme.onBackground)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AVATAR_COLORS.forEach { c ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(parseColor(c))
                            .then(if (form.avatarColor == c) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                            .clickable { form = form.copy(avatarColor = c) },
                    )
                }
            }

            OutlinedTextField(form.name, { form = form.copy(name = it) }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                form.email, { form = form.copy(email = it) }, label = { Text("Email (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
            )

            Text("Role", color = MaterialTheme.colorScheme.onBackground)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("child" to "Child", "parent" to "Parent", "admin" to "Admin", "kiosk" to "Kiosk").forEach { (v, l) ->
                    FilterChip(selected = form.role == v, onClick = { form = form.copy(role = v) }, label = { Text(l) })
                }
            }

            if (form.role == "child") {
                Text("Preferred pay day (optional, overrides the family default)", color = MaterialTheme.colorScheme.onBackground)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DAYS.forEachIndexed { i, d ->
                        FilterChip(
                            selected = form.preferredPayday == i,
                            onClick = { form = form.copy(preferredPayday = if (form.preferredPayday == i) null else i) },
                            label = { Text(d) },
                        )
                    }
                }
            }

            OutlinedTextField(
                form.pin, { form = form.copy(pin = it.filter(Char::isDigit).take(6)) },
                label = { Text(if (isEdit) "New PIN (leave blank to keep)" else "PIN * (4 digits)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
            )
            if (form.pin.isNotEmpty() || !isEdit) {
                OutlinedTextField(
                    form.confirmPin, { form = form.copy(confirmPin = it.filter(Char::isDigit).take(6)) },
                    label = { Text("Confirm PIN") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
                )
            }
            if (isEdit) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    com.rtvance.commission.ui.common.ColorSwitch(form.isActive, { form = form.copy(isActive = it) })
                    Text("Account active", color = MaterialTheme.colorScheme.onBackground)
                }
            }
            Text("🔔 Notification Schedule", color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeBox("Sleep Start", form.sleepStart, Modifier.weight(1f)) { form = form.copy(sleepStart = it) }
                TimeBox("Sleep End", form.sleepEnd, Modifier.weight(1f)) { form = form.copy(sleepEnd = it) }
            }
            SchoolWindowsEditor(form) { form = it }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                com.rtvance.commission.ui.common.ColorSwitch(form.blockSchool, { form = form.copy(blockSchool = it) })
                Text("Block notifications during school hours", color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            }
            Box(Modifier.size(24.dp))
        }
    }
}

/** HH:mm field that opens a clock dialog (the PWA uses <input type="time">). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeBox(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val parts = value.split(":")
    OutlinedButton(onClick = { open = true }, modifier = modifier) { Text(label + ": " + value, maxLines = 2, fontSize = 13.sp) }
    if (open) {
        val st = androidx.compose.material3.rememberTimePickerState(parts.getOrNull(0)?.toIntOrNull() ?: 0, parts.getOrNull(1)?.toIntOrNull() ?: 0, true)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = { androidx.compose.material3.TimePicker(st) },
            confirmButton = { TextButton(onClick = { onChange("%02d:%02d".format(st.hour, st.minute)); open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

private val DAY_LABELS = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")

/** PWA UsersTab "School windows": weekday chips + start/end per window, no-school dates, optional school-year end. */
@Composable
private fun SchoolWindowsEditor(form: UserForm, onChange: (UserForm) -> Unit) {
    Text("School windows", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
    form.schoolWindows.forEachIndexed { i, w ->
        androidx.compose.material3.Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAY_LABELS.forEachIndexed { d, label ->
                        FilterChip(
                            selected = d in w.days,
                            onClick = { onChange(form.withWindow(i, w.copy(days = if (d in w.days) w.days - d else w.days + d))) },
                            label = { Text(label) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TimeBox("Start", w.start, Modifier.weight(1f)) { onChange(form.withWindow(i, w.copy(start = it))) }
                    TimeBox("End", w.end, Modifier.weight(1f)) { onChange(form.withWindow(i, w.copy(end = it))) }
                    TextButton(onClick = { onChange(form.copy(schoolWindows = form.schoolWindows.filterIndexed { x, _ -> x != i })) }) { Text("✕") }
                }
            }
        }
    }
    OutlinedButton(onClick = { onChange(form.copy(schoolWindows = form.schoolWindows + SchoolWindow())) }) { Text("+ Add window") }

    Text("No-school days (notifications stay on)", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
    var pickingDay by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { pickingDay = true }) { Text("+ Add a date") }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        form.schoolExceptions.forEach { d ->
            OutlinedButton(onClick = { onChange(form.copy(schoolExceptions = form.schoolExceptions - d)) }) { Text("$d ✕", fontSize = 12.sp) }
        }
    }
    if (pickingDay) DatePickDialog(onDismiss = { pickingDay = false }) { date ->
        pickingDay = false
        if (date !in form.schoolExceptions) onChange(form.copy(schoolExceptions = (form.schoolExceptions + date).sorted()))
    }

    Text("Last day of school year (optional)", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
    var pickingEnd by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { pickingEnd = true }) { Text(form.schoolYearEnd.ifBlank { "Pick a date" }) }
        if (form.schoolYearEnd.isNotBlank()) TextButton(onClick = { onChange(form.copy(schoolYearEnd = "")) }) { Text("Clear") }
    }
    if (pickingEnd) DatePickDialog(onDismiss = { pickingEnd = false }) { date -> pickingEnd = false; onChange(form.copy(schoolYearEnd = date)) }
}

private fun UserForm.withWindow(i: Int, w: SchoolWindow) = copy(schoolWindows = schoolWindows.mapIndexed { x, old -> if (x == i) w else old })

/** Date dialog returning yyyy-MM-dd (the PWA uses <input type="date">). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val st = androidx.compose.material3.rememberDatePickerState()
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = st.selectedDateMillis != null, onClick = {
                st.selectedDateMillis?.let { ms -> onPick(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()) }
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { androidx.compose.material3.DatePicker(st) }
}
