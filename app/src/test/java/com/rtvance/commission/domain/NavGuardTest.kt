package com.rtvance.commission.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavGuardTest {
    @Test fun nonEmptyStackNeedsNoRecovery() {
        assertEquals(NavRecovery.NONE, navRecovery(stackEmpty = false, hadScreens = true, hasServer = true, signedIn = true))
    }

    @Test fun emptyBeforeFirstScreenIsIgnored() {
        assertEquals(NavRecovery.NONE, navRecovery(stackEmpty = true, hadScreens = false, hasServer = true, signedIn = true))
    }

    @Test fun emptiedStackGoesBackToChoresWhenSignedIn() {
        assertEquals(NavRecovery.CHORES, navRecovery(stackEmpty = true, hadScreens = true, hasServer = true, signedIn = true))
    }

    @Test fun emptiedStackGoesToLoginWhenSignedOut() {
        assertEquals(NavRecovery.LOGIN, navRecovery(stackEmpty = true, hadScreens = true, hasServer = true, signedIn = false))
    }

    @Test fun emptiedStackGoesToSetupWithoutAServer() {
        assertEquals(NavRecovery.SETUP, navRecovery(stackEmpty = true, hadScreens = true, hasServer = false, signedIn = true))
        assertEquals(NavRecovery.SETUP, navRecovery(stackEmpty = true, hadScreens = true, hasServer = false, signedIn = false))
    }

    @Test fun backPopsOnlyTheTopScreenAndNeverTheLast() {
        assertTrue(canPopBack(tappedScreenIsTop = true, hasScreenBelow = true))
        assertFalse(canPopBack(tappedScreenIsTop = false, hasScreenBelow = true)) // second tap on the screen sliding out
        assertFalse(canPopBack(tappedScreenIsTop = true, hasScreenBelow = false)) // would empty the stack: blank screen
    }
}
