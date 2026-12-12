package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlinx.serialization.Serializable

enum class MerchantHandoffState {
    NOT_READY,
    WAITING_FOR_DISPATCH,
    WAITING_FOR_RIDER,
    READY_FOR_RIDER,
    WAITING_FOR_CONSOLIDATION,
    READY_FOR_CUSTOMER,
    COLLECTED,
    ON_HOLD,
    UNAVAILABLE,
}

@Serializable
data class MerchantHandoffSnapshot(
    val subOrderId: String,
    val merchantId: String,
    val mode: String? = null,
    val state: String,
    val packageCount: Int,
    val reference: String,
    val collectedAt: String? = null,
    val reasonCode: String? = null,
    val deliveryReference: String? = null,
    val relayName: String? = null,
) {
    val handoffState: MerchantHandoffState
        get() = when (val parsed = MerchantHandoffState.entries.firstOrNull { it.name == state }) {
            MerchantHandoffState.READY_FOR_RIDER -> parsed.takeIf {
                packageCount > 0 && mode in setOf("HOME_DELIVERY", "SEQUO_CONSOLIDATION", "RELAY_PICKUP")
            } ?: MerchantHandoffState.UNAVAILABLE
            MerchantHandoffState.READY_FOR_CUSTOMER -> parsed.takeIf {
                packageCount > 0 && mode == "CUSTOMER_PICKUP"
            } ?: MerchantHandoffState.UNAVAILABLE
            null -> MerchantHandoffState.UNAVAILABLE
            else -> parsed
        }
}

internal fun MerchantSubOrder.showsHandoff(): Boolean =
    status == MerchantSubOrderStatus.PACKED_READY || status == MerchantSubOrderStatus.HANDED_TO_COURIER
