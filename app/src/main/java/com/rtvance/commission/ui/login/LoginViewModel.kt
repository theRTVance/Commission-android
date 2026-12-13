package com.rtvance.commission.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.session.SessionUser
import com.rtvance.commission.data.model.PublicUser
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.AuthSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface LoginUiState {
    data object Loading : LoginUiState
    data object Unreachable : LoginUiState
    data class Profiles(val users: List<PublicUser>) : LoginUiState
    data class Pin(
        val user: PublicUser,
        val digits: String = "",
        val error: String? = null,
        val busy: Boolean = false,
    ) : LoginUiState
    data class SignedIn(val user: SessionUser) : LoginUiState
}

class LoginViewModel(private val auth: AuthSource) : ViewModel() {
    private val _state = MutableStateFlow<LoginUiState>(LoginUiState.Loading)
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    private var profiles: List<PublicUser> = emptyList()

    init { load() }

    fun retry() = load()

    private fun load() {
        _state.value = LoginUiState.Loading
        viewModelScope.launch {
            if (auth.checkReachable() !is ApiResult.Ok) {
                _state.value = LoginUiState.Unreachable
                return@launch
            }
            when (val me = auth.currentUser()) {
                is ApiResult.Ok -> me.value?.let {
                    _state.value = LoginUiState.SignedIn(SessionUser(it.id, it.name, it.role, it.ttsAvailable))
                    return@launch
                }
                ApiResult.Unreachable -> {
                    _state.value = LoginUiState.Unreachable
                    return@launch
                }
                is ApiResult.Failure -> Unit
            }
            when (val p = auth.profiles()) {
                is ApiResult.Ok -> {
                    profiles = p.value
                    _state.value = LoginUiState.Profiles(p.value)
                }
                else -> _state.value = LoginUiState.Unreachable
            }
        }
    }

    fun selectUser(user: PublicUser) {
        if (_state.value is LoginUiState.Profiles) _state.value = LoginUiState.Pin(user)
    }

    fun back() {
        val s = _state.value
        if (s is LoginUiState.Pin && !s.busy) _state.value = LoginUiState.Profiles(profiles)
    }

    fun pressDigit(c: Char) {
        val s = _state.value as? LoginUiState.Pin ?: return
        if (s.busy || s.digits.length >= PIN_LENGTH || !c.isDigit()) return
        val next = s.copy(digits = s.digits + c, error = null)
        _state.value = next
        if (next.digits.length == PIN_LENGTH) submit(next)
    }

    fun backspace() {
        val s = _state.value as? LoginUiState.Pin ?: return
        if (s.busy || s.digits.isEmpty()) return
        _state.value = s.copy(digits = s.digits.dropLast(1), error = null)
    }

    private fun submit(s: LoginUiState.Pin) {
        _state.value = s.copy(busy = true)
        viewModelScope.launch {
            when (val r = auth.login(s.user.id, s.digits)) {
                is ApiResult.Ok -> _state.value = LoginUiState.SignedIn(r.value.let { SessionUser(it.id, it.name, it.role, it.ttsAvailable) })
                is ApiResult.Failure -> _state.value = s.copy(digits = "", busy = false, error = r.error.error)
                ApiResult.Unreachable -> _state.value =
                    s.copy(digits = "", busy = false, error = "Can't reach server. Try again.")
            }
        }
    }

    companion object { const val PIN_LENGTH = 4 }
}
