package com.rtvance.commission.domain

import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val EXIF_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

/**
 * True when a gallery photo was taken on [now]'s calendar day. [exifTime] is the camera's "yyyy:MM:dd HH:mm:ss" stamp
 * (wall-clock time, no zone) and [exifOffset] its optional "+HH:MM" zone. A photo with no readable stamp (screenshots, saved
 * downloads, edited copies) is refused: we can't show it was taken today.
 */
fun takenToday(exifTime: String?, exifOffset: String?, now: ZonedDateTime): Boolean {
    val raw = exifTime?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    val local = runCatching { LocalDateTime.parse(raw, EXIF_TIME) }.getOrNull() ?: return false
    val zone: ZoneId = exifOffset?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { runCatching { OffsetDateTime.parse("2000-01-01T00:00:00$it").offset }.getOrNull() } ?: now.zone
    return local.atZone(zone).withZoneSameInstant(now.zone).toLocalDate() == now.toLocalDate()
}
