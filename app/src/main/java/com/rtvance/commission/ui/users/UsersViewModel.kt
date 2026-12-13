package com.rtvance.commission.ui.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.UserSource
import com.rtvance.commission.domain.validateUserForm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

val AVATAR_COLORS = listOf("#7c3aed", "#2563eb", "#0891b2", "#059669", "#d97706", "#dc2626", "#db2777", "#6d28d9")

data class UserForm(
    val name: String = "",
    val email: String = "",
    val role: String = "child",
    val pin: String = "",
    val confirmPin: String = "",
    val avatarColor: String = AVATAR_COLORS.first(),
    val isActive: Boolean = true,
    val preferredPayday: Int? = null,
    val sleepStart: String = "21:00",
    val sleepEnd: String = "07:00",
    val schoolWindows: List<SchoolWindow> = listOf(SchoolWindow()),
    /** No-school days (yyyy-MM-dd): notifications stay on. */
    val schoolExceptions: List<String> = emptyList(),
    /** Optional last day of the school year (yyyy-MM-dd), blank when unset. */
    val schoolYearEnd: String = "",
    val blockSchool: Boolean = true,
)

/** One school-hours window: days are 0=Sunday..6=Saturday (the server's school_windows shape). */
data class SchoolWindow(val days: Set<Int> = setOf(1, 2, 3, 4, 5), val start: String = "08:00", val end: String = "14:30")

fun formFor(u: ManagedUser?) = if (u == null) UserForm() else UserForm(
    name = u.name, email = u.email.orEmpty(), role = u.role,
    avatarColor = u.avatarColor ?: AVATAR_COLORS.first(), isActive = u.isActive, preferredPayday = u.preferredPayday,
    sleepStart = u.setting("sleep_start") ?: "21:00", sleepEnd = u.setting("sleep_end") ?: "07:00",
    schoolWindows = schoolWindowsOf(u),
    schoolExceptions = (u.notificationSettings?.get("school_exceptions") as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
    schoolYearEnd = u.setting("school_year_end").orEmpty(),
    blockSchool = u.notificationSettings?.get("school_notifications_blocked")?.jsonPrimitive?.booleanOrNull != false,
)

/** school_windows when the server has them, else the old single school_start / school_end as a Mon-Fri window (as the PWA does). */
private fun schoolWindowsOf(u: ManagedUser): List<SchoolWindow> {
    val arr = u.notificationSettings?.get("school_windows") as? JsonArray
    if (arr != null) return arr.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        SchoolWindow(
            days = (o["days"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }?.toSet().orEmpty(),
            start = o["start"]?.jsonPrimitive?.contentOrNull ?: "08:00",
            end = o["end"]?.jsonPrimitive?.contentOrNull ?: "14:30",
        )
    }
    return listOf(SchoolWindow(start = u.setting("school_start") ?: "08:00", end = u.setting("school_end") ?: "14:30"))
}

private fun ManagedUser.setting(key: String): String? = notificationSettings?.get(key)?.jsonPrimitive?.contentOrNull

/** Body for POST/PATCH /users. A blank PIN is left out so an edit keeps the existing one. */
fun buildUserBody(f: UserForm): JsonObject = buildJsonObject {
    put("name", JsonPrimitive(f.name.trim()))
    put("email", if (f.email.isBlank()) JsonNull else JsonPrimitive(f.email.trim()))
    put("role", JsonPrimitive(f.role))
    put("avatar_color", JsonPrimitive(f.avatarColor))
    put("is_active", JsonPrimitive(f.isActive))
    put("preferred_payday", if (f.role == "child" && f.preferredPayday != null) JsonPrimitive(f.preferredPayday) else JsonNull)
    put("notification_settings", buildJsonObject {
        put("sleep_start", JsonPrimitive(f.sleepStart)); put("sleep_end", JsonPrimitive(f.sleepEnd))
        put("school_windows", JsonArray(f.schoolWindows.map { w ->
            buildJsonObject {
                put("days", JsonArray(w.days.sorted().map { JsonPrimitive(it) }))
                put("start", JsonPrimitive(w.start)); put("end", JsonPrimitive(w.end))
            }
        }))
        put("school_exceptions", JsonArray(f.schoolExceptions.sorted().map { JsonPrimitive(it) }))
        put("school_year_end", if (f.schoolYearEnd.isBlank()) JsonNull else JsonPrimitive(f.schoolYearEnd))
        put("school_notifications_blocked", JsonPrimitive(f.blockSchool))
    })
    if (f.pin.isNotBlank()) put("pin", JsonPrimitive(f.pin))
}

data class UsersState(
    val loading: Boolean = true,
    val users: List<ManagedUser> = emptyList(),
    val error: String? = null,
    val saving: Boolean = false,
    val formError: String? = null,
)

class UsersViewModel(private val source: UserSource) : ViewModel() {
    private val _state = MutableStateFlow(UsersState())
    val state: StateFlow<UsersState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            when (val r = source.users()) {
                is ApiResult.Ok -> _state.update { it.copy(loading = false, users = r.value, error = null) }
                is ApiResult.Failure -> _state.update { it.copy(loading = false, error = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(loading = false, error = "Can't reach server") }
            }
        }
    }

    fun clearFormError() = _state.update { it.copy(formError = null) }

    /** [editId] null creates a user. [onDone] runs only after the server accepted the change. */
    fun save(editId: Int?, form: UserForm, onDone: () -> Unit) {
        if (_state.value.saving) return
        validateUserForm(form.name, form.pin, form.confirmPin, isEdit = editId != null)?.let { msg ->
            _state.update { it.copy(formError = msg) }
            return
        }
        _state.update { it.copy(saving = true, formError = null) }
        viewModelScope.launch {
            val body = buildUserBody(form)
            val r: ApiResult<Unit> =
                if (editId == null) when (val c = source.create(body)) {
                    is ApiResult.Ok -> ApiResult.Ok(Unit)
                    is ApiResult.Failure -> c
                    ApiResult.Unreachable -> ApiResult.Unreachable
                } else source.update(editId, body)
            when (r) {
                is ApiResult.Ok -> { _state.update { it.copy(saving = false) }; refresh(); onDone() }
                is ApiResult.Failure -> _state.update { it.copy(saving = false, formError = r.error.error) }
                ApiResult.Unreachable -> _state.update { it.copy(saving = false, formError = "Can't reach server") }
            }
        }
    }
}
