package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderAction
import dev.orestegabo.sequovendor.core.fulfillment.isMerchantHistory
import dev.orestegabo.sequovendor.core.fulfillment.MerchantSubOrderDto
import dev.orestegabo.sequovendor.core.fulfillment.toDomain
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.ui.orders.VendorOrdersTab
import dev.orestegabo.sequovendor.ui.orders.currentVendorAction
import dev.orestegabo.sequovendor.ui.orders.customerOrderStateResource
import dev.orestegabo.sequovendor.ui.orders.filterByReference
import dev.orestegabo.sequovendor.ui.orders.fulfillmentNextStep
import dev.orestegabo.sequovendor.ui.orders.queueStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.finance_order_accepted
import sequovendor.shared.generated.resources.finance_order_cancelled
import sequovendor.shared.generated.resources.finance_order_delivered
import sequovendor.shared.generated.resources.finance_order_refunded
import sequovendor.shared.generated.resources.incoming_order_review
import sequovendor.shared.generated.resources.vendor_order_help_closed
import sequovendor.shared.generated.resources.vendor_order_help_expired
import sequovendor.shared.generated.resources.vendor_order_help_pack
import sequovendor.shared.generated.resources.vendor_order_help_payment
import sequovendor.shared.generated.resources.vendor_order_help_prepare
import sequovendor.shared.generated.resources.vendor_order_help_respond
import sequovendor.shared.generated.resources.vendor_order_help_returns

class VendorOrdersQueueTest {
    private val pending = MerchantSubOrder(
        id = "fixture-part",
        subOrderCode = "SQ-legacy-part",
        orderId = "SQ-legacy-parent",
        publicReference = "MAB-CDE-FJZ",
        orderReference = "C12-345-6E6",
        orderStatus = "ACCEPTED_FOR_FULFILLMENT",
        orderPaymentStatus = "Validated",
    )

    @Test
    fun stageOrderingAndTerminalStateClassifyThePaidPart() {
        val inProgress = pending.copy(status = MerchantSubOrderStatus.PREPARING)
        val ready = pending.copy(status = MerchantSubOrderStatus.PACKED_READY)
        val handedOff = pending.copy(status = MerchantSubOrderStatus.HANDED_TO_COURIER)
        val closed = handedOff.copy(orderStatus = "REFUNDED")

        assertEquals(VendorOrdersTab.orderFilters.drop(1), listOf(pending, inProgress, ready, handedOff, closed).map { it.queueStage() })
        assertEquals(VendorOrdersTab.InProgress, pending.copy(status = MerchantSubOrderStatus.ACCEPTED).queueStage())
        for (parentState in listOf("DELIVERED", "CANCELLED", "RETURN_REQUESTED", "RETURNED", "REFUNDED")) {
            assertEquals(VendorOrdersTab.Closed, handedOff.copy(orderStatus = parentState).queueStage())
        }
        assertEquals(VendorOrdersTab.HandedOff, handedOff.copy(orderStatus = null).queueStage())
        assertEquals(VendorOrdersTab.Closed, handedOff.copy(orderStatus = null, deliveredAt = "2026-11-07T10:00:00Z").queueStage())
        assertEquals(VendorOrdersTab.Closed, pending.copy(status = MerchantSubOrderStatus.REJECTED).queueStage())
    }

    @Test
    fun referenceSearchMatchesPartAndParentAcrossHistoryAndSupportsLegacy() {
        val legacy = pending.copy(id = "legacy", publicReference = null, orderReference = null, subOrderCode = "SQ-legacy-closed",
            orderId = "SQ-old-parent", status = MerchantSubOrderStatus.HANDED_TO_COURIER)
        val orders = listOf(pending, legacy)

        assertEquals(listOf(pending), orders.filterByReference(" mab cde-fjz "))
        assertEquals(listOf(pending), orders.filterByReference("c12 345 6e6"))
        assertEquals(listOf(legacy), orders.filterByReference("sq legacy closed"))
        assertEquals(listOf(legacy), orders.filterByReference("sq-old-parent"))
        assertEquals(emptyList(), orders.filterByReference("C90-999-999"))
        assertEquals(emptyList(), orders.filterByReference("---"))
        assertEquals(orders, orders.filterByReference(""))
    }

    @Test
    fun nextActionUsesConfirmedPaidStateAndTimedResponseDeadline() {
        val timed = pending.copy(
            responseDeadlineAt = "2026-11-07T10:15:00Z",
            serverNow = "2026-11-07T10:14:59Z",
        )

        assertEquals(VendorOrderAction.Accept, timed.currentVendorAction())
        val expiredBeforeWriteback = timed.copy(serverNow = "2026-11-07T10:15:00Z")
        assertNull(expiredBeforeWriteback.currentVendorAction())
        assertEquals(VendorOrdersTab.New, expiredBeforeWriteback.queueStage())
        assertEquals(VendorOrdersTab.Closed, expiredBeforeWriteback.copy(responseState = "EXPIRED").queueStage())
        assertNull(pending.copy(orderPaymentStatus = "Pending").currentVendorAction())
        assertNull(pending.copy(orderStatus = "CANCELLED").currentVendorAction())
        assertEquals(VendorOrderAction.StartPreparation, pending.copy(status = MerchantSubOrderStatus.ACCEPTED).currentVendorAction())
        assertEquals(VendorOrderAction.MarkPacked, pending.copy(status = MerchantSubOrderStatus.PREPARING).currentVendorAction())
        assertNull(pending.copy(status = MerchantSubOrderStatus.PACKED_READY, fulfillmentMode = "CUSTOMER_PICKUP").currentVendorAction())
    }

    @Test
    fun contextualHelpSeparatesCurrentActionsFromExpiredUnpaidAndClosedOrders() {
        assertEquals(Res.string.vendor_order_help_respond, pending.fulfillmentNextStep())
        val expired = pending.copy(responseDeadlineAt = "2026-11-07T10:15:00Z", serverNow = "2026-11-07T10:15:00Z")
        assertEquals(Res.string.vendor_order_help_expired, expired.fulfillmentNextStep())
        assertEquals(Res.string.vendor_order_help_payment, pending.copy(orderPaymentStatus = "Pending").fulfillmentNextStep())
        assertEquals(Res.string.vendor_order_help_closed, pending.copy(orderStatus = "CANCELLED").fulfillmentNextStep())
        assertEquals(Res.string.vendor_order_help_returns, pending.copy(orderStatus = "RETURN_REQUESTED").fulfillmentNextStep())
    }

    @Test
    fun contextualHelpFollowsPreparationThenDefersToAuthoritativeHandoff() {
        val accepted = pending.copy(status = MerchantSubOrderStatus.ACCEPTED, orderUnderReview = true)
        assertEquals(Res.string.vendor_order_help_prepare, accepted.fulfillmentNextStep())
        assertEquals(Res.string.vendor_order_help_pack, accepted.copy(status = MerchantSubOrderStatus.PREPARING).fulfillmentNextStep())
        assertNull(accepted.copy(status = MerchantSubOrderStatus.PACKED_READY).fulfillmentNextStep())
        assertNull(accepted.copy(status = MerchantSubOrderStatus.HANDED_TO_COURIER).fulfillmentNextStep())
    }

    @Test
    fun refreshedAggregateReviewDoesNotChangeTheOwnPartOrItsAllowedAction() {
        val refreshed = Json.decodeFromString<MerchantSubOrderDto>(
            """{"id":"fixture-part","subOrderCode":"fixture-code","orderId":"fixture-order","merchantId":"fixture-shop",
                "status":"ACCEPTED","itemSubtotalCfa":1200,"commissionRateBps":1000,"commissionCfa":120,"merchantNetCfa":1080,
                "packageCount":0,"updatedAt":"2026-11-07T10:00:00Z","orderStatus":"ACCEPTED_FOR_FULFILLMENT",
                "orderPaymentStatus":"Validated","orderUnderReview":true}""",
        ).toDomain()

        assertEquals(VendorOrdersTab.InProgress, refreshed.queueStage())
        assertEquals(VendorOrderAction.StartPreparation, refreshed.currentVendorAction())
        assertNull(refreshed.copy(cancellationReviewPending = true).currentVendorAction())
        assertEquals(VendorOrderAction.MarkPacked,
            refreshed.copy(status = MerchantSubOrderStatus.PREPARING).currentVendorAction())
        assertNull(refreshed.copy(status = MerchantSubOrderStatus.PREPARING,
            cancellationReviewPending = true).currentVendorAction())
        assertEquals(Res.string.incoming_order_review, refreshed.customerOrderStateResource())
        assertEquals(Res.string.finance_order_accepted, refreshed.copy(orderUnderReview = false,
            responseDisposition = "OPERATIONS_REVIEW_REQUIRED").customerOrderStateResource())
        assertEquals(Res.string.incoming_order_review, refreshed.copy(orderUnderReview = null,
            responseExpiryDisposition = "OPERATIONS_REVIEW_REQUIRED").customerOrderStateResource())
    }

    @Test
    fun consolidationHandoffStaysSeparateFromParentDeliveryAndRefund() {
        val inbound = pending.copy(status = MerchantSubOrderStatus.HANDED_TO_COURIER, fulfillmentMode = "SEQUO_CONSOLIDATION",
            handedToCourierAt = "2026-11-07T10:00:00Z")
        val delivered = inbound.copy(orderStatus = "DELIVERED", deliveredAt = "2026-11-07T11:00:00Z", orderUnderReview = true)

        assertEquals(VendorOrdersTab.HandedOff, inbound.queueStage())
        assertEquals(Res.string.finance_order_accepted, inbound.customerOrderStateResource())
        assertEquals(VendorOrdersTab.Closed, delivered.queueStage())
        assertEquals(Res.string.finance_order_delivered, delivered.customerOrderStateResource())
        assertEquals(Res.string.finance_order_delivered, delivered.copy(orderStatus = null).customerOrderStateResource())
        assertEquals(Res.string.finance_order_refunded, delivered.copy(orderStatus = "REFUNDED").customerOrderStateResource())

        val legacyCancelled = pending.copy(status = MerchantSubOrderStatus.ACCEPTED, orderStatus = "CANCELLED")
        assertTrue(legacyCancelled.isMerchantHistory())
        assertNull(legacyCancelled.currentVendorAction())
        assertEquals(Res.string.finance_order_cancelled, legacyCancelled.customerOrderStateResource())
    }
}
