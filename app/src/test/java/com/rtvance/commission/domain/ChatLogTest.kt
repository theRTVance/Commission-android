package com.rtvance.commission.domain

import com.rtvance.commission.data.model.ChoreNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ChatLogTest {
    private fun note(json: String) = ChoreNote(noteType = "ai_review", noteText = json)

    @Test fun chatLogEntriesBecomeCardsAndTheClipList() {
        val ai = parseAiReview(note("""{"verdict":"not_done","chat_log":[
            {"speaker":"timber_lakes","name":"Timber Lakes","image":"/characters/timber-lakes.jpg","text":"Not yet.","audio_url":"/uploads/audio/a.mp3"},
            {"speaker":"newcomer","name":"Someone New","image":"/characters/new.jpg","text":"Hi.","audio_url":null},
            {"speaker":"catcha","name":"Catcha","image":"/characters/catcha.jpg","text":"","audio_url":"/uploads/audio/c.mp3"}],
            "audio_playlist":[{"text":"old","url":"/old.mp3"}]}"""))
        assertNotNull(ai)
        assertEquals(listOf("timber_lakes", "newcomer"), ai!!.chatLog.map { it.speaker })
        assertEquals(listOf(SpeakItem("Not yet.", "/uploads/audio/a.mp3"), SpeakItem("Hi.", null)), aiPlaylist(ai))
    }

    @Test fun oldNotesWithoutChatLogKeepThePlaylist() {
        val ai = parseAiReview(note("""{"verdict":"done","audio_playlist":[{"text":"old","url":"/old.mp3","speaker":"grandpa_choreous"}]}"""))!!
        assertEquals(emptyList<ChatEntry>(), ai.chatLog)
        assertEquals(listOf(SpeakItem("old", "/old.mp3")), aiPlaylist(ai))
    }
}
