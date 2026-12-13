package com.rtvance.commission.data.repo

import android.util.Log
import com.rtvance.commission.domain.BBox
import com.rtvance.commission.domain.BulkItem
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One review card as saved to disk. */
@Serializable
private class DraftItem(
    val key: Int, val taskName: String, val notes: String, val bbox: List<Float>, val imageIndex: Int,
    val altImageIndices: List<Int>, val accepted: Boolean, val assigneeId: Int, val duplicateOf: Int?,
    val vague: Boolean = false,
)

@Serializable
private class DraftFile(val sessionKey: String, val items: List<DraftItem>)

/** What comes back from [BulkDraftStore.load]: the detection session and every card with the parent's edits. */
class BulkDraft(val sessionKey: String, val items: List<BulkItem>)

/**
 * The bulk review kept on disk while it is open, so a crash, an out-of-memory kill or a failed save
 * doesn't throw away edits to dozens of cards. Only text and crop boxes are kept (a few KB); the
 * photos themselves stay on the server under [BulkDraft.sessionKey]. Lives in the cache folder, so
 * signing out wipes it with the rest of the private cache.
 */
class BulkDraftStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Atomic: write a sibling file, then rename over the real one, so a kill mid-write can't leave half a draft. */
    fun save(sessionKey: String, items: List<BulkItem>) {
        runCatching {
            file.parentFile?.mkdirs()
            val data = DraftFile(sessionKey, items.map {
                DraftItem(it.key, it.taskName, it.notes, it.bbox.toList(), it.imageIndex, it.altImageIndices, it.accepted, it.assigneeId, it.duplicateOf, it.vague)
            })
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(DraftFile.serializer(), data))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }.onFailure { Log.w(TAG, "could not save bulk draft: $it") }
    }

    fun load(): BulkDraft? = runCatching {
        if (!file.exists()) return null
        val data = json.decodeFromString(DraftFile.serializer(), file.readText())
        if (data.sessionKey.isBlank() || data.items.isEmpty()) return null
        BulkDraft(data.sessionKey, data.items.map {
            val b = it.bbox
            BulkItem(
                key = it.key, taskName = it.taskName, notes = it.notes,
                bbox = if (b.size == 4) BBox(b[0], b[1], b[2], b[3]) else BBox(0f, 0f, 1f, 1f),
                imageIndex = it.imageIndex, altImageIndices = it.altImageIndices, accepted = it.accepted,
                assigneeId = it.assigneeId, duplicateOf = it.duplicateOf, vague = it.vague,
            )
        })
    }.onFailure { Log.w(TAG, "could not read bulk draft: $it") }.getOrNull()

    fun clear() {
        runCatching { file.delete(); File(file.path + ".tmp").delete() }
    }

    private companion object { const val TAG = "BulkDraft" }
}
