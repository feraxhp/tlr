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
        private val SELECT_TULLAVE_CMD = byteArrayOf(
            0x00.toByte(), // CLA: Command class
            0xa4.toByte(), // INS: SELECT command
            0x04.toByte(), // P1: Select by name
            0x00.toByte(), // P2: Empty
            0x07.toByte(), // Lc: Data length
            // Application ID TuLlave
            0xd4.toByte(), 0x10.toByte(), 0x00.toByte(), 0x00.toByte(),
            0x03.toByte(), 0x00.toByte(), 0x01.toByte()
        )

        private val READ_BALANCE_CMD = byteArrayOf(
            0x90.toByte(), // CLA: Tu Llave Class
            0x4c.toByte(), // INS: Balance read command
            0x00.toByte(), // P1: param 1
            0x00.toByte(), // P2: param 2
            0x04.toByte()  // Le: Expected response length
        )

        // Comando APDU para leer el historial de transacciones
        // P1 (índice 2) se modificará en tiempo de ejecución para cada transacción (1 a 10)
        private val READ_HISTORY_CMD = byteArrayOf(
            0x00.toByte(), // CLA
            0xb2.toByte(), // INS: READ RECORD
            0x00.toByte(), // P1: Record number (0x01 to 0x0A) - will be set dynamically
            0x24.toByte(), // P2: Control byte
            0x2e.toByte()  // Le: Expected response length (46 bytes)
        )

        // APDU -> Response codes
        private const val APDU_SW1_SUCCESS = 0x6f
        private const val APDU_SW_SUCCESS = 0x9000

        // Constants
        private const val CARD_NUMBER_LENGTH = 16 // 16 dígitos hexadecimales = 8 bytes
        private const val BALANCE_BYTES_LENGTH = 4 // Saldo principal son 4 bytes
        private const val TRANSACTION_BALANCE_COST_LENGTH = 3 // Saldo/costo en transacción son 3 bytes
        private const val TULLAVE_TIME_BYTES_LEN = 7 // Fecha y hora de transacción son 7 bytes
        private const val MAX_TRANSACTIONS = 10 // Número máximo de transacciones a leer

        // Wait times
        private const val SHORT_WAIT_TIME: Long = 1
        private const val LONG_WAIT_TIME: Long = 1
    }

    private suspend fun connect(tag: Tag): IsoDep {
        val isoDep = IsoDep.get(tag)
        if (isoDep == null) {
            Log.e(TAG, "No IsoDep NFC tag")
            throw Error("The card is not $TAG")
        }

        isoDep.connect()
        Log.d(TAG, "Connected to IsoDep card")

        delay(LONG_WAIT_TIME) // Stabilize connection

        return isoDep
    }

    private suspend fun getTuLlaveSelect(isoDep: IsoDep): ByteArray {
        val selectResponse = sendAPDUCommand(isoDep, SELECT_TULLAVE_CMD)

        if (selectResponse == null || selectResponse.isEmpty()) {
            throw Error("No response received from SELECT command")
        }

        if (selectResponse[0].toInt() and 0xFF != APDU_SW1_SUCCESS) {
            Log.e(TAG, "SELECT failed. Response: ${selectResponse.toHexString()}")
            throw Error("The card is not a valid $TAG")
        }

        return selectResponse
    }

    /**
     * Read balance and transaction history
     *
     * @param tag NFC tag detected
     * @param onProgress Callback to report progress
     * @return BalanceResult
     */
    suspend fun readBalance(
        tag: Tag,
        onProgress: suspend (stepId: Float, message: String) -> Unit = { _, _ -> }
    ): BalanceResult = withContext(Dispatchers.IO) {
        var isoDep: IsoDep? = null;

        try {

            onProgress(1f/BALANCE_STEPS, "Connecting")
            isoDep = connect(tag)

            onProgress(2f/BALANCE_STEPS, "Selecting Application TuLlave...")
            val selectResponse = getTuLlaveSelect(isoDep)
            Log.d(TAG, "SELECT succeed: ${selectResponse.toHexString()}")

            onProgress(3f/BALANCE_STEPS, "Reading card number...")
            val cardNumber = extractCardNumber(selectResponse)
            Log.d(TAG, "Card number: $cardNumber")

            delay(LONG_WAIT_TIME)

            onProgress(4f/BALANCE_STEPS, "Reading balance...")
            val balanceResponse = sendAPDUCommand(isoDep, READ_BALANCE_CMD)
            if (balanceResponse == null || balanceResponse.size < 6) {
                return@withContext BalanceResult(
                    success = false,
                    type = TAG,
                    error = "The balance response is malformed"
                )
            }

            Log.d(TAG, "Balance response: ${balanceResponse.toHexString()}")
            val balance = processBalanceResponse(balanceResponse)
            Log.d(TAG, "Balance: $balance COP")

            delay(LONG_WAIT_TIME)

            onProgress(5f/BALANCE_STEPS, "Transfer history read.")
            return@withContext BalanceResult(
                success = true,
                type = TAG,
                balance = balance,
                cardNumber = cardNumber
            )

        } catch (e: IOException) {
            Log.e(TAG, "Communication error NFC", e)
            return@withContext BalanceResult(
                success = false,
                type = TAG,
                error = "Communication error: ${e.message}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error", e)
            return@withContext BalanceResult(
                success = false,
                type = TAG,
                error = "Unexpected error: ${e.message}"
            )
        } finally {
            try {
                isoDep?.close()
                Log.d(TAG, "NFC Connection ended")
            } catch (e: Exception) {
                Log.w(TAG, "Error closing connection with NFC", e)
            }
        }
    }

    suspend fun readTransactions(
        tag: Tag,
        onProgress: suspend (stepId: Float, message: String) -> Unit = { _, _ -> }
    ): TransactionResult = withContext(Dispatchers.IO) {
        var isoDep: IsoDep? = null;

        try {
            onProgress(1f / TRANSACTION_STEPS, "Connecting")
            isoDep = connect(tag)

            onProgress(2f / TRANSACTION_STEPS, "Selecting Application TuLlave...")
            val selectResponse = getTuLlaveSelect(isoDep)
            Log.d(TAG, "SELECT succeed: ${selectResponse.toHexString()}")

            onProgress(3f / TRANSACTION_STEPS, "Reading card number...")
            val cardNumber = extractCardNumber(selectResponse)
            Log.d(TAG, "Card number: $cardNumber")

            delay(LONG_WAIT_TIME) // Stabilize connection

            // Step: Read transaction history
            onProgress(4f / TRANSACTION_STEPS, "Reading transaction history (1/10)...")
            val transactionHistory = mutableListOf<ReadTransaction>()
            val historyCmd = READ_HISTORY_CMD.copyOf() // Copia para modificar P1

            for (i in 1..MAX_TRANSACTIONS) {
                historyCmd[2] = i.toByte() // Establecer P1 = número de registro (1 a 10)

                onProgress(
                    5f / TRANSACTION_STEPS + (i.toFloat() / MAX_TRANSACTIONS) * (1f / TRANSACTION_STEPS),
                    "Reading transaction history ($i/$MAX_TRANSACTIONS)..."
                )

                val historyResponse = sendAPDUCommand(isoDep, historyCmd)

                if (historyResponse == null || historyResponse.size < 48) { // 46 bytes de datos + 2 de SW
                    Log.w(
                        TAG,
                        "Could not read transaction $i, response malformed or ended. Response: ${historyResponse?.toHexString()}"
                    )
                } else {
                    val statusCode =
                        ((historyResponse[historyResponse.size - 2].toInt() and 0xFF) shl 8) or
                        (historyResponse[historyResponse.size - 1].toInt() and 0xFF)

                    if (statusCode == APDU_SW_SUCCESS) {
                        try {
                            val transaction = processHistoryResponse(cardNumber, historyResponse)
                            if (transaction.datetime.year > 0) transactionHistory.add(transaction)
                            Log.d(TAG, "Transfer $i read: $transaction")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error processing transaction $i: ${e.message}", e)
                        }
                    } else {
                        Log.w(
                            TAG,
                            "Transfer $i failed with status code: ${statusCode.toString(16)}. Ending history read."
                        )
                        break
                    }
                }
                delay(SHORT_WAIT_TIME)
            }

            return@withContext TransactionResult(
                success = true,
                transactions = transactionHistory
            )

        } catch (e: IOException) {
            Log.e(TAG, "Communication error NFC", e)
            return@withContext TransactionResult(
                success = false,
                error = "Communication error: ${e.message}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error", e)
            return@withContext TransactionResult(
                success = false,
                error = "Unexpected error: ${e.message}"
            )
        } finally {
            try {
                isoDep?.close()
                Log.d(TAG, "NFC Connection ended")
            } catch (e: Exception) {
                Log.w(TAG, "Error closing connection with NFC", e)
            }
        }
    }

    /**
     * Send an APDU to NFC
     */
    private fun sendAPDUCommand(isoDep: IsoDep, command: ByteArray): ByteArray? {
        return try {
            Log.d(TAG, "TX: ${command.toHexString()}")
            val response = isoDep.transceive(command)
            Log.d(TAG, "RX: ${response.toHexString()}")
            response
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
            Log.e(TAG, "Error getting the card number", e)
            "Error getting the card number"
        }
    }


    private fun processBalanceResponse(response: ByteArray): Int {
        return try {
            if (response.size < 6) { // 4 bytes de datos + 2 de SW
                Log.e(TAG, "Invalid: to small response: ${response.size} bytes")
                return -1
            }

            // Read status code (LAST BITS MUT BE 90 00)
            val statusCode = (
                    (response[response.size - 2].toInt() and 0xFF) shl 8
                    ) or (
                    response[response.size - 1].toInt() and 0xFF
                    )

            if (statusCode != APDU_SW_SUCCESS) {
                Log.e(TAG, "Wrong status code: ${statusCode.toString(16)}")
                return -1
            }

            // First 4 bytes contains the balance information
            // Example: 00 00 0A 8C 90 00 -> balance = 0x00000A8C = 2700 COP
            val balanceBytes = response.sliceArray(0 until 4)

            Log.d(TAG, "Balance bytes: ${balanceBytes.toHexString()}")

            // Convert with big-endian
            var balance = 0
            for (i in balanceBytes.indices) {
                balance = balance shl 8
                balance = balance or (balanceBytes[i].toInt() and 0xFF)
            }

            Log.d(TAG, "Balance in COP: $balance")

            balance

        } catch (e: Exception) {
            Log.e(TAG, "Error processing balance", e)
            -1
        }
    }

    /**
     * Procesa la respuesta de un comando READ RECORD del historial.
     */
    private fun processHistoryResponse(cardNumber: String, response: ByteArray): ReadTransaction {
        if (response.size < 48) { // 46 bytes de datos + 2 de SW
            throw IllegalArgumentException("Historial de transacción malformado: ${response.toHexString()}")
        }

        // Tipo de transacción: byte 0
        val type = TuLlaveTransactionType.fromRawValue(response[0])

        // Saldo final: bytes 3-5 (3 bytes)
        val finalBalanceBytes = response.sliceArray(3 until 6)
        val finalBalance = byteArrayToBigEndianInt(finalBalanceBytes)

        // Costo de la transacción: bytes 11-13 (3 bytes)
        val costBytes = response.sliceArray(11 until 14)
        val cost = byteArrayToBigEndianInt(costBytes)

        // Fecha y hora: bytes 26-32 (7 bytes)
        val timeBytes = response.sliceArray(26 until 33)
        val datetime = parseTuLlaveTime(timeBytes)

        return ReadTransaction(cardNumber, datetime, match(type), finalBalance, cost)
    }

    /**
     * Convierte un array de bytes (big-endian) a un Int.
     * Usado para saldos y costos de transacción.
     */
    private fun byteArrayToBigEndianInt(bytes: ByteArray): Int {
        if (bytes.isEmpty() || bytes.size > 4) { // Max 4 bytes for Int
            throw IllegalArgumentException("Invalid byte array length for int conversion: ${bytes.size}")
        }
        var result = 0
        for (byte in bytes) {
            result = (result shl 8) or (byte.toInt() and 0xFF)
        }
        return result
    }

    /**
     * Parsea los 7 bytes de tiempo a una estructura TuLlaveTime.
     * Los bytes son una representación hexadecimal visual.
     * Ejemplo: [0x20, 0x24, 0x03, 0x01, 0x10, 0x30, 0x00] -> 2024-03-01 16:30:00
     * Esto significa que si el byte es 0x41, se lee como "41" (string hex) y se convierte a 41 (decimal).
     * Y si los bytes son [0x20, 0x24], se leen como "2024" (string hex) y se convierte a 2024 (decimal).
     */
    private fun parseTuLlaveTime(timeBytes: ByteArray): ReadTime {
        if (timeBytes.size < TULLAVE_TIME_BYTES_LEN) {
            throw IllegalArgumentException("Tiempo de TuLlave malformado: ${timeBytes.toHexString()}")
        }

        // Helper para convertir un byte (representado como hex visual) a su valor decimal
        // Por ejemplo, 0x41 (binario 01000001) debe interpretarse como "41" (string hex) y luego convertirse a 41 (decimal).
        fun parseHexByteToDecimal(byte: Byte): Int {
            // Formatear el byte como una cadena hexadecimal de dos dígitos (ej. 0x0A -> "0A", 0x41 -> "41")
            val hexString = "%02X".format(byte)
            // Luego, interpretar esa cadena hexadecimal como un número decimal
            return hexString.toInt(10)
        }

        // Año: dos bytes
        // Concatena las representaciones hexadecimales de los dos bytes (ej. 0x20, 0x24 -> "2024")
        val yearStr = "${"%02X".format(timeBytes[0])}${"%02X".format(timeBytes[1])}"
        // Luego, interpreta la cadena resultante "YYYY" como un número DECIMAL
        val year = yearStr.toInt(10)

        // Mes, Día, Hora, Minuto, Segundo: un byte cada uno
        val month = parseHexByteToDecimal(timeBytes[2])
        val day = parseHexByteToDecimal(timeBytes[3])
        val hour = parseHexByteToDecimal(timeBytes[4])
        val minute = parseHexByteToDecimal(timeBytes[5])
        val second = parseHexByteToDecimal(timeBytes[6])

        return ReadTime(year, month, day, hour, minute, second)
    }

    private fun ByteArray.toHexString(): String {
        return joinToString(" ") { "%02X".format(it) }
    }
}
