package com.rtvance.commission.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.domain.Section
import com.rtvance.commission.domain.SortMode
import com.rtvance.commission.ui.chores.ChoreCard
import java.time.Instant
import java.time.ZoneId

/** Sectioned chore list shared by Progress and Parent Hub. Collapsed sections start closed. */
@Composable
fun SectionList(
    sections: List<Section>,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    banner: String? = null,
    approvingIds: Set<Int> = emptySet(),
    onQuickApprove: ((Chore) -> Unit)? = null,
    onQuickReject: ((Chore) -> Unit)? = null,
    header: (LazyListScope.() -> Unit)? = null,
) {
    val zone = remember { ZoneId.systemDefault() }
    val now = Instant.now()
    val open = remember { mutableStateMapOf<String, Boolean>() }
    LazyColumn(
        modifier = modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        header?.invoke(this)
        banner?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(4.dp)) } }
        sections.forEach { s ->
            val isOpen = open[s.title] ?: !s.collapsed
            item(key = "h-${s.title}") {
                Row(
                    Modifier.fillMaxWidth().clickable { open[s.title] = !isOpen }.padding(top = 8.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${if (isOpen) "▾" else "▸"} ${s.title}", fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
                    Text("${s.chores.size}", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (isOpen) {
                items(s.chores.size, key = { "c-${s.title}-${s.chores[it].id}" }) { i ->
                    val c = s.chores[i]
                    ChoreCard(
                        c, now, zone, onClick = { onOpen(c.id) },
                        onQuickApprove = onQuickApprove?.let { f -> { f(c) } },
                        onQuickReject = onQuickReject?.let { f -> { f(c) } },
                        approving = c.id in approvingIds,
                    )
                }
            }
        }
    }
}

@Composable
fun SortChips(modes: List<SortMode>, selected: SortMode, onSelect: (SortMode) -> Unit) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Sort:", color = MaterialTheme.colorScheme.onBackground)
        modes.forEach { m ->
            FilterChip(selected = m == selected, onClick = { onSelect(m) }, label = { Text(m.label) })
        }
    }
}

@Composable
fun CenteredMessage(title: String, subtitle: String, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 8.dp))
        action()
    }
}
