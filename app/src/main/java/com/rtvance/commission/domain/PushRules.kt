package com.rtvance.commission.domain

/**
 * Turns a push message's data fields into a notification. The server sends data-only messages
 * (title, body, tag, ...), so the app decides how they look. Returns null when there is nothing to show.
 */
fun alertFromPush(data: Map<String, String>): Alert? {
    val title = data["title"]?.takeIf { it.isNotBlank() } ?: return null
    val body = data["body"].orEmpty()
    // Same tag => same id, so a newer message in a category replaces the older one (the PWA's tag behaviour).
    val id = data["tag"]?.takeIf { it.isNotBlank() }?.hashCode() ?: (title + body).hashCode()
    return Alert(id, title, body, type = data["type"]?.takeIf { it.isNotBlank() }, choreId = data["choreId"]?.toIntOrNull(),
        audioUrl = data["audio_url"]?.takeIf { it.isNotBlank() })
}
