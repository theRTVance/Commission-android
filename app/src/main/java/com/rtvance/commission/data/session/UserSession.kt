package com.rtvance.commission.data.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SessionUser(val id: Int, val name: String, val role: String, val ttsAvailable: Boolean = false) {
    val isParent: Boolean get() = role == "parent" || role == "admin"
}

/** Who is signed in right now; set by login, cleared on sign-out. */
class UserSession {
    private val _user = MutableStateFlow<SessionUser?>(null)
    val user: StateFlow<SessionUser?> = _user.asStateFlow()
    fun set(u: SessionUser?) { _user.value = u }
}
