package com.rtvance.commission.ui.bank

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.domain.MIN_PUNISHMENT_EXPLANATION
import com.rtvance.commission.media.ImageDownscaler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rtvance.commission.domain.ChildExpense
import com.rtvance.commission.domain.ExpenseLine
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.ui.theme.CommissionColors
import java.io.File
import kotlinx.coroutines.launch

/** Camera + gallery buttons that hold at most one photo (a receipt, or punishment evidence). */
@Composable
private fun SinglePhotoPicker(label: String, photo: PhotoFile?, onPhoto: (PhotoFile?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingShot by rememberSaveable { mutableStateOf<String?>(null) }
    fun ingest(uri: Uri) {
        scope.launch { ImageDownscaler.load(context, uri, "bank-${System.currentTimeMillis()}.jpg")?.let(onPhoto) }
    }
    val camera = com.rtvance.commission.ui.common.rememberCameraLauncher { ok ->
        pendingShot?.let { if (ok) ingest(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(it))) }
        pendingShot = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::ingest) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                val f = File(dir, "shot-${System.currentTimeMillis()}.jpg")
                pendingShot = f.absolutePath
                camera(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f))
            }) { Text("📷 Photo", maxLines = 1) }
            OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text("🖼️ Gallery", maxLines = 1)
            }
        }
        photo?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncImage(it.bytes, "attached photo", Modifier.size(80.dp))
                TextButton(onClick = { onPhoto(null) }) { Text("Remove") }
            }
        }
    }
}

private val moneyKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

/** Fixed-height shell shared by the three bank forms (ModalOverlay + modal-header/body/footer in the PWA). */
@Composable
private fun FormScreen(
    title: String, confirmLabel: String, busy: Boolean, danger: Boolean = false,
    onConfirm: () -> Unit, onCancel: () -> Unit, body: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onCancel, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)) { Text("← Back") }
                    Text(title, fontSize = 18.sp, modifier = Modifier.weight(1f))
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) { body() }
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                    Button(
                        onClick = onConfirm, enabled = !busy, modifier = Modifier.weight(1f),
                        colors = if (danger) ButtonDefaults.buttonColors(containerColor = CommissionColors.Overdue, contentColor = Color.White) else ButtonDefaults.buttonColors(),
                    ) { Text(if (busy) "…" else confirmLabel) }
                }
            }
        }
    }
}

private val isoDate = java.time.format.DateTimeFormatter.ISO_LOCAL_DATE

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, value: java.time.LocalDate, onChange: (java.time.LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth()) { Text("$label: ${value.format(isoDate)}") }
    if (open) {
        val utc = java.time.ZoneId.of("UTC")
        val st = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = value.atStartOfDay(utc).toInstant().toEpochMilli())
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { onChange(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { androidx.compose.material3.DatePicker(st) }
    }
}

private class LineItem(var description: String = "", var qty: String = "1", var price: String = "")

/**
 * ExpenseForm.jsx / ParentExpenseForm.jsx. [forUserId] != null means a parent is charging that child
 * (deducted immediately, simple mode only); null is a child's own request (pending until a parent approves),
 * which can be a Simple amount or an itemised Invoice.
 */
@Composable
fun ExpenseDialog(vm: BankActionsViewModel, forUserId: Int?, forUserName: String?, onDismiss: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val parent = forUserId != null
    var invoice by rememberSaveable { mutableStateOf(false) }
    var merchant by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var date by remember { mutableStateOf(java.time.LocalDate.now()) }
    var receipt by remember { mutableStateOf<PhotoFile?>(null) }
    val items = remember { mutableStateListOf(LineItem()) }
    var lowBalance by remember { mutableStateOf(false) }
    val context = LocalContext.current
    fun finish() { vm.clearError(); onDismiss() }
    val invoiceTotal = items.fold(java.math.BigDecimal.ZERO) { s, it ->
        s + (it.price.trim().toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO) * (it.qty.trim().toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO)
    }

    if (lowBalance) {
        AlertDialog(
            onDismissRequest = ::finish,
            title = { Text("Request sent") },
            text = { Text("A parent will review it. Heads up: your balance is low, so it may be declined.") },
            confirmButton = { TextButton(onClick = ::finish) { Text("OK") } },
        )
        return
    }
    FormScreen(
        title = if (parent) "💸 Charge Expense" else "💸 Submit Expense",
        confirmLabel = if (parent) "💸 Charge Expense" else "💸 Submit Expense",
        busy = state.busy,
        onCancel = ::finish,
        onConfirm = {
            if (parent) {
                vm.parentExpense(forUserId!!, description, amount, receipt, date.format(isoDate)) { onDismiss() }
            } else {
                val lines = items.map { ExpenseLine(it.description, it.qty, it.price) }
                vm.submitExpense(
                    ChildExpense(merchant, description, amount, date.format(isoDate), invoice, lines, receipt),
                ) { low ->
                    if (low) lowBalance = true else {
                        Toast.makeText(context, "Request sent to a parent", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
            }
        },
    ) {
        if (parent) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CommissionColors.Accent.copy(alpha = .08f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(forUserName.orEmpty(), null, 36)
                Column {
                    Text(forUserName.orEmpty(), fontWeight = FontWeight.Bold)
                    Text("This expense will be deducted immediately", fontSize = 12.sp)
                }
            }
            OutlinedTextField(description, { description = it }, label = { Text("Description *") }, placeholder = { Text("What is this charge for?") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(amount, { amount = it }, label = { Text("Amount (₢) *") }, singleLine = true, keyboardOptions = moneyKeyboard, modifier = Modifier.fillMaxWidth())
            DateField("Date", date) { date = it }
            SinglePhotoPicker("Receipt Photo (optional)", receipt) { receipt = it }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilterChip(selected = !invoice, onClick = { invoice = false }, label = { Text("Simple") })
                androidx.compose.material3.FilterChip(selected = invoice, onClick = { invoice = true }, label = { Text("Invoice") })
            }
            OutlinedTextField(merchant, { merchant = it }, label = { Text("Merchant / Store *") }, placeholder = { Text("e.g. Target, Amazon…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            DateField("Date", date) { date = it }
            if (!invoice) {
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount (₢) *") }, singleLine = true, keyboardOptions = moneyKeyboard, modifier = Modifier.fillMaxWidth())
            } else {
                Text("Line Items", fontSize = 13.sp)
                items.forEachIndexed { idx, it ->
                    var d by remember(it) { mutableStateOf(it.description) }
                    var q by remember(it) { mutableStateOf(it.qty) }
                    var p by remember(it) { mutableStateOf(it.price) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(d, { v -> d = v; it.description = v }, placeholder = { Text("Item…") }, singleLine = true, modifier = Modifier.weight(2f))
                        OutlinedTextField(q, { v -> q = v; it.qty = v }, placeholder = { Text("Qty") }, singleLine = true, keyboardOptions = moneyKeyboard, modifier = Modifier.weight(1f))
                        OutlinedTextField(p, { v -> p = v; it.price = v }, placeholder = { Text("Price") }, singleLine = true, keyboardOptions = moneyKeyboard, modifier = Modifier.weight(1.2f))
                        if (items.size > 1) TextButton(onClick = { items.removeAt(idx) }) { Text("×", color = MaterialTheme.colorScheme.error) }
                    }
                }
                OutlinedButton(onClick = { items.add(LineItem()) }) { Text("+ Add Item") }
                Text("Total: ${formatMoney(invoiceTotal)}", fontWeight = FontWeight.Bold, color = CommissionColors.Money, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
            OutlinedTextField(description, { description = it }, label = { Text("Description (optional)") }, placeholder = { Text("What was this for?") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Text("Receipt Photo", fontSize = 13.sp)
            Text("📸 If you attach a receipt, your full amount is approved as-is. Without one, a parent can add a 10% penalty to your total — so ₢10.00 becomes ₢11.00.", fontSize = 12.sp)
            SinglePhotoPicker("", receipt) { receipt = it }
        }
        state.error?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error) }
    }
}

/** PunishmentForm.jsx: the kid is fixed (the Bank card you tapped); the short description is the explanation's first 60 chars. */
@Composable
fun PunishDialog(vm: BankActionsViewModel, userId: Int, userName: String, onDismiss: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var amount by rememberSaveable { mutableStateOf("") }
    var explanation by rememberSaveable { mutableStateOf("") }
    var image by remember { mutableStateOf<PhotoFile?>(null) }
    fun finish() { vm.clearError(); onDismiss() }
    val remaining = (MIN_PUNISHMENT_EXPLANATION - explanation.length).coerceAtLeast(0)
    FormScreen(
        title = "⚠️ Issue Punishment", confirmLabel = "⚠️ Issue Punishment", busy = state.busy, danger = true,
        onCancel = ::finish,
        onConfirm = { vm.punish(userId, amount, explanation.trim().take(60), explanation, image) { onDismiss() } },
    ) {
        Text(
            "Note: The child has 7 days to dispute this before it is automatically approved and deducted from their balance.",
            fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CommissionColors.Overdue.copy(alpha = .06f)).padding(12.dp),
        )
        Text("Child: $userName", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(amount, { amount = it }, label = { Text("Amount (₢) *") }, singleLine = true, keyboardOptions = moneyKeyboard, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            explanation, { explanation = it }, label = { Text("Explanation * (min $MIN_PUNISHMENT_EXPLANATION chars)") },
            placeholder = { Text("Clearly explain why this punishment is being issued…") }, minLines = 4, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            if (remaining > 0) "$remaining more characters needed" else "✓ ${explanation.length} chars", fontSize = 12.sp,
            color = if (remaining == 0) CommissionColors.Money else MaterialTheme.colorScheme.onBackground.copy(alpha = .65f),
            modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
        SinglePhotoPicker("Evidence (optional)", image) { image = it }
        state.error?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error) }
    }
}
