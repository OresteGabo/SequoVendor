package dev.orestegabo.sequovendor.feature.auth

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private class PendingLocationPermission {
    var request: CancellableContinuation<Boolean>? = null
}

@Composable
internal actual fun rememberCurrentVendorPickupPin(): suspend () -> VendorPickupPin? {
    val context = LocalContext.current
    val pending = remember { PendingLocationPermission() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val request = pending.request
        pending.request = null
        if (request?.isActive == true) request.resume(context.locationAllowed())
    }
    return remember(context, launcher) {
        {
            withTimeoutOrNull(25_000) {
                val granted = context.locationAllowed() || suspendCancellableCoroutine { request ->
                    pending.request = request
                    request.invokeOnCancellation { if (pending.request === request) pending.request = null }
                    launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                if (granted) context.readVendorPickupLocation() else null
            }
        }
    }
}

private fun Context.locationAllowed(): Boolean =
    hasLocationPermission(Manifest.permission.ACCESS_FINE_LOCATION) ||
        hasLocationPermission(Manifest.permission.ACCESS_COARSE_LOCATION)

private fun Context.hasLocationPermission(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private suspend fun Context.readVendorPickupLocation(): VendorPickupPin? {
    val manager = getSystemService(LocationManager::class.java) ?: return null
    val providers = if (hasLocationPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    } else {
        listOf(LocationManager.NETWORK_PROVIDER)
    }
    val provider = providers.firstOrNull(manager::isProviderEnabled) ?: return null
    return suspendCancellableCoroutine { continuation ->
        val listener = object : LocationListener {
            private fun complete(pin: VendorPickupPin?) {
                manager.removeUpdates(this)
                if (continuation.isActive) continuation.resume(pin)
            }

            override fun onLocationChanged(location: Location) =
                complete(VendorPickupPin(location.latitude, location.longitude).takeIf { it.valid })

            override fun onProviderDisabled(provider: String) = complete(null)
            override fun onProviderEnabled(provider: String) = Unit

            @Deprecated("Legacy Android callback")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        continuation.invokeOnCancellation { manager.removeUpdates(listener) }
        try {
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
            if (continuation.isActive) continuation.resume(null)
        } catch (_: IllegalArgumentException) {
            if (continuation.isActive) continuation.resume(null)
        }
    }
}
