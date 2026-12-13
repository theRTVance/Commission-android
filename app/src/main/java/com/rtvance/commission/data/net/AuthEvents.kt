package com.rtvance.commission.data.net

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface AuthEvent {
    data object SessionExpired : AuthEvent
    data object DeviceRequired : AuthEvent
}

/** Global bus; no replay so a new collector never sees a stale event. */
class AuthEvents {
    private val _flow = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 16)
    val flow: SharedFlow<AuthEvent> = _flow.asSharedFlow()
    fun emit(e: AuthEvent) { _flow.tryEmit(e) }
}
