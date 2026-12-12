package dev.orestegabo.sequovendor.core.notifications

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class VendorPushPermission { UNCONFIGURED, NOT_DETERMINED, DENIED, GRANTED }

internal data class VendorDevicePushState(
    val permission: VendorPushPermission = VendorPushPermission.UNCONFIGURED,
    val token: String? = null,
) {
    override fun toString() = "VendorDevicePushState(permission=$permission)"
}

internal val VendorNotificationId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")

internal fun ApiFailure.canRetryPushRequest(): Boolean = when (kind) {
    ApiFailureKind.NetworkUnavailable, ApiFailureKind.RateLimited, ApiFailureKind.ServerUnavailable -> true
    else -> false
}

internal data class VendorPushActions(
    val pendingTap: String? = null,
    val lastDelivery: String? = null,
    private val handled: List<String> = emptyList(),
    private val delivered: List<String> = emptyList(),
) {
    fun tap(id: String) = if (id in handled) this else copy(pendingTap = id)

    fun deliver(id: String) = if (id in delivered) this else copy(
        lastDelivery = id,
        delivered = (delivered + id).takeLast(64),
    )

    fun finishTap(id: String) = copy(
        pendingTap = pendingTap.takeUnless { it == id },
        handled = (handled.filterNot { it == id } + id).takeLast(64),
    )
}

/** Bridges only the device state and opaque delivery IDs. Cross-shop routing always needs an inbox read. */
object VendorPushBridge {
    private val device = MutableStateFlow(VendorDevicePushState())
    internal val deviceState = device.asStateFlow()
    private val actions = MutableStateFlow(VendorPushActions())
    internal val notifications = actions.asStateFlow()
    private val eligibility = MutableStateFlow<Boolean?>(null)
    val sessionEligible = eligibility.asStateFlow()

    fun updatePermission(permission: VendorPushPermission) {
        device.update { it.copy(permission = permission) }
    }

    fun updateToken(token: String?) {
        device.update { it.copy(token = token?.takeIf { value -> value.length in 32..4096 }) }
    }

    fun receiveTap(appFamily: String?, notificationId: String?) {
        val id = checkedMessage(appFamily, notificationId) ?: return
        actions.update { it.tap(id) }
    }

    fun receiveDelivery(appFamily: String?, notificationId: String?) {
        val id = checkedMessage(appFamily, notificationId) ?: return
        actions.update { it.deliver(id) }
    }

    internal fun finishTap(id: String) {
        actions.update { it.finishTap(id) }
    }

    internal fun setSessionEligible(eligible: Boolean) {
        if (!eligible) actions.update { state ->
            val pending = state.pendingTap
            (if (pending == null) state else state.finishTap(pending)).copy(lastDelivery = null)
        }
        eligibility.value = eligible
    }

    private fun checkedMessage(appFamily: String?, notificationId: String?): String? =
        notificationId?.takeIf { appFamily == SequoMerchantAppFamily && VendorNotificationId.matches(it) }
}
