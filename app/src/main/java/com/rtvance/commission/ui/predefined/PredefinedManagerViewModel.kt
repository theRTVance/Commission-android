package com.rtvance.commission.ui.predefined

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.PredefinedAdminSource
import com.rtvance.commission.domain.PredefinedForm
import com.rtvance.commission.domain.canSavePredefined
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the form is editing: a brand-new entry, or an existing one by id. */
sealed interface PredefinedEdit {
    data object New : PredefinedEdit
    data class Existing(val id: Int) : PredefinedEdit
}

data class PredefinedManagerState(
    val loading: Boolean = true,
    val items: List<PredefinedChore> = emptyList(),
    val filter: String = "",
    val editing: PredefinedEdit? = null,
    val saving: Boolean = false,
    /** The row whose 🗑️ was tapped once; the second tap ("Sure?") deletes. */
    val confirmingDelete: Int? = null,
    val error: String? = null,
)

class PredefinedManagerViewModel(private val source: PredefinedAdminSource) : ViewModel() {
    private val _state = MutableStateFlow(PredefinedManagerState())
    val state: StateFlow<PredefinedManagerState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            when (val r = source.all()) {
                is ApiResult.Ok -> _state.update { it.copy(loading = false, items = r.value, error = null) }
                is ApiResult.Failure -> _state.update { it.copy(loading = false, error = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(loading = false, error = "Can't reach server") }
            }
        }
    }

    fun setFilter(f: String) = _state.update { it.copy(filter = f) }
    fun edit(e: PredefinedEdit?) = _state.update { it.copy(editing = e, confirmingDelete = null, error = null) }
    fun askDelete(id: Int?) = _state.update { it.copy(confirmingDelete = id) }

    fun save(form: PredefinedForm) {
        val s = _state.value
        val target = s.editing ?: return
        if (s.saving || !canSavePredefined(form)) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val r = when (target) {
                PredefinedEdit.New -> source.create(form)
                is PredefinedEdit.Existing -> source.update(target.id, form)
            }
            when (r) {
                is ApiResult.Ok -> { _state.update { it.copy(saving = false, editing = null) }; load() }
                is ApiResult.Failure -> _state.update { it.copy(saving = false, error = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(saving = false, error = "Can't reach server") }
            }
        }
    }

    fun delete(id: Int) {
        _state.update { it.copy(confirmingDelete = null) }
        viewModelScope.launch {
            when (val r = source.delete(id)) {
                is ApiResult.Ok -> load()
                is ApiResult.Failure -> _state.update { it.copy(error = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(error = "Can't reach server") }
            }
        }
    }
}
