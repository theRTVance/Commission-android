package com.rtvance.commission.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** The numbers from GET /notifications/summary. [awaiting] only exists for parents and admins. */
data class AlertCounts(val pending: Int, val progress: Int, val punishments: Int, val awaiting: Int?) {
    /** Stored between checks so the next check can tell what is new. */
    fun encode() = listOf(pending, progress, punishments, awaiting ?: -1).joinToString(",")

    companion object {
        fun decode(s: String?): AlertCounts? {
            val p = s?.split(",")?.map { it.toIntOrNull() ?: return null } ?: return null
            if (p.size != 4) return null
            return AlertCounts(p[0], p[1], p[2], p[3].takeIf { it >= 0 })
        }

        fun from(o: JsonObject): AlertCounts {
            fun n(k: String) = o[k]?.jsonPrimitive?.intOrNull
            return AlertCounts(n("pending") ?: 0, n("progress") ?: 0, n("punishments") ?: 0, n("awaiting_approval"))
        }
    }
}

/** [type] and [choreId] come from a server push (e.g. type "nag" is loud; choreId is opened on tap). */
class Alert(val id: Int, val title: String, val text: String, val type: String? = null, val choreId: Int? = null, val audioUrl: String? = null)

private fun chores(n: Int) = if (n == 1) "1 chore" else "$n chores"

/**
 * What to tell the user after a background check. The first check (no [prev]) only records a baseline so
 * installing the app or switching alerts on does not announce everything that was already waiting.
 */
fun alertsFor(prev: AlertCounts?, now: AlertCounts): List<Alert> {
    if (prev == null) return emptyList()
    return buildList {
        val aw = now.awaiting
        if (aw != null && aw > (prev.awaiting ?: 0)) add(Alert(1, "📥 Waiting for approval", "${chores(aw)} waiting for your approval"))
        if (now.pending > prev.pending) add(Alert(2, "🧹 New chore", "You have ${chores(now.pending)} to do"))
        if (now.punishments > prev.punishments) add(Alert(3, "⚠️ Deduction to review", "Open the app to see the new deduction"))
    }
}
