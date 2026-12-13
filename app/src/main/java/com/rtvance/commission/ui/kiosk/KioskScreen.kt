package com.rtvance.commission.ui.kiosk

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.kioskDue
import com.rtvance.commission.domain.kioskOrder
import com.rtvance.commission.domain.kioskOverdue
import com.rtvance.commission.domain.parseMoney
import com.rtvance.commission.ui.bank.Avatar
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import kotlinx.coroutines.delay

/** KioskApp.jsx: read-only wall display — open chores (2/3) beside every child's balance (1/3), refreshed every minute. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KioskScreen(userName: String, onSignOut: () -> Unit) {
    val container = (LocalContext.current.applicationContext as CommissionApp).container
    var chores by remember { mutableStateOf<List<Chore>>(emptyList()) }
    var family by remember { mutableStateOf<List<FamilyBalance>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    com.rtvance.commission.ui.common.WhileStarted(Unit) {
        while (true) {
            (container.chores.chores("assigned,rejected") as? ApiResult.Ok)?.let { chores = kioskOrder(it.value) }
            (container.bank.family() as? ApiResult.Ok)?.let { family = it.value }
            loading = false
            delay(60_000)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The PWA has no sign-out here; a long press keeps the display from being a trap.
            Text("📋 Commission", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f).combinedClickable(onClick = {}, onLongClick = onSignOut))
            Text(userName, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(2f).fillMaxHeight()) {
                SectionTitle("🧹 Chores")
                KioskChores(chores, loading)
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                SectionTitle("🏦 Balances")
                KioskBank(family, loading)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text.uppercase(), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))

@Composable
private fun Empty(icon: String, text: String) = Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    Text(icon, fontSize = 40.sp)
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
}

@Composable
private fun KioskChores(chores: List<Chore>, loading: Boolean) {
    if (loading) return Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    if (chores.isEmpty()) return Empty("🧹", "No active chores")
    val now = remember(chores) { Instant.now() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(chores, key = { it.id }) { c ->
            val overdue = kioskOverdue(c, now)
            val accent = when { overdue -> MaterialTheme.colorScheme.error; c.status == "rejected" -> CommissionColors.Pending; else -> null }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    if (accent != null) Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Avatar(c.assignedUserName ?: "?", c.assignedUserColor, 34)
                            Column(Modifier.weight(1f)) {
                                Text(c.taskName, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(c.assignedUserName.orEmpty(), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                            // Deliberately different icons from the rest of the app, as in the PWA's kiosk.
                            Text(
                                when (c.status) { "assigned" -> "📋 Assigned"; "rejected" -> "❌ Rejected"; else -> c.status }, fontSize = 12.sp,
                                color = if (c.status == "rejected") CommissionColors.Pending else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        }
                        Text(
                            "📅 " + kioskDue(c.dueDate, now), fontSize = 13.sp, modifier = Modifier.padding(start = 44.dp, top = 4.dp),
                            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, positive: Boolean, big: Boolean, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, fontSize = if (big) 11.sp else 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
    Text(value, fontWeight = if (big) FontWeight.Bold else FontWeight.SemiBold, fontSize = if (big) 15.sp else 14.sp, color = if (positive) CommissionColors.Money else MaterialTheme.colorScheme.error)
}

@Composable
private fun KioskBank(family: List<FamilyBalance>, loading: Boolean) {
    if (loading) return Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    if (family.isEmpty()) return Empty("👪", "No balances yet")
    fun m(s: String?) = formatMoney(parseMoney(s))
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(family, key = { it.id }) { kid ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Avatar(kid.name, kid.avatarColor, 40)
                        Text(kid.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text(
                            m(kid.balance), fontWeight = FontWeight.ExtraBold, fontSize = 22.sp,
                            color = if (parseMoney(kid.balance).signum() < 0) MaterialTheme.colorScheme.error else CommissionColors.Money,
                        )
                    }
                    Row { // all-time
                        Stat("Total Earned", m(kid.totalEarned), true, true, Modifier.weight(1f))
                        Stat("Total Spent", m(kid.totalSpent), false, true, Modifier.weight(1f))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Row { // last 7 days
                        Stat("Earned (7d)", m(kid.weekEarned), true, false, Modifier.weight(1f))
                        Stat("Spent (7d)", m(kid.weekSpent), false, false, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
