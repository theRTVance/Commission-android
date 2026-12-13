package com.rtvance.commission.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.Tab
import com.rtvance.commission.ui.theme.CommissionColors
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** GET /notifications/summary, polled once a minute and whenever chores change (useNotifications.js). */
@Composable
fun rememberNotificationCounts(): JsonObject? {
    val container = (LocalContext.current.applicationContext as CommissionApp).container
    var counts by remember { mutableStateOf<JsonObject?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { container.changes.flow.collect { tick++ } }
    com.rtvance.commission.ui.common.WhileStarted(tick) {
        while (true) {
            (container.admin.notificationSummary() as? ApiResult.Ok)?.let { counts = it.value }
            delay(60_000)
        }
    }
    return counts
}

private fun JsonObject.n(k: String) = this[k]?.jsonPrimitive?.intOrNull ?: 0

@Composable
private fun Badge(n: Int) {
    if (n <= 0) return
    Text(
        if (n > 99) "99+" else "$n", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
        modifier = Modifier.background(Color(0xFFEF4444), RoundedCornerShape(50)).defaultMinSize(minWidth = 16.dp).padding(horizontal = 4.dp),
    )
}

/** 📥 count of chores waiting on this parent (AwaitingApprovalBadge). */
@Composable
fun AwaitingApprovalBadge(counts: JsonObject?, onOpenHub: () -> Unit) {
    val n = counts?.get("awaiting_approval")?.jsonPrimitive?.intOrNull ?: return
    Box(Modifier.clickable(enabled = n > 0, onClick = onOpenHub).padding(6.dp).alpha(if (n > 0) 1f else .5f)) {
        Text("📥", fontSize = 21.sp)
        Box(Modifier.align(Alignment.TopEnd)) { Badge(n) }
    }
}

/** 🔔 with a dropdown of the user's own pending / in-progress / dispute counts, each jumping to its tab. */
@Composable
fun NotificationBell(counts: JsonObject?, isChild: Boolean, onNavigate: (Tab) -> Unit) {
    counts ?: return
    var open by remember { mutableStateOf(false) }
    val pending = counts.n("pending"); val progress = counts.n("progress"); val punish = counts.n("punishments")
    val total = pending + progress + punish
    Box {
        Box(Modifier.clickable { open = true }.padding(6.dp).alpha(if (total > 0) 1f else .5f)) {
            Text("🔔", fontSize = 21.sp)
            Box(Modifier.align(Alignment.TopEnd)) { Badge(total) }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                if (isChild) (if (total > 0) "$total notification${if (total != 1) "s" else ""}" else "No notifications")
                else "My tasks" + if (total > 0) " · $total" else "",
                fontSize = 12.sp, color = CommissionColors.Accent, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            listOf(
                Triple("📋", if (isChild) "Pending Chores" else "My Pending Chores", pending) to Tab.CHORES,
                Triple("📊", if (isChild) "In Progress" else "My In Progress", progress) to Tab.PROGRESS,
                Triple("⚠️", "Punishments / Disputes", punish) to Tab.BANK,
            ).forEach { (row, tab) ->
                DropdownMenuItem(
                    enabled = row.third > 0,
                    text = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(row.first); Text(row.second, Modifier.weight(1f)); Text("${row.third}", fontWeight = FontWeight.Bold)
                        }
                    },
                    onClick = { open = false; onNavigate(tab) },
                )
            }
        }
    }
}

/** 📋 chip for parents: how many chores are assigned to me. */
@Composable
fun PendingChip(counts: JsonObject?, onClick: () -> Unit) {
    val n = counts?.n("pending") ?: 0
    if (n <= 0) return
    Text(
        "📋 $n", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CommissionColors.Accent,
        modifier = Modifier.clickable(onClick = onClick).background(CommissionColors.Accent.copy(alpha = .15f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}
