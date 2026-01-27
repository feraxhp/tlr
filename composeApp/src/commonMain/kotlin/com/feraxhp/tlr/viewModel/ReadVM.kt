package com.feraxhp.tlr.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feraxhp.tlr.data.ReadDatabase
import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.data.entities.BalanceResult
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.reader.TransactionResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant


enum class ProgressType {
    BALANCE,
    TRANSACTION
}

sealed class BalanceReadState {
    class Idle() : BalanceReadState()
    data class Reading(val percentage: Float, val message: String) : BalanceReadState()
    data class Error(val message: String) : BalanceReadState()
}

sealed class TransactionReadState {
    class Idle() : TransactionReadState()
    data class Reading(val percentage: Float, val message: String) : TransactionReadState()
    data class Error(val message: String) : TransactionReadState()
}

@OptIn(ExperimentalTime::class)
data class Transfer (
    val start: Instant,
    val end: Instant,
    val remaining: Int,
    val max: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReadVM(private val database: ReadDatabase) : ViewModel() {
    companion object {
        private const val TAG = "ReadVM"
        private const val MAX_TRANSFERS = 2
        private const val MAX_MINUTES = 125
        private const val TRANSFER_VALUE = 0
    }

    private val _balanceReadState: MutableStateFlow<BalanceReadState> = MutableStateFlow(BalanceReadState.Idle())
    val balanceReadState: StateFlow<BalanceReadState> = _balanceReadState.asStateFlow()

    private val _transactionReadState: MutableStateFlow<TransactionReadState> = MutableStateFlow(TransactionReadState.Idle())
    val transactionReadState: StateFlow<TransactionReadState> = _transactionReadState.asStateFlow()

    private val _nfcStatus: MutableStateFlow<Boolean> = MutableStateFlow(false)
    val nfcStatus: StateFlow<Boolean> = _nfcStatus.asStateFlow()

    private val _balance: MutableStateFlow<Balance?> = MutableStateFlow(null)
    val balance: StateFlow<Balance?> = _balance.asStateFlow()

    private val _init: MutableStateFlow<Boolean> = MutableStateFlow(true)
    val init: StateFlow<Boolean> = _init.asStateFlow()

    private val _transfer: MutableStateFlow<Transfer?> = MutableStateFlow(null)
    val transfer: StateFlow<Transfer?> = _transfer.asStateFlow()

    var turnNFCOnCallback: () -> Unit = {}

    init {
        viewModelScope.launch {
            database.balanceDao().getLastAsFlow()
                .onStart { emit(database.balanceDao().getLast()) }
                .collect { newBalance ->
                    _balance.value = newBalance
                    if (_init.value) _init.value = false
                }
        }

        viewModelScope.launch {
            // Observa los cambios en el cardNumber del _balance
            _balance
                .map { it?.cardNumber } // Extrae el cardNumber (puede ser null)
                .filterNotNull() // Solo procede si el cardNumber no es nulo
                .distinctUntilChanged() // Importante: solo reacciona si el cardNumber *realmente* cambia
                .flatMapLatest { database.transactionDao().lastTransactions(it) }
                .collect { transactions -> this@ReadVM.setTransfer(transactions) }
        }
    }

    @OptIn(ExperimentalTime::class)
    private fun setTransfer(transactions: List<Transaction>) {
        val transaction = transactions.indexOfFirst { it.cost > TRANSFER_VALUE };
        val remaining = max(MAX_TRANSFERS - transaction, 0)

        if (transaction == -1) {
            _transfer.value = null
            return
        }

        val start = Instant.fromEpochMilliseconds(transactions[transaction].time) - 5.hours;
        val end = start.plus(MAX_MINUTES.minutes)

        _transfer.value = Transfer (
            start = start,
            end = end,
            remaining = remaining,
            max = MAX_TRANSFERS
        )
    }

    fun setProgress(percentage: Float, message: String, type: ProgressType) {
        if (
            percentage < 0f &&
            percentage > 1f
        ) throw NumberFormatException("percentage must be between 0f .. 1f")

        when (type) {
            ProgressType.BALANCE -> _balanceReadState.value = BalanceReadState.Reading(percentage, message)
            ProgressType.TRANSACTION -> _transactionReadState.value = TransactionReadState.Reading(percentage, message)
        }
    }

    fun finish(balance: BalanceResult) {
        if (balance.success) {
            val balance = balance.toBalance()

            _balanceReadState.value = BalanceReadState.Idle()
            this.launch {
                val last = database.balanceDao().getLast()

                if (last != null && last.isMergeable(balance)) {
                    database.balanceDao().delete(last)
                }

                database.balanceDao().insert(balance)
            }
            return
        }

        _balanceReadState.value = BalanceReadState.Error(balance.error!!)
        this.launch {
            delay(2 * 1000)
            _balanceReadState.value = BalanceReadState.Idle()
        }
    }

    fun finish(transactions: TransactionResult) {
        if (transactions.success) {
            val transactions = transactions.toTransactionList()
            _transactionReadState.value = TransactionReadState.Idle()
            this.launch { database.transactionDao().insert(transactions) }
            return
        }

        _transactionReadState.value = TransactionReadState.Error(transactions.error!!)
        this.launch {
            delay(2.seconds)
            _transactionReadState.value = TransactionReadState.Idle()
        }
    }

    fun launch(block: suspend (vm: ReadVM) -> Unit) {
        this.viewModelScope.launch { block(this@ReadVM) }
    }

    fun changeNfcStatus(enabled: Boolean) {
        this._nfcStatus.value = enabled
    }
}
