package com.rtvance.commission.ui.chores

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.rtvance.commission.domain.SortMode
import com.rtvance.commission.domain.hubSections
import com.rtvance.commission.domain.sortModesFor
import com.rtvance.commission.ui.common.SectionList
import com.rtvance.commission.ui.common.SortChips
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val sectionDate = DateTimeFormatter.ofPattern("M/d/yy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoreListScreen(
    viewModel: ChoreListViewModel,
    onOpen: (Int) -> Unit,
    currentUserId: Int = -1,
    onPickFromList: () -> Unit = {},
    isParent: Boolean = false,
    onCreate: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val listState = rememberLazyListState() // hoisted so scroll position survives refresh
    val expanded = remember { mutableStateMapOf<LocalDate, Boolean>() }
    val zone = remember { ZoneId.systemDefault() }
    val now = Instant.now()

    var sort by rememberSaveable { mutableStateOf(SortMode.DATE) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        SortChips(sortModesFor(isParent), sort) { sort = it }
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = viewModel::refresh, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                when (val s = state) {
                    ChoreListUiState.Loading ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is ChoreListUiState.Error ->
                        CenteredMessage("Couldn't load chores", s.message) { Button(onClick = viewModel::refresh) { Text("Retry") } }
                    ChoreListUiState.Empty ->
                        CenteredMessage("🎉 All done!", "Pull down to refresh.") {}
                    is ChoreListUiState.Content -> if (sort != SortMode.DATE) {
                        SectionList(
                            sections = hubSections(s.chores, sort, currentUserId, now, zone),
                            onOpen = onOpen, banner = s.banner,
                        )
                    } else LazyColumn(
                        state = listState,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        s.banner?.let { item { Text(it, color = CommissionColors.Pending, modifier = Modifier.padding(4.dp)) } }
                        val g = s.groups
                        if (g.overdue.isNotEmpty()) {
                            item { Header("⚠️ Overdue", g.overdue.size) }
                            cards(g.overdue, now, zone, onOpen)
                        }
                        if (g.today.isNotEmpty()) {
                            item { Header("📅 Today", g.today.size) }
                            cards(g.today, now, zone, onOpen)
                        }
                        g.future.forEach { (date, list) ->
                            val open = expanded[date] == true
                            item(key = "h$date") {
                                Header(date.format(sectionDate), list.size, if (open) "▾" else "▸") { expanded[date] = !open }
                            }
                            if (open) cards(list, now, zone, onOpen)
                        }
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
            if (isParent) {
                FloatingActionButton(onClick = onCreate, modifier = Modifier.testTag("fab_create")) { Text("➕", fontSize = 22.sp) }
            }
            FloatingActionButton(onClick = onPickFromList, modifier = Modifier.testTag("fab_pick")) { Text("📋", fontSize = 22.sp) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.cards(
    list: List<Chore>, now: Instant, zone: ZoneId, onOpen: (Int) -> Unit,
) {
    items(list.size, key = { list[it].id }) { i ->
        ChoreCard(list[i], now, zone, onClick = { onOpen(list[i].id) })
    }
}

@Composable
private fun Header(title: String, count: Int, marker: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("${marker?.let { "$it " } ?: ""}$title", fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
        Text("$count", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun CenteredMessage(title: String, subtitle: String, action: @Composable () -> Unit) {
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
