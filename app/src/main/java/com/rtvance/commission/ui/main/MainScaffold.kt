package com.rtvance.commission.ui.main

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.domain.Tab
import com.rtvance.commission.domain.barTabsFor
import com.rtvance.commission.domain.tabsFor
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow

/** Bottom tab bar gated by role. Back: leave tab -> Chores; on Chores, press twice within 2 s to exit. */
@Composable
fun MainScaffold(
    user: SessionUser,
    initialTab: Tab = Tab.CHORES,
    onSettings: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onHistory: (() -> Unit)? = null,
    devMode: Boolean = false,
    content: @Composable (Tab) -> Unit,
) {
    val tabs = remember(user.role, devMode) { tabsFor(user.role, devMode) }
    val barTabs = remember(user.role, devMode) { barTabsFor(user.role, devMode) }
    var selected by rememberSaveable { mutableStateOf(initialTab) }
    val current = if (selected in tabs) selected else Tab.CHORES
    val context = LocalContext.current
    var lastBack by remember { mutableLongStateOf(0L) }
    var showQr by remember { mutableStateOf(false) }
    if (showQr) QrDialog { showQr = false }

    BackHandler {
        if (current != Tab.CHORES) {
            selected = Tab.CHORES
        } else {
            val now = System.currentTimeMillis()
            if (now - lastBack < 2000) {
                (context as? android.app.Activity)?.finish()
            } else {
                lastBack = now
                Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            AppHeader(
                user, onSettings, onSignOut, onUsers = if (Tab.USERS in tabs) ({ selected = Tab.USERS }) else null,
                onHistory = onHistory, onInvite = if (user.isParent) ({ showQr = true }) else null, onTab = { t -> if (t in tabs) selected = t },
            )
        },
        bottomBar = {
            if (barTabs.size > 1) {
                NavigationBar {
                    barTabs.forEach { t ->
                        NavigationBarItem(
                            selected = t == current,
                            onClick = { selected = t },
                            icon = { Text(t.emoji, fontSize = 20.sp, maxLines = 1) },
                            label = { Text(t.label, fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) },
                            modifier = Modifier.testTag("tab_${t.name}"),
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopStart) { content(current) }
    }
}
