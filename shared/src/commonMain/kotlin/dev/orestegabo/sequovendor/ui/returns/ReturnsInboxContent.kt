package dev.orestegabo.sequovendor.ui.returns

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.activity.MerchantReturnEligibility
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import dev.orestegabo.sequovendor.ui.components.VendorTitleStatusRow
import dev.orestegabo.sequovendor.ui.orders.orderTimeLabel
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun ReturnsInboxContent(
    returns: List<MerchantReturnSnapshot>?,
    checkedAt: String?,
    loading: Boolean,
    failure: ApiFailure?,
    localMode: Boolean,
    timezone: String,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val search = query.trim()
    val matches = returns.orEmpty().filter {
        it.displayReference.contains(search, ignoreCase = true) ||
            it.displayOrderReference.contains(search, ignoreCase = true)
    }

    LazyColumn(
        modifier.imePadding().padding(horizontal = SequoDesign.ScreenGutter),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        if (localMode) {
            item { Text(appText(Res.string.finance_local)) }
            return@LazyColumn
        }
        item(key = "returns-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!returns.isNullOrEmpty()) {
                    VendorTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(appText(Res.string.returns_search)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SequoOutlineButton(onClick = onRefresh, enabled = !loading) { Text(appText(Res.string.orders_refresh)) }
            }
        }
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
        if (!loading && failure == null && matches.isEmpty() && returns != null) item(key = "returns-empty") {
            VendorCard {
                Text(
                    appText(if (returns.isEmpty()) Res.string.finance_empty_returns else Res.string.returns_no_matches),
                    modifier = Modifier.padding(SequoDesign.CardPadding),
                )
            }
        }
        items(matches, key = { it.id }) { item ->
            MerchantReturnCard(item, timezone, showSellerAction = !loading && failure == null)
        }
    }
}

@Composable
private fun MerchantReturnCard(item: MerchantReturnSnapshot, timezone: String, showSellerAction: Boolean) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val coordinateReturn = showSellerAction && item.sellerAction == "COORDINATE_CUSTOMER_MANAGED_RETURN"
    val tone = when {
        item.status == "Rejected" -> VendorStatusTone.Critical
        coordinateReturn || item.status == "RefundPending" -> VendorStatusTone.Attention
        else -> VendorStatusTone.Neutral
    }
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectionContainer {
                VendorTitleStatusRow(item.displayReference, appText(item.statusLabel()), tone)
            }
            SelectionContainer {
                KeyValueRow(appText(Res.string.order_id), item.displayOrderReference)
            }
            ReturnTime(Res.string.finance_return_requested_at, item.requestedAt, timezone)
            KeyValueRow(appText(Res.string.returns_custody), appText(item.custodyLabel()))
            KeyValueRow(appText(Res.string.returns_payout_state), appText(item.payoutLabel()))
            if (coordinateReturn) {
                Text(appText(Res.string.returns_seller_coordination), style = MaterialTheme.typography.bodyMedium)
            }
            Text(appText(Res.string.returns_affected_items), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall)
            val action = appText(if (expanded) Res.string.returns_hide_details else Res.string.returns_details)
            val context = appText(Res.string.returns_action_for_reference)
                .replace("{action}", action).replace("{reference}", item.displayReference)
            val expansion = appText(if (expanded) Res.string.returns_details_expanded else Res.string.returns_details_collapsed)
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.semantics { stateDescription = expansion },
            ) {
                Text(action, Modifier.clearAndSetSemantics { text = AnnotatedString(context) })
            }
            if (item.lines.isEmpty()) {
                Text(appText(Res.string.order_lines_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            (if (expanded) item.lines else item.lines.take(2)).forEach { line ->
                val spokenLine = appText(Res.string.returns_item_quantity)
                    .replace("{name}", line.productName).replace("{quantity}", line.quantity.toString())
                Text("${line.quantity} × ${line.productName}", Modifier.clearAndSetSemantics { text = AnnotatedString(spokenLine) },
                    style = MaterialTheme.typography.bodyMedium)
                line.optionLabel?.takeIf(String::isNotBlank)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (expanded) {
                ReturnDetails(item, timezone)
            }
        }
    }
}

@Composable
private fun ReturnDetails(item: MerchantReturnSnapshot, timezone: String) {
    Text(appText(Res.string.returns_details), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
    KeyValueRow(appText(Res.string.returns_eligibility), appText(item.eligibility.eligibilityLabel()))
    ReturnTime(Res.string.returns_request_deadline, item.eligibility?.returnWindowEndsAt, timezone)
    ReturnTime(Res.string.finance_return_dropped_at, item.droppedAt, timezone)
    ReturnTime(Res.string.finance_return_collected_at, item.collectedBySequoAt, timezone)
    ReturnTime(Res.string.finance_return_received_at, item.receivedBySequoAt, timezone)
    item.inspectionDecision?.let { decision ->
        val label = when (decision) {
            "ACCEPTED" -> Res.string.finance_inspection_accepted
            "REJECTED" -> Res.string.finance_inspection_rejected
            else -> Res.string.finance_unknown
        }
        KeyValueRow(appText(Res.string.finance_inspection), appText(label))
    }
    ReturnTime(Res.string.returns_inspected_at, item.inspectedAt, timezone)
    item.refundInstructionState?.let { state ->
        val label = when (state) {
            "REQUESTED" -> Res.string.finance_refund_requested
            "NOT_INSTRUCTED" -> Res.string.finance_refund_not_instructed
            "LEGACY_REVIEW_REQUIRED" -> Res.string.finance_legacy_review
            else -> Res.string.finance_unknown
        }
        KeyValueRow(appText(Res.string.finance_refund_instruction), appText(label))
    }
    ReturnTime(Res.string.returns_refund_instructed_at, item.refundInstructedAt, timezone)
    if (item.refundInstructionState != "NOT_INSTRUCTED" || item.refundPaymentStatus == "PROVIDER_CONFIRMED") {
        item.refundPaymentStatus?.let { state ->
            val label = when (state) {
                "NOT_SUBMITTED" -> Res.string.finance_refund_not_submitted
                "UNCONFIRMED" -> Res.string.finance_refund_unconfirmed
                "PROVIDER_CONFIRMED" -> Res.string.returns_refund_confirmed
                else -> Res.string.finance_unknown
            }
            KeyValueRow(appText(Res.string.finance_refund_payment), appText(label))
        }
    }
    val recordedTimes = listOf(item.requestedAt, item.droppedAt, item.collectedBySequoAt,
        item.receivedBySequoAt, item.inspectedAt, item.refundInstructedAt)
    if (item.updatedAt !in recordedTimes) ReturnTime(Res.string.dashboard_last_updated, item.updatedAt, timezone)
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
