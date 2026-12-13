package com.rtvance.commission.ui.bank

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.BankSource
import com.rtvance.commission.data.repo.MyBank
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.domain.LedgerGroups
import com.rtvance.commission.domain.groupLedger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface BankUiState {
    data object Loading : BankUiState
    data class Error(val message: String) : BankUiState
    data class Mine(val bank: MyBank) : BankUiState
    data class Family(val kids: List<FamilyBalance>) : BankUiState
}

/** Children see their own balance and ledger; parents see every child's balance. */
class BankViewModel(
    private val source: BankSource,
    private val user: SessionUser,
    changes: ChoreChanges,
) : ViewModel() {
    private val _state = MutableStateFlow<BankUiState>(BankUiState.Loading)
    val state: StateFlow<BankUiState> = _state.asStateFlow()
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
                val r: ApiResult<BankUiState> =
                    if (user.isParent) when (val f = source.family()) {
                        is ApiResult.Ok -> ApiResult.Ok(BankUiState.Family(f.value))
                        is ApiResult.Failure -> f
                        ApiResult.Unreachable -> ApiResult.Unreachable
                    } else when (val m = source.myBank(user.id)) {
                        is ApiResult.Ok -> ApiResult.Ok(BankUiState.Mine(m.value))
                        is ApiResult.Failure -> m
                        ApiResult.Unreachable -> ApiResult.Unreachable
                    }
                when (r) {
                    is ApiResult.Ok -> _state.value = r.value
                    is ApiResult.Failure -> fail(r.error.error)
                    ApiResult.Unreachable -> fail("Can't reach server")
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    /** Keep stale numbers on screen when a refresh fails; only a first load shows the error page. */
    private fun fail(message: String) {
        if (_state.value is BankUiState.Mine || _state.value is BankUiState.Family) return
        _state.value = BankUiState.Error(message)
    }
}

sealed interface LedgerUiState {
    data object Loading : LedgerUiState
    data class Error(val message: String) : LedgerUiState
    data class Content(val groups: LedgerGroups, val empty: Boolean) : LedgerUiState
}

class LedgerViewModel(
    private val source: BankSource,
    private val userId: Int,
    changes: ChoreChanges = ChoreChanges(),
) : ViewModel() {
    private val _state = MutableStateFlow<LedgerUiState>(LedgerUiState.Loading)
    val state: StateFlow<LedgerUiState> = _state.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { changes.flow.collect { refresh() } }
    }

    fun refresh() {
        viewModelScope.launch {
            when (val r = source.ledger(userId)) {
                is ApiResult.Ok -> _state.value = LedgerUiState.Content(groupLedger(r.value), r.value.isEmpty())
                is ApiResult.Failure -> _state.value = LedgerUiState.Error(r.error.error)
                ApiResult.Unreachable -> _state.value = LedgerUiState.Error("Can't reach server")
            }
        }
    }
}
