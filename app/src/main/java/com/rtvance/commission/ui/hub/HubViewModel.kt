package com.rtvance.commission.ui.hub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.RepeatingChore
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.StampResult
import com.rtvance.commission.data.repo.StampSource
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.domain.SortMode
import com.rtvance.commission.domain.choreFingerprint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Hub tabs. The server query for each is the PWA's STATUS_MAP (the source, not the handoff text, is truth). */
enum class HubTab(val label: String, val emoji: String, val statuses: String?, val sinceDays: Int? = null) {
    ASSIGNED("Assigned", "💜", "assigned,rejected,payment_adjusted"),
    PENDING("Pending Approval", "🕐", "submitted"),
    APPROVED("Pending Payment", "💰", "approved"),
    PAID("Paid", "✅", "paid", sinceDays = 7),
    REPEATING("Repeating", "🔁", null),
}

data class HubState(
    val tab: HubTab = HubTab.ASSIGNED,
    val sort: SortMode = SortMode.DATE,
    val chores: Map<HubTab, List<Chore>> = emptyMap(),
    val repeating: List<RepeatingChore>? = null,
    val loading: Set<HubTab> = emptySet(),
    val error: String? = null,
    val busy: Set<Int> = emptySet(),
    /** Another device changed something since the last load; the 🔄 button turns blue (ParentHubTab hasNewData). */
    val hasNewData: Boolean = false,
) {
    /** Count for a chip, or null until that tab has loaded. */
    fun count(t: HubTab): Int? = if (t == HubTab.REPEATING) repeating?.size else chores[t]?.size
}

class HubViewModel(
    private val source: ChoreSource,
    @Suppress("unused") private val user: SessionUser,
    changes: ChoreChanges,
    private val onChanged: () -> Unit = { changes.notifyChanged() },
    private val pollMs: Long = 30_000,
    /** New data waiting this long without a tap on 🔄 is pulled automatically. */
    private val autoPullMs: Long = 120_000,
    /** The tiny "what changed" check. Null (or an unavailable endpoint) falls back to comparing the full lists. */
    private val stamps: StampSource? = null,
    /** Multiplier on each wait so several devices do not all hit the server on the same second. */
    private val jitter: () -> Double = { 1.0 },
) : ViewModel() {
    private val _state = MutableStateFlow(HubState())
    val state: StateFlow<HubState> = _state.asStateFlow()

    // What each loaded tab looked like when we last fetched it, to notice changes made elsewhere.
    private val seen = mutableMapOf<HubTab, String>()
    private var pollJob: Job? = null
    private var flaggedMs = 0L
    private var baseline: Map<String, String>? = null
    private var backoffMs = 0L

    init {
        // Paid (hundreds of rows) and Repeating load lazily when selected.
        listOf(HubTab.ASSIGNED, HubTab.PENDING, HubTab.APPROVED).forEach(::load)
        viewModelScope.launch { changes.flow.collect { reloadLoaded() } }
    }

    fun select(tab: HubTab) {
        _state.update { it.copy(tab = tab) }
        if (_state.value.count(tab) == null) load(tab)
    }

    fun setSort(mode: SortMode) = _state.update { it.copy(sort = mode) }

    /** Wide screens show four columns at once, so every status column is needed. */
    fun loadColumns() = listOf(HubTab.ASSIGNED, HubTab.PENDING, HubTab.APPROVED, HubTab.PAID).forEach { if (_state.value.count(it) == null) load(it) }

    /** Called while the Hub is on screen: every [pollMs] look for changes made on another device. */
    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (true) {
                delay(((if (backoffMs > 0) backoffMs else pollMs) * jitter()).toLong())
                val wasFlagged = _state.value.hasNewData
                checkForNewData()
                // Count only the time the flag has already been up, so the pull happens autoPullMs after it appeared.
                if (wasFlagged && _state.value.hasNewData) {
                    flaggedMs += pollMs
                    if (flaggedMs >= autoPullMs) reloadLoaded()
                } else flaggedMs = 0
            }
        }
    }

    fun stopPolling() { pollJob?.cancel(); pollJob = null }

    private suspend fun checkForNewData() {
        val stampSource = stamps
        if (stampSource != null) when (val r = stampSource.stamps()) {
            is StampResult.Stamps -> {
                backoffMs = 0
                val base = baseline
                if (base == null) baseline = r.byUser
                else if (r.byUser != base) _state.update { it.copy(hasNewData = true) }
                return
            }
            // A struggling server (voice / speech jobs) gets fewer calls from us, not more: double the wait up to 5 minutes.
            is StampResult.Busy -> { backoffMs = maxOf(r.retryAfterMs ?: 0L, nextBackoff()); return }
            StampResult.Unreachable -> { backoffMs = nextBackoff(); return }
            StampResult.Unavailable -> Unit // no stamps on this server: compare the lists below
        }
        for ((tab, before) in seen.entries.toList()) {
            val fresh = (fetch(tab) as? ApiResult.Ok)?.value ?: continue
            if (choreFingerprint(fresh) != before) { _state.update { it.copy(hasNewData = true) }; return }
        }
    }

    private fun nextBackoff() = (if (backoffMs == 0L) pollMs * 2 else backoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)

    fun refresh() = reloadLoaded()

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun reloadLoaded() {
        flaggedMs = 0
        _state.update { it.copy(hasNewData = false) }
        // Our own reload already shows whatever the stamps said, so take the current ones as the new baseline.
        stamps?.let { src -> viewModelScope.launch { (src.stamps() as? StampResult.Stamps)?.let { baseline = it.byUser } } }
        val s = _state.value
        HubTab.entries.filter { (s.count(it) != null && it != HubTab.PAID) || it == s.tab }.forEach(::load)
    }

    private suspend fun fetch(tab: HubTab) = tab.sinceDays?.let { source.recent(tab.statuses!!, it) } ?: source.chores(tab.statuses!!)

    private fun load(tab: HubTab) {
        _state.update { it.copy(loading = it.loading + tab) }
        viewModelScope.launch {
            if (tab == HubTab.REPEATING) {
                when (val r = source.repeating()) {
                    is ApiResult.Ok -> _state.update { it.copy(repeating = r.value) }
                    is ApiResult.Failure -> _state.update { it.copy(error = r.error.error) }
                    ApiResult.Unreachable -> _state.update { it.copy(error = "Can't reach server") }
                }
            } else {
                when (val r = fetch(tab)) {
                    is ApiResult.Ok -> { seen[tab] = choreFingerprint(r.value); _state.update { it.copy(chores = it.chores + (tab to r.value)) } }
                    is ApiResult.Failure -> _state.update { it.copy(error = r.error.error) }
                    ApiResult.Unreachable -> _state.update { it.copy(error = "Can't reach server") }
                }
            }
            _state.update { it.copy(loading = it.loading - tab) }
        }
    }

    /** One request per chore at a time: a double tap must not approve twice. */
    fun quickApprove(chore: Chore) {
        if (chore.id in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + chore.id) }
        viewModelScope.launch {
            when (val r = source.approve(chore.id)) {
                is ApiResult.Ok -> onChanged()
                is ApiResult.Failure -> _state.update { it.copy(error = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(error = "Can't reach server") }
            }
            _state.update { it.copy(busy = it.busy - chore.id) }
        }
    }
}

private const val MAX_BACKOFF_MS = 300_000L
