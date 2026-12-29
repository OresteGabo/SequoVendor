package dev.orestegabo.sequovendor.core.activity

import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal enum class MerchantActivityPeriod(val days: Int?) {
    ALL(null),
    LAST_7_DAYS(7),
    LAST_30_DAYS(30),
}

internal data class MerchantSalesTotals(
    val count: Int,
    val grossCfa: Long,
    val commissionCfa: Long,
    val sellerNetCfa: Long,
)

internal data class MerchantActivityAdjustment(
    val payout: MerchantPayoutSnapshot,
    val adjustment: MerchantPayoutAdjustment,
    val signedAmountCfa: Long,
) {
    val displayReference: String get() = adjustment.publicReference?.takeIf(String::isNotBlank) ?: adjustment.id
}

internal data class MerchantPayoutLedgerTotals(
    val grossSalesCfa: Long?,
    val commissionCfa: Long,
    val ledgerCommissionCfa: Long?,
    val baseSellerNetCfa: Long,
    val sellerNetCfa: Long?,
    val heldCfa: Long?,
)

internal data class MerchantPayoutGroup(
    val sourceSales: List<MerchantPayoutSnapshot>,
    val transfer: MerchantPayoutTransfer?,
) {
    val key: String get() = transfer?.let { "transfer:${it.id}" } ?: "accrual:${sourceSales.first().id}"
    val reference: String get() = transfer?.displayReference ?: sourceSales.first().displayReference
    val stage: MerchantPayoutDisplayStage get() = sourceSales.first().displayStage()
}

internal data class MerchantActivitySummary(
    val orders: List<MerchantSubOrder>,
    val payouts: List<MerchantPayoutSnapshot>,
    val sales: MerchantSalesTotals,
    val payoutGroups: List<MerchantPayoutGroup>,
    val ledger: MerchantPayoutLedgerTotals,
    val confirmedTransferCfa: Long,
    val adjustments: List<MerchantActivityAdjustment>,
    val adjustmentCfa: Long?,
    val from: LocalDate?,
    val through: LocalDate?,
    val timezone: String,
)

internal fun MerchantActivitySnapshot.summarize(
    period: MerchantActivityPeriod,
    now: Instant,
    timezone: String,
): MerchantActivitySummary {
    val zone = runCatching { TimeZone.of(timezone) }.getOrDefault(TimeZone.UTC)
    val today = now.toLocalDateTime(zone).date
    val from = period.days?.let { today.minus(it - 1, DateTimeUnit.DAY) }
    fun inPeriod(at: Instant?): Boolean = from == null ||
        at?.toLocalDateTime(zone)?.date?.let { it in from..today } == true

    val ordersInPeriod = orders.distinctBy { it.id }.filter { order ->
        order.orderPaymentStatus == "Validated" && inPeriod(
            if (order.hasRecordedDelivery()) order.deliveredAt.instantOrNull()
            else order.orderCreatedAt.instantOrNull() ?: order.createdAt.instantOrNull()
        )
    }
    val deliveredSales = ordersInPeriod.filter { it.isCompletedVerifiedSale() }
    val uniquePayouts = payouts.distinctBy { it.id }
    val payoutsInPeriod = uniquePayouts.filter { inPeriod(it.packageReceivedAt.instantOrNull()) }
    val recordedTransfers = uniquePayouts.flatMap { it.transferContributions() }
        .groupBy { requireNotNull(it.payoutTransfer).id }
        .values.map { sources -> MerchantPayoutGroup(sources, sources.first().payoutTransfer) }
        .filter { inPeriod(it.transfer?.initiatedAt.instantOrNull()) }
    val unlinkedAccruals = payoutsInPeriod.filter { it.payoutTransfer == null && it.payoutTransferAttempts.isEmpty() }
        .map { MerchantPayoutGroup(listOf(it), null) }
    val payoutGroups = (recordedTransfers + unlinkedAccruals).sortedByDescending {
        (it.transfer?.initiatedAt ?: it.sourceSales.first().packageReceivedAt).instantOrNull()
    }
    val confirmedTransferCfa = recordedTransfers.mapNotNull { it.transfer?.takeIf { transfer -> transfer.status == "CONFIRMED" } }
        .sumOf { it.amountCfa }
    val heldPayouts = payoutsInPeriod.filter { it.displayStage() in merchantHoldStages }
    val ledger = MerchantPayoutLedgerTotals(
        grossSalesCfa = payoutsInPeriod.sumKnown { it.grossSalesCfa },
        commissionCfa = payoutsInPeriod.sumOf { it.commissionCfa.toLong() },
        ledgerCommissionCfa = payoutsInPeriod.sumKnown { it.ledgerCommissionCfa },
        baseSellerNetCfa = payoutsInPeriod.sumOf { it.merchantNetCfa.toLong() },
        sellerNetCfa = payoutsInPeriod.sumKnown { it.ledgerNetCfa },
        heldCfa = heldPayouts.sumKnown { it.ledgerNetCfa?.coerceAtLeast(0L) },
    )

    // Postings have their own date and may be linked to a sale outside the selected period.
    val postings = uniquePayouts.map { it.postedAdjustments() }
    val adjustments = postings.filterNotNull().flatten().distinctBy { it.adjustment.id }
    val adjustmentsInPeriod = adjustments.filter { inPeriod(it.adjustment.createdAt.instantOrNull()) }
    val completeAdjustments = postings.none { it == null } &&
        (from == null || adjustments.all { it.adjustment.createdAt.instantOrNull() != null })

    return MerchantActivitySummary(
        ordersInPeriod,
        payoutsInPeriod,
        MerchantSalesTotals(
            count = deliveredSales.size,
            grossCfa = deliveredSales.sumOf { it.itemSubtotalCfa.toLong() },
            commissionCfa = deliveredSales.sumOf { it.commissionCfa.toLong() },
            sellerNetCfa = deliveredSales.sumOf { it.merchantNetCfa.toLong() },
        ),
        payoutGroups,
        ledger,
        confirmedTransferCfa,
        adjustmentsInPeriod,
        adjustmentsInPeriod.sumOf { it.signedAmountCfa }.takeIf { completeAdjustments },
        from,
        today.takeIf { from != null },
        zone.id,
    )
}

internal fun MerchantSubOrder.isCompletedVerifiedSale(): Boolean = orderPaymentStatus == "Validated" &&
    testOrder != true && status !in setOf(MerchantSubOrderStatus.CANCELLED, MerchantSubOrderStatus.REJECTED) &&
    !orderStatus.equals("CANCELLED", ignoreCase = true) && hasRecordedDelivery()

private fun MerchantSubOrder.hasRecordedDelivery(): Boolean =
    deliveredAt.instantOrNull() != null || orderStatus.equals("DELIVERED", ignoreCase = true)

internal fun MerchantPayoutSnapshot.postedAdjustments(): List<MerchantActivityAdjustment>? =
    adjustments?.distinctBy { it.id }?.map { entry ->
        if (entry.id.isBlank() || entry.amountCfa <= 0) return null
        val signedAmount = when (entry.direction) {
            "Credit" -> entry.amountCfa.toLong()
            "Debit" -> -entry.amountCfa.toLong()
            else -> return null
        }
        MerchantActivityAdjustment(this, entry, signedAmount)
    }

internal enum class MerchantPayoutDisplayStage {
    PENDING,
    INITIATED,
    HELD_RETURN,
    HELD_DISPUTE,
    HELD_BOTH,
    ISSUED_UNCONFIRMED,
    PAID_UNCONFIRMED,
    CONFIRMED,
    FAILED,
    ADJUSTED,
    UNKNOWN,
}

internal fun MerchantPayoutSnapshot.displayStage(): MerchantPayoutDisplayStage {
    when (payoutTransfer?.status) {
        "CONFIRMED" -> return MerchantPayoutDisplayStage.CONFIRMED
        "INITIATED" -> return MerchantPayoutDisplayStage.INITIATED
        "FAILED" -> return MerchantPayoutDisplayStage.FAILED
        null -> Unit
        else -> return MerchantPayoutDisplayStage.UNKNOWN
    }
    val returnHold = activeReturnHold || status == "HeldReturnWindow"
    val disputeHold = activeDisputeHold || status == "HeldDispute"
    return when {
        transferStatus == "CONFIRMED" -> MerchantPayoutDisplayStage.CONFIRMED
        status == "Paid" -> MerchantPayoutDisplayStage.PAID_UNCONFIRMED
        status == "SentToProvider" -> MerchantPayoutDisplayStage.ISSUED_UNCONFIRMED
        status == "Failed" -> MerchantPayoutDisplayStage.FAILED
        status == "Adjusted" -> MerchantPayoutDisplayStage.ADJUSTED
        returnHold && disputeHold -> MerchantPayoutDisplayStage.HELD_BOTH
        returnHold -> MerchantPayoutDisplayStage.HELD_RETURN
        disputeHold -> MerchantPayoutDisplayStage.HELD_DISPUTE
        recordedStage == MerchantSettlementStage.PENDING -> MerchantPayoutDisplayStage.PENDING
        else -> MerchantPayoutDisplayStage.UNKNOWN
    }
}

internal val merchantHoldStages = setOf(
    MerchantPayoutDisplayStage.HELD_RETURN,
    MerchantPayoutDisplayStage.HELD_DISPUTE,
    MerchantPayoutDisplayStage.HELD_BOTH,
)

private inline fun List<MerchantPayoutSnapshot>.sumKnown(amount: (MerchantPayoutSnapshot) -> Long?): Long? =
    sumOf { amount(it) ?: return null }

private fun String?.instantOrNull(): Instant? = this?.let { runCatching { Instant.parse(it) }.getOrNull() }
