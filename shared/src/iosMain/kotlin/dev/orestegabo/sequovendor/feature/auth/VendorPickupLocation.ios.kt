package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.darwin.NSObject
import kotlin.coroutines.resume

@Composable
internal actual fun rememberCurrentVendorPickupPin(): suspend () -> VendorPickupPin? =
    remember { { currentVendorPickupPin() } }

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
