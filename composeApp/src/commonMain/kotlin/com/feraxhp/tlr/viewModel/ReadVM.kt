package com.feraxhp.tlr.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.data.entities.BalanceResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch


sealed class UiState {
    class Idle() : UiState()
    data class Reading(val percentage: Float, val message: String) : UiState()
    data class Error(val message: String) : UiState()
    data class ShowBalance(val balance: Balance) : UiState()
}

class ReadVM() : ViewModel() {
    companion object { private const val TAG = "ReadVM" }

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
        if (balance.success) _uiState.value = UiState.ShowBalance(balance.toBalance())
        else  {
            _uiState.value = UiState.Error(balance.error!!)
            this.launch {
                delay(2 * 1000)
                _uiState.value = UiState.Idle()
            }
        }
    }

    fun launch(block: suspend (vm: ReadVM) -> Unit) {
        this.viewModelScope.launch { block(this@ReadVM) }
    }
}