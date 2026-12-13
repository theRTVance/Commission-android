package com.rtvance.commission.data.settings

import com.rtvance.commission.domain.Tab
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferencesTest {
    @Test fun defaultsWhenNothingStored() {
        val p = Preferences(InMemoryKeyValueStore())
        assertEquals(FontStyle.DEFAULT, p.fontStyle.value)
        assertEquals(Tab.CHORES, p.defaultTab.value)
    }

    @Test fun choicesPersistAcrossInstances() {
        val store = InMemoryKeyValueStore()
        Preferences(store).apply { setFontStyle(FontStyle.OPEN_DYSLEXIC); setDefaultTab(Tab.HUB) }
        val again = Preferences(store)
        assertEquals(FontStyle.OPEN_DYSLEXIC, again.fontStyle.value)
        assertEquals(Tab.HUB, again.defaultTab.value)
    }

    @Test fun developerModeIsOffUntilSwitchedOnAndPersists() {
        val store = InMemoryKeyValueStore()
        assertEquals(false, Preferences(store).devMode.value)
        Preferences(store).setDevMode(true)
        assertEquals(true, Preferences(store).devMode.value)
    }

    @Test fun unknownStoredValuesFallBack() {
        val store = InMemoryKeyValueStore().apply { put("pref.font", "removed-font"); put("pref.defaultTab", "NOPE") }
        val p = Preferences(store)
        assertEquals(FontStyle.DEFAULT, p.fontStyle.value)
        assertEquals(Tab.CHORES, p.defaultTab.value)
    }
}
