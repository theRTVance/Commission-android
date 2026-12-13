package com.rtvance.commission.ui.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.RepeatingChore
import com.rtvance.commission.domain.repeatLabel
import com.rtvance.commission.domain.hubSections
import com.rtvance.commission.domain.sortModesFor
import com.rtvance.commission.ui.common.CenteredMessage
import com.rtvance.commission.ui.common.SectionList
import com.rtvance.commission.ui.common.SortChips
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(viewModel: HubViewModel, currentUserId: Int, onCreate: () -> Unit = {}, onEditRepeating: ((Int) -> Unit)? = null, onOpen: (Int) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    val quickReject = rememberQuickReject(onOpen)
    // Look for changes made on other devices while this screen is showing (ParentHubTab 30 s poll).
    androidx.lifecycle.compose.LifecycleResumeEffect(viewModel) {
        viewModel.startPolling()
        onPauseOrDispose { viewModel.stopPolling() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val quad = maxWidth >= 840.dp // hub-quad-grid breakpoint (PWA: 900px; 840dp = Material Expanded, so a phone sideways qualifies)
    LaunchedEffect(quad) { if (quad) viewModel.loadColumns() }
    if (quad) QuadGrid(state, currentUserId, viewModel, onOpen, quickReject) else Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HubTab.entries.forEach { t ->
                val n = state.count(t)
                FilterChip(
                    selected = t == state.tab,
                    onClick = { viewModel.select(t) },
                    label = { Text("${t.emoji} ${t.label}${n?.let { " ($it)" } ?: ""}") },
                )
            }
        }
        if (state.tab != HubTab.REPEATING) SortChips(sortModesFor(true), state.sort, viewModel::setSort)
        state.error?.let {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::dismissError) { Text("OK") }
            }
        }
        PullToRefreshBox(
            isRefreshing = state.tab in state.loading,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                if (state.tab == HubTab.REPEATING) {
                    val list = state.repeating
                    when {
                        list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        list.isEmpty() -> CenteredMessage("🔁 No repeating chores", "Nothing is scheduled to repeat.")
                        else -> RepeatingList(list, zone, onEditRepeating)
                    }
                } else {
                    val list = state.chores[state.tab]
                    when {
                        list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        list.isEmpty() -> CenteredMessage("${state.tab.emoji} Nothing here", "Pull down to refresh.")
                        else -> SectionList(
                            sections = remember(list, state.sort, currentUserId) { hubSections(list, state.sort, currentUserId, Instant.now(), zone) },
                            onOpen = onOpen,
                            approvingIds = state.busy,
                            onQuickApprove = if (state.tab == HubTab.PENDING) viewModel::quickApprove else null,
                            onQuickReject = if (state.tab == HubTab.PENDING) quickReject else null,
                        )
                    }
                }
            }
        }
    }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FloatingActionButton(onClick = onCreate) { Text("➕", fontSize = 22.sp) }
            FloatingActionButton(
                onClick = viewModel::refresh,
                containerColor = if (state.hasNewData) Color(0xFF2563EB) else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (state.hasNewData) Color.White else MaterialTheme.colorScheme.onSurface,
            ) { Text("🔄", fontSize = 22.sp) }
        }
    }
}

/** The wide-screen layout: Assigned | Pending Approval | Pending Payment | Paid side by side (hub-quad-grid). */
@Composable
private fun QuadGrid(state: HubState, currentUserId: Int, vm: HubViewModel, onOpen: (Int) -> Unit, quickReject: (Chore) -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val now = Instant.now()
    Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(HubTab.ASSIGNED, HubTab.PENDING, HubTab.APPROVED, HubTab.PAID).forEach { tab ->
            val list = state.chores[tab]
            val sortable = tab == HubTab.ASSIGNED || tab == HubTab.PENDING
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface).border(1.dp, Color(0xFF2A2A4A), RoundedCornerShape(12.dp)),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${tab.emoji} ${tab.label}".uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                    if (!list.isNullOrEmpty()) Text("${list.size}", fontSize = 12.sp, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CommissionColors.Accent).padding(horizontal = 8.dp, vertical = 1.dp))
                }
                if (sortable && !list.isNullOrEmpty()) SortChips(sortModesFor(true), state.sort, vm::setSort)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nothing here", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
                        sortable -> SectionList(
                            sections = remember(list, state.sort, currentUserId) { hubSections(list, state.sort, currentUserId, now, zone) }, onOpen = onOpen, approvingIds = state.busy,
                            onQuickApprove = if (tab == HubTab.PENDING) vm::quickApprove else null,
                            onQuickReject = if (tab == HubTab.PENDING) quickReject else null,
                        )
                        else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(list, key = { it.id }) { c -> com.rtvance.commission.ui.chores.ChoreCard(c, now, zone, onClick = { onOpen(c.id) }) }
                        }
                    }
                }
            }
        }
    }
}

private val nextFormat = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

private fun nextSpawnLabel(raw: String?, zone: ZoneId): String? {
    val d = raw?.let {
        runCatching { Instant.parse(it).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(it.take(10)) }.getOrNull()
    } ?: return null
    val today = LocalDate.now(zone)
    return when {
        d.isBefore(today) -> "${d.format(nextFormat)} (overdue)"
        d == today -> "Today"
        d == today.plusDays(1) -> "Tomorrow"
        else -> d.format(nextFormat)
    }
}

@Composable
private fun RepeatingList(list: List<RepeatingChore>, zone: ZoneId, onEdit: ((Int) -> Unit)?) {
    LazyColumn(
        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(list) { r ->
            val stale = r.isStale
            val statuses = r.activeChildStatuses.orEmpty()
            Card(
                Modifier.fillMaxWidth().border(1.dp, if (stale) CommissionColors.Overdue else Color(0xFF2A2A4A), RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp)).then(if (onEdit != null && r.id != null) Modifier.clickable { onEdit(r.id) } else Modifier),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(r.taskName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(r.assignedUserName.orEmpty(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (statuses.isEmpty()) StatusPill("idle", Color(0xFF9999BB), Color(0xFF646464).copy(alpha = .15f))
                            else statuses.forEach { st ->
                                val (label, fg, bg) = when (st) {
                                    "submitted" -> Triple("Pending", Color(0xFFFBBF24), Color(0xFFF59E0B).copy(alpha = .2f))
                                    "approved" -> Triple("Approved", Color(0xFF4ADE80), Color(0xFF22C55E).copy(alpha = .2f))
                                    "assigned" -> Triple("Assigned", Color(0xFFA78BFA), Color(0xFF7C3AED).copy(alpha = .25f))
                                    "payment_adjusted" -> Triple("Adjusted", Color(0xFFFB923C), Color(0xFFF97316).copy(alpha = .2f))
                                    "rejected" -> Triple("Rejected", Color(0xFFF87171), Color(0xFFEF4444).copy(alpha = .2f))
                                    else -> Triple(st, Color.Unspecified, Color.Transparent)
                                }
                                StatusPill(label, fg, bg)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("🔁 ${pwaRepeatLabel(r)}", fontSize = 13.sp)
                        if (r.isPaidChore) Text("₢ paid", fontSize = 13.sp, color = Color(0xFFA855F7))
                        val ws = r.windowStart?.take(5); val we = r.windowEnd?.take(5)
                        if (ws != null && we != null) Text("$ws–$we", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                        else if (ws != null) Text("by $ws", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Next spawn:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                        Text(nextSpawnLabel(r.nextSpawnDate, zone) ?: "—", fontSize = 13.sp, color = if (stale) CommissionColors.Overdue else Color.Unspecified, fontWeight = if (stale) FontWeight.Bold else FontWeight.Normal)
                        if (stale) Text("⚠️", fontSize = 13.sp)
                    }
                    if (onEdit != null && r.id != null) Text("✏️ Tap to edit the schedule", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .55f))
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, fg: Color, bg: Color) {
    Text(text, fontSize = 11.sp, color = fg, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 1.dp))
}

/** ParentHubTab.jsx repeatLabel(): monthly shows the days list when present. */
private fun pwaRepeatLabel(r: RepeatingChore): String = when (r.repeatType) {
    "daily" -> "Daily"
    "monthly" -> "Monthly (${r.repeatDays?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: (r.repeatDayOfMonth?.toString() ?: "?")})"
    "weekly" -> if (!r.repeatDays.isNullOrEmpty()) "Weekly (${r.repeatDays.sorted().joinToString(", ") { listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").getOrElse(it) { it.toString() } }})" else "Weekly"
    else -> r.repeatType.orEmpty()
}

/** Quick Reject: open the chore with its rejection reason box already open and focused (the detail screen reads the flag). */
@Composable
private fun rememberQuickReject(onOpen: (Int) -> Unit): (Chore) -> Unit {
    val container = com.rtvance.commission.ui.common.appContainer()
    return remember(container, onOpen) { { c: Chore -> container.rejectOnOpen.value = c.id; onOpen(c.id) } }
}
