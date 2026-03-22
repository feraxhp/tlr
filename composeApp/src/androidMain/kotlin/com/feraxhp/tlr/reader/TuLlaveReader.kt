@file:Suppress("SpellCheckingInspection")

package com.feraxhp.tlr.reader

import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.util.Log
import com.feraxhp.tlr.data.entities.BalanceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

const val BALANCE_STEPS = 5
const val TRANSACTION_STEPS = 6

enum class TuLlaveTransactionType(val rawValue: Byte) {
    BUS_TRAVEL(0x01),
    CARD_RELOAD(0x02),
    CARD_RELOAD_CANCELLED(0x04),
    UNKNOWN(0xFF.toByte());

    companion object {
        fun fromRawValue(value: Byte) = entries.firstOrNull { it.rawValue == value } ?: UNKNOWN
    }
}

fun match(tuLlaveTransactionType: TuLlaveTransactionType): TransactionType {
    return when (tuLlaveTransactionType) {
        TuLlaveTransactionType.BUS_TRAVEL -> TransactionType.BUS_TRAVEL
        TuLlaveTransactionType.CARD_RELOAD -> TransactionType.CARD_RELOAD
        TuLlaveTransactionType.CARD_RELOAD_CANCELLED -> TransactionType.CARD_RELOAD_CANCELLED
        else -> TransactionType.UNKNOWN
    }
}

/**
 * Class to Read the Balance and Transfer History of TuLlave cards
 */
class TuLlaveReader {

    companion object {
        private const val TAG = "Tu Llave"

        // APDU commands -> TuLlave
        private val SELECT_TU_LLAVE_CMD = byteArrayOf(
            0x00.toByte(), 0xa4.toByte(), 0x04.toByte(), 0x00.toByte(), 0x07.toByte(),
            0xd4.toByte(), 0x10.toByte(), 0x00.toByte(), 0x00.toByte(),
            0x03.toByte(), 0x00.toByte(), 0x01.toByte()
        )

        private val READ_BALANCE_CMD = byteArrayOf(
            0x90.toByte(), 0x4c.toByte(), 0x00.toByte(), 0x00.toByte(), 0x04.toByte()
        )

        private val READ_HISTORY_CMD = byteArrayOf(
            0x00.toByte(), 0xb2.toByte(), 0x00.toByte(), 0x24.toByte(), 0x2e.toByte()
        )

        private const val APDU_SW1_SUCCESS = 0x6f
        private const val APDU_SW_SUCCESS = 0x9000

        private const val CARD_NUMBER_LENGTH = 16
        private const val TU_LLAVE_TIME_BYTES_LEN = 7
        private const val MAX_TRANSACTIONS = 10

        private const val SHORT_WAIT_TIME: Long = 1
        private const val LONG_WAIT_TIME: Long = 2
    }

    private suspend fun connect(tag: Tag): IsoDep {
        val isoDep = IsoDep.get(tag) ?: throw IllegalStateException("The card is not $TAG")

        isoDep.connect()
        Log.d(TAG, "Connected to IsoDep card")
        delay(LONG_WAIT_TIME)

        return isoDep
    }

    private fun getTuLlaveSelect(isoDep: IsoDep): ByteArray {
        val selectResponse = sendAPDUCommand(isoDep, SELECT_TU_LLAVE_CMD)

        if (selectResponse == null || selectResponse.isEmpty()) {
            throw IllegalStateException("No response received from SELECT command")
        }

        if (selectResponse[0].toInt() and 0xFF != APDU_SW1_SUCCESS) {
            Log.e(TAG, "SELECT failed. Response: ${selectResponse.toHexString()}")
            throw IllegalStateException("The card is not a valid $TAG")
        }

        return selectResponse
    }

    suspend fun readBalance(
        tag: Tag,
        onProgress: suspend (stepId: Float, message: String) -> Unit = { _, _ -> }
    ): BalanceResult = withContext(Dispatchers.IO) {
        var isoDep: IsoDep? = null

        try {
            onProgress(1f/BALANCE_STEPS, "Connecting")
            isoDep = connect(tag)

            onProgress(2f/BALANCE_STEPS, "Selecting Application TuLlave...")
            val selectResponse = getTuLlaveSelect(isoDep)

            onProgress(3f/BALANCE_STEPS, "Reading card number...")
            val cardNumber = extractCardNumber(selectResponse)

            delay(LONG_WAIT_TIME)

            onProgress(4f/BALANCE_STEPS, "Reading balance...")
            val balanceResponse = sendAPDUCommand(isoDep, READ_BALANCE_CMD)

            if (balanceResponse == null || balanceResponse.size < 6) {
                return@withContext BalanceResult(success = false, type = TAG, error = "The balance response is malformed")
            }

            val balance = processBalanceResponse(balanceResponse)

            delay(LONG_WAIT_TIME)
            onProgress(5f/BALANCE_STEPS, "Balance read.")

            return@withContext BalanceResult(success = true, type = TAG, balance = balance, cardNumber = cardNumber)

        } catch (e: Exception) { // Ahora atrapará las IllegalStateException de connect() y getTuLlaveSelect()
            Log.e(TAG, "Error in readBalance", e)
            return@withContext BalanceResult(success = false, type = TAG, error = e.message ?: "Unknown error")
        } finally {
            try { isoDep?.close() } catch (e: Exception) { Log.w(TAG, "Error closing connection", e) }
        }
    }

    suspend fun readTransactions(
        tag: Tag,
        onProgress: suspend (stepId: Float, message: String) -> Unit = { _, _ -> }
    ): TransactionResult = withContext(Dispatchers.IO) {
        var isoDep: IsoDep? = null

        try {
            onProgress(1f / TRANSACTION_STEPS, "Connecting")
            isoDep = connect(tag)

            onProgress(2f / TRANSACTION_STEPS, "Selecting Application TuLlave...")
            val selectResponse = getTuLlaveSelect(isoDep)

            onProgress(3f / TRANSACTION_STEPS, "Reading card number...")
            val cardNumber = extractCardNumber(selectResponse)

            delay(LONG_WAIT_TIME)

            onProgress(4f / TRANSACTION_STEPS, "Reading transaction history (1/10)...")
            val transactionHistory = mutableListOf<ReadTransaction>()
            val historyCmd = READ_HISTORY_CMD.copyOf()

            for (i in 1..MAX_TRANSACTIONS) {
                historyCmd[2] = i.toByte()

                onProgress(
                    5f / TRANSACTION_STEPS + (i.toFloat() / MAX_TRANSACTIONS) * (1f / TRANSACTION_STEPS),
                    "Reading transaction history ($i/$MAX_TRANSACTIONS)..."
                )

                val historyResponse = sendAPDUCommand(isoDep, historyCmd)

                if (historyResponse == null || historyResponse.size < 48) {
                    Log.w(TAG, "Could not read transaction $i, response malformed.")
                } else {
                    val statusCode = ((historyResponse[historyResponse.size - 2].toInt() and 0xFF) shl 8) or
                            (historyResponse[historyResponse.size - 1].toInt() and 0xFF)

                    if (statusCode == APDU_SW_SUCCESS) {
                        try {
                            val transaction = processHistoryResponse(cardNumber, historyResponse)
                            if (transaction.datetime.year > 0) transactionHistory.add(transaction)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error processing transaction $i", e)
                        }
                    } else {
                        break
                    }
                }
                delay(SHORT_WAIT_TIME)
            }

            return@withContext TransactionResult(success = true, transactions = transactionHistory)

        } catch (e: Exception) {
            Log.e(TAG, "Error in readTransactions", e)
            return@withContext TransactionResult(success = false, error = e.message ?: "Unknown error")
        } finally {
            try { isoDep?.close() } catch (e: Exception) { Log.w(TAG, "Error closing connection", e) }
        }
    }

    private fun sendAPDUCommand(isoDep: IsoDep, command: ByteArray): ByteArray? {
        return try {
            isoDep.transceive(command)
        } catch (e: IOException) {
            Log.e(TAG, "Error sending command APDU to NFC", e)
            null
        }
    }

    private fun extractCardNumber(selectResponse: ByteArray): String {
        return try {
            if (selectResponse.size < 8 + CARD_NUMBER_LENGTH / 2) {
                "Hidden number"
            } else {
                val cardNumberBytes = selectResponse.sliceArray(8 until 8 + CARD_NUMBER_LENGTH / 2)
                cardNumberBytes.toHexString().replace(" ", "")
            }
        } catch (e: Exception) {
            "Error getting the card number"
        }
    }

    private fun processBalanceResponse(response: ByteArray): Int {
        if (response.size < 6) return -1
        val statusCode = ((response[response.size - 2].toInt() and 0xFF) shl 8) or (response[response.size - 1].toInt() and 0xFF)
        if (statusCode != APDU_SW_SUCCESS) return -1

        val balanceBytes = response.sliceArray(0 until 4)
        var balance = 0
        for (byte in balanceBytes) {
            balance = (balance shl 8) or (byte.toInt() and 0xFF)
        }
        return balance
    }

    private fun processHistoryResponse(cardNumber: String, response: ByteArray): ReadTransaction {
        if (response.size < 48) throw IllegalArgumentException("Historial malformado")

        val type = TuLlaveTransactionType.fromRawValue(response[0])
        val finalBalance = byteArrayToBigEndianInt(response.sliceArray(3 until 6))
        val cost = byteArrayToBigEndianInt(response.sliceArray(11 until 14))
        val datetime = parseTuLlaveTime(response.sliceArray(26 until 33))

        return ReadTransaction(cardNumber, datetime, match(type), finalBalance, cost)
    }

    private fun byteArrayToBigEndianInt(bytes: ByteArray): Int {
        var result = 0
        for (byte in bytes) {
            result = (result shl 8) or (byte.toInt() and 0xFF)
        }
        return result
    }

    /**
     * Convierte un byte BCD puro a un entero decimal de forma segura.
     * Retorna 0 si detecta bytes corruptos (A-F).
     */
    private fun bcdToDecimal(bcd: Byte): Int {
        val high = (bcd.toInt() shr 4) and 0x0F
        val low = bcd.toInt() and 0x0F
        if (high > 9 || low > 9) return 0 // Evita excepciones si hay datos basura (Ej: 0xFF)
        return (high * 10) + low
    }

    private fun parseTuLlaveTime(timeBytes: ByteArray): ReadTime {
        if (timeBytes.size < TU_LLAVE_TIME_BYTES_LEN) {
            throw IllegalArgumentException("Tiempo malformado")
        }

        val century = bcdToDecimal(timeBytes[0])
        val yearPart = bcdToDecimal(timeBytes[1])
        val year = (century * 100) + yearPart

        val month = bcdToDecimal(timeBytes[2])
        val day = bcdToDecimal(timeBytes[3])
        val hour = bcdToDecimal(timeBytes[4])
        val minute = bcdToDecimal(timeBytes[5])
        val second = bcdToDecimal(timeBytes[6])

        return ReadTime(year, month, day, hour, minute, second)
    }

    private fun ByteArray.toHexString(): String {
        return joinToString(" ") { "%02X".format(it) }
    }
}