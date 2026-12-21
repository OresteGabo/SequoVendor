package dev.orestegabo.sequovendor.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AssignmentReturn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.activity.MerchantActivityAdjustment
import dev.orestegabo.sequovendor.core.activity.MerchantActivityPeriod
import dev.orestegabo.sequovendor.core.activity.MerchantActivitySummary
import dev.orestegabo.sequovendor.core.activity.MerchantActivitySnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutDisplayStage
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutGroup
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutSnapshot
import dev.orestegabo.sequovendor.core.activity.displayStage
import dev.orestegabo.sequovendor.core.activity.merchantHoldStages
import dev.orestegabo.sequovendor.core.activity.postedAdjustments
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
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.orders.orderTimeLabel
import kotlin.time.Clock
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MerchantActivityPanel(
    snapshot: MerchantActivitySnapshot?,
    loading: Boolean,
    failure: ApiFailure?,
    localMode: Boolean,
    timezone: String,
    onRefresh: () -> Unit,
    onOpenReturns: () -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    var showPayouts by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(MerchantActivityPeriod.LAST_30_DAYS) }
    val actual = snapshot.takeUnless { loading || failure != null || localMode }
    val summary = remember(actual, period, timezone, expanded) {
        if (expanded) actual?.summarize(period, Clock.System.now(), timezone) else null
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VendorCard {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!expanded || localMode || loading || failure != null) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = SequoDesign.CardPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!expanded) Text(appText(Res.string.finance_title), Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        when {
                            localMode -> Text(appText(Res.string.finance_local))
                            loading -> VendorLoadingIndicator(appText(Res.string.finance_loading))
                            failure != null -> {
                                VendorInlineError(appText(failure.userMessage) + "\n" + appText(Res.string.finance_hidden))
                            }
                            actual != null && !expanded -> PayoutOverview(actual)
                        }
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    if (failure != null || expanded) {
                        FinanceAction(Res.string.finance_refresh, Icons.Filled.Refresh, onRefresh,
                            enabled = !loading && !localMode)
                    }
                    FinanceAction(Res.string.finance_returns, Icons.AutoMirrored.Outlined.AssignmentReturn, onOpenReturns)
                    if (!localMode) {
                        FinanceAction(
                            if (expanded) Res.string.dashboard_finance_hide else Res.string.dashboard_finance_open,
                            if (expanded) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            { onExpandedChange(!expanded) },
                        )
                    }
                }
            }
        }
        if (summary == null) return@Column
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FinanceChip(appText(Res.string.finance_sales), !showPayouts, { showPayouts = false })
            FinanceChip(appText(Res.string.finance_payout_tab), showPayouts, { showPayouts = true })
        }
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MerchantActivityPeriod.entries.forEach { choice ->
                FinanceChip(appText(choice.label()), period == choice, { period = choice }, role = Role.RadioButton)
            }
        }
        if (summary.from != null && summary.through != null) {
            val language = LocalAppLanguage.current
            val periodLabel = appText(Res.string.finance_period_range)
                .replace("{start}", formatVendorDate(summary.from, language))
                .replace("{end}", formatVendorDate(summary.through, language))
            Text("$periodLabel · ${summary.timezone}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showPayouts) PayoutActivity(summary) else SalesActivity(summary)
    }
}

@Composable
private fun FinanceAction(label: StringResource, icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 6.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(appText(label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FinanceChip(label: String, selected: Boolean, onClick: () -> Unit, role: Role = Role.Tab) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.widthIn(min = 48.dp).heightIn(min = SequoDesign.ControlHeight)
        .clip(CircleShape).selectable(selected, role = role, onClick = onClick), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = if (selected) colors.primary else colors.surface,
            contentColor = if (selected) colors.onPrimary else colors.onSurface,
            border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant)) {
            Text(label, Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PayoutOverview(snapshot: MerchantActivitySnapshot) {
    val attentionLabels = remember(snapshot) {
        snapshot.payouts.mapNotNull { payout ->
            val stage = payout.displayStage()
            payoutStageLabel(payout, stage).takeIf { stage in merchantHoldStages || stage == MerchantPayoutDisplayStage.FAILED }
        }.distinct()
    }
    if (attentionLabels.isEmpty()) {
        val latest = snapshot.payouts.maxByOrNull { it.packageReceivedAt.orEmpty() }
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
            FinanceAmount(appText(Res.string.finance_sequo_commission), summary.sales.commissionCfa)
            FinanceAmount(appText(Res.string.finance_base_seller_net), summary.sales.sellerNetCfa)
        }
    }
    Text(appText(Res.string.finance_verified_orders), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    if (summary.orders.isEmpty()) Text(appText(Res.string.finance_empty_sales))
    summary.orders.forEach { order -> SaleRecord(order, summary.timezone) }
}

@Composable
private fun SaleRecord(order: MerchantSubOrder, timezone: String) {
    ActivityRecord("${order.displayReference} · ${order.status.label()}") {
        if (order.testOrder == true) Text(appText(Res.string.finance_test_order), style = MaterialTheme.typography.labelLarge)
        order.displayOrderReference?.let { KeyValueRow(appText(Res.string.order_id), it) }
        KeyValueRow(appText(Res.string.finance_order_state), merchantOrderState(order.orderStatus))
        if (order.testOrder != true) {
            KeyValueRow(appText(Res.string.finance_customer_payment), customerPaymentState(order.orderPaymentStatus))
        }
        ActivityTime(Res.string.finance_created, order.orderCreatedAt, timezone)
        ActivityTime(Res.string.finance_delivered, order.deliveredAt, timezone)
        order.lines.forEach { Text("${it.quantity} × ${it.productName}") }
        FinanceAmount(appText(Res.string.order_item_subtotal), order.itemSubtotalCfa.toLong())
        FinanceAmount(appText(Res.string.finance_sequo_commission), order.commissionCfa.toLong())
        FinanceAmount(appText(Res.string.finance_order_net), order.merchantNetCfa.toLong())
    }
}

@Composable
private fun PayoutActivity(summary: MerchantActivitySummary) {
    ActivityRecord(appText(Res.string.finance_ledger_summary)) {
        if (summary.payouts.isEmpty()) {
            Text(appText(Res.string.finance_empty_payouts))
        } else {
            Text(appText(Res.string.finance_ledger_basis), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LedgerSummaryAmount(Res.string.finance_gross_sales, summary.ledger.grossSalesCfa)
                LedgerSummaryAmount(Res.string.finance_sequo_commission, summary.ledger.commissionCfa)
                summary.ledger.ledgerCommissionCfa?.takeIf { it != summary.ledger.commissionCfa }?.let {
                    LedgerSummaryAmount(Res.string.finance_effective_commission, it)
                }
                LedgerSummaryAmount(Res.string.finance_base_seller_net, summary.ledger.baseSellerNetCfa)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LedgerSummaryAmount(Res.string.finance_ledger_net, summary.ledger.sellerNetCfa, emphasized = true)
                LedgerSummaryAmount(Res.string.finance_held_amount, summary.ledger.heldCfa)
            }
        }
    }
    val transfers = summary.payoutGroups.filter { it.transfer != null }
    val accruals = summary.payoutGroups.filter { it.transfer == null }
    if (transfers.isNotEmpty()) {
        ActivityRecord(appText(Res.string.finance_transfer_records)) {
            FinanceAmount(appText(Res.string.finance_confirmed_transfers_total), summary.confirmedTransferCfa)
        }
        transfers.forEach { group -> key(group.key) { PayoutRecord(group, summary.timezone) } }
    }
    if (accruals.isNotEmpty()) {
        FinanceSectionHeading(Res.string.finance_payouts_by_receipt)
        accruals.forEach { group -> key(group.key) { PayoutRecord(group, summary.timezone) } }
    }
    ActivityRecord(appText(Res.string.finance_posted_adjustments)) {
        if (summary.adjustments.isEmpty() && summary.adjustmentCfa != null) {
            Text(appText(Res.string.finance_no_adjustments))
        } else {
            LedgerAmount(Res.string.finance_adjustment_total, summary.adjustmentCfa)
            summary.adjustments.forEach { adjustment -> AdjustmentRecord(adjustment, summary.timezone) }
        }
    }
}

@Composable
private fun LedgerSummaryAmount(label: StringResource, amount: Long?, emphasized: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val labelContent: @Composable (Modifier) -> Unit = { modifier ->
        Text(appText(label), modifier, style = MaterialTheme.typography.bodyMedium,
            color = if (emphasized) colors.onSurface else colors.onSurfaceVariant,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal)
    }
    val valueContent: @Composable (Modifier, TextAlign) -> Unit = { modifier, alignment ->
        val spoken = amount?.let { spokenCfa(it) }
        val accessible = if (spoken == null) modifier else modifier.clearAndSetSemantics { text = AnnotatedString(spoken) }
        Text(amount?.formatCfa() ?: appText(Res.string.finance_ledger_unavailable), accessible, textAlign = alignment,
            style = if (emphasized) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold, color = when {
                amount == null -> colors.onSurfaceVariant
                emphasized -> colors.primary
                else -> colors.onSurface
            })
    }
    BoxWithConstraints(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        val availableWidth = maxWidth
        if (availableWidth.value / LocalDensity.current.fontScale < 250f) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                labelContent(Modifier)
                valueContent(Modifier, TextAlign.Start)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                labelContent(Modifier.weight(1f))
                valueContent(Modifier.widthIn(max = availableWidth * 0.45f), TextAlign.End)
            }
        }
    }
}

@Composable
private fun FinanceSectionHeading(label: StringResource) {
    Text(appText(label), Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun PayoutRecord(group: MerchantPayoutGroup, timezone: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val first = group.sourceSales.first()
    val transfer = group.transfer
    val stage = group.stage
    ActivityRecord(group.reference) {
        VendorStatusBadge(appText(payoutStageLabel(first, stage)), when (stage) {
            MerchantPayoutDisplayStage.CONFIRMED -> VendorStatusTone.Active
            MerchantPayoutDisplayStage.FAILED -> VendorStatusTone.Critical
            in merchantHoldStages -> VendorStatusTone.Attention
            else -> VendorStatusTone.Neutral
        })
        if (transfer == null) {
            KeyValueRow(appText(Res.string.order_id), first.displayOrderReference)
            LedgerAmount(Res.string.finance_ledger_net, first.ledgerNetCfa)
            ActivityTime(Res.string.finance_received, first.packageReceivedAt, timezone)
            ActivityTime(Res.string.finance_eligible, first.payoutEligibleAt, timezone)
            ActivityTime(Res.string.finance_due, first.payoutDueBy, timezone)
        } else {
            FinanceAmount(appText(Res.string.finance_transfer_amount), transfer.amountCfa)
            ActivityTime(Res.string.finance_transfer_initiated, transfer.initiatedAt, timezone)
            ActivityTime(Res.string.finance_transfer_confirmed, transfer.confirmedAt.takeIf { stage == MerchantPayoutDisplayStage.CONFIRMED }, timezone)
            ActivityTime(Res.string.finance_transfer_failed, transfer.failedAt.takeIf { stage == MerchantPayoutDisplayStage.FAILED }, timezone)
            KeyValueRow(appText(Res.string.finance_contributing_sales), group.sourceSales.size.toString())
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(appText(if (expanded) Res.string.finance_hide_contributions else Res.string.finance_show_contributions))
        }
        if (expanded) group.sourceSales.forEach { source ->
            HorizontalDivider()
            PayoutContribution(source, transfer != null)
        }
    }
}

@Composable
private fun PayoutContribution(source: MerchantPayoutSnapshot, hasTransfer: Boolean) {
    KeyValueRow(appText(Res.string.order_id), source.displayOrderReference)
    source.sourceOrderItemReference?.takeIf(String::isNotBlank)?.let {
        KeyValueRow(appText(Res.string.finance_source_line), it)
    }
    LedgerAmount(Res.string.finance_gross_sales, source.grossSalesCfa)
    FinanceAmount(appText(Res.string.finance_sequo_commission), source.commissionCfa.toLong())
    FinanceAmount(appText(Res.string.finance_base_seller_net), source.merchantNetCfa.toLong())
    LedgerAmount(Res.string.finance_adjustment_total, source.postedAdjustments()?.sumOf { it.signedAmountCfa })
    source.ledgerCommissionCfa?.takeIf { it != source.commissionCfa.toLong() }?.let {
        FinanceAmount(appText(Res.string.finance_effective_commission), it)
    }
    LedgerAmount(Res.string.finance_ledger_net, source.ledgerNetCfa)
    if (hasTransfer) LedgerAmount(Res.string.finance_transfer_contribution_amount, source.transferContributionCfa)
    if (source.activeReturnHold || source.status == "HeldReturnWindow") Text(appText(Res.string.finance_return_hold))
    if (source.activeDisputeHold || source.status == "HeldDispute") Text(appText(Res.string.finance_dispute_hold))
}

@Composable
private fun LedgerAmount(label: StringResource, amount: Long?) {
    if (amount == null) KeyValueRow(appText(label), appText(Res.string.finance_ledger_unavailable))
    else FinanceAmount(appText(label), amount)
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
private fun ActivityTime(label: StringResource, value: String?, timezone: String) {
    value?.takeIf(String::isNotBlank)?.let { KeyValueRow(appText(label), orderTimeLabel(it, timezone)) }
}

private fun MerchantActivityPeriod.label(): StringResource = when (this) {
    MerchantActivityPeriod.ALL -> Res.string.finance_period_all
    MerchantActivityPeriod.LAST_7_DAYS -> Res.string.finance_period_week
    MerchantActivityPeriod.LAST_30_DAYS -> Res.string.finance_period_month
}

@Composable
private fun ActivityRecord(title: String, content: @Composable () -> Unit) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold)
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
