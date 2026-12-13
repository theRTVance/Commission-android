package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreNote
import com.rtvance.commission.data.model.Prerequisite
import com.rtvance.commission.data.model.ReadBy
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TtsRulesTest {
    private val zone = ZoneId.of("UTC")

    @Test fun systemVoiceReadsCurrencyAsDaddyDollars() {
        assertEquals("Pays 3 Daddy Dollars today", ttsText("Pays ₢3.00 today"))
        assertEquals("3.50 Daddy Dollars", ttsText("₢3.50"))
        assertEquals("12 Daddy Dollars", ttsText("₢12"))
    }

    @Test fun legacyHashUrlsAreNotTrusted() {
        assertNull(trustedTtsUrl("/api/tts/chc-" + "a".repeat(64) + "-v0.mp3"))
        assertNull(trustedTtsUrl(" "))
        assertEquals("/api/tts/clean-name.mp3", trustedTtsUrl("/api/tts/clean-name.mp3"))
    }

    private fun note(type: String, text: String) = ChoreNote(noteType = type, noteText = text)

    @Test fun cardPlaylistOrderIsChoreNotesAiThenOtherNotes() {
        val ai = """{"verdict":"done","speech":"Good","audio_playlist":[{"text":"one","url":"/a.mp3"},{"text":"two","url":null}]}"""
        val c = Chore(
            id = 1, taskName = "Dishes", taskAudioText = "Dishes. Pays 3", taskAudioUrl = "/main.mp3", notesAudioUrl = "/n.mp3",
            notes = listOf(note("task", "Use soap"), note("ai_review", ai), note("rejection", "Redo it"), note("comment", ""), ChoreNote(noteType = "character_comment", noteText = """{"text":"Nice","audio_url":"/c.mp3"}""")),
        )
        val list = choreCardPlaylist(c, "₢3.00", zone)
        assertEquals(
            listOf(SpeakItem("Dishes. Pays 3", "/main.mp3"), SpeakItem("Use soap", "/n.mp3"), SpeakItem("one", "/a.mp3"), SpeakItem("two", null), SpeakItem("Rejected: Redo it", null), SpeakItem("Nice", "/c.mp3")),
            list,
        )
    }

    @Test fun cardFallbackTextNamesPayAndWeekday() {
        // 2026-11-06 is a Friday
        val paid = Chore(id = 1, taskName = "Trash", isPaidChore = true, dueDate = "2026-11-06T17:00:00Z")
        assertEquals("Trash. Pays ₢2.00. Due Friday", choreCardPlaylist(paid, "₢2.00", zone).single().text)
        val unpaid = Chore(id = 2, taskName = "Trash", isPaidChore = false)
        assertEquals("Trash. Unpaid", choreCardPlaylist(unpaid, "Unpaid", zone).single().text)
    }

    @Test fun detailPlaylistReadsTheChoreThenTheReviewThenEveryCommentWithItsOwnReader() {
        val ai = """{"verdict":"done","chat_log":[{"speaker":"timber_lakes","name":"Timber","text":"Looks good","audio_url":"/t.mp3"}]}"""
        val timber = ReadBy("timber_lakes", "Timber Lakes", "/characters/timber-lakes.jpg")
        val c = Chore(
            id = 1, taskName = "Vacuum", isPaidChore = true,
            notes = listOf(
                ChoreNote(id = 1, noteType = "comment", noteText = "Do corners", createdAt = "2026-11-08T10:01:00Z", readBy = timber),
                note("ai_review", ai),
                ChoreNote(id = 2, noteType = "character_comment", noteText = """{"text":"Go Timber","audio_url":"/c.mp3"}""", createdAt = "2026-11-08T10:02:00Z"),
                ChoreNote(id = 3, noteType = "rejection", noteText = "Missed corners", createdAt = "2026-11-08T10:03:00Z"),
            ),
        )
        assertEquals(
            listOf(
                SpeakItem("Vacuum. Payment: ₢4.00. Status: Rejected"), SpeakItem("Looks good", "/t.mp3"),
                SpeakItem("Do corners", null, "timber_lakes"), SpeakItem("Go Timber", "/c.mp3"), SpeakItem("Rejected: Missed corners", null, null),
            ),
            choreDetailPlaylist(c, "₢4.00", "Rejected"),
        )
        val unpaid = c.copy(isPaidChore = false, notes = null)
        assertEquals("Vacuum. Status: Assigned", choreDetailPlaylist(unpaid, "x", "Assigned").single().text)
    }

    @Test fun aiPlaylistPrefersTheClipsThenFallsBackToTheSingleSpeech() {
        val clips = parseAiReview(note("ai_review", """{"verdict":"done","speech":"all","audio_playlist":[{"text":"a","url":"/a"}]}"""))!!
        assertEquals(listOf(SpeakItem("a", "/a")), aiPlaylist(clips))
        val old = parseAiReview(note("ai_review", """{"verdict":"done","speech":"all","audio_url":"/all.mp3"}"""))!!
        assertEquals(listOf(SpeakItem("all", "/all.mp3")), aiPlaylist(old))
        assertEquals(emptyList<SpeakItem>(), aiPlaylist(AiReview("done", "")))
    }

    @Test fun prerequisiteSpeech() {
        val done = Prerequisite(taskName = "Dishes", status = "paid")
        val open = Prerequisite(taskName = "Trash", status = "assigned")
        assertEquals("All required chores are complete. This chore required: Dishes — done.", prereqSpeech(listOf(done)))
        assertEquals("This chore requires Dishes — done, Trash — not yet done.", prereqSpeech(listOf(done, open)))
    }

    @Test fun badgeShowsOnlyWhileTheVoiceServerIsWorking() {
        assertNull(ttsBadgeLabel(false, true, true, 3, 50))
        assertNull(ttsBadgeLabel(true, false, false, 0, 0))
        assertEquals("Grandpa warming up…", ttsBadgeLabel(true, true, false, 0, 0))
        assertEquals("40%", ttsBadgeLabel(true, true, true, 0, 40)) // busy beats starting
        assertEquals("40% +2", ttsBadgeLabel(true, false, true, 2, 40))
        assertEquals("+2", ttsBadgeLabel(true, false, false, 2, 0))
    }

    @Test fun preCacheUsesBackendScriptsAndFallsBackToTheName() {
        val a = Chore(id = 1, taskName = "Dishes", taskAudioText = "Dishes. Pays 3", notesAudioText = "Use soap")
        val b = Chore(id = 2, taskName = "Trash")
        assertEquals(listOf("Dishes. Pays 3", "Use soap", "Trash"), preCacheTexts(listOf(a, b)))
    }
}
