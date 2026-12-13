package com.rtvance.commission.ui.bank

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.data.model.PendingExpense
import com.rtvance.commission.data.model.Statement
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.parseMoney
import com.rtvance.commission.ui.theme.CommissionColors
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WARN_BG = Color(0xFFEAB308).copy(alpha = .04f)
private val WARN_BORDER = Color(0xFFEAB308).copy(alpha = .35f)
private val historyFormat = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)

private fun historyTime(iso: String?): String =
    runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()).format(historyFormat) }.getOrDefault("")

private fun initials(name: String) =
    name.split(' ').filter { it.isNotEmpty() }.joinToString("") { it.take(1) }.uppercase().take(2)

/** PendingExpensesPanel.jsx: every kid's waiting spend request, approve/reject in place. */
@Composable
fun PendingExpensesPanel(actions: BankActionsViewModel) {
    val container = (LocalContext.current.applicationContext as CommissionApp).container
    var expenses by remember { mutableStateOf<List<PendingExpense>>(emptyList()) }
    var rejectingId by remember { mutableStateOf<Int?>(null) }
    var rejectNote by remember { mutableStateOf("") }
    var working by remember { mutableStateOf<Int?>(null) }
    val state by actions.state.collectAsStateWithLifecycle()
    val tick = remember { mutableIntStateOf(0) }

    LaunchedEffect(tick.intValue) {
        (container.bank.pendingExpenses() as? ApiResult.Ok)?.let { expenses = it.value }
    }
    LaunchedEffect(Unit) { container.changes.flow.collect { tick.intValue++ } }

    if (expenses.isEmpty()) return
    fun done() { working = null; rejectingId = null; rejectNote = ""; tick.intValue++; container.changes.notifyChanged() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "💸 Pending Expenses  ${expenses.size}", fontSize = 15.sp, color = CommissionColors.Pending,
            modifier = Modifier.padding(top = 8.dp),
        )
        expenses.forEach { exp ->
            val isWorking = working == exp.id && state.busy
            val rejecting = rejectingId == exp.id
            Card(
                Modifier.fillMaxWidth().border(1.dp, WARN_BORDER, RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Avatar(exp.userName, exp.userAvatarColor, 36)
                        Column(Modifier.weight(1f)) {
                            Text(exp.description.orEmpty(), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                            Text(
                                buildString {
                                    append(exp.userName); append(" · "); append(historyTime(exp.createdAt))
                                    if (!exp.hasReceipt) append(" · ⚠️ No receipt")
                                },
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f),
                            )
                        }
                        Text(formatMoney(parseMoney(exp.amount)), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    }
                    if (!rejecting) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { working = exp.id; actions.approveExpense(exp.id, false, ::done) },
                                enabled = !isWorking, modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
                            ) { Text(if (isWorking) "…" else "✓ Approve", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                            if (!exp.hasReceipt) OutlinedButton(
                                onClick = { working = exp.id; actions.approveExpense(exp.id, true, ::done) },
                                enabled = !isWorking, modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
                            ) { Text(if (isWorking) "…" else "✓ +Penalty", fontSize = 12.sp, color = CommissionColors.Pending, maxLines = 1, softWrap = false) }
                            OutlinedButton(
                                onClick = { rejectingId = exp.id; rejectNote = "" },
                                enabled = !isWorking, modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
                            ) { Text("✕ Reject", fontSize = 12.sp, color = CommissionColors.Overdue, maxLines = 1, softWrap = false) }
                        }
                    } else {
                        OutlinedTextField(
                            rejectNote, { rejectNote = it }, Modifier.fillMaxWidth(), minLines = 2,
                            placeholder = { Text("Rejection reason (min 10 characters)…") },
                        )
                        Text("${rejectNote.trim().length}/10 min characters", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { rejectingId = null; rejectNote = "" }, Modifier.weight(1f)) { Text("Cancel") }
                            OutlinedButton(
                                onClick = { working = exp.id; actions.rejectExpense(exp.id, rejectNote.trim(), ::done) },
                                enabled = rejectNote.trim().length >= 10 && !isWorking, modifier = Modifier.weight(1f),
                            ) { Text(if (isWorking) "…" else "Confirm Reject", color = CommissionColors.Overdue, maxLines = 1, softWrap = false) }
                        }
                    }
                }
            }
        }
        state.error?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error) }
    }
}

private val MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
)

/** StatementsSection.jsx: collapsible list of monthly PDF statements. */
@Composable
fun StatementsSection(userId: Int) {
    val context = LocalContext.current
    val container = (context.applicationContext as CommissionApp).container
    val scope = rememberCoroutineScope()
    var statements by remember { mutableStateOf<List<Statement>>(emptyList()) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(userId) { (container.bank.statements(userId) as? ApiResult.Ok)?.let { statements = it.value } }
    if (statements.isEmpty()) return

    fun openPdf(s: Statement) = scope.launch {
        when (val r = container.bank.statementPdf(userId, s.year, s.month)) {
            is ApiResult.Ok -> {
                val dir = File(context.cacheDir, "statements").apply { mkdirs() }
                val f = File(dir, "statement-$userId-${s.year}-${s.month}.pdf").apply { writeBytes(r.value) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try { context.startActivity(view) } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No PDF viewer installed", Toast.LENGTH_LONG).show()
                }
            }
            is ApiResult.Failure -> Toast.makeText(context, r.error.error, Toast.LENGTH_LONG).show()
            ApiResult.Unreachable -> Toast.makeText(context, "Can't reach server", Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "${if (open) "▼" else "▶"} 📄 Monthly Statements (${statements.size})",
            fontSize = 15.sp, modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 6.dp),
        )
        if (open) statements.forEach { s ->
            Card(
                Modifier.fillMaxWidth().clickable { openPdf(s) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("📄", fontSize = 22.sp)
                    Column(Modifier.weight(1f)) {
                        Text("${MONTH_NAMES.getOrElse(s.month - 1) { "?" }} ${s.year}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("+${formatMoney(parseMoney(s.totalEarned))}", fontSize = 12.sp, color = CommissionColors.Money)
                            Text("−${formatMoney(parseMoney(s.totalSpent))}", fontSize = 12.sp, color = CommissionColors.Overdue)
                            Text("Balance ${formatMoney(parseMoney(s.closingBalance))}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                        }
                    }
                    Text("Open ↗", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                }
            }
        }
    }
}
