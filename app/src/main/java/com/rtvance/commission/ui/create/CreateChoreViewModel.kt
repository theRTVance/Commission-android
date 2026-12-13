package com.rtvance.commission.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.repo.UserSource
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.domain.ChoreDraft
import com.rtvance.commission.domain.RepeatType
import com.rtvance.commission.domain.buildChoreFields
import com.rtvance.commission.domain.choreDraftError
import com.rtvance.commission.domain.draftFromChore
import com.rtvance.commission.domain.draftFromTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val MAX_REFERENCE_PHOTOS = 21

data class CreateChoreState(
    val users: List<ManagedUser> = emptyList(),
    val usersError: String? = null,
    val draft: ChoreDraft = ChoreDraft(),
    val photos: List<PhotoFile> = emptyList(),
    val saving: Boolean = false,
    val error: String? = null,
    /** Set in edit mode once the saved chore has loaded. */
    val editing: Chore? = null,
    val loadingEdit: Boolean = false,
    /** Edit of a repeating chore: ask "just this one / all future" before saving. */
    val askScope: Boolean = false,
    /** 0 = none; 1 and 2 are the two "could get detention" confirmations after the server reported a school conflict. */
    val schoolStep: Int = 0,
    val schoolTimes: List<String> = emptyList(),
    val prereqCandidates: List<Chore> = emptyList(),
    /** Edit of a repeating chore: the schedule as loaded (type, weekdays), to tell whether the user changed it. */
    val originalRepeat: Pair<RepeatType, Set<Int>>? = null,
    /** Repeating chore with AI review on: the approved proof photos the AI compares against, loaded after the chore. */
    val examples: com.rtvance.commission.data.model.ExamplesResponse? = null,
    val examplesBusy: Boolean = false,
) {
    /** True when the edited repeating chore's type or weekdays differ from what was loaded (applies to the whole series). */
    val scheduleChanged: Boolean get() = originalRepeat != null && originalRepeat != (draft.repeat to if (draft.repeat == RepeatType.WEEKLY) draft.weekDays else emptySet())
    val assignee: ManagedUser? get() = users.firstOrNull { it.id == draft.assigneeId }
    val isEdit: Boolean get() = editing != null || loadingEdit
}

class CreateChoreViewModel(
    private val chores: ChoreSource,
    private val users: UserSource,
    private val changes: ChoreChanges,
    private val editId: Int? = null,
    template: com.rtvance.commission.data.model.PredefinedChore? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(
        CreateChoreState(loadingEdit = editId != null, draft = template?.let(::draftFromTemplate) ?: ChoreDraft()),
    )
    val state: StateFlow<CreateChoreState> = _state.asStateFlow()

    init {
        loadUsers()
        if (editId != null) loadEditTarget(editId)
    }

    fun loadUsers() {
        viewModelScope.launch {
            when (val r = users.users()) {
                is ApiResult.Ok -> _state.value = _state.value.copy(
                    users = r.value.filter { it.role != "kiosk" && it.isActive }, usersError = null,
                )
                is ApiResult.Failure -> _state.value = _state.value.copy(usersError = r.error.error)
                ApiResult.Unreachable -> _state.value = _state.value.copy(usersError = "Can't reach server")
            }
        }
    }

    private fun loadEditTarget(id: Int) {
        viewModelScope.launch {
            when (val r = chores.detail(id)) {
                is ApiResult.Ok -> {
                    var draft = draftFromChore(r.value)
                    // A weekly chore is one chain per weekday; the edit screen opens on one of them but must show all the days.
                    if (draft.repeat == RepeatType.WEEKLY) {
                        val series = (chores.repeating() as? ApiResult.Ok)?.value?.let { all -> seriesEntryFor(r.value, all) }
                        series?.repeatDays?.takeIf { it.isNotEmpty() }?.let { draft = draft.copy(weekDays = it.toSet()) }
                    }
                    val original: Pair<RepeatType, Set<Int>>? = if (draft.repeat == RepeatType.NONE) null
                    else draft.repeat to if (draft.repeat == RepeatType.WEEKLY) draft.weekDays else emptySet()
                    _state.value = _state.value.copy(editing = r.value, loadingEdit = false, draft = draft, originalRepeat = original)
                    if (draft.repeat != RepeatType.NONE) loadExamples()
                }
                is ApiResult.Failure -> _state.value = _state.value.copy(loadingEdit = false, error = r.error.error)
                ApiResult.Unreachable -> _state.value = _state.value.copy(loadingEdit = false, error = "Can't reach server")
            }
        }
    }

    /** ChoreCreator's "+ Add requirement": every assigned chore except this one. */
    fun loadPrereqCandidates() {
        viewModelScope.launch {
            (chores.chores("assigned") as? ApiResult.Ok)?.let { r ->
                _state.value = _state.value.copy(prereqCandidates = r.value.filter { it.id != editId })
            }
        }
    }

    fun edit(change: (ChoreDraft) -> ChoreDraft) {
        _state.value = _state.value.copy(draft = change(_state.value.draft), error = null)
    }

    fun addPhoto(p: PhotoFile) {
        if (_state.value.photos.size < MAX_REFERENCE_PHOTOS) _state.value = _state.value.copy(photos = _state.value.photos + p)
    }

    /** Markup of a new photo is added as one more photo (ChoreCreator handleMarkupSave, !isExisting). */
    fun addMarkup(bytes: ByteArray) = addPhoto(PhotoFile("markup_${System.currentTimeMillis()}.webp", bytes, "image/webp"))

    /** Markup of a photo already saved on the chore uploads right away (ChoreCreator handleMarkupSave, isExisting). */
    fun saveExistingMarkup(bytes: ByteArray) {
        val id = editId ?: return
        viewModelScope.launch {
            val photo = PhotoFile("markup_${System.currentTimeMillis()}.webp", bytes, "image/webp")
            when (val r = chores.addImage(id, photo, com.rtvance.commission.domain.MarkupUpload("markup", null, null))) {
                is ApiResult.Ok -> Unit
                is ApiResult.Failure -> _state.value = _state.value.copy(error = r.error.error)
                ApiResult.Unreachable -> _state.value = _state.value.copy(error = "Can't reach server")
            }
        }
    }

    /** Removes a saved reference photo from the chore (the whole series when it repeats) and drops it from the screen. */
    fun deleteSavedPhoto(imageId: Int) {
        val id = editId ?: return
        viewModelScope.launch {
            when (val r = chores.deleteImage(id, imageId)) {
                is ApiResult.Ok -> _state.value = _state.value.let { s ->
                    s.copy(editing = s.editing?.let { e -> e.copy(images = e.images?.filter { it.id != imageId }) })
                }
                is ApiResult.Failure -> _state.value = _state.value.copy(error = r.error.error)
                ApiResult.Unreachable -> _state.value = _state.value.copy(error = "Can't reach server")
            }
        }
    }

    fun loadExamples() {
        val id = editId ?: return
        viewModelScope.launch { applyExamples(chores.examples(id)) }
    }

    /** Applied right away, not on Save: [keep] stays selected, [add] are candidate image ids; everything else is removed. */
    fun setExamples(keep: List<Int>, add: List<Int>) {
        val id = editId ?: return
        _state.value = _state.value.copy(examplesBusy = true)
        viewModelScope.launch { applyExamples(chores.setExamples(id, keep, add)) }
    }

    private fun applyExamples(r: ApiResult<com.rtvance.commission.data.model.ExamplesResponse>) {
        _state.value = when (r) {
            is ApiResult.Ok -> _state.value.copy(examples = r.value, examplesBusy = false)
            is ApiResult.Failure -> _state.value.copy(error = r.error.error, examplesBusy = false)
            ApiResult.Unreachable -> _state.value.copy(error = "Can't reach server", examplesBusy = false)
        }
    }

    fun removePhoto(index: Int) {
        _state.value = _state.value.copy(photos = _state.value.photos.filterIndexed { i, _ -> i != index })
    }

    fun dismissScope() { _state.value = _state.value.copy(askScope = false) }

    /** Cancelling at either school confirmation creates nothing. */
    fun cancelSchool() { _state.value = _state.value.copy(schoolStep = 0, schoolTimes = emptyList()) }
    fun nextSchoolStep(onDone: () -> Unit) {
        val s = _state.value
        if (s.schoolStep == 1) _state.value = s.copy(schoolStep = 2)
        else { _state.value = s.copy(schoolStep = 0); save(confirmSchool = true, onDone = onDone) }
    }

    /** [scope] is "one" or "all" and only matters when editing a repeating chore. */
    fun save(scope: String? = null, confirmSchool: Boolean = false, onDone: () -> Unit) {
        val s = _state.value
        if (s.saving) return
        val role = s.assignee?.role ?: "child"
        choreDraftError(s.draft, role)?.let { _state.value = s.copy(error = it); return }
        val editing = s.editing
        val repeating = editing?.repeatType?.let { it.isNotBlank() && it != "none" } == true
        // Editing a repeating chore always asks: just this one, or all of them (the answer is sent as the scope).
        val series = scope
        if (editing != null && repeating && series == null) { _state.value = s.copy(askScope = true); return }
        _state.value = s.copy(saving = true, error = null, askScope = false)
        viewModelScope.launch {
            val r = if (editing != null) chores.replaceChore(editing.id, buildChoreFields(s.draft, edit = true, scope = series, sendRepeat = !repeating || (series == "all" && s.scheduleChanged)), s.photos)
            else chores.createChore(buildChoreFields(s.draft, confirmSchool = confirmSchool), s.photos)
            when (r) {
                is ApiResult.Ok -> {
                    _state.value = _state.value.copy(saving = false)
                    changes.notifyChanged()
                    onDone()
                }
                is ApiResult.Failure ->
                    if (r.error.schoolConflict) _state.value = _state.value.copy(saving = false, schoolStep = 1, schoolTimes = r.error.schoolTimes)
                    else _state.value = _state.value.copy(saving = false, error = r.error.error)
                ApiResult.Unreachable -> _state.value = _state.value.copy(saving = false, error = "Can't reach server")
            }
        }
    }
}

/**
 * The Repeating-list entry for [c]. The chore opened from a detail screen is often an instance, or another weekday's chain,
 * so match by series_id first; the root ids are only a fallback for a chore that does not report one.
 */
fun seriesEntryFor(c: Chore, all: List<com.rtvance.commission.data.model.RepeatingChore>): com.rtvance.commission.data.model.RepeatingChore? {
    c.seriesId?.takeIf { it.isNotBlank() }?.let { sid -> all.firstOrNull { it.seriesId == sid }?.let { return it } }
    val root = c.parentChoreId?.toIntOrNull() ?: c.id
    return all.firstOrNull { e -> e.id == root || root in e.rootIds || c.id in e.rootIds }
}
