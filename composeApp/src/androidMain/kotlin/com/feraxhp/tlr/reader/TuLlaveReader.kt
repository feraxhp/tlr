package com.feraxhp.tlr.reader


import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.util.Log
import com.feraxhp.tlr.data.entities.BalanceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException


const val STEPS = 6;

/**
 * Class to Read the Balance of TuLlave cards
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

        // APDU -> Response codes
        private const val APDU_SW1_SUCCESS = 0x6f
        private const val APDU_SW_SUCCESS = 0x9000

        // Constants
        private const val CARD_NUMBER_LENGTH = 16
        private const val BALANCE_BYTES_LENGTH = 6
    }

    /**
     * Read balance
     *
     * @param tag NFC tag detected
     * @param onProgress Callback to report progress
     * @return BalanceResult
     */
    suspend fun readBalance(
        tag: Tag,
        onProgress: suspend (stepId: Float, message: String) -> Unit = { _, _ -> }
    ): BalanceResult = withContext(Dispatchers.IO) {

        val isoDep = IsoDep.get(tag)
        if (isoDep == null) {
            Log.e(TAG, "No IsoDep NFC tag")
            return@withContext BalanceResult(
                success = false,
                type = TAG,
                error = "The card is not TuLlave",
            )
        }

        try {
            onProgress(3f/STEPS, "Connecting")
            isoDep.connect()
            Log.d(TAG, "Connected to IsoDep card")

            delay(200) // Stabilize connection

            onProgress(4f/STEPS, "Selecting Aplication TuLlave...")
            val selectResponse = sendAPDUCommand(isoDep, SELECT_TULLAVE_CMD)

            if (selectResponse == null || selectResponse.isEmpty()) {
                return@withContext BalanceResult(
                    success = false,
                    type = TAG,
                    error = "No response received from SELECT command"
                )
            }

            // Verify success state from SELECT
            if (selectResponse[0].toInt() and 0xFF != APDU_SW1_SUCCESS) {
                Log.e(TAG, "SELECT failed. Response: ${selectResponse.toHexString()}")
                return@withContext BalanceResult(
                    success = false,
                    type = TAG,
                    error = "The card is not a valid TuLLave"
                )
            }

            Log.d(TAG, "SELECT succeed: ${selectResponse.toHexString()}")

            // Step 2: Get card number
            onProgress(5f/STEPS, "Reading card number...")
            val cardNumber = extractCardNumber(selectResponse)
            Log.d(TAG, "Card number: $cardNumber")

            delay(200) // Stabilize connection

            // step 3: Read balance
            onProgress(6f/STEPS, "Reading balance...")
            val balanceResponse = sendAPDUCommand(isoDep, READ_BALANCE_CMD)

            if (balanceResponse == null || balanceResponse.size < 6) {
                return@withContext BalanceResult(
                    success = false,
                    type = TAG,
                    error = "The balance response is malformed"
                )
            }

            Log.d(TAG, "Balance response: ${balanceResponse.toHexString()}")

            // step 4: Process balance
            val balance = processBalanceResponse(balanceResponse)

            Log.d(TAG, "Balance: $balance COP")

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
                isoDep.close()
                Log.d(TAG, "NFC Connection ended")
            } catch (e: Exception) {
                Log.w(TAG, "Error closing connection with NFC", e)
            }
        }
    }

    /**
     * Send an APDU to NFC
     */
    private suspend fun sendAPDUCommand(isoDep: IsoDep, command: ByteArray): ByteArray? {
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
            if (response.size < 6) {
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

    private fun ByteArray.toHexString(): String {
        return joinToString(" ") { "%02X".format(it) }
    }
}