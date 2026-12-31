package dev.orestegabo.sequovendor.ui.dashboard

import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorChip
import androidx.compose.runtime.saveable.rememberSaveable
import dev.orestegabo.sequo.design.SequoDesign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.core.activity.MerchantActivityAdjustment
import dev.orestegabo.sequovendor.core.activity.MerchantActivityPeriod
import dev.orestegabo.sequovendor.core.activity.MerchantActivitySummary
import dev.orestegabo.sequovendor.core.activity.MerchantActivitySnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutDisplayStage
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutSnapshot
import dev.orestegabo.sequovendor.core.activity.displayStage
import dev.orestegabo.sequovendor.core.activity.summarize
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.formatVendorDate
import dev.orestegabo.sequovendor.feature.settings.spokenCfa
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.statusTone
import dev.orestegabo.sequovendor.ui.orders.orderTimeLabel
import kotlin.time.Clock
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MerchantActivityPanel(
    salesOrders: List<MerchantSubOrder>?,
    salesLoading: Boolean,
    salesFailure: ApiFailure?,
    payouts: List<MerchantPayoutSnapshot>?,
    payoutsLoading: Boolean,
    payoutsFailure: ApiFailure?,
    localMode: Boolean,
    timezone: String,
    onRefresh: () -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    var showPayouts by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(MerchantActivityPeriod.LAST_30_DAYS) }
    val reportPayouts = !expanded || showPayouts
    val loading = if (reportPayouts) payoutsLoading else salesLoading
    val failure = if (reportPayouts) payoutsFailure else salesFailure
    val summary = remember(salesOrders, payouts, period, timezone, expanded, showPayouts, loading, failure, localMode) {
        if (!expanded || loading || failure != null || localMode) null
        else {
            val actual = if (showPayouts) {
                payouts?.let { MerchantActivitySnapshot(emptyList(), emptyList(), it) }
            } else {
                salesOrders?.let { MerchantActivitySnapshot(it, emptyList(), emptyList()) }
            }
            actual?.summarize(period, Clock.System.now(), timezone)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VendorCard {
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                    Text(appText(Res.string.finance_title), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                }
                when {
                    localMode -> Text(appText(Res.string.finance_unavailable_for_shop))
                    loading -> VendorLoadingIndicator(appText(Res.string.finance_loading))
                    failure != null -> {
                        VendorInlineError(appText(failure.userMessage) + "\n" + appText(Res.string.finance_hidden))
                    }
                    payouts != null && !expanded -> PayoutOverview(payouts)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (expanded || !localMode) {
                        TextButton(onClick = { onExpandedChange(!expanded) }) {
                            Text(appText(if (expanded) Res.string.dashboard_finance_hide else Res.string.dashboard_finance_open))
                        }
                    }
                    if (failure != null || expanded) {
                        TextButton(onClick = onRefresh, enabled = !loading && !localMode) {
                            Text(appText(Res.string.finance_refresh))
                        }
                    }
                }
            }
        }
        if (!expanded || localMode) return@Column
        VendorCard {
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VendorChip(appText(Res.string.finance_sales), !showPayouts, { showPayouts = false })
                    VendorChip(appText(Res.string.finance_payouts), showPayouts, { showPayouts = true })
                }
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MerchantActivityPeriod.entries.forEach { choice ->
                        VendorChip(appText(choice.label()), period == choice, { period = choice }, role = Role.RadioButton)
                    }
                }
                if (summary?.from != null && summary.through != null) {
                    val language = LocalAppLanguage.current
                    val periodLabel = appText(Res.string.finance_period_range)
                        .replace("{start}", formatVendorDate(summary.from, language))
                        .replace("{end}", formatVendorDate(summary.through, language))
                    Text("$periodLabel · ${summary.timezone}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (summary != null) {
            if (showPayouts) PayoutActivity(summary) else SalesActivity(summary)
        }
    }
}

@Composable
private fun PayoutOverview(payouts: List<MerchantPayoutSnapshot>) {
    val attentionLabels = remember(payouts) {
        payouts.mapNotNull { payout ->
            val stage = payout.displayStage()
            payoutStageLabel(payout, stage).takeIf { stage in holdStages || stage == MerchantPayoutDisplayStage.FAILED }
        }.distinct()
    }
    if (attentionLabels.isEmpty()) {
        val latest = payouts.maxByOrNull { it.packageReceivedAt.orEmpty() }
        Text(if (latest == null) appText(Res.string.dashboard_finance_empty)
            else "${latest.displayReference} · ${appText(payoutStageLabel(latest))}")
    } else {
        attentionLabels.forEach { label -> Text(appText(label)) }
    }
}

@Composable
private fun SalesActivity(summary: MerchantActivitySummary) {
    ActivityRecord(appText(Res.string.finance_delivered_sales)) {
        if (summary.sales.count == 0) {
            Text(appText(Res.string.finance_no_delivered_sales))
        } else {
            KeyValueRow(appText(Res.string.finance_delivered_order_count), summary.sales.count.toString())
            FinanceAmount(appText(Res.string.finance_gross_sales), summary.sales.grossCfa)
            FinanceAmount(appText(Res.string.order_commission), summary.sales.commissionCfa)
            FinanceTotal(appText(Res.string.finance_base_seller_net), summary.sales.sellerNetCfa)
        }
    }
    Text(appText(Res.string.finance_verified_orders), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    if (summary.orders.isEmpty()) Text(appText(Res.string.finance_empty_sales))
    summary.orders.forEach { order -> SaleRecord(order, summary.timezone) }
}

@Composable
private fun SaleRecord(order: MerchantSubOrder, timezone: String) {
    ActivityRecord(order.displayReference) {
        VendorStatusBadge(order.status.label(), order.status.statusTone())
        if (order.testOrder == true) VendorStatusBadge(appText(Res.string.finance_test_order), VendorStatusTone.Neutral)
        order.displayOrderReference?.let { KeyValueRow(appText(Res.string.order_id), it) }
        KeyValueRow(appText(Res.string.finance_order_state), merchantOrderState(order.orderStatus))
        if (order.testOrder != true) {
            KeyValueRow(appText(Res.string.finance_customer_payment), customerPaymentState(order.orderPaymentStatus))
        }
        ActivityTime(Res.string.finance_created, order.orderCreatedAt, timezone)
        ActivityTime(Res.string.finance_delivered, order.deliveredAt, timezone)
        order.lines.forEach { Text("${it.quantity} × ${it.productName}") }
        FinanceAmount(appText(Res.string.order_item_subtotal), order.itemSubtotalCfa.toLong())
        FinanceAmount(appText(Res.string.order_commission), order.commissionCfa.toLong())
        FinanceTotal(appText(Res.string.finance_order_net), order.merchantNetCfa.toLong())
    }
}

@Composable
private fun PayoutActivity(summary: MerchantActivitySummary) {
    val transfers = summary.payoutGroups.filter { it.transfer != null }
    if (transfers.isNotEmpty()) {
        ActivityRecord(appText(Res.string.finance_transfer_records)) {
            FinanceAmount(appText(Res.string.finance_confirmed_transfers_total), summary.confirmedTransferCfa)
        }
        transfers.forEach { group ->
            val transfer = requireNotNull(group.transfer)
            val stage = group.stage
            ActivityRecord(group.reference) {
                VendorStatusBadge(appText(payoutStageLabel(group.sourceSales.first(), stage)), when (stage) {
                    MerchantPayoutDisplayStage.CONFIRMED -> VendorStatusTone.Active
                    MerchantPayoutDisplayStage.FAILED -> VendorStatusTone.Critical
                    else -> VendorStatusTone.Neutral
                })
                FinanceAmount(appText(Res.string.finance_transfer_amount), transfer.amountCfa)
                ActivityTime(Res.string.finance_transfer_initiated, transfer.initiatedAt, summary.timezone)
                ActivityTime(Res.string.finance_transfer_confirmed, transfer.confirmedAt.takeIf {
                    stage == MerchantPayoutDisplayStage.CONFIRMED
                }, summary.timezone)
                ActivityTime(Res.string.finance_transfer_failed, transfer.failedAt.takeIf {
                    stage == MerchantPayoutDisplayStage.FAILED
                }, summary.timezone)
                KeyValueRow(appText(Res.string.finance_contributing_sales), group.sourceSales.size.toString())
            }
        }
    }
    Text(appText(Res.string.finance_payouts_by_receipt), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    if (summary.payouts.isEmpty()) Text(appText(Res.string.finance_empty_payouts))
    summary.payouts.forEach { payout ->
        ActivityRecord(payout.displayReference) {
            KeyValueRow(appText(Res.string.order_id), payout.displayOrderReference)
            KeyValueRow(appText(Res.string.finance_source_line), payout.sourceOrderItemReference?.takeIf(String::isNotBlank) ?: payout.sourceOrderItemId)
            val stage = payout.displayStage()
            Text(appText(Res.string.account_status), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            VendorStatusBadge(appText(payoutStageLabel(payout, stage)), when {
                stage == MerchantPayoutDisplayStage.CONFIRMED -> VendorStatusTone.Active
                stage == MerchantPayoutDisplayStage.FAILED -> VendorStatusTone.Critical
                stage in holdStages -> VendorStatusTone.Attention
                else -> VendorStatusTone.Neutral
            })
            FinanceTotal(appText(Res.string.finance_payout_net), payout.merchantNetCfa.toLong())
            FinanceAmount(appText(Res.string.order_commission), payout.commissionCfa.toLong())
            ActivityTime(Res.string.finance_received, payout.packageReceivedAt, summary.timezone)
            ActivityTime(Res.string.finance_eligible, payout.payoutEligibleAt, summary.timezone)
            ActivityTime(Res.string.finance_due, payout.payoutDueBy, summary.timezone)
            if (stage !in holdStages) {
                if (payout.activeReturnHold) Text(appText(Res.string.finance_return_hold))
                if (payout.activeDisputeHold) Text(appText(Res.string.finance_dispute_hold))
            }
        }
    }
    ActivityRecord(appText(Res.string.finance_posted_adjustments)) {
        when {
            summary.adjustmentCfa == null -> Text(appText(Res.string.finance_adjustments_unavailable))
            summary.adjustments.isEmpty() -> Text(appText(Res.string.finance_no_adjustments))
            else -> FinanceAmount(appText(Res.string.finance_adjustment_total), summary.adjustmentCfa)
        }
        summary.adjustments.forEach { adjustment -> AdjustmentRecord(adjustment, summary.timezone) }
    }
}

@Composable
private fun AdjustmentRecord(entry: MerchantActivityAdjustment, timezone: String) {
    FinanceAmount(entry.displayReference, entry.signedAmountCfa)
    KeyValueRow(appText(Res.string.finance_payout_reference), entry.payout.displayReference)
    ActivityTime(Res.string.finance_adjustment_posted_at, entry.adjustment.createdAt, timezone)
}

@Composable
private fun FinanceAmount(label: String, amount: Long) {
    KeyValueRow(label, amount.formatCfa(), spokenValue = spokenCfa(amount))
}

@Composable
private fun FinanceTotal(label: String, amount: Long) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(12.dp)) { FinanceAmount(label, amount) }
    }
}

@Composable
private fun ActivityTime(label: StringResource, value: String?, timezone: String) {
    value?.takeIf(String::isNotBlank)?.let { KeyValueRow(appText(label), orderTimeLabel(it, timezone)) }
}

private fun MerchantActivityPeriod.label(): StringResource = when (this) {
    MerchantActivityPeriod.ALL -> Res.string.finance_period_all
    MerchantActivityPeriod.LAST_7_DAYS -> Res.string.finance_period_week
    MerchantActivityPeriod.LAST_30_DAYS -> Res.string.finance_period_month
}

private val holdStages = setOf(MerchantPayoutDisplayStage.HELD_RETURN, MerchantPayoutDisplayStage.HELD_DISPUTE,
    MerchantPayoutDisplayStage.HELD_BOTH)

@Composable
private fun ActivityRecord(title: String, content: @Composable () -> Unit) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
internal fun ActivityField(label: String, value: String) {
    Text("$label: $value", style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun customerPaymentState(status: String?): String = when (status) {
    "Pending" -> appText(Res.string.finance_payment_pending)
    "Validated" -> appText(Res.string.finance_payment_validated)
    "Failed" -> appText(Res.string.finance_payment_failed)
    "Cancelled" -> appText(Res.string.finance_payment_cancelled)
    "BlockedByPolicy" -> appText(Res.string.finance_payment_blocked)
    else -> appText(Res.string.finance_unknown)
}

@Composable
internal fun merchantOrderState(status: String?): String = appText(merchantOrderStateResource(status))

internal fun merchantOrderStateResource(status: String?): StringResource = when (status) {
    "ACCEPTED_FOR_FULFILLMENT", "AcceptedForFulfillment" -> Res.string.finance_order_accepted
    "DELIVERED" -> Res.string.finance_order_delivered
    "CANCELLED" -> Res.string.finance_order_cancelled
    "RETURN_REQUESTED" -> Res.string.finance_order_return_requested
    "RETURNED" -> Res.string.order_history_returned
    "REFUNDED" -> Res.string.finance_order_refunded
    else -> Res.string.finance_unknown
}

internal fun payoutStageLabel(
    payout: MerchantPayoutSnapshot,
    stage: MerchantPayoutDisplayStage = payout.displayStage(),
): StringResource = when (stage) {
    MerchantPayoutDisplayStage.PENDING -> when (payout.status) {
        "Eligible" -> Res.string.finance_payout_eligible
        "Batched" -> Res.string.finance_payout_batched
        "Approved" -> Res.string.finance_payout_approved
        else -> Res.string.finance_payout_pending
    }
    MerchantPayoutDisplayStage.INITIATED -> Res.string.finance_transfer_pending
    MerchantPayoutDisplayStage.HELD_RETURN -> Res.string.finance_return_hold
    MerchantPayoutDisplayStage.HELD_DISPUTE -> Res.string.finance_dispute_hold
    MerchantPayoutDisplayStage.HELD_BOTH -> Res.string.returns_payout_both_holds
    MerchantPayoutDisplayStage.ISSUED_UNCONFIRMED -> Res.string.finance_payout_issued
    MerchantPayoutDisplayStage.PAID_UNCONFIRMED -> Res.string.finance_payout_recorded_settled
    MerchantPayoutDisplayStage.CONFIRMED -> Res.string.finance_payout_confirmed
    MerchantPayoutDisplayStage.FAILED -> Res.string.finance_payout_failed
    MerchantPayoutDisplayStage.ADJUSTED -> Res.string.finance_payout_adjusted
    MerchantPayoutDisplayStage.UNKNOWN -> Res.string.finance_unknown
}
