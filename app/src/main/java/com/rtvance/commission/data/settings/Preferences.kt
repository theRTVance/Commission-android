package com.rtvance.commission.data.settings

import com.rtvance.commission.domain.Tab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FontStyle(val id: String, val label: String, val sample: String) {
    DEFAULT("default", "Default", "The quick brown fox jumps over the lazy dog"),
    OPEN_DYSLEXIC("opendyslexic", "OpenDyslexic", "The quick brown fox jumps over the lazy dog"),
    CURSIVE("cursive", "Cursive", "The quick brown fox jumps over the lazy dog"),
    // The phone has neither Comic Sans nor Arial, so these ship open-licensed look-alikes (Comic Neue, Arimo).
    COMIC_SANS("comicsans", "Comic Sans (Comic Neue)", "Widely recommended for dyslexia"),
    ARIAL("arial", "Arial (Arimo)", "Plain, evenly-spaced, easy to read");

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** Per-device display preferences (not secrets, but the encrypted store is already there). */
class Preferences(private val store: KeyValueStore) {
    private val _font = MutableStateFlow(FontStyle.fromId(store.get(FONT_KEY)))
    val fontStyle: StateFlow<FontStyle> = _font.asStateFlow()

    fun setFontStyle(f: FontStyle) {
        store.put(FONT_KEY, f.id)
        _font.value = f
    }

    private val _tab = MutableStateFlow(Tab.entries.firstOrNull { it.name == store.get(TAB_KEY) } ?: Tab.CHORES)
    val defaultTab: StateFlow<Tab> = _tab.asStateFlow()

    fun setDefaultTab(t: Tab) {
        store.put(TAB_KEY, t.name)
        _tab.value = t
    }

    private val _dev = MutableStateFlow(store.get(DEV_KEY) == "true")
    val devMode: StateFlow<Boolean> = _dev.asStateFlow()

    fun setDevMode(on: Boolean) {
        store.put(DEV_KEY, on.toString())
        _dev.value = on
    }

    /** Grandpa Choragous (server-made voice) is the default; "system" uses the phone's own voice. */
    private val _grandpa = MutableStateFlow(store.get(VOICE_KEY) != "system")
    val grandpaVoice: StateFlow<Boolean> = _grandpa.asStateFlow()

    fun setGrandpaVoice(on: Boolean) {
        store.put(VOICE_KEY, if (on) "grandpa" else "system")
        _grandpa.value = on
    }

    /** Background alerts (WorkManager check every ~15 min). Off until the user turns them on. */
    private val _alerts = MutableStateFlow(store.get(ALERTS_KEY) == "true")
    val bgAlerts: StateFlow<Boolean> = _alerts.asStateFlow()

    fun setBgAlerts(on: Boolean) {
        store.put(ALERTS_KEY, on.toString())
        _alerts.value = on
        alertBaseline = null // switching on starts fresh: don't announce what was already waiting
    }

    /** The counts seen at the last background check (AlertCounts.encode()). */
    var alertBaseline: String?
        get() = store.get(BASELINE_KEY)
        set(v) = store.put(BASELINE_KEY, v)

    /** This install's FCM token, and whether the server accepted it (then push replaces the polling check). */
    var pushToken: String?
        get() = store.get(PUSH_TOKEN_KEY)
        set(v) = store.put(PUSH_TOKEN_KEY, v)
    var pushRegistered: Boolean
        get() = store.get(PUSH_OK_KEY) == "true"
        set(v) = store.put(PUSH_OK_KEY, v.toString())

    /** The signed-in user's notification_settings (JSON), kept so school hours can be checked offline. */
    var schoolSettings: String?
        get() = store.get(SCHOOL_KEY)
        set(v) = store.put(SCHOOL_KEY, v)

    /** Alerts that arrived during school hours, waiting for school to end (one line per alert, see HeldAlerts). */
    var heldAlerts: String?
        get() = store.get(HELD_KEY)
        set(v) = store.put(HELD_KEY, v)

    /** This device only takes one proof photo per chore (set by a parent in Settings, for tablets that run low on memory). */
    var onePhoto: Boolean
        get() = store.get(ONE_PHOTO_KEY) == "true"
        set(v) = store.put(ONE_PHOTO_KEY, v.toString())

    private companion object {
        const val ONE_PHOTO_KEY = "pref.onePhoto"
        const val SCHOOL_KEY = "alerts.school"
        const val HELD_KEY = "alerts.held"
        const val PUSH_TOKEN_KEY = "push.token"
        const val PUSH_OK_KEY = "push.registered"
        const val ALERTS_KEY = "pref.bgAlerts"
        const val BASELINE_KEY = "alerts.baseline"
        const val VOICE_KEY = "pref.ttsVoice"
        const val DEV_KEY = "pref.devMode"
        const val FONT_KEY = "pref.font"
        const val TAB_KEY = "pref.defaultTab"
    }
}
