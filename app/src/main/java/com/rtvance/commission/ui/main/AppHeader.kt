package com.rtvance.commission.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.ui.bank.Avatar

/** PWA-style top bar: avatar, name and a menu (the role is shown at the top of the menu) with Settings and Sign Out. */
@Composable
fun AppHeader(
    user: SessionUser, onSettings: () -> Unit, onSignOut: () -> Unit, onUsers: (() -> Unit)? = null,
    onHistory: (() -> Unit)? = null, onInvite: (() -> Unit)? = null, onTab: (com.rtvance.commission.domain.Tab) -> Unit = {},
) {
    val counts = rememberNotificationCounts()
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.weight(1f).clickable { menu = true }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(user.name, null, 36)
            Text(user.name, fontSize = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text("▾", fontSize = 14.sp)
            }
            if (user.ttsAvailable) TtsStatusBadge()
            if (user.isParent) PendingChip(counts) { onTab(com.rtvance.commission.domain.Tab.CHORES) }
            if (user.isParent) AwaitingApprovalBadge(counts) { onTab(com.rtvance.commission.domain.Tab.HUB) }
            NotificationBell(counts, isChild = !user.isParent, onNavigate = onTab)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            // The role used to be a chip beside the name; it did not fit next to the header badges.
            DropdownMenuItem(text = { Text("${user.name} · ${user.role}", color = MaterialTheme.colorScheme.primary) }, onClick = {}, enabled = false)
            DropdownMenuItem(text = { Text("⚙️ Settings") }, onClick = { menu = false; onSettings() })
            onUsers?.let { u -> DropdownMenuItem(text = { Text("👥 Users") }, onClick = { menu = false; u() }) }
            onHistory?.let { h -> DropdownMenuItem(text = { Text("📜 Complete History") }, onClick = { menu = false; h() }) }
            onInvite?.let { i -> DropdownMenuItem(text = { Text("📲 Invite / QR Code") }, onClick = { menu = false; i() }) }
            DropdownMenuItem(text = { Text("🚪 Sign Out") }, onClick = { menu = false; onSignOut() })
        }
    }
}
