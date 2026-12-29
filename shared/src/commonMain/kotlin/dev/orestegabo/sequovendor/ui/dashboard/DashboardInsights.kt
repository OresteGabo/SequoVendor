package dev.orestegabo.sequovendor.ui.dashboard

import dev.orestegabo.sequovendor.core.activity.MerchantActivitySnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.activity.isCompletedVerifiedSale
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.ui.account.NegotiationInboxFilter
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal data class DashboardInsights(
    val salesTodayCfa: Long?,
    val salesYesterdayCfa: Long?,
    val ordersToday: Int?,
    val recentOrders: List<MerchantSubOrder>,
)

internal fun dashboardInsights(
    merchantId: String,
    activeOrders: List<MerchantSubOrder>?,
    activity: MerchantActivitySnapshot?,
    timezone: String,
    now: Instant,
): DashboardInsights {
    val recent = activeOrders.scopedTo(merchantId)
    val history = activity?.orders.scopedTo(merchantId)
    val orders = (recent.orEmpty() + history.orEmpty())
        .groupBy { it.id }
        .values.map { observations ->
            observations.maxBy { it.serverNow.timestamp() ?: it.updatedAt.timestamp() ?: Instant.DISTANT_PAST }
        }
        .filter { it.testOrder != true }
    val recentOrders = orders.sortedWith(
        compareByDescending<MerchantSubOrder> { it.orderCreatedAt.timestamp() ?: it.createdAt.timestamp() }
            .thenBy { it.id },
    )
    if (history == null) return DashboardInsights(null, null, null, recentOrders)

    val zone = runCatching { TimeZone.of(timezone) }.getOrDefault(TimeZone.UTC)
    val today = now.toLocalDateTime(zone).date
    val yesterday = today.minus(1, DateTimeUnit.DAY)
    var salesTodayCfa = 0L
    var salesYesterdayCfa = 0L
    var ordersToday = 0
    for (order in orders) {
        if (order.orderPaymentStatus != "Validated") continue
        val receivedAt = order.createdAt.timestamp() ?: order.orderCreatedAt.timestamp()
        if (receivedAt?.toLocalDateTime(zone)?.date == today) ordersToday++
        if (!order.isCompletedVerifiedSale()) continue
        when (order.deliveredAt.timestamp()?.toLocalDateTime(zone)?.date) {
            today -> salesTodayCfa += order.itemSubtotalCfa
            yesterday -> salesYesterdayCfa += order.itemSubtotalCfa
        }
    }
    return DashboardInsights(salesTodayCfa, salesYesterdayCfa, ordersToday, recentOrders)
}

internal fun dashboardActionableReturns(
    items: List<MerchantReturnSnapshot>?,
    merchantId: String,
): List<MerchantReturnSnapshot>? {
    if (items == null || merchantId.isBlank() || items.any { it.merchantId != null && it.merchantId != merchantId }) {
        return null
    }
    // Older merchant-scoped return responses omit merchantId.
    return items.distinctBy { it.id }.filter {
        it.id.isNotBlank() && it.status.equals("Requested", ignoreCase = true) &&
            it.sellerAction == "COORDINATE_CUSTOMER_MANAGED_RETURN"
    }
}

internal fun dashboardActionableNegotiations(
    threads: List<VendorNegotiationThread>?,
    merchantId: String,
    now: Instant,
): List<VendorNegotiationThread>? {
    if (threads == null || merchantId.isBlank() || threads.any { it.merchantId != merchantId }) return null
    return threads.distinctBy { it.id }.filter {
        it.id.isNotBlank() && !it.localDemo && NegotiationInboxFilter.ActionNeeded.includes(it, now)
    }
}

private fun List<MerchantSubOrder>?.scopedTo(merchantId: String): List<MerchantSubOrder>? =
    this?.takeIf { rows -> merchantId.isNotBlank() && rows.all { it.merchantId == merchantId && it.id.isNotBlank() } }

private fun String?.timestamp(): Instant? = this?.let { runCatching { Instant.parse(it) }.getOrNull() }
