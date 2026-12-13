package com.rtvance.commission.ui.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private val dateLabel = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")

/**
 * SchedulePicker.jsx: quick picks, date, clock, optional "forfeit payment if deadline missed",
 * and an [extra] slot (the Reschedule screen puts its reminders there).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SchedulePicker(
    initial: Instant?,
    showDeadline: Boolean,
    onSelect: (Instant?, Boolean) -> Unit,
    onClose: () -> Unit,
    extra: @Composable (Instant) -> Unit = {},
) {
    val zone = remember { ZoneId.systemDefault() }
    val start = remember { initial?.atZone(zone)?.toLocalDateTime() ?: LocalDateTime.of(LocalDate.now(zone), LocalTime.of(17, 0)) }
    var date by remember { mutableStateOf(start.toLocalDate()) }
    val clock = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute, is24Hour = false)
    var deadline by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    val today = LocalDate.now(zone)
    fun current(): Instant = LocalDateTime.of(date, LocalTime.of(clock.hour, clock.minute)).atZone(zone).toInstant()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClose) { Text("← Back") }
                    Text("📅 Schedule", fontSize = 18.sp, modifier = Modifier.weight(1f))
                    if (initial != null) TextButton(onClick = { onSelect(null, false); onClose() }) { Text("Clear") }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                                        fun preset(d: LocalDate, h: Int) { date = d; clock.hour = h; clock.minute = 0 }
                    var quickOpen by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { quickOpen = true }) { Text("⚡ Quick pick ▾", maxLines = 1, softWrap = false) }
                        DropdownMenu(expanded = quickOpen, onDismissRequest = { quickOpen = false }) {
                            DropdownMenuItem(text = { Text("Today 5 PM") }, onClick = { preset(today, 17); quickOpen = false })
                            DropdownMenuItem(text = { Text("Tomorrow 9 AM") }, onClick = { preset(today.plusDays(1), 9); quickOpen = false })
                            DropdownMenuItem(text = { Text("End of Week") }, onClick = {
                                val fri = today.with(TemporalAdjusters.next(DayOfWeek.FRIDAY)).let { if (today.dayOfWeek == DayOfWeek.FRIDAY) today.plusDays(7) else it }
                                preset(fri, 17); quickOpen = false
                            })
                        }
                    }
                    Text("DATE", fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .65f))
                    OutlinedButton(onClick = { pickingDate = true }, Modifier.fillMaxWidth()) { Text(date.format(dateLabel)) }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { TimePicker(clock) }
                    if (showDeadline) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Forfeit payment if deadline missed", Modifier.weight(1f))
                        com.rtvance.commission.ui.common.ColorSwitch(deadline, { deadline = it })
                    }
                    extra(current())
                }
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = onClose) { Text("Cancel") }
                    Button(onClick = { onSelect(current(), deadline); onClose() }, Modifier.weight(1f)) { Text("Set Schedule") }
                }
            }
        }
    }

    if (pickingDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate() }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}
