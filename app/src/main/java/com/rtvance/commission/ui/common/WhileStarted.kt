package com.rtvance.commission.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope

/**
 * A polling loop that runs only while the screen is visible: it stops when the app goes to the background and starts again
 * (running its first pass at once) when it comes back. Saves battery and server calls on the kids' tablets.
 */
@Composable
fun WhileStarted(key: Any? = Unit, block: suspend CoroutineScope.() -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(key, owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED, block) }
}
