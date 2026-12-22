package dev.orestegabo.sequovendor.ui.returns

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.outlined.AssignmentReturn
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.activity.MerchantReturnEligibility
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.EmptyStateVisual
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.SequoEmptyState
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.orders.VendorInboxSearch
import dev.orestegabo.sequovendor.ui.orders.VendorInboxTile
import dev.orestegabo.sequovendor.ui.orders.orderTimeLabel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun ReturnsInboxContent(
    returns: List<MerchantReturnSnapshot>?,
    checkedAt: String?,
    loading: Boolean,
    failure: ApiFailure?,
    localMode: Boolean,
    timezone: String,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val search = query.trim()
    val matches = returns.orEmpty().filter {
        it.displayReference.contains(search, ignoreCase = true) ||
            it.displayOrderReference.contains(search, ignoreCase = true)
    }

    Column(
        modifier.imePadding().padding(horizontal = SequoDesign.ScreenGutter),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (localMode) {
            Text(appText(Res.string.finance_local))
            return@Column
        }
        if (!returns.isNullOrEmpty()) {
            VendorInboxSearch(
                query = query,
                onQueryChange = { query = it },
                searchLabel = appText(Res.string.returns_search),
            ) {}
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (loading || (returns == null && failure == null)) {
                item(key = "returns-loading") { VendorLoadingIndicator(appText(Res.string.returns_loading)) }
            }
            if (failure != null) {
                item(key = "returns-error") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VendorInlineError(appText(failure.userMessage))
                        checkedAt?.let { ReturnTime(Res.string.returns_last_checked, it, timezone) }
                    }
                }
            }
            if (!loading && failure == null && returns != null) {
                if (returns.isEmpty()) {
                    item(key = "returns-empty") { ReturnsEmptyCard() }
                    item(key = "returns-guide") { ReturnsGuideCard() }
                } else if (matches.isEmpty()) {
                    item(key = "returns-no-matches") {
                        SequoEmptyState(
                            visual = EmptyStateVisual.Search,
                            title = appText(Res.string.returns_search_empty_title),
                            detail = appText(Res.string.returns_no_matches),
                            actionLabel = appText(Res.string.inbox_clear_search),
                            onAction = {
                                query = ""
                                focusManager.clearFocus()
                            },
                        )
                    }
                }
            }
            items(matches, key = { it.id }) { item ->
                MerchantReturnCard(item, timezone, showSellerAction = !loading && failure == null)
            }
        }
    }
}

@Composable
private fun ReturnsEmptyCard() {
    VendorCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.vendor_returns_parcel),
                contentDescription = null,
                modifier = Modifier.size(width = 164.dp, height = 126.dp),
            )
            Text(
                appText(Res.string.returns_empty_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                appText(Res.string.returns_empty_detail),
                modifier = Modifier.widthIn(max = 320.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ReturnsGuideCard() {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding)) {
            Text(
                appText(Res.string.returns_guide_title),
                modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            ReturnGuideRow(
                Icons.AutoMirrored.Outlined.AssignmentReturn,
                Res.string.returns_guide_request,
                Res.string.returns_guide_request_detail,
            )
            HorizontalDivider(Modifier.padding(start = 44.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ReturnGuideRow(
                Icons.Outlined.Inventory2,
                Res.string.returns_guide_track,
                Res.string.returns_guide_track_detail,
            )
            HorizontalDivider(Modifier.padding(start = 44.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ReturnGuideRow(
                Icons.Outlined.AccountBalanceWallet,
                Res.string.returns_guide_refund,
                Res.string.returns_guide_refund_detail,
            )
        }
    }
}

@Composable
private fun ReturnGuideRow(icon: ImageVector, title: StringResource, detail: StringResource) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(appText(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(appText(detail), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MerchantReturnCard(item: MerchantReturnSnapshot, timezone: String, showSellerAction: Boolean) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val coordinateReturn = showSellerAction && item.sellerAction == "COORDINATE_CUSTOMER_MANAGED_RETURN"
    val refundConfirmed = item.refundPaymentStatus == "PROVIDER_CONFIRMED"
    val tone = when {
        refundConfirmed -> VendorStatusTone.Complete
        item.status == "Rejected" -> VendorStatusTone.Critical
        coordinateReturn || item.status == "RefundPending" -> VendorStatusTone.Attention
        item.status == "Requested" || item.status == "AwaitingRelayDropoff" -> VendorStatusTone.ReturnRequested
        item.status == "DroppedAtRelay" || item.status == "CollectedBySequo" -> VendorStatusTone.InTransit
        else -> VendorStatusTone.Neutral
    }
    val reference = item.displayReference
    val firstProduct = item.lines.firstNotNullOfOrNull { it.productName.trim().takeIf(String::isNotBlank) }
    val extra = (item.lines.sumOf { it.quantity.toLong() } - 1).coerceAtLeast(0)
    val title = if (firstProduct == null) reference else firstProduct + if (extra > 0) " +$extra" else ""
    val action = appText(if (expanded) Res.string.returns_hide_details else Res.string.returns_details)
    val context = appText(Res.string.returns_action_for_reference)
        .replace("{action}", action).replace("{reference}", reference)
    val expansion = appText(if (expanded) Res.string.returns_details_expanded else Res.string.returns_details_collapsed)
    val colors = MaterialTheme.colorScheme
    VendorCard {
        Column(Modifier.fillMaxWidth()) {
            VendorInboxTile(
                title = title,
                metadata = reference.takeIf { firstProduct != null }.orEmpty(),
                status = appText(if (refundConfirmed) Res.string.returns_refund_confirmed else item.statusLabel()),
                tone = tone,
                icon = Icons.AutoMirrored.Outlined.AssignmentReturn,
                actionLabel = context,
                onClick = { expanded = !expanded },
                modifier = Modifier.semantics { stateDescription = expansion },
                chevron = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            )
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectionContainer {
                    Text("${appText(Res.string.order_id)} · ${item.displayOrderReference}",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                ReturnTime(Res.string.finance_return_requested_at, item.requestedAt, timezone)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${appText(Res.string.returns_custody)} · ${appText(item.custodyLabel())}",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text("${appText(Res.string.returns_payout_state)} · ${appText(item.payoutLabel())}",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (coordinateReturn) {
                    Text(appText(Res.string.returns_seller_coordination), style = MaterialTheme.typography.bodyMedium)
                }
                Text(appText(Res.string.returns_affected_items), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleSmall)
                if (item.lines.isEmpty()) {
                    Text(appText(Res.string.order_lines_unavailable), color = colors.onSurfaceVariant)
                }
                (if (expanded) item.lines else item.lines.take(2)).forEach { line ->
                    val spokenLine = appText(Res.string.returns_item_quantity)
                        .replace("{name}", line.productName).replace("{quantity}", line.quantity.toString())
                    Text("${line.quantity} × ${line.productName}", Modifier.clearAndSetSemantics { text = AnnotatedString(spokenLine) },
                        style = MaterialTheme.typography.bodyMedium)
                    line.optionLabel?.takeIf(String::isNotBlank)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                if (expanded) {
                    HorizontalDivider()
                    SelectionContainer { Text(reference, style = MaterialTheme.typography.labelLarge) }
                    ReturnDetails(item, timezone)
                }
            }
        }
    }
}

private data class ReturnMilestone(
    val title: StringResource,
    val timestamp: String? = null,
    val status: StringResource? = null,
    val tone: VendorStatusTone = VendorStatusTone.Complete,
)

@Composable
private fun ReturnDetails(item: MerchantReturnSnapshot, timezone: String) {
    Text(appText(Res.string.returns_timeline), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
    val milestones = buildList {
        add(ReturnMilestone(Res.string.finance_return_requested, item.requestedAt))
        item.droppedAt?.takeIf(String::isNotBlank)?.let { add(ReturnMilestone(Res.string.finance_return_dropped, it)) }
        item.collectedBySequoAt?.takeIf(String::isNotBlank)?.let { add(ReturnMilestone(Res.string.finance_return_collected, it)) }
        item.receivedBySequoAt?.takeIf(String::isNotBlank)?.let { add(ReturnMilestone(Res.string.finance_return_received, it)) }
        if (item.inspectionDecision != null || !item.inspectedAt.isNullOrBlank()) {
            val (label, tone) = when (item.inspectionDecision) {
                "ACCEPTED" -> Res.string.finance_inspection_accepted to VendorStatusTone.Complete
                "REJECTED" -> Res.string.finance_inspection_rejected to VendorStatusTone.Critical
                else -> Res.string.finance_unknown to VendorStatusTone.Neutral
            }
            add(ReturnMilestone(Res.string.finance_inspection, item.inspectedAt, label, tone))
        }
        if (item.refundInstructionState != null || !item.refundInstructedAt.isNullOrBlank()) {
            val (label, tone) = when (item.refundInstructionState) {
                "REQUESTED" -> Res.string.finance_refund_requested to VendorStatusTone.Complete
                "NOT_INSTRUCTED" -> Res.string.finance_refund_not_instructed to VendorStatusTone.Attention
                "LEGACY_REVIEW_REQUIRED" -> Res.string.finance_legacy_review to VendorStatusTone.Attention
                else -> Res.string.finance_unknown to VendorStatusTone.Neutral
            }
            add(ReturnMilestone(Res.string.finance_refund_instruction, item.refundInstructedAt, label, tone))
        }
        if (item.refundInstructionState != "NOT_INSTRUCTED" || item.refundPaymentStatus == "PROVIDER_CONFIRMED") {
            item.refundPaymentStatus?.let { state ->
                val (label, tone) = when (state) {
                    "NOT_SUBMITTED" -> Res.string.finance_refund_not_submitted to VendorStatusTone.Attention
                    "UNCONFIRMED" -> Res.string.finance_refund_unconfirmed to VendorStatusTone.Attention
                    "PROVIDER_CONFIRMED" -> Res.string.returns_refund_confirmed to VendorStatusTone.Complete
                    else -> Res.string.finance_unknown to VendorStatusTone.Neutral
                }
                add(ReturnMilestone(Res.string.finance_refund_payment, status = label, tone = tone))
            }
        }
    }
    Column {
        milestones.forEachIndexed { index, milestone ->
            ReturnTimelineRow(milestone, timezone, drawConnector = index < milestones.lastIndex)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    KeyValueRow(appText(Res.string.returns_eligibility), appText(item.eligibility.eligibilityLabel()))
    ReturnTime(Res.string.returns_request_deadline, item.eligibility?.returnWindowEndsAt, timezone)
    if (milestones.none { it.timestamp == item.updatedAt }) ReturnTime(Res.string.dashboard_last_updated, item.updatedAt, timezone)
}

@Composable
private fun ReturnTimelineRow(event: ReturnMilestone, timezone: String, drawConnector: Boolean) {
    val colors = MaterialTheme.colorScheme
    val (icon, container, ink) = when (event.tone) {
        VendorStatusTone.Complete -> Triple(Icons.Outlined.Check, colors.primaryContainer, colors.onPrimaryContainer)
        VendorStatusTone.Critical -> Triple(Icons.Outlined.Close, colors.errorContainer, colors.onErrorContainer)
        VendorStatusTone.Attention -> Triple(Icons.Outlined.Schedule, colors.primary, colors.onPrimary)
        else -> Triple(Icons.Outlined.Schedule, colors.surfaceContainerHigh, colors.onSurfaceVariant)
    }
    val dotSize = 24.dp
    Row(
        Modifier.fillMaxWidth().drawBehind {
            if (drawConnector) {
                val x = if (layoutDirection == LayoutDirection.Ltr) dotSize.toPx() / 2
                    else size.width - dotSize.toPx() / 2
                drawLine(colors.outlineVariant, Offset(x, dotSize.toPx()), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(modifier = Modifier.size(dotSize), shape = CircleShape, color = container, contentColor = ink) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
            }
        }
        Column(Modifier.weight(1f).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(appText(event.title), style = MaterialTheme.typography.titleSmall)
            event.status?.let { Text(appText(it), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
            event.timestamp?.takeIf(String::isNotBlank)?.let {
                Text(orderTimeLabel(it, timezone), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ReturnTime(label: StringResource, value: String?, timezone: String) {
    value?.takeIf(String::isNotBlank)?.let {
        KeyValueRow(appText(label), orderTimeLabel(it, timezone))
    }
}

private fun MerchantReturnSnapshot.statusLabel(): StringResource = when (status) {
    "Requested" -> Res.string.finance_return_requested
    "AwaitingRelayDropoff" -> Res.string.finance_return_awaiting_dropoff
    "DroppedAtRelay" -> Res.string.finance_return_dropped
    "CollectedBySequo" -> Res.string.finance_return_collected
    "ReceivedBySequo" -> Res.string.finance_return_received
    "RefundPending" -> Res.string.finance_return_refund_pending
    "Rejected" -> Res.string.finance_return_rejected
    else -> Res.string.finance_unknown
}

internal fun MerchantReturnSnapshot.custodyLabel(): StringResource = when (custodyState) {
    "AWAITING_DROPOFF" -> Res.string.finance_return_awaiting_dropoff
    "AWAITING_SEQUO_INSTRUCTIONS" -> Res.string.returns_awaiting_instructions
    "AWAITING_SELLER_COORDINATION" -> Res.string.returns_awaiting_coordination
    "WITH_RELAY" -> Res.string.finance_return_dropped
    "COLLECTED_BY_SEQUO" -> Res.string.finance_return_collected
    "RECEIVED_BY_SEQUO" -> Res.string.finance_return_received
    null -> when {
        receivedBySequoAt != null || status == "ReceivedBySequo" -> Res.string.finance_return_received
        collectedBySequoAt != null || status == "CollectedBySequo" -> Res.string.finance_return_collected
        droppedAt != null || status == "DroppedAtRelay" -> Res.string.finance_return_dropped
        status == "AwaitingRelayDropoff" -> Res.string.finance_return_awaiting_dropoff
        else -> Res.string.finance_unknown
    }
    else -> Res.string.finance_unknown
}

internal fun MerchantReturnSnapshot.payoutLabel(): StringResource = when (payoutEffect) {
    "RETURN_HOLD" -> Res.string.finance_return_hold
    "DISPUTE_HOLD" -> Res.string.finance_dispute_hold
    "BOTH_HOLDS" -> Res.string.returns_payout_both_holds
    "NO_HOLD_RECORDED" -> Res.string.returns_payout_no_hold
    "NO_PAYOUT_RECORD" -> Res.string.returns_payout_no_record
    else -> Res.string.finance_unknown
}

internal fun MerchantReturnEligibility?.eligibilityLabel(): StringResource = when (this?.code) {
    "return_already_requested" -> Res.string.returns_already_requested
    "return_window_expired" -> Res.string.returns_window_expired
    "item_not_returnable" -> Res.string.returns_item_excluded
    "order_not_delivered" -> Res.string.returns_not_delivered
    "invalid_return_time" -> Res.string.returns_policy_review
    else -> if (this?.eligible == true) Res.string.returns_eligible else Res.string.finance_unknown
}
