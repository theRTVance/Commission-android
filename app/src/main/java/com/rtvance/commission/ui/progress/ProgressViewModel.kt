package com.rtvance.commission.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.domain.Section
import com.rtvance.commission.domain.SortMode
import com.rtvance.commission.domain.progressSections
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ProgressUiState {
    data object Loading : ProgressUiState
    data class Error(val message: String) : ProgressUiState
    data object Empty : ProgressUiState
    data class Content(val sections: List<Section>, val banner: String? = null) : ProgressUiState
}

class ProgressViewModel(
    private val chores: ChoreSource,
    private val user: SessionUser,
    changes: ChoreChanges,
) : ViewModel() {
    private val _state = MutableStateFlow<ProgressUiState>(ProgressUiState.Loading)
    val state: StateFlow<ProgressUiState> = _state.asStateFlow()

    private val _sort = MutableStateFlow(SortMode.DATE)
    val sort: StateFlow<SortMode> = _sort.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private var loaded: List<Chore>? = null

    init {
        refresh()
        viewModelScope.launch { changes.flow.collect { refresh() } }
    }

    fun setSort(mode: SortMode) {
        _sort.value = mode
        loaded?.let { show(it) }
    }

    fun refresh() {
        _refreshing.value = true
        viewModelScope.launch {
            try {
                when (val r = chores.chores("submitted,approved")) {
                    is ApiResult.Ok -> { loaded = r.value; show(r.value) }
                    is ApiResult.Failure -> fail(r.error.error)
                    ApiResult.Unreachable -> fail("Can't reach server")
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    private fun show(list: List<Chore>) {
        _state.value =
            if (list.isEmpty()) ProgressUiState.Empty
            else ProgressUiState.Content(progressSections(list, _sort.value, user.id, user.isParent))
    }

    private fun fail(message: String) {
        val cur = _state.value
        _state.value = if (cur is ProgressUiState.Content) cur.copy(banner = message) else ProgressUiState.Error(message)
    }
}
