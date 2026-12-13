package com.rtvance.commission.ui.progress

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.domain.sortModesFor
import com.rtvance.commission.ui.common.CenteredMessage
import com.rtvance.commission.ui.common.SectionList
import com.rtvance.commission.ui.common.SortChips

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(viewModel: ProgressViewModel, isParent: Boolean, onOpen: (Int) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        SortChips(sortModesFor(isParent), sort, viewModel::setSort)
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = viewModel::refresh, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                when (val s = state) {
                    ProgressUiState.Loading ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is ProgressUiState.Error ->
                        CenteredMessage("Couldn't load progress", s.message) { Button(onClick = viewModel::refresh) { Text("Retry") } }
                    ProgressUiState.Empty -> CenteredMessage("📊 Nothing in progress", "Pull down to refresh.")
                    is ProgressUiState.Content -> SectionList(s.sections, onOpen, banner = s.banner)
                }
            }
        }
    }
}
