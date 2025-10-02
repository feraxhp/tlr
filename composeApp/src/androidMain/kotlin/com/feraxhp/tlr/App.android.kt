package com.feraxhp.tlr

import android.annotation.SuppressLint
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
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feraxhp.tlr.data.ReadDatabase
import com.feraxhp.tlr.data.getReadDatabase
import com.feraxhp.tlr.reader.TuLlaveReader
import com.feraxhp.tlr.viewModel.ReadVM


class AppActivity : ComponentActivity() {
    private var nfcAdapter: NfcAdapter? = null
    private lateinit var readVM: ReadVM
    private lateinit var database: ReadDatabase

    private val nfcStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) {
                val state = intent.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, NfcAdapter.STATE_OFF)
                val isEnabled = (state == NfcAdapter.STATE_ON)

                if (::readVM.isInitialized) { readVM.changeNfcStatus(isEnabled) }
            }
        }
    }

    @SuppressLint("CoroutineCreationDuringComposition")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        database = getReadDatabase(this)

        enableEdgeToEdge()
        setContent {
            readVM = viewModel<ReadVM>(key = "readVM")
            readVM.initDatabase(database)
            App(readVM)

            LaunchedEffect(nfcAdapter)
            { nfcAdapter?.let { readVM.changeNfcStatus(it.isEnabled) } }

            LaunchedEffect(key1 = true)
            { this@AppActivity.handleNfcIntent(intent) }
        }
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
        nfcAdapter?.let {
            if (::readVM.isInitialized) {
                readVM.changeNfcStatus(it.isEnabled)
            }
        }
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
                    if (::readVM.isInitialized) {
                        readVM.launch { vm ->
                            val result = TuLlaveReader().readBalance(tag) { p, m ->
                                vm.setProgress(p, m)
                            }

                            readVM.finish(result)
                        }
                    }
                }
            }
        }
    }
}

