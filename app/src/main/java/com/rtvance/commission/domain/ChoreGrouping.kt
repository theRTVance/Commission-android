package com.rtvance.commission.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.SortedMap
import java.util.TreeMap

data class ChoreGroups<T>(
    val overdue: List<T>,
    val today: List<T>,
    val future: SortedMap<LocalDate, List<T>>,
)

/**
 * Buckets by LOCAL calendar day only (handoff T2). Chores without a due date are "today".
 * Within a bucket: window end time-of-day, else due time-of-day, else created time-of-day.
 * The overdue bucket sorts oldest local day first, then by that time-of-day.
 */
fun <T> groupByDay(
    items: List<T>,
    now: Instant,
    zone: ZoneId,
    due: (T) -> Instant?,
    windowEnd: (T) -> LocalTime?,
    createdAt: (T) -> Instant,
): ChoreGroups<T> {
    val today = now.atZone(zone).toLocalDate()
    fun sortKey(t: T): LocalTime =
        windowEnd(t) ?: (due(t) ?: createdAt(t)).atZone(zone).toLocalTime()

    val overdue = ArrayList<T>()
    val todayList = ArrayList<T>()
    val future = TreeMap<LocalDate, MutableList<T>>()
    for (item in items) {
        val day = due(item)?.atZone(zone)?.toLocalDate()
        when {
            day == null || day == today -> todayList.add(item)
            day.isBefore(today) -> overdue.add(item)
            else -> future.getOrPut(day) { ArrayList() }.add(item)
        }
    }
    val byKey = compareBy<T> { sortKey(it) }
    // Overdue spans many days: oldest day first, then time of day (a bare time-of-day sort looked random).
    val byDayThenKey = compareBy<T> { (due(it) ?: createdAt(it)).atZone(zone).toLocalDate() }.then(byKey)
    val sortedFuture = TreeMap<LocalDate, List<T>>()
    future.forEach { (d, l) -> sortedFuture[d] = l.sortedWith(byKey) }
    return ChoreGroups(overdue.sortedWith(byDayThenKey), todayList.sortedWith(byKey), sortedFuture)
}
