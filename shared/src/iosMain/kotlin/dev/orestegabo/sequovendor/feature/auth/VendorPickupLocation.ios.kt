package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLGeocoder
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.CLPlacemark
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.Foundation.NSLocale
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

@Composable
internal actual fun rememberCurrentVendorPickupPin(): suspend () -> VendorPickupPin? =
    remember { { currentVendorPickupPin() } }

@Composable
internal actual fun rememberVendorPickupAddressLookup(): suspend (VendorPickupPin) -> VendorPickupAddress? {
    val locale = when (LocalAppLanguage.current) {
        AppLanguage.English -> "en"
        AppLanguage.French -> "fr"
    }
    return remember(locale) { { pin -> vendorPickupAddress(pin, locale) } }
}

@OptIn(ExperimentalForeignApi::class)
@Suppress("DEPRECATION") // CLGeocoder supports the app's minimum iOS version, 18.2.
private suspend fun vendorPickupAddress(pin: VendorPickupPin, locale: String): VendorPickupAddress? {
    if (!pin.valid) return null
    return withTimeoutOrNull(8_000) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val geocoder = CLGeocoder()
                continuation.invokeOnCancellation {
                    dispatch_async(dispatch_get_main_queue()) { geocoder.cancelGeocode() }
                }
                if (!continuation.isActive) return@suspendCancellableCoroutine
                val location = CLLocation(latitude = pin.latitude, longitude = pin.longitude)
                geocoder.reverseGeocodeLocation(location, NSLocale(localeIdentifier = locale)) { placemarks, _ ->
                    if (continuation.isActive) {
                        val address = placemarks.orEmpty().filterIsInstance<CLPlacemark>()
                            .firstNotNullOfOrNull { it.vendorPickupAddress() }
                        continuation.resume(address)
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun CLPlacemark.vendorPickupAddress(): VendorPickupAddress? {
    val city = locality?.trim()?.takeIf(String::isNotEmpty)
    val neighborhood = subLocality?.trim()?.takeIf { it.isNotEmpty() && !it.equals(city, ignoreCase = true) }
    val streetAddress = thoroughfare?.trim()?.takeIf(String::isNotEmpty)?.let { street ->
        listOfNotNull(subThoroughfare?.trim()?.takeIf(String::isNotEmpty), street).joinToString(" ")
    }
    if (city == null && neighborhood == null && streetAddress == null) return null
    return VendorPickupAddress(city = city, neighborhood = neighborhood, streetAddress = streetAddress)
}

@OptIn(ExperimentalForeignApi::class)
private suspend fun currentVendorPickupPin(): VendorPickupPin? = withTimeoutOrNull(25_000) {
    suspendCancellableCoroutine { continuation ->
        val manager = CLLocationManager()
        var permissionRequested = false
        var positionRequested = false

        fun finish(pin: VendorPickupPin?) {
            manager.stopUpdatingLocation()
            manager.delegate = null
            if (continuation.isActive) continuation.resume(pin)
        }

        val delegate = object : NSObject(), CLLocationManagerDelegateProtocol {
            fun updateAuthorization() {
                if (!continuation.isActive) return
                when (manager.authorizationStatus) {
                    kCLAuthorizationStatusAuthorizedAlways, kCLAuthorizationStatusAuthorizedWhenInUse -> {
                        if (!positionRequested) {
                            positionRequested = true
                            manager.requestLocation()
                        }
                    }
                    kCLAuthorizationStatusNotDetermined -> {
                        if (!permissionRequested) {
                            permissionRequested = true
                            manager.requestWhenInUseAuthorization()
                        }
                    }
                    kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted -> finish(null)
                    else -> finish(null)
                }
            }

            override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) = updateAuthorization()

            override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
                val location = didUpdateLocations.lastOrNull() as? CLLocation
                val point = location?.coordinate?.useContents { VendorPickupPin(latitude, longitude) }
                finish(point?.takeIf { it.valid })
            }

            override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) = finish(null)
        }
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.delegate = delegate
        // CoreLocation retains its delegate weakly. Keep it alive until the request finishes.
        continuation.invokeOnCancellation {
            manager.stopUpdatingLocation()
            manager.delegate = null
            delegate.hashCode()
        }
        delegate.updateAuthorization()
    }
}
