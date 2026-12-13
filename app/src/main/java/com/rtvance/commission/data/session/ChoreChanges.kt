package com.rtvance.commission.data.session

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Fired after any write (approve, submit, ...) so every open list reloads. */
class ChoreChanges {
    private val _flow = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val flow: SharedFlow<Unit> = _flow.asSharedFlow()
    fun notifyChanged() { _flow.tryEmit(Unit) }
}
