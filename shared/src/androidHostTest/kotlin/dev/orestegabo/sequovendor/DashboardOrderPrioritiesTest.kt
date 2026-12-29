package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.ACCEPTED
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.CANCELLED
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.HANDED_TO_COURIER
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.MERCHANT_PENDING
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.PACKED_READY
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.PREPARING
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.REJECTED
import dev.orestegabo.sequovendor.ui.dashboard.DashboardOrderPriorities
import dev.orestegabo.sequovendor.ui.dashboard.DashboardOrderTask
import dev.orestegabo.sequovendor.ui.dashboard.DashboardOrderTotals
import dev.orestegabo.sequovendor.ui.dashboard.dashboardOrderTotals
import dev.orestegabo.sequovendor.ui.dashboard.dashboardOrderPriorities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DashboardOrderPrioritiesTest {
    @Test
    fun countsRequireASuccessfulQueueReadForTheSelectedShop() {
        val own = order("own-part")
        assertNull(dashboardOrderPriorities(null, merchant))
        assertNull(dashboardOrderPriorities(emptyList(), ""))
        assertNull(dashboardOrderPriorities(listOf(own.copy(merchantId = null)), merchant))
        assertNull(dashboardOrderPriorities(listOf(own, order("other-part").copy(merchantId = "other-shop")), merchant))
        assertNull(dashboardOrderPriorities(listOf(own, own), merchant))
        assertNull(dashboardOrderPriorities(listOf(own, own.copy(id = "duplicate-parent")), merchant))
        assertEquals(DashboardOrderPriorities(emptyList(), emptyList(), emptyList()), priorities(emptyList()))
    }

    @Test
    fun incomingOrdersSortByServerDeadlineWithStableFallbackForUntimedOrders() {
        val urgent = order("urgent").copy(
            responseState = "PENDING", responseDeadlineAt = at(4), sellerResponseDueAt = at(9),
        )
        val following = order("following").copy(responseState = "PENDING", responseDeadlineAt = at(10))
        val legacyTarget = order("legacy-with-target").copy(sellerResponseDueAt = at(8))
        val legacyUntimed = order("legacy-untimed").copy(orderPaymentStatus = null, orderStatus = null, createdAt = at(1))
        val malformed = order("malformed").copy(responseDeadlineAt = "unavailable", orderCreatedAt = at(2))
        val priorities = priorities(listOf(malformed, following, legacyUntimed, legacyTarget, urgent))

        assertEquals(listOf("urgent", "legacy-with-target", "following", "legacy-untimed", "malformed"), priorities.incoming.ids())
        assertEquals(listOf(at(4), at(8), at(10), null, null), priorities.incoming.map { it.deadlineAt })
        assertTrue(priorities.incoming.none { it.pastDeadlineAtSnapshot })
    }

    @Test
    fun terminalAndUnpaidOrdersNeverBecomeDashboardWork() {
        val excluded = listOf(
            order("expired").copy(responseState = "EXPIRED"),
            order("cutoff").copy(responseState = "PENDING", responseDeadlineAt = at(8), serverNow = at(8)),
            order("ruled-out").copy(responseDisposition = "OPERATIONS_REVIEW_REQUIRED"),
            order("response-recorded").copy(responseState = "ACCEPTED"),
            order("handed-off", HANDED_TO_COURIER),
            order("refused", REJECTED),
            order("cancelled", CANCELLED),
            order("delivery", ACCEPTED).copy(deliveredAt = at(8)),
            order("refunding", PACKED_READY).copy(orderStatus = "REFUNDED"),
            order("parent-closed", PREPARING).copy(orderStatus = "Cancelled"),
            order("payment-pending", ACCEPTED).copy(orderPaymentStatus = "Pending"),
            order("payment-failed", PACKED_READY).copy(orderPaymentStatus = "Failed"),
        )
        val visible = order("before-cutoff").copy(responseState = "PENDING", responseDeadlineAt = at(8), serverNow = at(7))
        val priorities = priorities(excluded + visible)

        assertEquals(listOf("before-cutoff"), priorities.incoming.ids())
        assertTrue(priorities.preparation.isEmpty())
        assertTrue(priorities.handoff.isEmpty())
    }

    @Test
    fun packingTargetsUseServerTimeAndReadyTasksUseTheirOwnStage() {
        val overdue = order("preparing", PREPARING).copy(packingDueAt = at(7), serverNow = at(8))
        val upcoming = order("accepted", ACCEPTED).copy(packingDueAt = at(9), serverNow = at(8))
        val unknownClock = order("no-server-time", ACCEPTED).copy(packingDueAt = at(6))
        val readyOld = order("ready-old", PACKED_READY).copy(packingDueAt = at(5), packedReadyAt = at(6), serverNow = at(8))
        val readyReviewed = order("ready-reviewed", PACKED_READY).copy(packedReadyAt = at(7), packageCount = 3, orderUnderReview = true)
        val priorities = priorities(listOf(readyReviewed, upcoming, unknownClock, overdue, readyOld))

        assertEquals(listOf("no-server-time", "preparing", "accepted"), priorities.preparation.ids())
        assertEquals(listOf(false, true, false), priorities.preparation.map { it.pastDeadlineAtSnapshot })
        assertEquals(listOf("ready-old", "ready-reviewed"), priorities.handoff.ids())
        assertTrue(priorities.handoff.all { it.deadlineAt == null })
        assertFalse(priorities.handoff.any { it.pastDeadlineAtSnapshot })
        assertEquals(3, priorities.handoff.last().order.packageCount)
        assertTrue(priorities.handoff.last().underReview)
    }

    @Test
    fun reviewRemainsVisibleWithoutPresentingAnObsoletePackingTarget() {
        val packing = order("reviewed-preparation", PREPARING).copy(
            packingDueAt = at(7), serverNow = at(8), responseDisposition = "OPERATIONS_REVIEW_REQUIRED",
        )
        val pendingSibling = order("pending-sibling").copy(
            responseState = "PENDING", responseDeadlineAt = at(9), serverNow = at(8), orderUnderReview = true,
        )
        val priorities = priorities(listOf(packing, pendingSibling))

        val review = priorities.preparation.single()
        assertTrue(review.underReview)
        assertNull(review.deadlineAt)
        assertFalse(review.pastDeadlineAtSnapshot)
        assertEquals(at(9), priorities.incoming.single().deadlineAt)
    }

    @Test
    fun dashboardTotalsUseTheShopDateAndCountACompletedHandoffOnce() {
        val current = "2026-01-02T00:15:00Z"
        val previousUtcDay = "2026-01-01T23:30:00Z"
        val received = order("today").copy(createdAt = previousUtcDay)
        val handoff = order("finished", HANDED_TO_COURIER).copy(
            createdAt = "2026-01-01T12:00:00Z", handedToCourierAt = previousUtcDay,
        )
        val unpaid = order("unpaid").copy(createdAt = current, orderPaymentStatus = "Pending")
        val cancelled = order("cancelled", CANCELLED).copy(createdAt = current, deliveredAt = current)
        val history = listOf(received, handoff, unpaid, cancelled)

        val paris = dashboardOrderTotals(listOf(received), history, merchant, "Europe/Paris", current)
        assertEquals(DashboardOrderTotals(2, 1, 1), paris)
        val lome = dashboardOrderTotals(listOf(received), history, merchant, "Africa/Lome", current)
        assertEquals(DashboardOrderTotals(1, 0, 0), lome)
    }

    @Test
    fun dashboardDoesNotDisplayPartialOrCrossShopHistoryAsTotals() {
        val received = order("today").copy(createdAt = at(0))
        val partial = dashboardOrderTotals(listOf(received), null, merchant, "Africa/Lome", at(1))
        val foreign = dashboardOrderTotals(listOf(received), listOf(received.copy(merchantId = "other-shop")),
            merchant, "Africa/Lome", at(1))
        assertEquals(DashboardOrderTotals(null, 1, null), partial)
        assertEquals(partial, foreign)
    }

    private fun priorities(orders: List<MerchantSubOrder>): DashboardOrderPriorities =
        assertNotNull(dashboardOrderPriorities(orders, merchant))

    private fun List<DashboardOrderTask>.ids(): List<String> = map { it.order.id }

    private fun order(id: String, status: MerchantSubOrderStatus = MERCHANT_PENDING): MerchantSubOrder =
        MerchantSubOrder(
            id = id, subOrderCode = "PART-$id", merchantId = merchant, orderId = "order-$id", status = status,
            orderStatus = "ACCEPTED_FOR_FULFILLMENT", orderPaymentStatus = "Validated",
        )

    private fun at(minute: Int): String = "2026-01-01T12:${minute.toString().padStart(2, '0')}:00Z"

    private companion object {
        const val merchant = "shop-fixture"
    }
}
