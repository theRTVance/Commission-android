package com.rtvance.commission.data.model

import java.time.Instant
import java.time.LocalTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One lenient Json for the whole API: unknown keys ignored, nulls tolerated. */
val ApiJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
}

/** Money/unit fields are NUMERIC strings ("1.00") but may arrive as numbers; keep text, parse later. */
object FlexStringSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("FlexString", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): String? {
        val el = (decoder as JsonDecoder).decodeJsonElement()
        return if (el is JsonNull) null else (el as? JsonPrimitive)?.content
    }
    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) encoder.encodeString("") else encoder.encodeString(value)
    }
}

@Serializable
data class PingResponse(val ok: Boolean = false)

@Serializable
data class PublicUser(
    val id: Int,
    val name: String,
    val role: String = "child",
    @SerialName("avatar_color") val avatarColor: String? = null,
)

@Serializable
data class LoginRequest(val userId: Int, val pin: String)

@Serializable
data class LoginResponse(
    val id: Int,
    val name: String,
    val role: String = "child",
    @SerialName("avatar_color") val avatarColor: String? = null,
    @SerialName("tts_available") val ttsAvailable: Boolean = false,
)

@Serializable
data class MeResponse(
    val id: Int,
    val name: String,
    val email: String? = null,
    val role: String = "child",
    val notificationSettings: JsonObject? = null,
    @SerialName("tts_available") val ttsAvailable: Boolean = false,
)

@Serializable
data class ChoreImage(
    val id: Int = 0,
    @SerialName("chore_id") val choreId: Int = 0,
    @SerialName("image_path") val imagePath: String = "",
    @SerialName("image_type") val imageType: String = "reference",
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("parent_image_id") val parentImageId: Int? = null,
    @SerialName("original_filename") val originalFilename: String? = null,
)

/** Who reads a comment aloud, chosen by the server (`note.read_by`). */
@Serializable
data class ReadBy(val speaker: String? = null, val name: String? = null, val image: String? = null)

@Serializable
data class ChoreNote(
    val id: Int = 0,
    @SerialName("chore_id") val choreId: Int = 0,
    @SerialName("user_id") val userId: Int? = null,
    @SerialName("note_text") val noteText: String = "",
    @SerialName("note_type") val noteType: String = "comment",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("read_by") val readBy: ReadBy? = null,
    /** A recorded clip of this note (rejections read by Agnes); played in place of the phone voice. */
    @SerialName("audio_url") val audioUrl: String? = null,
)

@Serializable
data class Prerequisite(
    @SerialName("required_chore_id") val requiredChoreId: Int = 0,
    @SerialName("task_name") val taskName: String = "",
    val status: String = "assigned",
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("repeat_type") val repeatType: String? = null,
    @SerialName("assigned_user_id") val assignedUserId: Int? = null,
    @SerialName("sub_prereqs") val subPrereqs: List<Prerequisite>? = null,
)

@Serializable
data class Chore(
    val id: Int,
    @SerialName("task_name") val taskName: String = "",
    @SerialName("assigned_user_id") val assignedUserId: Int? = null,
    @SerialName("assigned_user_name") val assignedUserName: String? = null,
    @SerialName("assigned_user_color") val assignedUserColor: String? = null,
    val status: String = "assigned",
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("window_start") val windowStart: String? = null,
    @SerialName("window_end") val windowEnd: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("base_units") val baseUnits: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("adjusted_units") val adjustedUnits: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("rate_per_unit") val ratePerUnit: String? = null,
    @SerialName("is_paid_chore") val isPaidChore: Boolean = true,
    @SerialName("unpaid_reason") val unpaidReason: String? = null,
    @SerialName("repeat_type") val repeatType: String? = null,
    @SerialName("repeat_days") val repeatDays: List<Int>? = null,
    @SerialName("ai_assisted") val aiAssisted: Boolean = false,
    @SerialName("prereq_count") val prereqCount: Int = 0,
    @SerialName("created_by_name") val createdByName: String? = null,
    @SerialName("pay_amount") val payAmount: Double? = null,
    @SerialName("assigner_name") val assignerName: String? = null,
    @SerialName("assigner_character") val assignerCharacter: String? = null,
    @SerialName("assigner_image") val assignerImage: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("submitted_at") val submittedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("submitted_units") val submittedUnits: String? = null,
    @SerialName("adjustment_reason") val adjustmentReason: String? = null,
    @SerialName("require_proof") val requireProof: Boolean = true,
    /** Parent's per-chore switch: a submission after the window end is paid $0. */
    @SerialName("late_unpaid") val lateUnpaid: Boolean = false,
    /** Set by the server when the child submitted after the window end on the due day. */
    @SerialName("submitted_late") val submittedLate: Boolean = false,
    /** Series-wide: proof photos are never sent to the AI and no ai_review note appears. */
    @SerialName("skip_ai_review") val skipAiReview: Boolean = false,
    @Serializable(with = FlexStringSerializer::class) @SerialName("nag_interval_minutes") val nagIntervalMinutes: String? = null,
    @SerialName("nag_escalate") val nagEscalate: Boolean = false,
    @SerialName("deadline_enforced") val deadlineEnforced: Boolean = false,
    @Serializable(with = FlexStringSerializer::class) @SerialName("auto_remove_days") val autoRemoveDays: String? = null,
    @SerialName("pay_immediately") val payImmediately: Boolean = false,
    @Serializable(with = FlexStringSerializer::class) @SerialName("repeat_interval") val repeatInterval: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("repeat_day_of_month") val repeatDayOfMonth: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("series_id") val seriesId: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("parent_chore_id") val parentChoreId: String? = null,
    @SerialName("task_audio_url") val taskAudioUrl: String? = null,
    @SerialName("task_audio_text") val taskAudioText: String? = null,
    @SerialName("notes_audio_url") val notesAudioUrl: String? = null,
    @SerialName("notes_audio_text") val notesAudioText: String? = null,
    @SerialName("submit_phrase_text") val submitPhraseText: String? = null,
    @SerialName("submit_phrase_url") val submitPhraseUrl: String? = null,
    @SerialName("submit_phrase_ready") val submitPhraseReady: Boolean = false,
    val images: List<ChoreImage>? = null,
    val notes: List<ChoreNote>? = null,
    val history: List<JsonObject>? = null,
    val prerequisites: List<Prerequisite>? = null,
) {
    val dueInstant: Instant? get() = parseInstant(dueDate)
    val createdInstant: Instant get() = parseInstant(createdAt) ?: Instant.EPOCH
    val windowEndTime: LocalTime? get() = parseTime(windowEnd)
    val windowStartTime: LocalTime? get() = parseTime(windowStart)
}

fun parseInstant(s: String?): Instant? =
    if (s.isNullOrBlank()) null else runCatching { Instant.parse(s) }.getOrNull()

fun parseTime(s: String?): LocalTime? =
    if (s.isNullOrBlank()) null else runCatching { LocalTime.parse(s) }.getOrNull()

@Serializable
data class RepeatingChore(
    /** A root chore id of the series: open the edit screen on it. */
    val id: Int? = null,
    @SerialName("assigned_user_id") val assignedUserId: Int? = null,
    @SerialName("root_ids") val rootIds: List<Int> = emptyList(),
    /** The series this entry covers: the one reliable way to match a chore (instance or any weekday chain) to its entry. */
    @Serializable(with = FlexStringSerializer::class) @SerialName("series_id") val seriesId: String? = null,
    @SerialName("task_name") val taskName: String = "",
    @SerialName("assigned_user_name") val assignedUserName: String? = null,
    @SerialName("repeat_type") val repeatType: String? = null,
    @SerialName("repeat_days") val repeatDays: List<Int>? = null,
    @SerialName("repeat_day_of_month") val repeatDayOfMonth: Int? = null,
    @SerialName("window_start") val windowStart: String? = null,
    @SerialName("window_end") val windowEnd: String? = null,
    @SerialName("is_paid_chore") val isPaidChore: Boolean = true,
    @SerialName("next_spawn_date") val nextSpawnDate: String? = null,
    @SerialName("active_child_statuses") val activeChildStatuses: List<String>? = null,
    @SerialName("is_stale") val isStale: Boolean = false,
)

@Serializable
data class PredefinedChore(
    val id: Int,
    @SerialName("task_name") val taskName: String = "",
    val emoji: String? = null,
    @SerialName("room_category") val roomCategory: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("base_units") val baseUnits: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("rate_per_unit") val ratePerUnit: String? = null,
    @SerialName("advanced_pay") val advancedPay: Boolean = false,
    @SerialName("default_notes") val defaultNotes: String? = null,
    @SerialName("pay_immediately") val payImmediately: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
data class PredefinedResponse(val flat: List<PredefinedChore> = emptyList())

/** `GET/PUT /chores/:id/examples`: approved proof photos the AI review compares a repeating chore against (max 3). */
@Serializable
data class ExamplePhoto(
    val id: Int = 0,
    @SerialName("image_path") val imagePath: String = "",
    @SerialName("source_image_id") val sourceImageId: Int? = null,
)

@Serializable
data class ExampleCandidate(
    @SerialName("image_id") val imageId: Int = 0,
    @SerialName("image_path") val imagePath: String = "",
    @SerialName("chore_id") val choreId: Int = 0,
    val date: String? = null,
)

@Serializable
data class ExamplesResponse(
    val max: Int = 3,
    val selected: List<ExamplePhoto> = emptyList(),
    val candidates: List<ExampleCandidate> = emptyList(),
)

@Serializable data class ExamplesBody(val keep: List<Int>, val add: List<Int>)

@Serializable data class RejectBody(@SerialName("rejection_note") val rejectionNote: String)

@Serializable
data class AdjustBody(
    @SerialName("adjusted_units") val adjustedUnits: String,
    @SerialName("adjustment_reason") val adjustmentReason: String,
)

@Serializable data class CommentBody(@SerialName("note_text") val noteText: String)

/** Kept to silence unused-import checks when JsonElement is only referenced in docs. */
typealias RawJson = JsonElement

@Serializable
data class FamilyBalance(
    val id: Int,
    val name: String = "",
    @SerialName("avatar_color") val avatarColor: String? = null,
    val role: String = "child",
    @Serializable(with = FlexStringSerializer::class) val balance: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("total_earned") val totalEarned: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("total_spent") val totalSpent: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("pending_count") val pendingCount: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("week_earned") val weekEarned: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("week_spent") val weekSpent: String? = null,
)

@Serializable
data class BalanceResponse(
    @Serializable(with = FlexStringSerializer::class) val balance: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("total_earned") val totalEarned: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("total_spent") val totalSpent: String? = null,
)

@Serializable
data class BankTransaction(
    val id: Int,
    @SerialName("user_id") val userId: Int = 0,
    @SerialName("transaction_type") val type: String = "earnings",
    @Serializable(with = FlexStringSerializer::class) val amount: String? = null,
    val description: String? = null,
    val status: String = "approved",
    @SerialName("chore_id") val choreId: Int? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("approved_at") val approvedAt: String? = null,
    @SerialName("dispute_window_end") val disputeWindowEnd: String? = null,
    val archived: Boolean = false,
    @SerialName("has_receipt") val hasReceipt: Boolean? = null,
    val explanation: String? = null,
    @SerialName("dispute_status") val disputeStatus: String? = null,
    @SerialName("chore_due_date") val choreDueDate: String? = null,
    @SerialName("created_by_name") val createdByName: String? = null,
    @SerialName("approved_by_name") val approvedByName: String? = null,
    @SerialName("assigned_user_name") val assignedUserName: String? = null,
    @SerialName("chore_assigned_at") val choreAssignedAt: String? = null,
    @SerialName("chore_submitted_at") val choreSubmittedAt: String? = null,
    @SerialName("chore_approved_at") val choreApprovedAt: String? = null,
    @SerialName("punishment_image_path") val punishmentImagePath: String? = null,
    @SerialName("invoice_mode") val invoiceMode: String? = null,
    @SerialName("invoice_items") val invoiceItems: List<InvoiceItem>? = null,
    @SerialName("chore_images") val choreImages: List<ChoreImage>? = null,
    val notes: List<TxNote>? = null,
)

@Serializable
data class InvoiceItem(
    val description: String = "",
    @Serializable(with = FlexStringSerializer::class) val qty: String? = null,
    @Serializable(with = FlexStringSerializer::class) val total: String? = null,
)

@Serializable
data class TxNote(
    val id: Int = 0,
    @SerialName("user_id") val userId: Int? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("note_text") val noteText: String = "",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class PendingExpense(
    val id: Int,
    @SerialName("user_name") val userName: String = "",
    @SerialName("user_avatar_color") val userAvatarColor: String? = null,
    val description: String? = null,
    @Serializable(with = FlexStringSerializer::class) val amount: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("has_receipt") val hasReceipt: Boolean = false,
)

@Serializable
data class Statement(
    val year: Int = 0,
    val month: Int = 1,
    @Serializable(with = FlexStringSerializer::class) @SerialName("total_earned") val totalEarned: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("total_spent") val totalSpent: String? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("closing_balance") val closingBalance: String? = null,
)

@Serializable
data class LedgerResponse(val transactions: List<BankTransaction> = emptyList())

@Serializable
data class UserBankResponse(val pendingChores: List<Chore> = emptyList())

/** A row of GET /users (parents/admin): full account details. */
@Serializable
data class ManagedUser(
    val id: Int,
    val name: String = "",
    val email: String? = null,
    val role: String = "child",
    @SerialName("avatar_color") val avatarColor: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("preferred_payday") val preferredPayday: Int? = null,
    @Serializable(with = FlexStringSerializer::class) @SerialName("active_chores") val activeChores: String? = null,
    @SerialName("notification_settings") val notificationSettings: JsonObject? = null,
)
