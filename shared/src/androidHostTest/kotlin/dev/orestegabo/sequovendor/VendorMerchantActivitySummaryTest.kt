package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.activity.MerchantActivityPeriod
import dev.orestegabo.sequovendor.core.activity.MerchantActivitySnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutAdjustment
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutDisplayStage
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutSnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutTransfer
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantSalesTotals
import dev.orestegabo.sequovendor.core.activity.displayStage
import dev.orestegabo.sequovendor.core.activity.summarize
import dev.orestegabo.sequovendor.core.fulfillment.MerchantSubOrderDto
import dev.orestegabo.sequovendor.core.fulfillment.toDomain
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class VendorMerchantActivitySummaryTest {
    private val now = Instant.parse("2026-03-29T22:15:00Z")
    private val deliveredAt = "2026-03-26T14:00:00Z"

    @Test
    fun deliveredTotalsUsePaidSubOrdersOnceAndPreserveOriginalAmountsDuringReturn() {
        val sale = delivered("sale", subtotal = 9_750)
        val reviewed = delivered("review", subtotal = 3_825).copy(orderStatus = "RETURN_REQUESTED")
        val cancelled = delivered("cancelled", subtotal = 1_000).copy(
            status = MerchantSubOrderStatus.CANCELLED, orderStatus = "CANCELLED", deliveredAt = null,
        )
        val rejected = delivered("rejected", subtotal = 800).copy(status = MerchantSubOrderStatus.REJECTED)
        val paidPending = delivered("pending", subtotal = 600).copy(
            status = MerchantSubOrderStatus.PACKED_READY, orderStatus = "ACCEPTED_FOR_FULFILLMENT", deliveredAt = null,
        )
        val testOrder = delivered("demo", subtotal = 1_900).copy(testOrder = true)
        val unknownPayment = delivered("legacy", subtotal = 500).copy(orderPaymentStatus = null)
        val returned = MerchantReturnSnapshot("return-1", "review", "RefundPending", deliveredAt)
        val summary = MerchantActivitySnapshot(
            orders = listOf(sale, reviewed, cancelled, rejected, paidPending, testOrder, sale, unknownPayment),
            returns = listOf(returned, returned),
            payouts = emptyList(),
        ).summarize(MerchantActivityPeriod.ALL, now, "Africa/Lome")

        assertEquals(MerchantSalesTotals(2, 13_575L, 200L, 13_375L), summary.sales)
        assertEquals(
            listOf("sale", "review", "cancelled", "rejected", "pending", "demo"),
            summary.orders.map { it.id },
        )
        assertEquals(0L, summary.adjustmentCfa)
    }

    @Test
    fun periodUsesLocalDeliveryAndPayoutReceiptDatesWithAnInclusiveStart() {
        val older = "2026-03-23T22:59:59Z"
        val beginning = "2026-03-23T23:00:00Z"
        val tomorrow = "2026-03-30T22:00:00Z"
        val withoutDeliveryDate = delivered("legacy").copy(deliveredAt = null, orderCreatedAt = deliveredAt)
        val summary = MerchantActivitySnapshot(
            orders = listOf(
                delivered("older", delivered = older), delivered("start", delivered = beginning),
                withoutDeliveryDate, delivered("future", delivered = tomorrow),
            ),
            returns = emptyList(),
            payouts = listOf(payout("older", older), payout("start", beginning), payout("future", tomorrow)),
        ).summarize(MerchantActivityPeriod.LAST_7_DAYS, now, "Europe/Paris")

        assertEquals("2026-03-24", summary.from.toString())
        assertEquals("2026-03-30", summary.through.toString())
        assertEquals("Europe/Paris", summary.timezone)
        assertEquals(listOf("start"), summary.orders.map { it.id })
        assertEquals(listOf("start"), summary.payouts.map { it.id })
        assertEquals(MerchantSalesTotals(1, 2000L, 100L, 1900L), summary.sales)
    }

    @Test
    fun adjustmentUsesPostingDateAndOneSignedEntryEvenWhenItsPayoutIsOlder() {
        val older = "2026-02-13T04:00:00Z"
        val credit = MerchantPayoutAdjustment("adjustment-1", "Credit", 490, deliveredAt, publicReference = "FIN-ONE")
        val debit = MerchantPayoutAdjustment("adjustment-2", "Debit", 140, deliveredAt)
        val past = MerchantPayoutAdjustment("adjustment-3", "Credit", 1_000, older)
        val reference = payout("older", older).copy(adjustments = listOf(credit, debit, past))
        val summary = MerchantActivitySnapshot(
            orders = listOf(delivered("sale", subtotal = 1_825)),
            returns = emptyList(),
            payouts = listOf(reference, reference, payout("current").copy(adjustments = listOf(credit))),
        ).summarize(MerchantActivityPeriod.LAST_7_DAYS, now, "Europe/Paris")

        assertEquals(listOf("current"), summary.payouts.map { it.id })
        assertEquals(listOf(490L, -140L), summary.adjustments.map { it.signedAmountCfa })
        assertEquals(listOf("FIN-ONE", "adjustment-2"), summary.adjustments.map { it.displayReference })
        assertEquals(listOf("older", "older"), summary.adjustments.map { it.payout.id })
        assertEquals(350L, summary.adjustmentCfa)
        assertEquals(1_725L, summary.sales.sellerNetCfa)
    }

    @Test
    fun unknownLedgerDetailsStayUnavailableAndEmptyPeriodHasZeroVerifiedSales() {
        val emptyPeriod = MerchantActivitySnapshot(
            orders = listOf(delivered("legacy").copy(deliveredAt = null)),
            returns = emptyList(),
            payouts = listOf(payout("legacy", "unknown").copy(adjustments = null)),
        ).summarize(MerchantActivityPeriod.LAST_30_DAYS, now, "not-a-zone")

        assertEquals("UTC", emptyPeriod.timezone)
        assertEquals(emptyList(), emptyPeriod.orders)
        assertEquals(emptyList(), emptyPeriod.payouts)
        assertEquals(MerchantSalesTotals(0, 0L, 0L, 0L), emptyPeriod.sales)
        assertNull(emptyPeriod.adjustmentCfa)
    }

    @Test
    fun onlyExplicitTransferEvidenceShowsConfirmationAndHoldsHaveDistinctStages() {
        val payout = payout("payout")
        assertEquals(MerchantPayoutDisplayStage.PENDING, payout.displayStage())
        assertEquals(MerchantPayoutDisplayStage.HELD_RETURN, payout.copy(status = "HeldReturnWindow").displayStage())
        assertEquals(MerchantPayoutDisplayStage.HELD_DISPUTE, payout.copy(activeDisputeHold = true).displayStage())
        assertEquals(
            MerchantPayoutDisplayStage.HELD_BOTH,
            payout.copy(activeReturnHold = true, activeDisputeHold = true).displayStage(),
        )
        assertEquals(MerchantPayoutDisplayStage.ISSUED_UNCONFIRMED, payout.copy(status = "SentToProvider").displayStage())
        assertEquals(MerchantPayoutDisplayStage.PAID_UNCONFIRMED, payout.copy(status = "Paid").displayStage())
        assertEquals(
            MerchantPayoutDisplayStage.PAID_UNCONFIRMED,
            payout.copy(status = "Paid", transferStatus = "UNCONFIRMED").displayStage(),
        )
        assertEquals(
            MerchantPayoutDisplayStage.CONFIRMED,
            payout.copy(status = "Paid", transferStatus = "CONFIRMED").displayStage(),
        )
    }

    @Test
    fun twoLargeDeliveredSalesUseLongTotalsAndDecodeNoFundsMarker() {
        val decoded = Json.decodeFromString<MerchantSubOrderDto>(
            """{"id":"demo","subOrderCode":"S-DEMO","orderId":"demo-order","merchantId":"shop",
                "status":"HANDED_TO_COURIER","itemSubtotalCfa":2000,"commissionRateBps":500,
                "commissionCfa":100,"merchantNetCfa":1900,"packageCount":1,"updatedAt":"2026-03-26T14:00:00Z",
                "orderPaymentStatus":"Validated","orderStatus":"DELIVERED","testOrder":true}""",
        ).toDomain()
        val snapshot = MerchantActivitySnapshot(
            orders = listOf(delivered("one", Int.MAX_VALUE), delivered("two", Int.MAX_VALUE), decoded),
            returns = emptyList(),
            payouts = emptyList(),
        )
        assertEquals(4_294_967_294L, snapshot.summarize(MerchantActivityPeriod.ALL, now, "Africa/Lome").sales.grossCfa)
    }

    @Test
    fun payoutLedgerUsesPostedAmountsAndGroupsSharedTransferWithoutLosingOlderContributions() {
        val older = "2026-03-05T05:30:00Z"
        val transfer = MerchantPayoutTransfer(
            "transfer-1", "BANK-REF", "CONFIRMED", 3_900, deliveredAt, deliveredAt,
        )
        val firstSale = payout("first", older).copy(
            payoutTransfer = transfer, transferContributionCfa = 1_900, ledgerNetCfa = 1_800,
        )
        val secondSale = payout("second").copy(
            grossSalesCfa = 2_500, ledgerCommissionCfa = 100, ledgerNetCfa = 2_050,
            payoutTransfer = transfer, transferContributionCfa = 2_000,
        )
        val held = payout("held").copy(
            grossSalesCfa = 2_000, ledgerNetCfa = 1_850, ledgerCommissionCfa = 150,
            status = "HeldReturnWindow", activeReturnHold = true,
        )
        val failedTransfer = MerchantPayoutTransfer("transfer-2", status = "FAILED", amountCfa = 1_900,
            initiatedAt = deliveredAt, failedAt = deliveredAt)
        val failed = payout("failed", older).copy(status = "Failed", payoutTransfer = failedTransfer)
        val summary = MerchantActivitySnapshot(emptyList(), emptyList(), listOf(held, firstSale, secondSale, firstSale, failed))
            .summarize(MerchantActivityPeriod.LAST_7_DAYS, now, "Africa/Lome")

        assertEquals(4_500L, summary.ledger.grossSalesCfa)
        assertEquals(200L, summary.ledger.commissionCfa)
        assertEquals(250L, summary.ledger.ledgerCommissionCfa)
        assertEquals(3_900L, summary.ledger.sellerNetCfa)
        assertEquals(1_850L, summary.ledger.heldCfa)
        val confirmed = summary.payoutGroups.single { it.stage == MerchantPayoutDisplayStage.CONFIRMED }
        assertEquals("BANK-REF", confirmed.reference)
        assertEquals(3_900L, confirmed.transfer?.amountCfa)
        assertEquals(listOf("first", "second"), confirmed.sourceSales.map { it.id })
        assertEquals(listOf(1_900L, 2_000L), confirmed.sourceSales.map { it.transferContributionCfa })
        assertEquals(1_800L, confirmed.sourceSales.first().ledgerNetCfa)
        assertEquals(failedTransfer, summary.payoutGroups.single { it.stage == MerchantPayoutDisplayStage.FAILED }.transfer)
        assertEquals(3, summary.payoutGroups.size)
    }

    @Test
    fun missingLedgerAmountsAreUnavailableAndProviderEvidenceOutranksLegacyStatus() {
        val held = payout("held").copy(status = "HeldReturnWindow", ledgerNetCfa = 1_000)
        val legacy = payout("legacy").copy(status = "HeldDispute")
        val summary = MerchantActivitySnapshot(emptyList(), emptyList(), listOf(held, legacy))
            .summarize(MerchantActivityPeriod.ALL, now, "Africa/Lome")
        assertNull(summary.ledger.grossSalesCfa)
        assertNull(summary.ledger.sellerNetCfa)
        assertNull(summary.ledger.heldCfa)

        val initiated = MerchantPayoutTransfer("t", status = "INITIATED", amountCfa = 1_000, initiatedAt = deliveredAt)
        assertEquals(MerchantPayoutDisplayStage.INITIATED, legacy.copy(status = "Paid", payoutTransfer = initiated).displayStage())
        assertEquals(MerchantPayoutDisplayStage.FAILED, legacy.copy(status = "Paid", payoutTransfer = initiated.copy(status = "FAILED")).displayStage())
    }

    private fun delivered(id: String, subtotal: Int = 2000, delivered: String = deliveredAt) = MerchantSubOrder(
        id = id,
        subOrderCode = id,
        orderId = id,
        status = MerchantSubOrderStatus.HANDED_TO_COURIER,
        itemSubtotalCfa = subtotal,
        commissionCfa = 100,
        merchantNetCfa = subtotal - 100,
        orderStatus = "DELIVERED",
        orderPaymentStatus = "Validated",
        orderCreatedAt = "2026-03-26T04:00:00Z",
        deliveredAt = delivered,
    )

    private fun payout(id: String, received: String = deliveredAt) = MerchantPayoutSnapshot(
        id = id,
        merchantId = "shop",
        orderId = "order",
        sourceOrderItemId = "part",
        merchantNetCfa = 1900,
        commissionCfa = 100,
        platformMarginCfa = 0,
        packageReceivedAt = received,
        status = "Accrued",
        adjustments = emptyList(),
    )
}
