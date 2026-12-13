package com.rtvance.commission.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.BulkConfirmOutcome
import com.rtvance.commission.data.model.BulkConflict
import com.rtvance.commission.data.model.BulkStatus
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.BulkDraftStore
import com.rtvance.commission.data.repo.BulkSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.domain.BBox
import com.rtvance.commission.domain.BulkChoreParams
import com.rtvance.commission.domain.BulkItem
import com.rtvance.commission.domain.bulkAcceptedCount
import com.rtvance.commission.domain.bulkConfirmItems
import com.rtvance.commission.domain.bulkItemsFrom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/** What the bottom picker on a card is choosing: a person to assign, or another card this one is an angle of. */
enum class PickerKind { USER, DUPLICATE }
class BulkPicker(val kind: PickerKind, val key: Int)

class BulkSummary(val created: Int, val merged: Int)

data class BulkState(
    /** null until /bulk-detect/status answers (or when it can't be reached: the option simply stays hidden). */
    val status: BulkStatus? = null,
    val tierSaving: Boolean = false,
    val detecting: Boolean = false,
    val error: String? = null,
    /** True once the AI has answered; the creator is replaced by the review screen. */
    val reviewing: Boolean = false,
    val sessionKey: String = "",
    val items: List<BulkItem> = emptyList(),
    val confirming: Boolean = false,
    val summary: BulkSummary? = null,
    val adjustingKey: Int? = null,
    val picker: BulkPicker? = null,
    /** The last detect failed (so the form shows a Retry next to the error). */
    val detectFailed: Boolean = false,
    /** Cards the server asked about; while non-empty a "make new or add to old" list is on screen and nothing has been written. */
    val conflicts: List<BulkConflict> = emptyList(),
    /** The parent's answer per conflicting card, by position in the confirm items: "create" (default) or "merge". */
    val matchChoices: Map<Int, String> = emptyMap(),
) {
    val acceptedCount: Int get() = bulkAcceptedCount(items)
}

/**
 * "Create multiple chores from images": detect on the server, review the proposals, then confirm.
 * Detection costs Anthropic API credits on the server, so nothing here retries on its own.
 */
class BulkViewModel(
    private val source: BulkSource,
    private val changes: ChoreChanges,
    /** When given, the open review is kept on disk and put back after a crash or restart. */
    private val draftStore: BulkDraftStore? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(BulkState())
    val state: StateFlow<BulkState> = _state.asStateFlow()

    private var defaultAssigneeId = 0

    init {
        if (draftStore != null) viewModelScope.launch {
            // Restore first, then start saving: otherwise the empty starting state would erase the draft.
            val saved = withContext(Dispatchers.IO) { draftStore.load() }
            if (saved != null && !_state.value.reviewing) {
                _state.update { it.copy(reviewing = true, sessionKey = saved.sessionKey, items = saved.items, summary = null, adjustingKey = null, picker = null) }
            }
            _state.map { s -> if (s.reviewing && s.summary == null && s.items.isNotEmpty()) s.sessionKey to s.items else null }
                .distinctUntilChanged().conflate()
                .collect { snap ->
                    withContext(Dispatchers.IO) { if (snap == null) draftStore.clear() else draftStore.save(snap.first, snap.second) }
                }
        }
    }

    fun loadStatus() {
        viewModelScope.launch {
            val r = source.status()
            _state.update { it.copy(status = (r as? ApiResult.Ok)?.value?.takeIf { s -> s.configured }) }
        }
    }

    fun setTier(tier: String) {
        val s = _state.value
        if (s.status == null || s.status.tier == tier || s.tierSaving) return
        _state.update { it.copy(tierSaving = true) }
        viewModelScope.launch {
            val ok = source.setTier(tier) is ApiResult.Ok
            _state.update { st -> st.copy(tierSaving = false, status = if (ok) st.status?.copy(tier = tier) else st.status) }
        }
    }

    fun detect(assigneeId: Int?, photos: List<PhotoFile>, existingImagePaths: List<String>, guideRails: String, notes: String) {
        if (_state.value.detecting) return
        if (assigneeId == null) return fail("Please select who this is for")
        if (photos.isEmpty() && existingImagePaths.isEmpty()) return fail("Add at least one photo to detect chores")
        defaultAssigneeId = assigneeId
        _state.update { it.copy(detecting = true, detectFailed = false, error = null) }
        viewModelScope.launch {
            when (val r = source.detect(photos, existingImagePaths, guideRails, notes)) {
                is ApiResult.Ok -> _state.update {
                    it.copy(
                        detecting = false, detectFailed = false, reviewing = true, sessionKey = r.value.sessionKey,
                        items = bulkItemsFrom(r.value.proposals, assigneeId), summary = null, adjustingKey = null, picker = null,
                    )
                }
                is ApiResult.Failure -> _state.update { it.copy(detecting = false, detectFailed = true, error = describe(r.error.error)) }
                ApiResult.Unreachable -> _state.update { it.copy(detecting = false, detectFailed = true, error = "Can't reach server") }
            }
        }
    }

    private fun describe(msg: String) =
        if (msg == "autodetect_not_configured") "AI detection isn't set up on the server" else msg

    fun closeReview() = _state.update {
        it.copy(reviewing = false, items = emptyList(), summary = null, adjustingKey = null, picker = null, error = null, conflicts = emptyList(), matchChoices = emptyMap())
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun update(key: Int, f: (BulkItem) -> BulkItem) =
        _state.update { s -> s.copy(items = s.items.map { if (it.key == key) f(it) else it }) }

    fun toggle(key: Int) = update(key) { it.copy(accepted = !it.accepted) }
    fun rename(key: Int, name: String) = update(key) { it.copy(taskName = name, vague = false) }
    fun setNotes(key: Int, notes: String) = update(key) { it.copy(notes = notes) }
    fun setBbox(key: Int, box: BBox) = update(key) { it.copy(bbox = box) }
    fun assign(key: Int, userId: Int) = update(key) { it.copy(assigneeId = userId) }
    fun linkAsAngleOf(key: Int, primaryKey: Int) = update(key) { it.copy(duplicateOf = primaryKey) }
    fun unlink(key: Int) = update(key) { it.copy(duplicateOf = null) }

    fun adjust(key: Int?) = _state.update { it.copy(adjustingKey = key) }
    fun openPicker(kind: PickerKind, key: Int) = _state.update { it.copy(picker = BulkPicker(kind, key)) }
    fun closePicker() = _state.update { it.copy(picker = null) }

    fun confirm(params: BulkChoreParams) {
        val s = _state.value
        if (s.confirming) return
        val items = bulkConfirmItems(s.items)
        if (items.isEmpty()) return fail("Accept at least one task")
        // A fresh press starts without earlier answers; a re-send after the list uses [resolveConflicts].
        _state.update { it.copy(conflicts = emptyList(), matchChoices = emptyMap()) }
        send(s.sessionKey, items, params)
    }

    /** One row of the "possible duplicates" list: [choice] is "create" or "merge". */
    fun chooseMatch(index: Int, choice: String) = _state.update { it.copy(matchChoices = it.matchChoices + (index to choice)) }

    /** Dismissing the list writes nothing; the review stays as it was. */
    fun cancelConflicts() = _state.update { it.copy(conflicts = emptyList(), matchChoices = emptyMap()) }

    /** Re-sends the same cards with the parent's answers on the ones the server asked about. */
    fun resolveConflicts(params: BulkChoreParams) {
        val s = _state.value
        if (s.confirming || s.conflicts.isEmpty()) return
        val answers = s.conflicts.associate { it.index to "create" } + s.matchChoices
        val items = bulkConfirmItems(s.items).mapIndexed { i, it -> answers[i]?.let { c -> it.copy(onMatch = c) } ?: it }
        _state.update { it.copy(conflicts = emptyList(), matchChoices = answers) }
        send(s.sessionKey, items, params)
    }

    private fun send(sessionKey: String, items: List<com.rtvance.commission.domain.BulkConfirmItem>, params: BulkChoreParams) {
        _state.update { it.copy(confirming = true, error = null) }
        viewModelScope.launch {
            when (val r = source.confirm(sessionKey, items, params)) {
                is ApiResult.Ok -> when (val o = r.value) {
                    is BulkConfirmOutcome.Created -> {
                        _state.update { it.copy(confirming = false, matchChoices = emptyMap(), summary = BulkSummary(o.results.count { x -> !x.merged }, o.results.count { x -> x.merged })) }
                        changes.notifyChanged()
                    }
                    is BulkConfirmOutcome.Duplicates -> _state.update { st ->
                        st.copy(confirming = false, conflicts = o.conflicts, matchChoices = st.matchChoices + o.conflicts.associate { c -> c.index to (st.matchChoices[c.index] ?: "create") })
                    }
                }
                is ApiResult.Failure -> _state.update { it.copy(confirming = false, error = r.error.error) }
                // The server may have finished creating some or all of the chores even though the answer never arrived.
                ApiResult.Unreachable -> _state.update {
                    it.copy(confirming = false, error = "No answer from the server. Some chores may already have been created. Check the chore list before pressing Create again.")
                }
            }
        }
    }

    private fun fail(m: String) = _state.update { it.copy(error = m) }
}
