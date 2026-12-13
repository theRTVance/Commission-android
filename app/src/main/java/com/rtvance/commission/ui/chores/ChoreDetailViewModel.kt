package com.rtvance.commission.ui.chores

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.ApiJson
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreImage
import com.rtvance.commission.data.model.ChoreNote
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.domain.canSubmit
import com.rtvance.commission.domain.parseAiReview
import com.rtvance.commission.domain.inWindow
import com.rtvance.commission.domain.markupUploadFor
import com.rtvance.commission.domain.unitsText
import com.rtvance.commission.domain.validateReason
import java.math.BigDecimal
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface ChoreDetailUiState {
    data object Loading : ChoreDetailUiState
    data class Error(val message: String) : ChoreDetailUiState
    data class Content(val chore: Chore) : ChoreDetailUiState
}

/** DB image_path is "{choreId}/{type}/{filename}"; the endpoint takes those three segments. */
fun choreImageUrl(apiBase: String, img: ChoreImage): String = "${apiBase}chores/image/${img.imagePath}"

data class ActionState(val busy: Boolean = false, val error: String? = null, val notice: String? = null)

class ChoreDetailViewModel(
    private val choreId: Int,
    private val chores: ChoreSource,
    private val changes: ChoreChanges = ChoreChanges(),
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now() },
) : ViewModel() {
    private val _state = MutableStateFlow<ChoreDetailUiState>(ChoreDetailUiState.Loading)
    val state: StateFlow<ChoreDetailUiState> = _state.asStateFlow()

    private val _action = MutableStateFlow(ActionState())
    val action: StateFlow<ActionState> = _action.asStateFlow()

    private val _photos = MutableStateFlow<List<PhotoFile>>(emptyList())
    val photos: StateFlow<List<PhotoFile>> = _photos.asStateFlow()

    // Every detail fetch writes a "viewed" audit row on the server (T11): fetch on open and explicit refresh only.
    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            when (val r = chores.detail(choreId)) {
                is ApiResult.Ok -> _state.value = ChoreDetailUiState.Content(r.value)
                is ApiResult.Failure -> _state.value = ChoreDetailUiState.Error(r.error.error)
                ApiResult.Unreachable -> _state.value = ChoreDetailUiState.Error("Can't reach server")
            }
        }
    }

    fun dismissMessage() = _action.update { it.copy(error = null, notice = null) }

    // After marking up a proof photo the parent is dropped into the rejection form (ChoreDetail handleMarkupSave).
    private val _rejectRequested = MutableStateFlow(false)
    val rejectRequested: StateFlow<Boolean> = _rejectRequested.asStateFlow()
    fun consumeRejectRequest() { _rejectRequested.value = false }

    /** Saves the edited picture. A marked-up proof photo becomes the new thumbnail; a reference photo gets an overlay. */
    fun saveMarkup(bytes: ByteArray, imageId: Int, fromProof: Boolean) {
        val photo = PhotoFile("markup_${System.currentTimeMillis()}.webp", bytes, "image/webp")
        run("Markup saved ✓", onOk = { if (fromProof) _rejectRequested.value = true }) {
            chores.addImage(choreId, photo, markupUploadFor(fromProof, imageId))
        }
    }

    fun addPhoto(p: PhotoFile) = _photos.update { it + p }
    /** One-photo devices: a new picture replaces the old one. */
    fun setPhoto(p: PhotoFile) { _photos.value = listOf(p) }
    fun removePhoto(index: Int) = _photos.update { list -> list.filterIndexed { i, _ -> i != index } }

    fun approve() = run("Approved ✓") { chores.approve(choreId) }

    fun reject(note: String) {
        validateReason(note)?.let { return fail(it) }
        run("Rejected") { chores.reject(choreId, note.trim()) }
    }

    fun adjust(units: BigDecimal, reason: String) {
        validateReason(reason)?.let { return fail(it) }
        if (units.signum() <= 0) return fail("Units must be greater than zero")
        run("Payment adjusted") { chores.adjust(choreId, unitsText(units), reason.trim()) }
    }

    fun acceptAdjustment() = run("Accepted ✓") { chores.acceptAdjustment(choreId) }

    /** Reschedule screen: POST /chores/:id/replace with just the schedule fields. */
    fun reschedule(due: java.time.Instant?, deadlineEnforced: Boolean, reminders: List<com.rtvance.commission.domain.Reminder>) =
        run("Rescheduled ✓") { chores.replaceChore(choreId, com.rtvance.commission.domain.buildRescheduleFields(due, deadlineEnforced, reminders), emptyList()) }

    /** [scope] is "one" or "all" and only sent for repeating chores. [onDeleted] runs after the server accepts. */
    fun delete(reason: String, scope: String?, onDeleted: () -> Unit) {
        if (reason.trim().length < 10) return fail("Minimum 10 characters required")
        run("Deleted", onOk = onDeleted, refreshAfter = false) { chores.deleteChore(choreId, reason, scope) }
    }

    fun comment(text: String) {
        if (text.isBlank()) return
        run("Comment added") { chores.comment(choreId, text.trim()) }
    }

    fun submit(units: BigDecimal, notes: String) {
        val c = (_state.value as? ChoreDetailUiState.Content)?.chore ?: return
        val shots = _photos.value
        if (!canSubmit(c, shots.size, inWindow(c, clock()), _action.value.busy)) return
        // Photos are kept until the server confirms, so a retry never needs them re-taken. A network error or timeout
        // does not mean the submit failed (the server may have saved it before the answer got lost), so check the chore.
        run("Submitted for approval ✓", onOk = { _photos.value = emptyList() }, confirmedAnyway = {
            (chores.detail(choreId) as? ApiResult.Ok)?.value?.status == "submitted"
        }) {
            chores.submit(choreId, unitsText(units), notes.trim().ifEmpty { null }, null, shots)
        }
    }

    private fun fail(message: String) = _action.update { it.copy(error = message) }

    /** One write at a time (double taps are ignored). Success announces the change and reloads. */
    private fun run(
        done: String, onOk: () -> Unit = {}, refreshAfter: Boolean = true,
        confirmedAnyway: (suspend () -> Boolean)? = null, call: suspend () -> ApiResult<Unit>,
    ) {
        if (_action.value.busy) return
        _action.value = ActionState(busy = true)
        viewModelScope.launch {
            val first = call()
            // No usable answer: ask the server what happened before showing an error.
            val r = if (first is ApiResult.Unreachable && confirmedAnyway?.invoke() == true) ApiResult.Ok(Unit) else first
            when (r) {
                is ApiResult.Ok -> {
                    _action.value = ActionState(notice = done)
                    onOk()
                    changes.notifyChanged()
                    if (refreshAfter) refresh()
                }
                is ApiResult.Failure -> _action.value = ActionState(error = r.error.error)
                ApiResult.Unreachable -> _action.value = ActionState(error = "Can't reach server")
            }
        }
    }
}
