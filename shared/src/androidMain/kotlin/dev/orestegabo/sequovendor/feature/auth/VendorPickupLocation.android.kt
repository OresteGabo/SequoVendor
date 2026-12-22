package dev.orestegabo.sequovendor.feature.auth

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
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

@Composable
internal actual fun rememberVendorPickupAddressLookup(): suspend (VendorPickupPin) -> VendorPickupAddress? {
    val context = LocalContext.current.applicationContext
    val locale = when (LocalAppLanguage.current) {
        AppLanguage.English -> Locale.ENGLISH
        AppLanguage.French -> Locale.FRENCH
    }

    return remember(context, locale) {
        { pin -> context.lookupVendorPickupAddress(pin, locale) }
    }
}

private suspend fun Context.lookupVendorPickupAddress(pin: VendorPickupPin, locale: Locale): VendorPickupAddress? {
    if (!pin.valid) return null
    return try {
        if (!Geocoder.isPresent()) return null
        withTimeoutOrNull(8_000) {
            val geocoder = Geocoder(this@lookupVendorPickupAddress, locale)
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                geocoder.readVendorPickupAddresses(pin)
            } else {
                @Suppress("DEPRECATION")
                runInterruptible(Dispatchers.IO) { geocoder.getFromLocation(pin.latitude, pin.longitude, 3) }
            }
            addresses.orEmpty().firstNotNullOfOrNull(Address::toVendorPickupAddress)
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private suspend fun Geocoder.readVendorPickupAddresses(pin: VendorPickupPin): List<Address> =
    suspendCancellableCoroutine { continuation ->
        getFromLocation(pin.latitude, pin.longitude, 3, object : Geocoder.GeocodeListener {
            override fun onGeocode(addresses: List<Address>) {
                if (continuation.isActive) continuation.resume(addresses)
            }

            override fun onError(errorMessage: String?) {
                if (continuation.isActive) continuation.resume(emptyList())
            }
        })
    }

private fun Address.toVendorPickupAddress(): VendorPickupAddress? {
    val city = locality?.trim()?.takeIf(String::isNotEmpty)
    val neighborhood = subLocality?.trim()?.takeIf { it.isNotEmpty() && !it.equals(city, ignoreCase = true) }
    val number = subThoroughfare?.trim()?.takeIf(String::isNotEmpty)
    val streetAddress = thoroughfare?.trim()?.takeIf(String::isNotEmpty)?.let { street ->
        if (number == null || street == number || street.startsWith("$number ")) street else "$number $street"
    }
    if (city == null && neighborhood == null && streetAddress == null) return null
    return VendorPickupAddress(city = city, neighborhood = neighborhood, streetAddress = streetAddress)
}
