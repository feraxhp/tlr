package com.feraxhp.tlr.data


data class BalanceResult(
    val success: Boolean,
    val balance: Int? = null,
    val cardNumber: String? = null,
    val error: String? = null
)