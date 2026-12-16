package com.feraxhp.tlr.map.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.Settings

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.core.location.LocationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.app.ActivityCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue


private const val MIN_UPDATE_INTERVAL_MS       = 2_500L
private const val MIN_UPDATE_DISTANCE_METERS   = 3f
private const val SIGNIFICANT_TIME_DELTA_MS    = 90_000L
private const val MAX_ACCEPTABLE_ACCURACY_M    = 120f

private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

@Composable
actual fun rememberUserLocationController(): UserLocationController {
    val context        = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val locationMgr    = remember(context) {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    var hasPrecise        by remember(context) { mutableStateOf(context.hasPreciseLocationPermission()) }
    var hasCoarseOnly     by remember(context) { mutableStateOf(context.hasCoarseOnlyLocationPermission()) }
    var isLocationEnabled by remember(locationMgr) { mutableStateOf(locationMgr.isEnabledCompat()) }
    var isStarted         by remember { mutableStateOf(true) }
    var deniedPreciseOnce by remember { mutableStateOf(false) }
    var bestRawLocation   by remember { mutableStateOf<Location?>(null) }

    fun refreshPermissionFlags() {
        val precise = context.hasPreciseLocationPermission()
        hasPrecise = precise
        hasCoarseOnly = context.hasCoarseOnlyLocationPermission()
        isLocationEnabled = locationMgr.isEnabledCompat()
        if (!precise) {
            bestRawLocation = null
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val preciseGranted = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            context.hasPreciseLocationPermission()
        hasPrecise = preciseGranted
        hasCoarseOnly = context.hasCoarseOnlyLocationPermission()
        isLocationEnabled = locationMgr.isEnabledCompat()
        if (!preciseGranted) {
            deniedPreciseOnce = true
            bestRawLocation = null
        }
    }

    // Re-sync permission & GPS toggle whenever returning from system dialogs/settings,
    // and pause location listeners while the app is stopped.
    DisposableEffect(lifecycleOwner, context, locationMgr) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isStarted = true
                    refreshPermissionFlags()
                }
                Lifecycle.Event.ON_RESUME -> {
                    refreshPermissionFlags()
                }
                Lifecycle.Event.ON_STOP -> {
                    isStarted = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(locationMgr, hasPrecise, isLocationEnabled, isStarted) {
        if (!hasPrecise || !isStarted || locationMgr == null) {
            return@DisposableEffect onDispose {}
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!location.isPreciseEnough()) return
                if (isBetterLocation(candidate = location, currentBest = bestRawLocation)) {
                    bestRawLocation = location
                }
            }

            override fun onProviderEnabled(provider: String) {
                isLocationEnabled = locationMgr.isEnabledCompat()
            }

            override fun onProviderDisabled(provider: String) {
                isLocationEnabled = locationMgr.isEnabledCompat()
            }

            @Deprecated(
                message = "Deprecated in Android API 29",
                replaceWith = ReplaceWith(""),
            )
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        // Seed immediately from the freshest precise last-known fix across available providers.
        val lastKnown = locationMgr.bestPreciseLastKnownLocation()
        if ((lastKnown != null) && isBetterLocation(candidate = lastKnown, currentBest = bestRawLocation)) {
            bestRawLocation = lastKnown
        }

        locationMgr.registerUpdatesCompat(listener)

        onDispose {
            runCatching { locationMgr.removeUpdates(listener) }
        }
    }

    val openLocationSettings: () -> Unit = remember(context) {
        {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    val requestPermission: () -> Unit = remember(context, permissionLauncher, deniedPreciseOnce) {
        {
            if (context.hasPreciseLocationPermission()) {
                refreshPermissionFlags()
            } else {
                val activity = context.findActivity()
                val permanentlyDenied = deniedPreciseOnce &&
                    (activity != null) &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                    )

                if (permanentlyDenied) {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                } else {
                    permissionLauncher.launch(LOCATION_PERMISSIONS)
                }
            }
        }
    }

    val userLocation = if (hasPrecise) {
        bestRawLocation?.let { loc ->
            UserLocation(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                speedMetersPerSecond = if (loc.hasSpeed()) loc.speed else null,
                bearingDegrees = if (loc.hasBearing()) loc.bearing else null,
            )
        }
    } else {
        null
    }

    return UserLocationController(
        location = userLocation,
        hasPermission = hasPrecise,
        hasCoarseOnly = hasCoarseOnly,
        isLocationEnabled = isLocationEnabled,
        requestPermission = requestPermission,
        openLocationSettings = openLocationSettings,
    )
}

private fun Context.hasPreciseLocationPermission(): Boolean {
    return ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
}

private fun Context.hasCoarseOnlyLocationPermission(): Boolean {
    val coarse = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return coarse && !hasPreciseLocationPermission()
}

private fun Location.isPreciseEnough(): Boolean {
    return !hasAccuracy() || (accuracy <= MAX_ACCEPTABLE_ACCURACY_M)
}

private fun LocationManager?.isEnabledCompat(): Boolean {
    return (this != null) && runCatching { LocationManagerCompat.isLocationEnabled(this) }.getOrDefault(false)
}

private fun LocationManager.activeProviders(): List<String> {
    val preferred = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER)
        }
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }
    return preferred.filter { provider ->
        runCatching { (provider in allProviders) && isProviderEnabled(provider) }.getOrDefault(false)
    }
}

@SuppressLint("MissingPermission")
private fun LocationManager.bestPreciseLastKnownLocation(): Location? {
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER)
        }
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.PASSIVE_PROVIDER)
    }

    var best: Location? = null
    candidates.forEach { provider ->
        val loc = runCatching { getLastKnownLocation(provider) }.getOrNull() ?: return@forEach
        if (!loc.isPreciseEnough()) return@forEach
        if (isBetterLocation(candidate = loc, currentBest = best)) {
            best = loc
        }
    }
    return best
}

@SuppressLint("MissingPermission")
private fun LocationManager.registerUpdatesCompat(listener: LocationListener) {
    val providers = activeProviders()
    providers.forEach { provider ->
        runCatching {
            requestLocationUpdates(
                provider,
                MIN_UPDATE_INTERVAL_MS,
                MIN_UPDATE_DISTANCE_METERS,
                listener,
                Looper.getMainLooper(),
            )
        }
    }
}

private fun isBetterLocation(candidate: Location, currentBest: Location?): Boolean {
    if (currentBest == null) return true

    val timeDelta   = candidate.time - currentBest.time
    val isMuchNewer = timeDelta > SIGNIFICANT_TIME_DELTA_MS
    val isMuchOlder = timeDelta < -SIGNIFICANT_TIME_DELTA_MS
    val isNewer     = timeDelta > 0L

    if (isMuchNewer) return true
    if (isMuchOlder) return false

    val accuracyDelta          = (candidate.accuracy - currentBest.accuracy).toInt()
    val isMoreAccurate         = accuracyDelta < 0
    val isLessAccurate         = accuracyDelta > 0
    val isSignificantlyLessAcc = accuracyDelta > 80
    val isSameProvider         = candidate.provider == currentBest.provider

    return when {
        isMoreAccurate                                       -> true
        isNewer && !isLessAccurate                           -> true
        isNewer && !isSignificantlyLessAcc && isSameProvider -> true
        else                                                 -> false
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity       -> this
    is ContextWrapper -> baseContext.findActivity()
    else              -> null
}
