package com.feraxhp.tlr.map.location

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest

import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue


@SuppressLint("MissingPermission")
@Composable
actual fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val cm      = remember(context) {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }

    var isOnline by remember(cm) { mutableStateOf(cm.hasInternetNow()) }

    DisposableEffect(cm) {
        if (cm == null) return@DisposableEffect onDispose {}

        val activeNetworks = HashSet<Network>()
        cm.activeNetwork?.let { net ->
            val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull()
            if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) {
                activeNetworks.add(net)
            }
        }
        isOnline = activeNetworks.isNotEmpty() || cm.hasInternetNow()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                activeNetworks.add(network)
                isOnline = true
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    activeNetworks.add(network)
                } else {
                    activeNetworks.remove(network)
                }
                isOnline = activeNetworks.isNotEmpty() || cm.hasInternetNow()
            }

            override fun onLost(network: Network) {
                activeNetworks.remove(network)
                isOnline = activeNetworks.isNotEmpty() || cm.hasInternetNow()
            }

            override fun onUnavailable() {
                activeNetworks.clear()
                isOnline = false
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching { cm.registerNetworkCallback(request, callback) }

        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    return isOnline
}

@SuppressLint("MissingPermission")
private fun ConnectivityManager?.hasInternetNow(): Boolean {
    if (this == null) return true
    val network = runCatching { activeNetwork }.getOrNull() ?: return false
    val caps    = runCatching { getNetworkCapabilities(network) }.getOrNull() ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
