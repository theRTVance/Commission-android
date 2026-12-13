package com.rtvance.commission.ui.predefined

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.domain.PredefinedForm
import com.rtvance.commission.domain.canSavePredefined
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.predefinedAmount
import com.rtvance.commission.domain.predefinedFormFrom
import com.rtvance.commission.domain.predefinedGroups
import com.rtvance.commission.ui.common.ColorSwitch
import com.rtvance.commission.ui.theme.CommissionColors

private val Muted @Composable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)

/** PredefinedChoresManager.jsx (embedded): add, edit, hide and delete the quick-add chores. */
@Composable
fun PredefinedManager(vm: PredefinedManagerViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(onClick = { vm.edit(PredefinedEdit.New) }) { Text("➕ Add") }
        }
        s.error?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        if (s.editing == PredefinedEdit.New) {
            FormBox("New Predefined Chore") { ChoreForm(PredefinedForm(), s.saving, vm::save) { vm.edit(null) } }
        }
        OutlinedTextField(s.filter, vm::setFilter, placeholder = { Text("Filter by name or category…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (s.loading) CircularProgressIndicator()
        else predefinedGroups(s.items, s.filter).forEach { (cat, items) ->
            Text(cat.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Muted)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { c ->
                    if (s.editing == PredefinedEdit.Existing(c.id)) {
                        FormBox(null) { ChoreForm(predefinedFormFrom(c), s.saving, vm::save) { vm.edit(null) } }
                    } else {
                        ChoreRow(c, confirming = s.confirmingDelete == c.id, onEdit = { vm.edit(PredefinedEdit.Existing(c.id)) },
                            onAsk = { vm.askDelete(c.id) }, onCancel = { vm.askDelete(null) }, onDelete = { vm.delete(c.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun FormBox(title: String?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.background)
            .border(1.dp, Color(0xFF2A2A4A), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (title != null) Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        content()
    }
}

@Composable
private fun ChoreRow(c: PredefinedChore, confirming: Boolean, onEdit: () -> Unit, onAsk: () -> Unit, onCancel: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (c.isActive) 1f else 0.55f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, Color(0xFF2A2A4A), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EmojiOrIcon(c.emoji, 18.sp)
            Column {
                Text(c.taskName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(formatMoney(predefinedAmount(c)), fontSize = 12.sp, color = CommissionColors.Accent)
                    if (!c.isActive) Text("[hidden]", fontSize = 11.sp, color = Muted)
                }
            }
        }
        TextButton(onClick = onEdit) { Text("✏️") }
        if (confirming) {
            Button(onClick = onDelete, colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Overdue, contentColor = Color.White)) { Text("Sure?") }
            TextButton(onClick = onCancel) { Text("✕") }
        } else TextButton(onClick = onAsk) { Text("🗑️") }
    }
}

@Composable
private fun ChoreForm(initial: PredefinedForm, saving: Boolean, onSave: (PredefinedForm) -> Unit, onCancel: () -> Unit) {
    var f by remember { mutableStateOf(initial) }
    OutlinedTextField(f.taskName, { f = f.copy(taskName = it) }, label = { Text("Name") }, placeholder = { Text("e.g. Vacuum Stairs") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(f.emoji, { f = f.copy(emoji = it) }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.weight(1f))
        OutlinedTextField(f.roomCategory, { f = f.copy(roomCategory = it) }, label = { Text("Category") }, placeholder = { Text("e.g. Bedroom") }, singleLine = true, modifier = Modifier.weight(2f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(f.baseUnits, { f = f.copy(baseUnits = it) }, label = { Text("Units") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        OutlinedTextField(f.ratePerUnit, { f = f.copy(ratePerUnit = it) }, label = { Text("Rate/unit") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
    }
    OutlinedTextField(f.defaultNotes, { f = f.copy(defaultNotes = it) }, label = { Text("Notes") }, placeholder = { Text("Default instructions…") }, minLines = 2, modifier = Modifier.fillMaxWidth())
    SwitchRow("Child sets qty", f.advancedPay) { f = f.copy(advancedPay = it) }
    SwitchRow("Pay immediately", f.payImmediately) { f = f.copy(payImmediately = it) }
    SwitchRow("Active", f.isActive) { f = f.copy(isActive = it) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onSave(f) }, enabled = !saving && canSavePredefined(f)) { Text(if (saving) "⏳" else "💾 Save") }
        OutlinedButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
private fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        ColorSwitch(value, onChange)
    }
}
