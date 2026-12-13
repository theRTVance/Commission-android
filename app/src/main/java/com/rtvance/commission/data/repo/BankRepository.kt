package com.rtvance.commission.data.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.rtvance.commission.data.api.CommissionApi
import com.rtvance.commission.data.model.BankTransaction
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.FamilyBalance
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.data.model.PendingExpense
import com.rtvance.commission.data.model.Statement
import com.rtvance.commission.domain.ChildExpense
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** A child's own bank screen: balance numbers, ledger rows, and chores still waiting on money. */
data class MyBank(
    val balance: String?,
    val earned: String?,
    val spent: String?,
    val transactions: List<BankTransaction>,
    val pendingChores: List<Chore>,
)

interface BankSource {
    suspend fun myBank(userId: Int): ApiResult<MyBank>
    suspend fun family(): ApiResult<List<FamilyBalance>>
    suspend fun ledger(userId: Int): ApiResult<List<BankTransaction>>
    /** Child spend request (pending until a parent approves). Value = server's low-balance warning. */
    suspend fun submitExpense(description: String, amount: String, receipt: PhotoFile?): ApiResult<Boolean> = error("unused")
    suspend fun parentExpense(userId: Int, description: String, amount: String, receipt: PhotoFile?, date: String? = null): ApiResult<Unit> = error("unused")
    suspend fun submitChildExpense(e: ChildExpense): ApiResult<Boolean> = error("unused")
    suspend fun punish(userId: Int, amount: String, description: String, explanation: String, image: PhotoFile?): ApiResult<Unit> =
        error("unused")
    suspend fun approveExpense(id: Int, applyPenalty: Boolean): ApiResult<Unit> = error("unused")
    suspend fun rejectExpense(id: Int, note: String): ApiResult<Unit> = error("unused")
    suspend fun reverseExpense(id: Int): ApiResult<Unit> = error("unused")
    suspend fun approvePunishment(id: Int): ApiResult<Unit> = error("unused")
    suspend fun cancelPunishment(id: Int): ApiResult<Unit> = error("unused")
    suspend fun disputePunishment(id: Int, reason: String): ApiResult<Unit> = error("unused")
    suspend fun addNote(id: Int, text: String, type: String): ApiResult<Unit> = error("unused")
    suspend fun transaction(id: Int): ApiResult<BankTransaction> = error("unused")
    suspend fun editPunishmentAmount(id: Int, amount: String): ApiResult<Unit> = error("unused")
    suspend fun pendingExpenses(): ApiResult<List<PendingExpense>> = error("unused")
    suspend fun statements(userId: Int): ApiResult<List<Statement>> = error("unused")
    suspend fun statementPdf(userId: Int, year: Int, month: Int): ApiResult<ByteArray> = error("unused")
}

interface UserSource {
    suspend fun users(): ApiResult<List<ManagedUser>>
    suspend fun create(body: JsonObject): ApiResult<ManagedUser>
    suspend fun update(id: Int, body: JsonObject): ApiResult<Unit>
}

class BankRepository(
    private val api: CommissionApi,
    private val timeouts: Timeouts = Timeouts(),
    private val uploadMs: Long = 60_000,
) : BankSource, UserSource {
    override suspend fun myBank(userId: Int): ApiResult<MyBank> = apiCall(timeouts.readMs) {
        val bal = api.balance(userId)
        val ledger = api.ledger(userId)
        val bank = api.userBank(userId)
        MyBank(bal.balance, bal.totalEarned, bal.totalSpent, ledger.transactions, bank.pendingChores)
    }

    override suspend fun family(): ApiResult<List<FamilyBalance>> = apiCall(timeouts.readMs) { api.family() }

    override suspend fun ledger(userId: Int): ApiResult<List<BankTransaction>> =
        apiCall(timeouts.readMs) { api.ledger(userId).transactions }

    override suspend fun submitExpense(description: String, amount: String, receipt: PhotoFile?): ApiResult<Boolean> =
        apiCall(uploadMs) {
            val body = api.childExpense(expenseParts(null, description, amount, receipt)).use { b -> withContext(Dispatchers.IO) { b.string() } }
            runCatching { Json.parseToJsonElement(body).jsonObject["low_balance"]?.jsonPrimitive?.booleanOrNull }.getOrNull() == true
        }

    override suspend fun parentExpense(userId: Int, description: String, amount: String, receipt: PhotoFile?, date: String?): ApiResult<Unit> =
        apiCall(uploadMs) {
            val parts = expenseParts(userId, description, amount, receipt) + listOfNotNull(date?.let { text("date", it) })
            api.parentExpense(parts).close()
        }

    /** ExpenseForm.jsx: merchant + date + simple/invoice mode (line items as JSON), description defaults to the merchant. */
    override suspend fun submitChildExpense(e: ChildExpense): ApiResult<Boolean> = apiCall(uploadMs) {
        fun n(s: String) = s.trim().toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO
        val parts = buildList {
            add(text("merchant", e.merchant.trim()))
            add(text("amount", e.total.stripTrailingZeros().toPlainString()))
            add(text("date", e.date))
            add(text("description", e.description.trim().ifEmpty { e.merchant.trim() }))
            add(text("invoice_mode", if (e.invoice) "advanced" else "simple"))
            if (e.invoice) add(text("invoice_items", buildJsonArray {
                e.items.forEach { l ->
                    val qty = n(l.qty).let { if (it.signum() == 0) java.math.BigDecimal.ONE else it }
                    val price = n(l.price)
                    add(buildJsonObject {
                        put("description", l.description)
                        put("qty", qty)
                        put("price", price)
                        put("total", qty * price)
                    })
                }
            }.toString()))
            e.receipt?.let { add(file("receipt", it)) }
        }
        val body = api.childExpense(parts).use { b -> withContext(Dispatchers.IO) { b.string() } }
        runCatching { Json.parseToJsonElement(body).jsonObject["low_balance"]?.jsonPrimitive?.booleanOrNull }.getOrNull() == true
    }

    override suspend fun punish(userId: Int, amount: String, description: String, explanation: String, image: PhotoFile?): ApiResult<Unit> =
        apiCall(uploadMs) {
            val parts = buildList {
                add(text("user_id", userId.toString()))
                add(text("amount", amount.trim()))
                add(text("description", description.trim()))
                add(text("explanation", explanation.trim()))
                image?.let { add(file("image", it)) }
            }
            api.punishment(parts).close()
        }

    override suspend fun approveExpense(id: Int, applyPenalty: Boolean): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.approveExpense(id, buildJsonObject { put("apply_penalty", applyPenalty) }).close() }

    override suspend fun rejectExpense(id: Int, note: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.rejectExpense(id, buildJsonObject { put("note", note.trim()) }).close() }

    override suspend fun reverseExpense(id: Int): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.reverseExpense(id, JsonObject(emptyMap())).close() }

    override suspend fun approvePunishment(id: Int): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.approvePunishment(id, JsonObject(emptyMap())).close() }

    override suspend fun cancelPunishment(id: Int): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.cancelPunishment(id, JsonObject(emptyMap())).close() }

    override suspend fun disputePunishment(id: Int, reason: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.disputePunishment(id, buildJsonObject { put("reason", reason.trim()) }).close() }

    override suspend fun addNote(id: Int, text: String, type: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.addNote(id, buildJsonObject { put("note_text", text.trim()); put("note_type", type) }).close() }

    override suspend fun transaction(id: Int): ApiResult<BankTransaction> = apiCall(timeouts.readMs) { api.transaction(id) }

    override suspend fun editPunishmentAmount(id: Int, amount: String): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.editPunishmentAmount(id, buildJsonObject { put("amount", amount.trim()) }).close() }

    override suspend fun pendingExpenses(): ApiResult<List<PendingExpense>> = apiCall(timeouts.readMs) { api.pendingExpenses() }

    override suspend fun statements(userId: Int): ApiResult<List<Statement>> = apiCall(timeouts.readMs) { api.statements(userId) }

    override suspend fun statementPdf(userId: Int, year: Int, month: Int): ApiResult<ByteArray> =
        apiCall(uploadMs) { api.statementPdf(userId, year, month).use { b -> withContext(Dispatchers.IO) { b.bytes() } } }

    private fun expenseParts(userId: Int?, description: String, amount: String, receipt: PhotoFile?) = buildList {
        userId?.let { add(text("user_id", it.toString())) }
        add(text("description", description.trim()))
        add(text("amount", amount.trim()))
        add(text("invoice_mode", "simple"))
        receipt?.let { add(file("receipt", it)) }
    }

    private fun text(name: String, value: String) = MultipartBody.Part.createFormData(name, value)

    private fun file(field: String, p: PhotoFile) =
        MultipartBody.Part.createFormData(field, p.name, p.bytes.toRequestBody(p.mime.toMediaType()))

    override suspend fun users(): ApiResult<List<ManagedUser>> = apiCall(timeouts.readMs) { api.manageUsers() }

    override suspend fun create(body: JsonObject): ApiResult<ManagedUser> =
        apiCall(timeouts.readMs) { api.createUser(body) }

    override suspend fun update(id: Int, body: JsonObject): ApiResult<Unit> =
        apiCall(timeouts.readMs) { api.updateUser(id, body).close() }
}
