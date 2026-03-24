package com.feraxhp.tlr.viewModel

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feraxhp.tlr.data.ReadDatabase
import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.data.entities.BalanceResult
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.reader.TransactionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

enum class ProgressType {
    BALANCE,
    TRANSACTION
}

sealed class BalanceReadState {
    class Idle : BalanceReadState()
    data class Reading(val percentage: Float, val message: String) : BalanceReadState()
    data class Error(val message: String) : BalanceReadState()
}

sealed class TransactionReadState {
    class Idle : TransactionReadState()
    data class Reading(val percentage: Float, val message: String) : TransactionReadState()
    data class Error(val message: String) : TransactionReadState()
}

@OptIn(ExperimentalTime::class)
data class Transfer  constructor(
    val start: Instant,
    val end: Instant,
    val remaining: Int,
    val max: Int,
)

val LocalReadVM = staticCompositionLocalOf<ReadVM> { error("ReadVM no ha sido proveído") }

@OptIn(ExperimentalCoroutinesApi::class)
class ReadVM(private val database: ReadDatabase) : ViewModel() {
    companion object {
        private const val TAG = "ReadVM"
        private const val MAX_TRANSFERS = 2
        private const val MAX_MINUTES = 125
        private const val TRANSFER_VALUE = 0
    }

    private val _balanceReadState = MutableStateFlow<BalanceReadState>(BalanceReadState.Idle())
    val balanceReadState: StateFlow<BalanceReadState> = _balanceReadState.asStateFlow()

    private val _transactionReadState = MutableStateFlow<TransactionReadState>(TransactionReadState.Idle())
    val transactionReadState: StateFlow<TransactionReadState> = _transactionReadState.asStateFlow()

    private val _nfcStatus = MutableStateFlow(false)
    val nfcStatus: StateFlow<Boolean> = _nfcStatus.asStateFlow()

    private val _balance = MutableStateFlow<Balance?>(null)
    val balance: StateFlow<Balance?> = _balance.asStateFlow()

    private val _init = MutableStateFlow(true)
    val init: StateFlow<Boolean> = _init.asStateFlow()

    private val _transfer = MutableStateFlow<Transfer?>(null)
    val transfer: StateFlow<Transfer?> = _transfer.asStateFlow()

    var turnNFCOnCallback: () -> Unit = {}

    init {
        this.launch {
            database.balanceDao().getLastAsFlow()
                .onStart { emit(database.balanceDao().getLast()) }
                .collect { newBalance ->
                    _balance.value = newBalance
                }
            if (_init.value) _init.value = false
        }

        this.launch {
            _balance
                .map { it?.cardNumber }
                .filterNotNull()
                .distinctUntilChanged()
                .flatMapLatest { database.transactionDao().lastTransactions(it) }
                .collect { transactions -> setTransfer(transactions) }
        }
    }

    @OptIn(ExperimentalTime::class)
    private fun setTransfer(transactions: List<Transaction>) {
        val transactionIndex = transactions.indexOfFirst { it.cost > TRANSFER_VALUE }

        if (transactionIndex == -1) {
            _transfer.value = null
            return
        }

        val remaining = max(MAX_TRANSFERS - transactionIndex, 0)
        val start = Instant.fromEpochMilliseconds(transactions[transactionIndex].time)
        val end = start.plus(MAX_MINUTES.minutes)

        _transfer.value = Transfer (
            start = start,
            end = end,
            remaining = remaining,
            max = MAX_TRANSFERS
        )
    }

    fun setProgress(percentage: Float, message: String, type: ProgressType) {
        if (percentage !in 0f..1f) {
            throw IllegalArgumentException("percentage ($percentage) must be between 0f .. 1f")
        }

        when (type) {
            ProgressType.BALANCE -> _balanceReadState.value = BalanceReadState.Reading(percentage, message)
            ProgressType.TRANSACTION -> _transactionReadState.value = TransactionReadState.Reading(percentage, message)
        }
    }

    fun finish(result: BalanceResult) {
        if (result.success) {
            val balanceEntity = result.toBalance()

            _balanceReadState.value = BalanceReadState.Idle()
            this.launch {
                val last = database.balanceDao().getLast()

                if (last != null && last.isMergeable(balanceEntity)) {
                    database.balanceDao().delete(last)
                }
                database.balanceDao().insert(balanceEntity)
            }
            return
        }

        _balanceReadState.value = BalanceReadState.Error(result.error ?: "Error desconocido al leer saldo")
        this.launch {
            delay(2.seconds)
            _balanceReadState.value = BalanceReadState.Idle()
        }
    }

    fun finish(result: TransactionResult) {
        if (result.success) {
            val transactionList = result.toTransactionList()

            _transactionReadState.value = TransactionReadState.Idle()
            this.launch {
                database.transactionDao().insert(transactionList)
            }
            return
        }
        _transactionReadState.value = TransactionReadState.Error(result.error ?: "Error desconocido al leer historial")
        this.launch {
            delay(2.seconds)
            _transactionReadState.value = TransactionReadState.Idle()
        }
    }

    fun launch(block: suspend (vm: ReadVM) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block(this@ReadVM) }
    }

    fun changeNfcStatus(enabled: Boolean) {
        _nfcStatus.value = enabled
    }

    fun transactions(cardNumber: String): Flow<List<Transaction>> {
        return this.database.transactionDao().transactions(cardNumber)
    }

    fun cards(): Flow<List<String>> {
        return this.database.balanceDao().getCardNumbers()
    }
}
