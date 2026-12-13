package com.rtvance.commission.domain

/** Where to send the app when its screen stack has gone empty: an empty NavHost draws nothing, just the blank background. */
enum class NavRecovery { NONE, SETUP, LOGIN, CHORES }

/**
 * [hadScreens] keeps the guard quiet while the NavHost is still being built (the stack starts empty for a moment).
 * Signed in goes straight back to the chore list; otherwise Login (or Setup when no server is chosen yet).
 */
fun navRecovery(stackEmpty: Boolean, hadScreens: Boolean, hasServer: Boolean, signedIn: Boolean): NavRecovery = when {
    !stackEmpty || !hadScreens -> NavRecovery.NONE
    !hasServer -> NavRecovery.SETUP
    signedIn -> NavRecovery.CHORES
    else -> NavRecovery.LOGIN
}

/**
 * A Back/✕ tap may pop only the screen that is on top, and never the last screen. A second tap that lands on a screen
 * already sliding out (it stays tappable during the exit animation) would otherwise pop the chore list too and empty the stack.
 */
fun canPopBack(tappedScreenIsTop: Boolean, hasScreenBelow: Boolean): Boolean = tappedScreenIsTop && hasScreenBelow
