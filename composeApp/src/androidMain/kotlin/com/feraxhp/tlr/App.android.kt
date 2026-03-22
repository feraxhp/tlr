package com.feraxhp.tlr

import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
import android.nfc.NfcAdapter
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.feraxhp.tlr.data.getReadDatabase
import com.feraxhp.tlr.reader.TuLlaveReader
import com.feraxhp.tlr.viewModel.ProgressType
import com.feraxhp.tlr.viewModel.ReadVM
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val readVM: ReadVM by viewModels { ReadVMFactory(application) }

    private var nfcStatePollingJob: Job? = null
    private var isReading = false

    @SuppressLint("CoroutineCreationDuringComposition")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen().apply {
            setKeepOnScreenCondition { !readVM.init.value }
        }

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        readVM.turnNFCOnCallback = { OpenNFCConfig() }

        enableEdgeToEdge()
        setContent {
            App(readVM)

            LaunchedEffect(nfcAdapter) {
                nfcAdapter?.let { readVM.changeNfcStatus(it.isEnabled) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableNfcReaderMode() // Activamos el Reader Mode al volver a la app
        startNfcStatePolling()
    }

    override fun onPause() {
        super.onPause()
        disableNfcReaderMode() // Liberamos el sensor NFC si la app va a segundo plano
        stopNfcStatePolling()
    }

    private fun OpenNFCConfig() {
        val intent = Intent(Settings.ACTION_NFC_SETTINGS)
        this.startActivity(intent)
    }

    private fun startNfcStatePolling() {
        nfcStatePollingJob?.cancel()
        nfcStatePollingJob = lifecycleScope.launch {
            while (isActive) {
                val isEnabled = nfcAdapter?.isEnabled ?: false
                if (readVM.nfcStatus.value != isEnabled) {
                    readVM.changeNfcStatus(isEnabled)
                    Log.d("TlrActivity", "NFC state changed: $isEnabled")
                }
                delay(1000)
            }
        }
    }

    private fun stopNfcStatePolling() {
        nfcStatePollingJob?.cancel()
        nfcStatePollingJob = null
    }

    // --- NUEVO MANEJO DE NFC (READER MODE) ---

    private fun enableNfcReaderMode() {
        val options = Bundle()
        // Retraso para evitar lecturas fantasmas y desactivar el sonido molesto de Android
        options.putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250)

        nfcAdapter?.enableReaderMode(this, { tag ->
            // Si ya estamos leyendo, ignoramos este nuevo evento
            if (isReading) return@enableReaderMode
            isReading = true

            // Usamos tu ViewModel para lanzar la corrutina de lectura
            readVM.launch { vm ->
                try {
                    // Instanciamos el lector UNA sola vez para esta tarjeta
                    val reader = TuLlaveReader()

                    val result = reader.readBalance(tag) { p, m ->
                        vm.setProgress(p, m, ProgressType.BALANCE)
                    }
                    readVM.finish(result)

                    // Pequeña pausa para que el chip de la tarjeta "respire" tras cerrar la primera conexión
                    delay(200)

                    val transactionsResult = reader.readTransactions(tag) { p, m ->
                        vm.setProgress(p, m, ProgressType.TRANSACTION)
                    }
                    readVM.finish(transactionsResult)

                } catch (e: Exception) {
                    Log.e("TlrActivity", "Error de lectura general", e)
                } finally { isReading = false }
            }
        }, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, options)
    }

    private fun disableNfcReaderMode() {
        nfcAdapter?.disableReaderMode(this)
    }
}

class ReadVMFactory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReadVM::class.java)) {
            val database = getReadDatabase(application)

            @Suppress("UNCHECKED_CAST")
            return ReadVM(database) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}