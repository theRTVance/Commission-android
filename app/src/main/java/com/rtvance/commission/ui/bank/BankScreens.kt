package com.rtvance.commission.ui.bank

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.lifecycle.viewmodel.initializer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.model.BankTransaction
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.repo.MyBank
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import com.rtvance.commission.domain.TxAction
import com.rtvance.commission.domain.txActions
import com.rtvance.commission.domain.choreAmount
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.initials
import com.rtvance.commission.domain.isDebit
import com.rtvance.commission.domain.parseMoney
import com.rtvance.commission.domain.pendingEarnings
import com.rtvance.commission.domain.signedAmount
import com.rtvance.commission.ui.common.CenteredMessage
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun parseColor(hex: String?, fallback: Color = CommissionColors.Accent): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex ?: return fallback)) }.getOrDefault(fallback)

@Composable
fun Avatar(name: String, colorHex: String?, size: Int = 44) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(parseColor(colorHex)),
        contentAlignment = Alignment.Center,
    ) { Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2.6).sp) }
}

@Composable
private fun balanceColor(v: String?) = if (parseMoney(v).signum() < 0) CommissionColors.Overdue else CommissionColors.Money

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankScreen(viewModel: BankViewModel, actions: BankActionsViewModel, userId: Int = 0) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    var ledgerKid by rememberSaveable { mutableStateOf<Int?>(null) }
    var ledgerName by rememberSaveable { mutableStateOf("") }
    var ledgerBalance by rememberSaveable { mutableStateOf<String?>(null) }

    ledgerKid?.let { id ->
        BackHandler { ledgerKid = null }
        LedgerHost(id, ledgerName, ledgerBalance, actions) { ledgerKid = null }
        return
    }

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = viewModel::refresh, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when (val s = state) {
                BankUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is BankUiState.Error -> CenteredMessage("Couldn't load the bank", s.message) {
                    Button(onClick = viewModel::refresh) { Text("Retry") }
                }
                is BankUiState.Mine -> MyBankContent(s.bank, actions, userId)
                is BankUiState.Family -> FamilyContent(s.kids, actions) { k ->
                    ledgerName = k.name; ledgerBalance = k.balance; ledgerKid = k.id
                }
            }
        }
    }
}

@Composable
private fun MyBankContent(b: MyBank, actions: BankActionsViewModel, userId: Int) {
    var selected by remember { mutableStateOf<BankTransaction?>(null) }
    var spending by remember { mutableStateOf(false) }
    val pending = pendingEarnings(b.pendingChores)
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
                Column(
                    Modifier.fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x337C3AED), Color(0x1AA855F7))))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Current Balance", color = dim())
                    Text(formatMoney(parseMoney(b.balance)), fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = balanceColor(b.balance))
                    if (pending.signum() > 0) Text("+ ${formatMoney(pending)} pending chore earnings", color = CommissionColors.Pending)
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total Earned", fontSize = 12.sp, color = dim())
                            Text(formatMoney(parseMoney(b.earned)), color = CommissionColors.Money, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total Spent", fontSize = 12.sp, color = dim())
                            Text(formatMoney(parseMoney(b.spent)), color = CommissionColors.Overdue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (b.pendingChores.isNotEmpty()) {
            item { SectionTitle("🕐 Pending Chore Earnings") }
            val ordered = b.pendingChores.sortedBy { it.status != "submitted" }
            items(ordered.size, key = { ordered[it].id }) { i ->
                val c = ordered[i]
                val approved = c.status == "approved"
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.taskName, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (approved) "💰 Approved — Awaiting Payment" else "🕐 Pending Approval",
                                fontSize = 13.sp, color = if (approved) CommissionColors.Money else CommissionColors.Pending,
                            )
                        }
                        Text(formatMoney(choreAmount(c)), fontWeight = FontWeight.Bold, color = if (approved) CommissionColors.Money else CommissionColors.Pending)
                    }
                }
            }
        }
        if (b.transactions.isNotEmpty()) {
            item { SectionTitle("📒 Transactions") }
            items(b.transactions.size, key = { b.transactions[it].id }) { i -> TransactionRow(b.transactions[i]) { selected = it } }
        }
        if (b.transactions.isEmpty() && b.pendingChores.isEmpty()) {
            item { CenteredMessage("🏦 No transactions yet", "Complete chores to earn ₢!") }
        }
        if (userId != 0) item { StatementsSection(userId) }
        item { Box(Modifier.size(80.dp)) }
    }
    androidx.compose.material3.FloatingActionButton(
        onClick = { spending = true },
        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
    ) { Text("💸", fontSize = 22.sp) }
    }
    selected?.let { TransactionDialog(it, false, actions) { selected = null } }
    if (spending) ExpenseDialog(actions, null, null) { spending = false }
}

@Composable
private fun FamilyContent(kids: List<FamilyBalance>, actions: BankActionsViewModel, onLedger: (FamilyBalance) -> Unit) {
    var expenseFor by remember { mutableStateOf<FamilyBalance?>(null) }
    var punishFor by remember { mutableStateOf<FamilyBalance?>(null) }
    val waiting = kids.sumOf { parseMoney(it.pendingCount).toInt() }
    LazyColumn(
        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (waiting > 0) item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CommissionColors.Pending.copy(alpha = .12f))) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("🕐", fontSize = 24.sp)
                    Column {
                        Text("$waiting item${if (waiting == 1) "" else "s"} need attention", fontWeight = FontWeight.SemiBold)
                        Text("Tap a child's Ledger to review", fontSize = 13.sp, color = dim())
                    }
                }
            }
        }
        item { PendingExpensesPanel(actions) }
        item { SectionTitle("👨‍👩‍👧 Family Balances") }
        if (kids.isEmpty()) item { CenteredMessage("👪 No kids yet", "Add children in the Users tab") }
        items(kids.size) { i ->
            val k = kids[i]
            val pend = parseMoney(k.pendingCount).toInt()
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(k.name, k.avatarColor)
                        Column(Modifier.weight(1f)) {
                            Text(k.name + if (pend > 0) "  ($pend pending)" else "", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Earned ${formatMoney(parseMoney(k.totalEarned))} · Spent ${formatMoney(parseMoney(k.totalSpent))}", fontSize = 12.sp, color = dim())
                        }
                        Text(formatMoney(parseMoney(k.balance)), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = balanceColor(k.balance))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onLedger(k) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp)) { Text("📒 Ledger" + if (pend > 0) " ($pend)" else "", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        Button(onClick = { expenseFor = k }, Modifier.weight(1.2f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("💸 Expense", fontSize = 12.sp, maxLines = 1, softWrap = false, color = androidx.compose.ui.graphics.Color.White) }
                        OutlinedButton(onClick = { punishFor = k }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp)) { Text("⚠️ Punish", color = CommissionColors.Overdue, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
    }
    expenseFor?.let { k -> ExpenseDialog(actions, k.id, k.name) { expenseFor = null } }
    punishFor?.let { k -> PunishDialog(actions, k.id, k.name) { punishFor = null } }
}

@Composable
private fun LedgerHost(userId: Int, name: String, balance: String?, actions: BankActionsViewModel, onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as com.rtvance.commission.CommissionApp).container
    val vm: LedgerViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "ledger-$userId",
        factory = androidx.lifecycle.viewmodel.viewModelFactory { initializer { LedgerViewModel(container.bank, userId, container.changes) } },
    )
    LedgerScreen(vm, name, balance, actions, onBack, userId)
}

@Composable
fun LedgerScreen(viewModel: LedgerViewModel, name: String, balance: String?, actions: BankActionsViewModel, onBack: () -> Unit, userId: Int? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<BankTransaction?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)) { Text("← Back") }
            Text("$name's Ledger", fontSize = 18.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
            Text(formatMoney(parseMoney(balance)), fontWeight = FontWeight.ExtraBold, color = balanceColor(balance), modifier = Modifier.padding(end = 12.dp))
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when (val s = state) {
                LedgerUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is LedgerUiState.Error -> CenteredMessage("Couldn't load the ledger", s.message) { Button(onClick = viewModel::refresh) { Text("Retry") } }
                is LedgerUiState.Content -> LazyColumn(
                    Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 96.dp), // keep the last row clear of the bottom tab bar
                ) {
                    if (s.empty) item { Text("📒 No transactions", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 24.dp)) }
                    if (s.groups.needsAttention.isNotEmpty()) {
                        item { SectionTitle("🕐 Needs Attention (${s.groups.needsAttention.size})") }
                        items(s.groups.needsAttention.size) { i -> TransactionRow(s.groups.needsAttention[i]) { selected = it } }
                    }
                    s.groups.months.forEach { m ->
                        item(key = "m-${m.key}") { SectionTitle("📒 ${m.label}${if (m.archived) "  🗄️ archived" else ""}") }
                        items(m.transactions.size, key = { "t-${m.key}-${m.transactions[it].id}" }) { i ->
                            TransactionRow(m.transactions[i]) { selected = it }
                        }
                    }
                    if (userId != null) item { StatementsSection(userId) }
                }
            }
        }
    }
    selected?.let { TransactionDialog(it, true, actions) { selected = null } }
}

private val shortDate = DateTimeFormatter.ofPattern("M/d")

private fun dateLabel(tx: BankTransaction): String {
    val zone = ZoneId.systemDefault()
    fun fmt(s: String?) = s?.let { runCatching { Instant.parse(it).atZone(zone).format(shortDate) }.getOrNull() }
    return fmt(tx.choreDueDate) ?: fmt(tx.approvedAt)?.let { "Approved $it" } ?: fmt(tx.createdAt)?.let { "Submitted $it" }.orEmpty()
}

private fun statusLabel(s: String) = when (s) {
    "pending" -> "Pending"; "rejected" -> "Rejected"; "reversed" -> "Reversed"
    "disputed" -> "Disputed"; "cancelled" -> "Cancelled"; else -> s
}

@Composable
private fun TransactionRow(tx: BankTransaction, onClick: (BankTransaction) -> Unit) {
    val icon = when (tx.type) { "earnings" -> "💰"; "expense" -> "🛍️"; "punishment" -> "⚠️"; else -> "₢" }
    Card(Modifier.fillMaxWidth().clickable { onClick(tx) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(icon, fontSize = 22.sp)
            Column(Modifier.weight(1f)) {
                Text(tx.description ?: tx.type, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (tx.status != "approved") {
                        val fg = when (tx.status) { "pending", "disputed" -> Color(0xFFFBBF24); "reversed" -> Color(0xFFFB923C); else -> Color(0xFFF87171) }
                        Text(statusLabel(tx.status), fontSize = 11.sp, color = fg, maxLines = 1,
                            modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(fg.copy(alpha = .2f)).padding(horizontal = 8.dp, vertical = 1.dp))
                    }
                    Text(dateLabel(tx), fontSize = 11.sp, color = dim(), maxLines = 1)
                    if (tx.status == "pending") disputeTimeLeft(tx.disputeWindowEnd, Instant.now())?.let { Text("⏱ $it left", fontSize = 11.sp, color = CommissionColors.Pending, maxLines = 1) }
                    tx.assignedUserName?.let { Text("· $it", fontSize = 11.sp, color = dim(), maxLines = 1) }
                }
                if (tx.choreId != null) {
                    fun sd(s: String?) = s?.let { runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).format(shortDate) }.getOrNull() }
                    val line = listOfNotNull(sd(tx.choreAssignedAt)?.let { "Assigned $it" }, sd(tx.choreSubmittedAt)?.let { "Submitted $it" }, sd(tx.choreApprovedAt)?.let { "Approved $it" }).joinToString(" · ")
                    if (line.isNotEmpty()) Text(line, fontSize = 10.sp, color = dim(), maxLines = 1)
                }
            }
            Text(signedAmount(tx), fontWeight = FontWeight.Bold, color = if (isDebit(tx.type)) CommissionColors.Overdue else CommissionColors.Money)
        }
    }
}

private enum class TxPrompt { REJECT, DISPUTE, EDIT_AMOUNT }

private fun disputeTimeLeft(endIso: String?, now: Instant): String? {
    val end = runCatching { Instant.parse(endIso) }.getOrNull() ?: return null
    val ms = end.toEpochMilli() - now.toEpochMilli()
    if (ms <= 0) return null
    val d = ms / 86_400_000
    val h = (ms % 86_400_000) / 3_600_000
    val m = (ms % 3_600_000) / 60_000
    return if (d > 0) "${d}d ${h}h" else if (h > 0) "${h}h ${m}m" else "${m}m"
}

@Composable
private fun TxImages(title: String, startOpen: Boolean, images: List<com.rtvance.commission.data.model.ChoreImage>) {
    var open by remember { mutableStateOf(startOpen) }
    val env = com.rtvance.commission.ui.chores.LocalChoreImages.current
    Text("${if (open) "▼" else "▶"} $title", fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp))
    if (open && env != null) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(images.size) { i ->
            coil3.compose.AsyncImage(
                model = "${env.apiBase}chores/image/${images[i].imagePath}", imageLoader = env.loader,
                contentDescription = images[i].imageType, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(150.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
            )
        }
    }
}

/** TransactionDetail.jsx. Loads the full record (notes, photos, invoice) and offers the role's actions. */
@Composable
private fun TransactionDialog(initial: BankTransaction, isParent: Boolean, actions: BankActionsViewModel, onDismiss: () -> Unit) {
    val container = (LocalContext.current.applicationContext as com.rtvance.commission.CommissionApp).container
    val me = container.session.user.value
    val isAdmin = me?.role == "admin"
    val state by actions.state.collectAsStateWithLifecycle()
    var tx by remember { mutableStateOf(initial) }
    var reload by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(initial.id, reload) {
        (container.bank.transaction(initial.id) as? com.rtvance.commission.data.repo.ApiResult.Ok)?.let { tx = it.value }
    }
    val now = remember { Instant.now() }
    val allowed = remember(tx, isParent) { txActions(tx, isParent, now) }
    var prompt by remember { mutableStateOf<TxPrompt?>(null) }
    var promptText by remember { mutableStateOf("") }
    var penalty by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val archived = tx.archived
    val amtColor = if (isDebit(tx.type)) CommissionColors.Overdue else CommissionColors.Money
    val images = tx.choreImages.orEmpty()
    val refs = images.filter { it.imageType == "reference" }
    val proofs = images.filter { it.imageType == "proof" }
    val timeLeft = disputeTimeLeft(tx.disputeWindowEnd, now)
    val canDispute = TxAction.DISPUTE in allowed
    val shape12 = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    val shape8 = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
    fun close() { actions.clearError(); onDismiss() }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = ::close,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize().padding(8.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = ::close, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)) { Text("← Back") }
                    Column(Modifier.weight(1f)) {
                        Text(tx.description ?: tx.type, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text(dateLabel(tx) + (tx.assignedUserName?.let { " · $it" } ?: ""), fontSize = 12.sp, color = dim())
                    }
                    Text(signedAmount(tx), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = amtColor, modifier = Modifier.padding(end = 12.dp))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (tx.type == "punishment" && !tx.explanation.isNullOrBlank()) Card(Modifier.fillMaxWidth().border(1.dp, CommissionColors.Overdue, shape12), colors = CardDefaults.cardColors(containerColor = CommissionColors.Overdue.copy(alpha = .06f))) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("⚠️ Reason for Punishment", fontWeight = FontWeight.SemiBold, color = CommissionColors.Overdue)
                            Text(tx.explanation!!, fontSize = 14.sp)
                            tx.createdByName?.let { Text("Issued by $it", fontSize = 12.sp, color = dim()) }
                        }
                    }
                    if (tx.type == "punishment" && !tx.punishmentImagePath.isNullOrBlank()) {
                        val env = com.rtvance.commission.ui.chores.LocalChoreImages.current
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("📎 Evidence", fontWeight = FontWeight.SemiBold)
                                if (env != null) coil3.compose.AsyncImage(
                                    model = "${env.apiBase}banking/punishment-image/${tx.id}", imageLoader = env.loader,
                                    contentDescription = "punishment evidence", modifier = Modifier.fillMaxWidth().clip(shape8),
                                    contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                                )
                            }
                        }
                    }
                    if (tx.type == "punishment" && tx.disputeWindowEnd != null) Text(
                        if (canDispute) "⏱ You have $timeLeft left to dispute" else "Dispute window has expired — punishment will be applied automatically",
                        fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = if (canDispute) CommissionColors.Pending else dim(),
                        modifier = Modifier.fillMaxWidth().clip(shape8).background(Color(0xFF16213E)).padding(10.dp),
                    )
                    if (tx.type == "expense" && tx.invoiceMode == "advanced" && !tx.invoiceItems.isNullOrEmpty()) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Invoice Items", fontWeight = FontWeight.SemiBold)
                            tx.invoiceItems!!.forEach {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${it.description} × ${it.qty ?: ""}", fontSize = 14.sp)
                                    Text(formatMoney(parseMoney(it.total)), fontSize = 14.sp)
                                }
                            }
                        }
                    }
                    if (tx.type == "expense" && tx.hasReceipt == true) Text("🧾 Receipt on file", fontSize = 13.sp, color = dim())
                    if (refs.isNotEmpty()) TxImages("📷 Reference Images (${refs.size})", proofs.isEmpty(), refs)
                    if (proofs.isNotEmpty()) TxImages("✅ Proof of Work (${proofs.size} photo${if (proofs.size != 1) "s" else ""})", true, proofs)

                    val notes = tx.notes.orEmpty()
                    if (notes.isNotEmpty()) {
                        Text("💬 Notes", fontSize = 15.sp)
                        notes.forEach { n ->
                            val mine = n.userId != null && n.userId == me?.id
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                                Column(
                                    Modifier.fillMaxWidth(.82f).clip(shape8)
                                        .background(if (mine) CommissionColors.Accent.copy(alpha = .15f) else Color(0xFF16213E)).padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(n.noteText, fontSize = 14.sp)
                                    Text("${n.userName.orEmpty()} · ${n.createdAt?.take(10).orEmpty()}", fontSize = 11.sp, color = dim())
                                }
                            }
                        }
                    }
                    if (archived) Text(
                        "🗄️ This record is archived — view only", fontSize = 13.sp, color = dim(), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(shape8).background(Color(0xFF16213E)).padding(10.dp),
                    )
                    if (!archived) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(note, { note = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Ask a question or add a note…") })
                        OutlinedButton(enabled = !state.busy && note.isNotBlank(), onClick = {
                            actions.addNote(tx.id, note, isParent) { note = ""; reload++ }
                        }) { Text("Send") }
                    }

                    if (!archived && allowed.isNotEmpty()) {
                        Text("👨‍👩‍👧 Actions", fontSize = 15.sp)
                        if (TxAction.APPROVE_EXPENSE in allowed) {
                            if (tx.hasReceipt != true) Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.Checkbox(penalty, { penalty = it })
                                Text("Apply 10% no-receipt penalty", fontSize = 13.sp)
                            }
                            Button(enabled = !state.busy, modifier = Modifier.fillMaxWidth(), colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
                                onClick = { actions.approveExpense(tx.id, penalty, ::close) }) { Text("✓ Approve Expense") }
                        }
                        if (TxAction.REJECT_EXPENSE in allowed) Button(modifier = Modifier.fillMaxWidth(), colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = CommissionColors.Overdue, contentColor = Color.White),
                            onClick = { prompt = TxPrompt.REJECT }) { Text("🚫 Reject") }
                        if (TxAction.APPROVE_PUNISHMENT in allowed && (tx.status == "disputed" || isAdmin)) Button(enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = if (tx.status == "disputed") CommissionColors.Money else CommissionColors.Overdue, contentColor = Color.White),
                            onClick = { actions.approvePunishment(tx.id, ::close) }) { Text(if (tx.status == "disputed") "Uphold — Deduct" else "⚡ Approve Now") }
                        if (TxAction.CANCEL_PUNISHMENT in allowed) OutlinedButton(enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
                            onClick = { actions.cancelPunishment(tx.id, ::close) }) {
                            Text(when (tx.status) { "approved" -> "↩️ Reverse & Refund"; "disputed" -> "Cancel Punishment"; else -> "🚫 Cancel Punishment" })
                        }
                        if (isParent && tx.type == "punishment" && tx.status in listOf("pending", "disputed")) OutlinedButton(modifier = Modifier.fillMaxWidth(),
                            onClick = { prompt = TxPrompt.EDIT_AMOUNT; promptText = parseMoney(tx.amount).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() }) { Text("✏️ Edit Amount") }
                        if (TxAction.REVERSE_EXPENSE in allowed) OutlinedButton(enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
                            onClick = { actions.reverseExpense(tx.id, ::close) }) { Text("↩️ Reverse") }
                        if (canDispute) OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { prompt = TxPrompt.DISPUTE }) { Text("✋ Dispute This Punishment") }
                    }
                    prompt?.let { pr ->
                        Card(Modifier.fillMaxWidth().border(1.dp, if (pr == TxPrompt.DISPUTE) CommissionColors.Pending else CommissionColors.Overdue, shape12),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    promptText, { promptText = it }, modifier = Modifier.fillMaxWidth(),
                                    minLines = if (pr == TxPrompt.EDIT_AMOUNT) 1 else 3, singleLine = pr == TxPrompt.EDIT_AMOUNT,
                                    label = { Text(when (pr) { TxPrompt.REJECT -> "Reason for rejection (min 10 chars)…"; TxPrompt.DISPUTE -> "Explain why this is unfair (min 10 chars)…"; TxPrompt.EDIT_AMOUNT -> "New amount" }) },
                                )
                                if (pr != TxPrompt.EDIT_AMOUNT) Text("${promptText.length}/10 min", fontSize = 12.sp, color = dim())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { prompt = null }) { Text("Cancel") }
                                    Button(enabled = !state.busy, onClick = {
                                        when (pr) {
                                            TxPrompt.REJECT -> actions.rejectExpense(tx.id, promptText, ::close)
                                            TxPrompt.DISPUTE -> actions.dispute(tx.id, promptText, ::close)
                                            TxPrompt.EDIT_AMOUNT -> actions.editPunishmentAmount(tx.id, promptText) { prompt = null; reload++ }
                                        }
                                    }) { Text(when (pr) { TxPrompt.REJECT -> "Reject"; TxPrompt.DISPUTE -> "Submit Dispute"; TxPrompt.EDIT_AMOUNT -> "Save" }) }
                                }
                            }
                        }
                    }
                    state.error?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.error) }
                    androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(t: String) =
    Text(t, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))

@Composable
private fun dim() = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
