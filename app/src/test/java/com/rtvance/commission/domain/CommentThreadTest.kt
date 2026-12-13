package com.rtvance.commission.domain

import com.rtvance.commission.data.model.ChoreNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommentThreadTest {
    private fun note(id: Int, type: String, text: String, at: String, user: Int? = null, author: String? = null) =
        ChoreNote(id = id, userId = user, noteText = text, noteType = type, createdAt = at, authorName = author)

    @Test fun commentsRejectionsAndCharacterCommentsShareOneListOldestFirst() {
        val notes = listOf(
            note(3, "character_comment", "{}", "2026-11-08T10:03:00Z"),
            note(1, "comment", "a", "2026-11-08T10:01:00Z"),
            note(4, "ai_review", "{}", "2026-11-08T10:00:00Z"),
            note(2, "rejection", "no", "2026-11-08T10:02:00Z"),
            note(5, "task", "t", "2026-11-08T10:00:30Z"),
        )
        assertEquals(listOf(1, 2, 3), commentThread(notes).map { it.id })
    }

    @Test fun catchaCommentShowsHisTextAndClipNeverTheJson() {
        val n = note(9, "character_comment", """{"speaker":"catcha","name":"Catcha","image":"/characters/catcha.jpg","text":"Nice!","audio_url":"/uploads/audio/c.mp3"}""", "x")
        val c = parseCharacterComment(n)!!
        assertEquals("Catcha", c.name)
        assertEquals("Nice!", c.text)
        assertEquals("/uploads/audio/c.mp3", c.audioUrl)
        assertNull(parseCharacterComment(note(10, "character_comment", "not json", "x")))
        assertNull(parseCharacterComment(note(11, "character_comment", """{"text":""}""", "x")))
    }

    @Test fun cardNotesShowCatchasWordsNeverTheJson() {
        val json = """{"speaker":"catcha","name":"Catcha","text":"I did it twice","audio_url":"/c.mp3"}"""
        assertEquals("Catcha: I did it twice", noteLine(note(1, "character_comment", json, "x")))
        assertNull(noteLine(note(2, "character_comment", "not json", "x")))
        assertEquals("🚫 Rejected: Redo", noteLine(note(3, "rejection", "Redo", "x")))
        assertEquals("hello", noteLine(note(4, "comment", "hello", "x")))
        assertNull(noteLine(note(5, "comment", "  ", "x")))
    }

    @Test fun writerIsTheAuthorNameElseTheAssigneeWhenTheNoteIsTheirs() {
        assertEquals("RT", writerFirstName(note(1, "comment", "a", "x", user = 1, author = "RT Vance"), 7, "KenaDee Vance"))
        assertEquals("KenaDee", writerFirstName(note(2, "comment", "a", "x", user = 7), 7, "KenaDee Vance"))
        assertNull(writerFirstName(note(3, "comment", "a", "x", user = 1), 7, "KenaDee Vance"))
    }

    @Test fun readerAndPayAmountComeFromTheServer() {
        val n = com.rtvance.commission.data.model.ApiJson.decodeFromString(ChoreNote.serializer(),
            """{"id":1,"note_text":"hi","note_type":"comment","read_by":{"speaker":"timber_lakes","name":"Timber Lakes","image":"/characters/timber-lakes.jpg"}}""")
        assertEquals("timber_lakes", n.readBy?.speaker)
        val c = com.rtvance.commission.data.model.ApiJson.decodeFromString(com.rtvance.commission.data.model.Chore.serializer(),
            """{"id":2,"is_paid_chore":true,"base_units":"2","rate_per_unit":"1.00","pay_amount":3.5}""")
        assertEquals(java.math.BigDecimal("3.5"), choreAmount(c))
    }
}
