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
import kotlin.time.Duration.Companion.milliseconds

const val BALANCE_STEPS = 5
const val TRANSACTION_STEPS = 6

enum class TuLlaveTransactionType(val rawValue: Byte) {
    BUS_TRAVEL(0x01),
    CARD_RELOAD(0x02),
    CARD_RELOAD_CANCELLED(0x04),
    UNKNOWN(0xFF.toByte());

    fun toTransactionType(): TransactionType = when (this) {
        BUS_TRAVEL -> TransactionType.BUS_TRAVEL
        CARD_RELOAD -> TransactionType.CARD_RELOAD
        CARD_RELOAD_CANCELLED -> TransactionType.CARD_RELOAD_CANCELLED
        UNKNOWN -> TransactionType.UNKNOWN
    }

    companion object {
        fun fromRawValue(value: Byte) = entries.find { it.rawValue == value } ?: UNKNOWN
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

    private var activeIsoDep: IsoDep? = null
    private var activeCardNumber: String? = null

    private suspend fun connect(tag: Tag): IsoDep {
        val isoDep = IsoDep.get(tag) ?: throw IllegalStateException("The card is not $TAG")

        if (!isoDep.isConnected) {
            isoDep.connect()
            isoDep.timeout = 5000
        }
        Log.d(TAG, "Connected to IsoDep card")
        delay(LONG_WAIT_TIME.milliseconds)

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

    private suspend fun getOrCreateSession(
        tag: Tag,
        totalSteps: Int,
        onProgress: suspend (stepId: Float, message: String) -> Unit
    ): Pair<IsoDep, String> {
        val currentIsoDep = activeIsoDep
        val currentCardNumber = activeCardNumber
        if (currentIsoDep != null && currentIsoDep.isConnected && currentCardNumber != null) {
            return Pair(currentIsoDep, currentCardNumber)
        }

        closeConnection()

        onProgress(1f / totalSteps, "Connecting")
        val isoDep = connect(tag)

        onProgress(2f / totalSteps, "Selecting Application TuLlave...")
        val selectResponse = getTuLlaveSelect(isoDep)

        onProgress(3f / totalSteps, "Reading card number...")
        val cardNumber = extractCardNumber(selectResponse)

        delay(LONG_WAIT_TIME.milliseconds)

        activeIsoDep = isoDep
        activeCardNumber = cardNumber

        return Pair(isoDep, cardNumber)
    }

    fun closeConnection() {
        try {
            activeIsoDep?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing connection", e)
        } finally {
            activeIsoDep = null
            activeCardNumber = null
        }
    }

    suspend fun readBalance(
        tag: Tag,
        onProgress: suspend (stepId: Float, message: String) -> Unit = { _, _ -> }
    ): BalanceResult = withContext(Dispatchers.IO) {
        try {
            val (isoDep, cardNumber) = getOrCreateSession(tag, BALANCE_STEPS, onProgress)

            onProgress(4f / BALANCE_STEPS, "Reading balance...")
            val balanceResponse = sendAPDUCommand(isoDep, READ_BALANCE_CMD)

            if (balanceResponse == null || balanceResponse.size < 6) {
                closeConnection()
                return@withContext BalanceResult(
                    success = false,
                    type = TAG,
                    error = "The balance response is malformed"
                )
            }

            val balance = processBalanceResponse(balanceResponse)

            delay(LONG_WAIT_TIME.milliseconds)
            onProgress(5f / BALANCE_STEPS, "Balance read.")

            BalanceResult(success = true, type = TAG, balance = balance, cardNumber = cardNumber)
        } catch (e: Exception) {
            Log.e(TAG, "Error in NFC session (balance)", e)
            closeConnection()
            BalanceResult(success = false, type = TAG, error = e.message ?: "Unknown error")
        }
    }

    suspend fun readTransactions(
        tag: Tag,
        onProgress: suspend (stepId: Float, message: String) -> Unit = { _, _ -> }
    ): TransactionResult = withContext(Dispatchers.IO) {
        try {
            val (isoDep, cardNumber) = getOrCreateSession(tag, TRANSACTION_STEPS, onProgress)

            onProgress(4f / TRANSACTION_STEPS, "Reading transaction history (1/10)...")
            val transactionHistory = mutableListOf<ReadTransaction>()
            val historyCmd = READ_HISTORY_CMD.copyOf()

            for (i in 1..MAX_TRANSACTIONS) {
                historyCmd[2] = i.toByte()

                onProgress(
                    4f / TRANSACTION_STEPS + (i.toFloat() / MAX_TRANSACTIONS) * (2f / TRANSACTION_STEPS),
                    "Reading transaction history ($i/$MAX_TRANSACTIONS)..."
                )

                val historyResponse = sendAPDUCommand(isoDep, historyCmd)

                if (historyResponse == null) {
                    Log.w(TAG, "Could not read transaction $i, tag lost or transceive failed.")
                    if (transactionHistory.isEmpty()) {
                        return@withContext TransactionResult(
                            success = false,
                            error = "Error de comunicación NFC al leer transacciones"
                        )
                    }
                    break
                }

                if (historyResponse.size < 48) {
                    Log.w(TAG, "Could not read transaction $i, response malformed.")
                    break
                }

                val statusCode = historyResponse.sliceArray(historyResponse.size - 2 until historyResponse.size).toInt()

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
                delay(SHORT_WAIT_TIME.milliseconds)
            }

            TransactionResult(success = true, transactions = transactionHistory)
        } catch (e: Exception) {
            Log.e(TAG, "Error in NFC session (transactions)", e)
            TransactionResult(success = false, error = e.message ?: "Unknown error")
        } finally {
            closeConnection()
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
                cardNumberBytes.toHexString()
            }
        } catch (e: Exception) {
            "Error getting the card number"
        }
    }

    private fun processBalanceResponse(response: ByteArray): Int {
        if (response.size < 6) return -1
        val statusCode = response.sliceArray(response.size - 2 until response.size).toInt()
        if (statusCode != APDU_SW_SUCCESS) return -1

        return response.sliceArray(0 until 4).toInt()
    }

    private fun processHistoryResponse(cardNumber: String, response: ByteArray): ReadTransaction {
        if (response.size < 48) throw IllegalArgumentException("Historial malformado")

        val type = TuLlaveTransactionType.fromRawValue(response[0])
        val finalBalance = response.sliceArray(3 until 6).toInt()
        val cost = response.sliceArray(11 until 14).toInt()
        val datetime = parseTuLlaveTime(response.sliceArray(26 until 33))

        return ReadTransaction(cardNumber, datetime, type.toTransactionType(), finalBalance, cost)
    }

    private fun ByteArray.toInt(bigEndian: Boolean = true): Int {
        var result = 0
        val bytes = if (bigEndian) this else reversedArray()
        for (byte in bytes) {
            result = (result shl 8) or (byte.toInt() and 0xFF)
        }
        return result
    }

    private fun Byte.bcdToDecimal(): Int {
        val high = (toInt() shr 4) and 0x0F
        val low = toInt() and 0x0F
        return if (high > 9 || low > 9) 0 else (high * 10) + low
    }

    private fun parseTuLlaveTime(timeBytes: ByteArray): ReadTime {
        if (timeBytes.size < TU_LLAVE_TIME_BYTES_LEN) {
            throw IllegalArgumentException("Tiempo malformado")
        }

        val century = timeBytes[0].bcdToDecimal()
        val yearPart = timeBytes[1].bcdToDecimal()
        val year = (century * 100) + yearPart

        val month = timeBytes[2].bcdToDecimal()
        val day = timeBytes[3].bcdToDecimal()
        val hour = timeBytes[4].bcdToDecimal()
        val minute = timeBytes[5].bcdToDecimal()
        val second = timeBytes[6].bcdToDecimal()

        return ReadTime(year, month, day, hour, minute, second)
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02X".format(it) }
}
