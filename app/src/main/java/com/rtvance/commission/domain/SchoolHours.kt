package com.rtvance.commission.domain

import java.time.ZonedDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Is [now] inside one of the user's school windows? Mirrors the server's isSchoolTime (utils/notifications.js):
 * school_notifications_blocked must be on, no-school dates and dates after school_year_end never block, and the
 * old school_start / school_end pair counts as a Mon-Fri window. Days are 0=Sunday..6=Saturday.
 */
fun isSchoolTime(settings: JsonObject?, now: ZonedDateTime): Boolean {
    if (settings == null) return false
    if (settings["school_notifications_blocked"]?.jsonPrimitive?.booleanOrNull != true) return false
    val ymd = "%04d-%02d-%02d".format(now.year, now.monthValue, now.dayOfMonth)
    val yearEnd = settings["school_year_end"]?.let { it as? kotlinx.serialization.json.JsonPrimitive }?.contentOrNull
    if (!yearEnd.isNullOrBlank() && ymd > yearEnd) return false
    val exceptions = (settings["school_exceptions"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
    if (ymd in exceptions) return false

    fun minutes(t: String?): Int? {
        val p = t?.split(":") ?: return null
        val h = p.getOrNull(0)?.toIntOrNull() ?: return null
        return h * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }
    val dow = now.dayOfWeek.value % 7 // java: Monday=1..Sunday=7 -> 0=Sunday
    val nowMin = now.hour * 60 + now.minute
    val windows = settings["school_windows"] as? JsonArray
    if (windows != null) {
        return windows.any { w ->
            val o = w.jsonObject
            val days = (o["days"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
            val a = minutes(o["start"]?.jsonPrimitive?.contentOrNull)
            val b = minutes(o["end"]?.jsonPrimitive?.contentOrNull)
            dow in days && a != null && b != null && nowMin >= a && nowMin < b
        }
    }
    val a = minutes(settings["school_start"]?.jsonPrimitive?.contentOrNull)
    val b = minutes(settings["school_end"]?.jsonPrimitive?.contentOrNull)
    return a != null && b != null && dow in 1..5 && nowMin >= a && nowMin < b
}

/** Alerts held back for school hours, stored as a JSON array so they survive the app being killed. */
fun encodeHeld(alerts: List<Alert>): String? = if (alerts.isEmpty()) null else
    kotlinx.serialization.json.JsonArray(alerts.map {
        kotlinx.serialization.json.buildJsonObject {
            put("id", kotlinx.serialization.json.JsonPrimitive(it.id))
            put("title", kotlinx.serialization.json.JsonPrimitive(it.title))
            put("text", kotlinx.serialization.json.JsonPrimitive(it.text))
            it.type?.let { t -> put("type", kotlinx.serialization.json.JsonPrimitive(t)) }
            it.choreId?.let { c -> put("choreId", kotlinx.serialization.json.JsonPrimitive(c)) }
        }
    }).toString()

fun decodeHeld(s: String?): List<Alert> = runCatching {
    kotlinx.serialization.json.Json.parseToJsonElement(s ?: return emptyList()).jsonArray.map { e ->
        val o = e.jsonObject
        Alert(
            o["id"]!!.jsonPrimitive.intOrNull ?: 0,
            o["title"]!!.jsonPrimitive.content,
            o["text"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            o["type"]?.jsonPrimitive?.contentOrNull,
            o["choreId"]?.jsonPrimitive?.intOrNull,
        )
    }
}.getOrDefault(emptyList())

/** When the school block that [now] is in finishes (back-to-back windows are chased through); null when not in school. */
fun schoolEnd(settings: JsonObject?, now: ZonedDateTime): ZonedDateTime? {
    if (!isSchoolTime(settings, now)) return null
    var t = now.withSecond(0).withNano(0)
    var steps = 0
    while (isSchoolTime(settings, t) && steps++ < 24 * 60) t = t.plusMinutes(1)
    return t
}
