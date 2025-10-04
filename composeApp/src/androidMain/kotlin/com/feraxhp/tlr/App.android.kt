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
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.feraxhp.tlr.data.getReadDatabase
import com.feraxhp.tlr.reader.TuLlaveReader
import com.feraxhp.tlr.viewModel.ProgressType
import com.feraxhp.tlr.viewModel.ReadVM


class AppActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private val readVM: ReadVM by viewModels { ReadVMFactory(application) }

    private val nfcStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) {
                val state = intent.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, NfcAdapter.STATE_OFF)
                val isEnabled = (state == NfcAdapter.STATE_ON)

                readVM.changeNfcStatus(isEnabled)
            }
        }
    }

    @SuppressLint("CoroutineCreationDuringComposition")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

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

        val intentFilter = IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
        ContextCompat.registerReceiver(
            this, nfcStateReceiver,
            intentFilter, ContextCompat.RECEIVER_NOT_EXPORTED
        )
        nfcAdapter?.let { readVM.changeNfcStatus(it.isEnabled) }
    }

    override fun onPause() {
        super.onPause()
        disableNfcForegroundDispatch()
        unregisterReceiver(nfcStateReceiver)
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

