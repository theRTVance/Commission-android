package com.rtvance.commission.ui.chores

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.domain.ChoreGroups
import com.rtvance.commission.domain.groupByDay
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ChoreListUiState {
    data object Loading : ChoreListUiState
    data class Error(val message: String) : ChoreListUiState
    data object Empty : ChoreListUiState
    /** [banner] is a non-blocking message (e.g. a failed refresh) shown over the stale list. */
    data class Content(val groups: ChoreGroups<Chore>, val banner: String? = null, val chores: List<Chore> = emptyList()) : ChoreListUiState
}

class ChoreListViewModel(
    private val chores: ChoreSource,
    private val clock: () -> Instant = { Instant.now() },
    private val zone: ZoneId = ZoneId.systemDefault(),
    changes: ChoreChanges = ChoreChanges(),
) : ViewModel() {
    private val _state = MutableStateFlow<ChoreListUiState>(ChoreListUiState.Loading)
    val state: StateFlow<ChoreListUiState> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { changes.flow.collect { refresh() } }
    }

    fun refresh() {
        _refreshing.value = true
        viewModelScope.launch {
            try {
                when (val r = chores.activeChores()) {
                    is ApiResult.Ok -> _state.value =
                        if (r.value.isEmpty()) ChoreListUiState.Empty
                        else ChoreListUiState.Content(
                            groupByDay(
                                r.value, clock(), zone,
                                due = { it.dueInstant },
                                windowEnd = { it.windowEndTime },
                                createdAt = { it.createdInstant },
                            ),
                            chores = r.value,
                        )
                    is ApiResult.Failure -> fail(r.error.error)
                    ApiResult.Unreachable -> fail("Can't reach server")
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    private fun fail(message: String) {
        val current = _state.value
        _state.value =
            if (current is ChoreListUiState.Content) current.copy(banner = message)
            else ChoreListUiState.Error(message)
    }
}
