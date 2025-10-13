package com.feraxhp.tlr

import android.annotation.SuppressLint
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.launch
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.feraxhp.tlr.data.getReadDatabase
import com.feraxhp.tlr.reader.TuLlaveReader
import com.feraxhp.tlr.viewModel.ProgressType
import com.feraxhp.tlr.viewModel.ReadVM
import android.provider.Settings
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch


class AppActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val readVM: ReadVM by viewModels { ReadVMFactory(application) }

    private var nfcStatePollingJob: Job? = null

    @SuppressLint("CoroutineCreationDuringComposition")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen().apply {
            setKeepOnScreenCondition { !readVM.init.value }
        }

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        readVM.turnNFCOnCallback = { OpenNFCConfig() };

        enableEdgeToEdge()
        setContent {
            App(readVM)

            LaunchedEffect(nfcAdapter)
            { nfcAdapter?.let { readVM.changeNfcStatus(it.isEnabled) } }
        }

        handleNfcIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        setupNfcForegroundDispatch()

        startNfcStatePolling()
    }

    override fun onPause() {
        super.onPause()
        disableNfcForegroundDispatch()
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
                    Log.d("TlrActivity", "NFC state changed (detected by polling): $isEnabled")
                }
                delay(1000)
            }
        }
    }

    private fun stopNfcStatePolling() {
        nfcStatePollingJob?.cancel()
        nfcStatePollingJob = null
    }

    private fun setupNfcForegroundDispatch() {
        nfcAdapter?.let { adapter ->
            val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pendingIntent = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            adapter.enableForegroundDispatch(this, pendingIntent, null, null)
        }
    }

    private fun disableNfcForegroundDispatch() {
        nfcAdapter?.disableForegroundDispatch(this)
    }

    private fun handleNfcIntent(intent: Intent) {
        when (intent.action) {
            NfcAdapter.ACTION_TAG_DISCOVERED,
            NfcAdapter.ACTION_TECH_DISCOVERED -> {
                val tag: Tag? = if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
                else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(NfcAdapter.EXTRA_TAG) as? Tag
                }

                tag?.let { tag ->
                    readVM.launch { vm ->
                        val result = TuLlaveReader().readBalance(tag) { p, m ->
                            vm.setProgress(p, m, ProgressType.BALANCE)
                        }

                        readVM.finish(result)

                        val transactionsResult = TuLlaveReader().readTransactions(tag) { p, m ->
                            vm.setProgress(p, m, ProgressType.TRANSACTION)
                        }

                        readVM.finish(transactionsResult)
                    }
                }
            }
        }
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
