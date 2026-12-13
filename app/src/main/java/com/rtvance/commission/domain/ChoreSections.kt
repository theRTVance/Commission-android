package com.rtvance.commission.domain

import com.rtvance.commission.data.model.Chore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class SortMode(val label: String) { DATE("Date"), USER("User"), PAID("Amount") }

/** A titled run of chores. [collapsed] sections (future days) start closed. */
data class Section(val title: String, val chores: List<Chore>, val collapsed: Boolean = false)

private val sectionDate = DateTimeFormatter.ofPattern("M/d/yy")

fun sortModesFor(isParent: Boolean): List<SortMode> =
    if (isParent) listOf(SortMode.DATE, SortMode.USER, SortMode.PAID) else listOf(SortMode.DATE, SortMode.PAID)

private fun byAmountDesc(list: List<Chore>) = list.sortedByDescending { choreAmount(it) }

/**
 * Progress tab: submitted (waiting on a parent) and approved (waiting on payment).
 * Parents see their own chores first under "My Tasks", then one section per other person.
 */
fun progressSections(chores: List<Chore>, sort: SortMode, currentUserId: Int, isParent: Boolean): List<Section> {
    if (sort == SortMode.PAID) return listOf(Section("💰 By amount", byAmountDesc(chores))).filter { it.chores.isNotEmpty() }
    fun split(list: List<Chore>, prefix: String = ""): List<Section> = listOf(
        Section("${prefix}🕐 Pending Approval", list.filter { it.status == "submitted" }),
        Section("${prefix}💰 Approved — Awaiting Payment", list.filter { it.status == "approved" }),
    ).filter { it.chores.isNotEmpty() }
    if (!isParent) return split(chores)
    return userSections(chores, currentUserId).flatMap { (title, list) ->
        split(list).map { s -> Section("$title · ${s.title}", s.chores) }
    }
}

/** "My Tasks" first, then others alphabetically. */
private fun userSections(chores: List<Chore>, currentUserId: Int): List<Pair<String, List<Chore>>> {
    val (mine, others) = chores.partition { it.assignedUserId == currentUserId }
    val result = ArrayList<Pair<String, List<Chore>>>()
    if (mine.isNotEmpty()) result += "👤 My Tasks" to mine
    others.groupBy { it.assignedUserName ?: "Unassigned" }
        .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        .forEach { (name, list) -> result += "👤 $name" to list }
    return result
}

/** Parent Hub list for one tab. */
fun hubSections(
    chores: List<Chore>,
    sort: SortMode,
    currentUserId: Int,
    now: Instant,
    zone: ZoneId,
): List<Section> = when (sort) {
    SortMode.PAID -> listOf(Section("💰 By amount", byAmountDesc(chores))).filter { it.chores.isNotEmpty() }
    SortMode.USER -> userSections(chores, currentUserId).map { (t, l) -> Section(t, l) }
    SortMode.DATE -> {
        val g = groupByDay(chores, now, zone, due = { it.dueInstant }, windowEnd = { it.windowEndTime }, createdAt = { it.createdInstant })
        buildList {
            if (g.overdue.isNotEmpty()) add(Section("⚠️ Overdue", g.overdue))
            if (g.today.isNotEmpty()) add(Section("📅 Today", g.today))
            g.future.forEach { (d, l) -> add(Section(d.format(sectionDate), l, collapsed = true)) }
        }
    }
}

/** "Daily", "Weekly (Mon, Wed)", "Monthly (day 15)" for the Repeating list. */
fun repeatLabel(type: String?, days: List<Int>?, dayOfMonth: Int?): String {
    val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    return when (type) {
        "daily" -> "Daily"
        "weekly" -> {
            val d = days.orEmpty().sorted().mapNotNull { names.getOrNull(it) }
            if (d.isEmpty()) "Weekly" else "Weekly (${d.joinToString(", ")})"
        }
        "monthly" -> if (dayOfMonth != null) "Monthly (day $dayOfMonth)" else "Monthly"
        null, "", "none" -> "Once"
        else -> type.replaceFirstChar { it.uppercase() }
    }
}

/** ParentHubTab.jsx fingerprint(): changes whenever a chore appears, disappears, changes status or is touched. */
fun choreFingerprint(chores: List<Chore>): String =
    chores.map { "${it.id}:${it.status}:${it.updatedAt}" }.sorted().joinToString("|")
