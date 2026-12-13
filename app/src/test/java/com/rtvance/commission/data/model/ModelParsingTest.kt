package com.rtvance.commission.data.model

import com.rtvance.commission.data.net.parseApiError
import java.time.Instant
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelParsingTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test fun parsesFullChore() {
        val c = ApiJson.decodeFromString(Chore.serializer(), res("chore_full.json"))
        assertEquals(42, c.id)
        assertEquals("payment_adjusted", c.status)
        assertEquals("1.00", c.baseUnits)
        assertEquals("2.5", c.adjustedUnits)
        assertEquals(listOf(1, 3, 5), c.repeatDays)
        assertEquals(Instant.parse("2026-11-05T06:30:00Z"), c.dueInstant)
        assertEquals(LocalTime.of(19, 0), c.windowEndTime)
        assertEquals(2, c.images!!.size)
        assertEquals("42/proof/a.webp", c.images!![0].imagePath)
        assertEquals("ai_review", c.notes!![1].noteType)
        assertNull(c.notes!![1].userId)
        assertEquals("Set table", c.prerequisites!![0].subPrereqs!![0].taskName)
    }

    @Test fun parsesMinimalChoreWithNumbersAndNulls() {
        val c = ApiJson.decodeFromString(Chore.serializer(), res("chore_minimal.json"))
        assertEquals("1", c.baseUnits)
        assertEquals("0.5", c.ratePerUnit)
        assertNull(c.dueInstant)
        assertNull(c.windowEndTime)
        assertNull(c.assignedUserName)
        assertTrue(c.images.orEmpty().isEmpty())
        assertTrue(c.notes.orEmpty().isEmpty())
    }

    @Test fun parsesLoginAndProfiles() {
        val l = ApiJson.decodeFromString(
            LoginResponse.serializer(),
            """{"id":3,"name":"Sam","role":"child","avatar_color":"#abc","tts_available":true}""",
        )
        assertEquals("child", l.role)
        assertTrue(l.ttsAvailable)
        val users = ApiJson.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(PublicUser.serializer()),
            """[{"id":1,"name":"Mom","role":"parent","avatar_color":null}]""",
        )
        assertNull(users[0].avatarColor)
    }

    @Test fun parsesMeWithCamelCaseSettings() {
        val m = ApiJson.decodeFromString(
            MeResponse.serializer(),
            """{"id":1,"name":"Mom","email":null,"role":"parent","notificationSettings":{"sleep_start":"21:00"},"tts_available":false}""",
        )
        assertNotNull(m.notificationSettings)
    }

    @Test fun parsesErrorBody() {
        val e = parseApiError(429, """{"error":"Account locked. Try again in 14 minute(s)."}""")
        assertEquals(429, e.status)
        assertEquals("Account locked. Try again in 14 minute(s).", e.error)
        val bad = parseApiError(500, "<html>boom</html>")
        assertEquals("Request failed (500)", bad.error)
    }

    @Test fun schoolConflictErrorCarriesTheFlagAndTimes() {
        val e = parseApiError(409, """{"error":"School time","school_conflict":true,"times":["2026-11-09T16:00:00Z"]}""")
        assertTrue(e.schoolConflict)
        assertEquals(listOf("2026-11-09T16:00:00Z"), e.schoolTimes)
        assertFalse(parseApiError(409, """{"error":"Duplicate chore"}""").schoolConflict)
    }

    @Test fun schoolTestPushErrorIsFlagged() {
        val e = parseApiError(409, """{"error":"School time","school":true}""")
        assertTrue(e.school)
        assertFalse(parseApiError(409, """{"error":"x"}""").school)
    }

    @Test fun lateFlagsParseAndDefaultOff() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val c = json.decodeFromString(com.rtvance.commission.data.model.Chore.serializer(), """{"id":1,"late_unpaid":true,"submitted_late":true}""")
        assertTrue(c.lateUnpaid && c.submittedLate)
        val d = json.decodeFromString(com.rtvance.commission.data.model.Chore.serializer(), """{"id":2}""")
        assertFalse(d.lateUnpaid || d.submittedLate)
    }
}
