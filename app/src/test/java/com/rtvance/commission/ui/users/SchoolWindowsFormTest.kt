package com.rtvance.commission.ui.users

import com.rtvance.commission.data.model.ManagedUser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolWindowsFormTest {
    private fun user(settings: String) =
        ManagedUser(id = 1, name = "Ariya", notificationSettings = Json.parseToJsonElement(settings) as JsonObject)

    @Test fun serverWindowsExceptionsAndYearEndLoadIntoTheForm() {
        val f = formFor(user("""{"school_windows":[{"days":[1,3],"start":"09:00","end":"15:00"},{"days":[6],"start":"10:00","end":"11:00"}],"school_exceptions":["2026-12-24"],"school_year_end":"2027-06-05"}"""))
        assertEquals(2, f.schoolWindows.size)
        assertEquals(setOf(1, 3), f.schoolWindows[0].days)
        assertEquals("09:00", f.schoolWindows[0].start)
        assertEquals(listOf("2026-12-24"), f.schoolExceptions)
        assertEquals("2027-06-05", f.schoolYearEnd)
    }

    @Test fun oldSingleSchoolTimesBecomeAWeekdayWindow() {
        val f = formFor(user("""{"school_start":"08:30","school_end":"14:00"}"""))
        assertEquals(listOf(SchoolWindow(setOf(1, 2, 3, 4, 5), "08:30", "14:00")), f.schoolWindows)
    }

    @Test fun saveBodyCarriesTheSameShapeTheServerReads() {
        val body = buildUserBody(
            UserForm(
                name = "Ariya",
                schoolWindows = listOf(SchoolWindow(setOf(3, 1), "08:00", "14:30")),
                schoolExceptions = listOf("2026-12-24", "2026-11-26"),
                schoolYearEnd = "",
            ),
        )
        val ns = body["notification_settings"]!!.jsonObject
        val w = ns["school_windows"]!!.jsonArray[0].jsonObject
        assertEquals(listOf(1, 3), w["days"]!!.jsonArray.map { it.jsonPrimitive.int }) // sorted
        assertEquals("14:30", w["end"]!!.jsonPrimitive.content)
        assertEquals(listOf("2026-11-26", "2026-12-24"), (ns["school_exceptions"] as JsonArray).map { it.jsonPrimitive.content })
        assertEquals(JsonNull, ns["school_year_end"]) // blank clears it
        assertTrue(!ns.containsKey("school_start"))
    }
}
