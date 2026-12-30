package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.ui.dashboard.DashboardInsights
import dev.orestegabo.sequovendor.ui.dashboard.dashboardActionableNegotiations
import dev.orestegabo.sequovendor.ui.dashboard.dashboardActionableReturns
import dev.orestegabo.sequovendor.ui.dashboard.dashboardInsights
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class DashboardInsightsTest {
    private val merchantId = "dashboard-shop"
    private val now = Instant.parse("2027-01-03T02:00:00Z")

    @Test
    fun salesUseDeliveryDayWhilePaidOrdersUseTheMerchantReceiptDay() {
        val current = order("current", received = "2027-01-02T22:30:00Z").copy(
            orderCreatedAt = "2027-01-02T20:00:00Z",
            status = MerchantSubOrderStatus.PREPARING,
        )
        val yesterday = order("yesterday", delivered = "2027-01-02T18:00:00Z").copy(itemSubtotalCfa = 1_500)
        val today = order("today", delivered = "2027-01-02T23:00:00Z")
        val staleDuplicate = current.copy(deliveredAt = today.deliveredAt, itemSubtotalCfa = 99_000)
        val test = today.copy(id = "test", testOrder = true)
        val unpaid = today.copy(id = "unpaid", orderPaymentStatus = "Pending")
        val rejected = today.copy(id = "rejected", status = MerchantSubOrderStatus.REJECTED)
        val history = snapshot(today, staleDuplicate, yesterday, test, unpaid, rejected)

        val insights = dashboardInsights(merchantId, listOf(current), history, "Africa/Nairobi", now, metricsCurrent = true)

        assertEquals(2_000L, insights.salesTodayCfa)
        assertEquals(1_500L, insights.salesYesterdayCfa)
        assertEquals(1, insights.ordersToday)
        assertEquals(listOf(current, rejected, today, unpaid, yesterday), insights.recentOrders)
    }

    @Test
    fun newerDeliveryReadSupersedesAnOlderActiveQueueSnapshot() {
        val active = order("same").copy(serverNow = "2027-01-03T01:00:00Z")
        val verified = order("same", delivered = "2027-01-03T01:10:00Z").copy(
            serverNow = "2027-01-03T01:20:00Z",
        )

        val insights = dashboardInsights(merchantId, listOf(active), snapshot(verified), "UTC", now, metricsCurrent = true)

        assertEquals(2_000L, insights.salesTodayCfa)
        assertEquals(listOf(verified), insights.recentOrders)
    }

    @Test
    fun missingOrWrongShopHistoryDoesNotProduceZeroMetrics() {
        val current = order("local")
        val wrongShop = order("other").copy(merchantId = "different-shop")
        val unknown = DashboardInsights(null, null, null, listOf(current))
        assertEquals(unknown, dashboardInsights(merchantId, listOf(current), null, "UTC", now, metricsCurrent = true))
        assertEquals(unknown, dashboardInsights(merchantId, listOf(current), snapshot(wrongShop), "UTC", now, metricsCurrent = true))
        assertEquals(
            DashboardInsights(0L, 0L, 0, emptyList()),
            dashboardInsights(merchantId, listOf(wrongShop), snapshot(), "UTC", now, metricsCurrent = true),
        )
    }

    @Test
    fun lastConfirmedOrdersDoNotSupplyCurrentTotals() {
        val active = order("active", received = "2027-01-03T00:30:00Z")
        val delivered = order("delivered", delivered = "2027-01-03T01:10:00Z")

        val stale = dashboardInsights(merchantId, listOf(active), listOf(delivered), "UTC", now, metricsCurrent = false)

        assertEquals(DashboardInsights(null, null, null, listOf(active, delivered)), stale)
    }

    @Test
    fun returnsCountOnlyCurrentSellerCoordinationAndPermitTheScopedLegacyFormat() {
        val coordination = MerchantReturnSnapshot(
            id = "return", orderId = "order", status = "Requested", requestedAt = now.toString(),
            sellerAction = "COORDINATE_CUSTOMER_MANAGED_RETURN",
        )
        val inTransit = coordination.copy(id = "in-transit", status = "CollectedBySequo")
        val refundPending = coordination.copy(id = "refund", status = "RefundPending", sellerAction = null)

        assertNull(dashboardActionableReturns(null, merchantId))
        assertNull(dashboardActionableReturns(listOf(coordination.copy(merchantId = "different-shop")), merchantId))
        assertEquals(listOf(coordination), dashboardActionableReturns(listOf(coordination, inTransit, refundPending), merchantId))
    }

    @Test
    fun negotiationsCountOnlyLivePendingOffersWithAnAction() {
        val offer = VendorNegotiationThread(
            id = "offer", merchantId = merchantId, productId = "product", productName = "Chemise",
            customerOfferCfa = 2_000, localDemo = false, pendingOfferId = "incoming",
            allowedActions = setOf(VendorNegotiationAction.ACCEPT, VendorNegotiationAction.MESSAGE),
        )
        val messageOnly = offer.copy(id = "message", allowedActions = setOf(VendorNegotiationAction.MESSAGE))
        val waiting = offer.copy(id = "waiting", status = VendorNegotiationStatus.MERCHANT_COUNTERED)
        val demo = offer.copy(id = "demo", localDemo = true)

        assertNull(dashboardActionableNegotiations(null, merchantId, now))
        assertNull(dashboardActionableNegotiations(listOf(offer.copy(merchantId = "different-shop")), merchantId, now))
        assertEquals(listOf(offer), dashboardActionableNegotiations(listOf(offer, messageOnly, waiting, demo), merchantId, now))
    }

    private fun snapshot(vararg orders: MerchantSubOrder) = orders.toList()

    private fun order(id: String, received: String = "2027-01-02T16:00:00Z", delivered: String? = null) =
        MerchantSubOrder(
            id = id, subOrderCode = id, merchantId = merchantId, itemSubtotalCfa = 2_000,
            createdAt = received, deliveredAt = delivered, orderPaymentStatus = "Validated",
            status = if (delivered == null) MerchantSubOrderStatus.MERCHANT_PENDING else MerchantSubOrderStatus.HANDED_TO_COURIER,
        )
}
