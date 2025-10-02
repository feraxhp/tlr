package com.feraxhp.tlr.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feraxhp.tlr.data.ReadDatabase
import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.data.entities.BalanceResult
import com.feraxhp.tlr.reader.ReadTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class UiState {
    class Idle() : UiState()
    data class Reading(val percentage: Float, val message: String) : UiState()
    data class Error(val message: String) : UiState()
}

class ReadVM(private val database: ReadDatabase) : ViewModel() {
    companion object { private const val TAG = "ReadVM" }

    private val _uiState: MutableStateFlow<UiState> = MutableStateFlow(UiState.Idle())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _nfcStatus: MutableStateFlow<Boolean?> = MutableStateFlow(false)
    val nfcStatus: StateFlow<Boolean?> = _nfcStatus.asStateFlow()

    private val _balance: MutableStateFlow<Balance?> = MutableStateFlow(null)
    val balance: StateFlow<Balance?> = _balance.asStateFlow()

    private val _init: MutableStateFlow<Boolean> = MutableStateFlow(true)
    val init: StateFlow<Boolean> = _init.asStateFlow()

    private val _transactionHistory: MutableStateFlow<List<ReadTransaction>> = MutableStateFlow(emptyList())
    val transactionHistory: StateFlow<List<ReadTransaction>> = _transactionHistory.asStateFlow()

    init {
        viewModelScope.launch {
            database.balanceDao().getLastAsFlow()
                .onStart { emit(database.balanceDao().getLast()) }
                .collect { newBalance ->
                    _balance.value = newBalance
                    if (_init.value) _init.value = false
                }
        }
    }

    fun setProgress(percentage: Float, message: String) {
        if (
            percentage < 0f &&
            percentage > 1f
        ) throw NumberFormatException("percentage must be between 0f .. 1f")

        _uiState.value = UiState.Reading(percentage, message)
    }

    fun finish(balance_: BalanceResult) {
        if (balance_.success) {
            val balance = balance_.toBalance()
            if (balance_.transactionHistory != null) _transactionHistory.value = balance_.transactionHistory

            _uiState.value = UiState.Idle()
            this.launch {
                val last = database.balanceDao().getLast()

                if (last != null && last.isMergeable(balance)) {
                    database.balanceDao().delete(last)
                }

                database.balanceDao().insert(balance)
            }
        }
        else  {
            _uiState.value = UiState.Error(balance_.error!!)
            this.launch {
                delay(2 * 1000)
                _uiState.value = UiState.Idle()
            }
        }
    }

    fun launch(block: suspend (vm: ReadVM) -> Unit) {
        this.viewModelScope.launch { block(this@ReadVM) }
    }

    fun changeNfcStatus(enabled: Boolean) {
        this._nfcStatus.value = enabled
    }
}