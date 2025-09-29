package com.feraxhp.tlr.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.feraxhp.tlr.data.ReadDatabase
import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.data.entities.BalanceResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch


sealed class UiState {
    data class Idle(val balance: Balance? = null) : UiState()
    data class Reading(val percentage: Float, val message: String) : UiState()
    data class Error(val message: String) : UiState()
    data class ShowBalance(val balance: Balance) : UiState()
}

class ReadVM() : ViewModel() {
    companion object { private const val TAG = "ReadVM" }

    var database: ReadDatabase? = null
        private set

    private val _uiState: MutableStateFlow<UiState> = MutableStateFlow(UiState.Idle())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _nfcStatus: MutableStateFlow<Boolean?> = MutableStateFlow(false)
    val nfcStatus: StateFlow<Boolean?> = _nfcStatus.asStateFlow()

    private val _totalSteps: MutableStateFlow<Float> = MutableStateFlow(1f)
    val totalSteps: StateFlow<Float> = _totalSteps.asStateFlow()

    fun setProgress(percentage: Float, message: String) {
        if (
            percentage < 0f &&
            percentage > 1f
        ) throw NumberFormatException("percentage must be between 0f .. 1f")

        _uiState.value = UiState.Reading(percentage, message)
    }

    fun finish(balance: BalanceResult) {
        if (balance.success) {
            val balance = balance.toBalance()
            _uiState.value = UiState.ShowBalance(balance)
            this.launch {
                database?.let{
                    val last = it.balanceDao().getLast()

                    if (last != null && last.isMergeable(balance)) {
                        it.balanceDao().delete(last)
                    }

                    Logger.i("Insertando balance", tag = "Database")

                    it.balanceDao().insert(balance)
                }
            }
        }
        else  {
            _uiState.value = UiState.Error(balance.error!!)
            this.launch {
                delay(2 * 1000)
                _uiState.value = UiState.Idle(database?.balanceDao()?.getLast())
            }
        }
    }

    fun launch(block: suspend (vm: ReadVM) -> Unit) {
        this.viewModelScope.launch { block(this@ReadVM) }
    }

    fun initDatabase(database: ReadDatabase) {
        this.database = database

        Logger.i("Iniciando database", tag = "Database")
        this.launch {
            if (_uiState.value is UiState.Idle) {
                _uiState.value = UiState.Idle(database.balanceDao().getLast())

                Logger.i("Modo idle", tag = "Database")
            }
        }
    }
}