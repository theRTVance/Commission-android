package com.rtvance.commission.ui.predefined

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.domain.parseMoney
import com.rtvance.commission.domain.unitsText
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PredefinedState(
    val loading: Boolean = true,
    val error: String? = null,
    val grouped: Map<String, List<PredefinedChore>> = emptyMap(),
    val selected: PredefinedChore? = null,
    val units: BigDecimal = BigDecimal.ONE,
    val photos: List<PhotoFile> = emptyList(),
    val busy: Boolean = false,
    val submitted: Boolean = false,
)

/** "Pick from list" extras: choose a template, add proof photo(s), and it lands already submitted. */
class PredefinedViewModel(
    private val source: ChoreSource,
    private val changes: ChoreChanges,
) : ViewModel() {
    private val _state = MutableStateFlow(PredefinedState())
    val state: StateFlow<PredefinedState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val r = source.predefined()) {
                is ApiResult.Ok -> _state.update {
                    it.copy(loading = false, grouped = r.value.groupBy { c -> c.roomCategory ?: "Other" }.toSortedMap())
                }
                is ApiResult.Failure -> _state.update { it.copy(loading = false, error = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(loading = false, error = "Can't reach server") }
            }
        }
    }

    fun select(item: PredefinedChore?) = _state.update {
        it.copy(selected = item, photos = emptyList(), error = null, units = item?.let { i -> baseUnits(i) } ?: BigDecimal.ONE)
    }

    /** Units are only adjustable when the template allows advanced pay; otherwise they stay at the base. */
    fun setUnits(u: BigDecimal) = _state.update {
        if (it.selected?.advancedPay == true && u.signum() > 0) it.copy(units = u) else it
    }

    fun addPhoto(p: PhotoFile) = _state.update { it.copy(photos = it.photos + p) }
    fun setPhoto(p: PhotoFile) = _state.update { it.copy(photos = listOf(p)) }
    fun removePhoto(i: Int) = _state.update { s -> s.copy(photos = s.photos.filterIndexed { idx, _ -> idx != i }) }

    fun submit() {
        val s = _state.value
        val item = s.selected ?: return
        if (s.busy || s.photos.isEmpty()) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val r = source.submitPredefined(item.id, unitsText(s.units), s.photos)) {
                is ApiResult.Ok -> {
                    _state.update { it.copy(busy = false, submitted = true, photos = emptyList()) }
                    changes.notifyChanged()
                }
                is ApiResult.Failure -> _state.update { it.copy(busy = false, error = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(busy = false, error = "Can't reach server") }
            }
        }
    }

    private fun baseUnits(i: PredefinedChore): BigDecimal = parseMoney(i.baseUnits).let { if (it.signum() > 0) it else BigDecimal.ONE }
}
