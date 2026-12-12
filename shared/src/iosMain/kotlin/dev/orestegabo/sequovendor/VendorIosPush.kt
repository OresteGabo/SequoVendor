package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.notifications.VendorPushBridge
import dev.orestegabo.sequovendor.core.notifications.VendorPushPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

class VendorIosPushSessionObservation internal constructor(private val job: Job) {
    fun cancel() = job.cancel()
}

fun observeVendorIosPushSession(onChanged: (String) -> Unit): VendorIosPushSessionObservation =
    VendorIosPushSessionObservation(CoroutineScope(Dispatchers.Main.immediate).launch {
        VendorPushBridge.sessionEligible.filterNotNull().collect { eligible ->
            onChanged(if (eligible) "eligible" else "ineligible")
        }
    })

fun updateVendorIosPushPermission(status: String) {
    val permission = when (status) {
        "granted" -> VendorPushPermission.GRANTED
        "denied" -> VendorPushPermission.DENIED
        "notDetermined" -> VendorPushPermission.NOT_DETERMINED
        else -> VendorPushPermission.UNCONFIGURED
    }
    if (permission != VendorPushPermission.GRANTED) VendorPushBridge.updateToken(null)
    VendorPushBridge.updatePermission(permission)
}

fun updateVendorIosPushToken(token: String?) {
    VendorPushBridge.updateToken(token)
}

fun receiveVendorIosPush(appFamily: String?, notificationId: String?, tapped: Boolean) {
    if (tapped) VendorPushBridge.receiveTap(appFamily, notificationId)
    else VendorPushBridge.receiveDelivery(appFamily, notificationId)
}
