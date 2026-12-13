package com.rtvance.commission.ui.bank

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.BankSource
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.domain.ChildExpense
import com.rtvance.commission.domain.childExpenseError
import com.rtvance.commission.domain.expenseFormError
import com.rtvance.commission.domain.punishmentFormError
import com.rtvance.commission.domain.reasonError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BankActionState(val busy: Boolean = false, val error: String? = null)

/** Bank write forms (expense request, parent expense, punishment). Validates locally, then posts. */
class BankActionsViewModel(private val source: BankSource, private val changes: ChoreChanges) : ViewModel() {
    private val _state = MutableStateFlow(BankActionState())
    val state: StateFlow<BankActionState> = _state.asStateFlow()

    fun clearError() { _state.value = _state.value.copy(error = null) }

    /** [onDone] receives the server's low-balance warning. */
    fun submitExpense(description: String, amount: String, receipt: PhotoFile?, onDone: (lowBalance: Boolean) -> Unit) {
        val bad = expenseFormError(description, amount)
        if (bad != null) return fail(bad)
        run({ source.submitExpense(description, amount, receipt) }, onDone)
    }

    fun submitExpense(e: ChildExpense, onDone: (lowBalance: Boolean) -> Unit) {
        val bad = childExpenseError(e)
        if (bad != null) return fail(bad)
        run({ source.submitChildExpense(e) }, onDone)
    }

    fun parentExpense(userId: Int, description: String, amount: String, receipt: PhotoFile?, date: String? = null, onDone: () -> Unit) {
        val bad = expenseFormError(description, amount)
        if (bad != null) return fail(bad)
        run({ source.parentExpense(userId, description, amount, receipt, date) }) { onDone() }
    }

    fun punish(userId: Int, amount: String, description: String, explanation: String, image: PhotoFile?, onDone: () -> Unit) {
        val bad = punishmentFormError(amount, description, explanation)
        if (bad != null) return fail(bad)
        run({ source.punish(userId, amount, description, explanation, image) }) { onDone() }
    }

    fun approveExpense(id: Int, applyPenalty: Boolean, onDone: () -> Unit) = run({ source.approveExpense(id, applyPenalty) }) { onDone() }

    fun rejectExpense(id: Int, note: String, onDone: () -> Unit) {
        reasonError(note)?.let { return fail(it) }
        run({ source.rejectExpense(id, note) }) { onDone() }
    }

    fun reverseExpense(id: Int, onDone: () -> Unit) = run({ source.reverseExpense(id) }) { onDone() }
    fun approvePunishment(id: Int, onDone: () -> Unit) = run({ source.approvePunishment(id) }) { onDone() }
    fun cancelPunishment(id: Int, onDone: () -> Unit) = run({ source.cancelPunishment(id) }) { onDone() }

    fun editPunishmentAmount(id: Int, amount: String, onDone: () -> Unit) {
        val v = amount.trim().toBigDecimalOrNull()
        if (v == null || v.signum() <= 0) return fail("Enter an amount above zero.")
        run({ source.editPunishmentAmount(id, amount) }) { onDone() }
    }

    fun dispute(id: Int, reason: String, onDone: () -> Unit) {
        reasonError(reason)?.let { return fail(it) }
        run({ source.disputePunishment(id, reason) }) { onDone() }
    }

    /** Parents answer; children ask. The server only accepts the matching type for each role. */
    fun addNote(id: Int, text: String, asParent: Boolean, onDone: () -> Unit) {
        if (text.isBlank()) return fail("Write something first.")
        run({ source.addNote(id, text, if (asParent) "parent_response" else "kid_question") }) { onDone() }
    }

    private fun fail(message: String) { _state.value = BankActionState(error = message) }

    private fun <T> run(call: suspend () -> ApiResult<T>, onDone: (T) -> Unit) {
        if (_state.value.busy) return
        _state.value = BankActionState(busy = true)
        viewModelScope.launch {
            when (val r = call()) {
                is ApiResult.Ok -> {
                    _state.value = BankActionState()
                    changes.notifyChanged()
                    onDone(r.value)
                }
                is ApiResult.Failure -> fail(r.error.error)
                ApiResult.Unreachable -> fail("Can't reach server")
            }
        }
    }
}
