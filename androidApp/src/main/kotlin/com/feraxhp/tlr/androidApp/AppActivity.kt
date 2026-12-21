package com.feraxhp.tlr.androidApp

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import com.feraxhp.tlr.viewModel.ReadVM
import kotlinx.coroutines.Job
import com.feraxhp.tlr.App
import com.feraxhp.tlr.data.getReadDatabase
import com.feraxhp.tlr.reader.TuLlaveReader
import com.feraxhp.tlr.transit.TransitRepository
import com.feraxhp.tlr.transit.data.getTransitDatabase
import com.feraxhp.tlr.transit.sync.AndroidGtfsCacheStorage
import com.feraxhp.tlr.transit.sync.GtfsIndexSyncService
import com.feraxhp.tlr.viewModel.MapVM
import com.feraxhp.tlr.viewModel.ProgressType
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class AppActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val readVM: ReadVM by viewModels { ReadVMFactory(application) }
    private val mapVM: MapVM by viewModels { MapVMFactory(application) }

    private var nfcStatePollingJob: Job? = null
    private var isReading = false

    @SuppressLint("CoroutineCreationDuringComposition")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen().apply {
            setKeepOnScreenCondition { !readVM.init.value }
        }

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        readVM.turnNFCOnCallback = { openNFCConfig() }

        enableEdgeToEdge()
        setContent {
            App(readVM = readVM, mapVM = mapVM)

            LaunchedEffect(nfcAdapter) {
                nfcAdapter?.let { readVM.changeNfcStatus(it.isEnabled) }
            }
        }

        // Process tag immediately if app was launched via NFC intent
        handleNfcIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Process tag if app receives a new NFC intent while already alive
        handleNfcIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        enableNfcReaderMode() // Enable Reader Mode when returning to the app
        startNfcStatePolling()
    }

    override fun onPause() {
        super.onPause()
        disableNfcReaderMode() // Release NFC sensor if app goes to background
        stopNfcStatePolling()
    }

    private fun openNFCConfig() {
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
                delay(1000.milliseconds)
            }
        }
    }

    private fun stopNfcStatePolling() {
        nfcStatePollingJob?.cancel()
        nfcStatePollingJob = null
    }

    // --- NFC HANDLING (READER MODE & INTENT) ---

    private fun handleNfcIntent(intent: Intent) {
        when (intent.action) {
            NfcAdapter.ACTION_TAG_DISCOVERED,
            NfcAdapter.ACTION_TECH_DISCOVERED,
            NfcAdapter.ACTION_NDEF_DISCOVERED -> {
                val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(NfcAdapter.EXTRA_TAG) as? Tag
                }

                tag?.let { processNfcTag(it) }
            }
        }
    }

    private fun enableNfcReaderMode() {
        val options = Bundle()
        // Delay to prevent ghost reads and disable the default annoying Android sound
        options.putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250)

        nfcAdapter?.enableReaderMode(this, { tag ->
            processNfcTag(tag)
        }, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, options)
    }

    private fun disableNfcReaderMode() {
        nfcAdapter?.disableReaderMode(this)
    }

    private fun processNfcTag(tag: Tag) {
        if (isReading) return
        isReading = true

        readVM.launch { vm ->
            try {
                val reader = TuLlaveReader()

                val result = reader.readBalance(tag) { p, m ->
                    vm.setProgress(p, m, ProgressType.BALANCE)
                }
                readVM.finish(result)

                delay(200.milliseconds)

                val transactionsResult = reader.readTransactions(tag) { p, m ->
                    vm.setProgress(p, m, ProgressType.TRANSACTION)
                }
                readVM.finish(transactionsResult)

            } catch (e: Exception) {
                Log.e("TlrActivity", "General read error", e)
            } finally {
                isReading = false
            }
        }
    }
}

class ReadVMFactory(val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReadVM::class.java)) {
            val database = getReadDatabase(application)

            @Suppress("UNCHECKED_CAST")
            return ReadVM(database) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

class MapVMFactory(val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MapVM::class.java)) {
            val database        = getTransitDatabase(application)
            val repository      = TransitRepository(database)
            val gtfsSyncService = GtfsIndexSyncService(
                cacheStorage = AndroidGtfsCacheStorage(application),
            )

            @Suppress("UNCHECKED_CAST")
            return MapVM(
                repository = repository,
                gtfsSyncService = gtfsSyncService,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

@Composable
private fun ThemeChanged(isDark: Boolean) {
    val view = LocalView.current
    LaunchedEffect(isDark) {
        val window = (view.context as Activity).window
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = isDark
            isAppearanceLightNavigationBars = isDark
        }
    }
}
