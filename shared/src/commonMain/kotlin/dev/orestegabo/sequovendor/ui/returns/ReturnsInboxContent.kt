package dev.orestegabo.sequovendor.ui.returns

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.activity.MerchantReturnEligibility
import dev.orestegabo.sequovendor.core.activity.MerchantReturnIssue
import dev.orestegabo.sequovendor.core.activity.MerchantReturnLine
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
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
    onReportIssue: suspend (returnId: String, note: String, idempotencyKey: String) -> ApiResult<MerchantReturnIssue>,
    modifier: Modifier = Modifier,
    selectedReturnId: String? = null,
    onOpenReturn: ((String) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var expandedIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var reportingReturnId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val contentModifier = modifier.imePadding()
    val contentPadding = PaddingValues(
        start = SequoDesign.ScreenGutter,
        top = 8.dp,
        end = SequoDesign.ScreenGutter,
        bottom = SequoDesign.SectionGap,
    )
    val search = query.trim()
    val matches = returns.orEmpty().filter {
        it.displayReference.contains(search, ignoreCase = true) ||
            it.displayOrderReference.contains(search, ignoreCase = true)
    }
    val selected = returns?.firstOrNull { it.id == selectedReturnId }
    val hasCurrentData = failure == null
    if (selectedReturnId != null && !localMode) {
        LazyColumn(contentModifier, contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap)) {
            if (failure != null) {
                item { ReturnReadFailure(failure, checkedAt, timezone, onRefresh) }
            }
            if (selected != null) {
                item(key = selected.id) {
                    MerchantReturnDetail(selected, timezone, hasCurrentData, onReportIssue = {
                        reportingReturnId = selected.id
                    })
                }
            } else if (loading || (returns == null && failure == null)) {
                item { VendorLoadingIndicator(appText(Res.string.returns_loading)) }
            } else if (failure == null) {
                item { Text(appText(Res.string.returns_no_matches)) }
            }
        }
    } else {
        LazyColumn(
            contentModifier,
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (localMode) {
                item { Text(appText(Res.string.finance_local)) }
                return@LazyColumn
            }
            item(key = "returns-actions") {
                ReturnsToolbar(query, { query = it }, !returns.isNullOrEmpty(), loading, onRefresh)
            }
            if (loading || (returns == null && failure == null)) {
                item(key = "returns-loading") { VendorLoadingIndicator(appText(Res.string.returns_loading)) }
            }
            if (failure != null) {
                item(key = "returns-error") { ReturnReadFailure(failure, checkedAt, timezone) }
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
                val expanded = item.id in expandedIds
                MerchantReturnCard(
                    item = item,
                    timezone = timezone,
                    expanded = expanded,
                    showSellerAction = hasCurrentData,
                    onExpand = {
                        expandedIds = ArrayList(
                            if (expanded) expandedIds - item.id else expandedIds + item.id,
                        )
                    },
                    onOpenDetail = onOpenReturn?.let { open -> { open(item.id) } },
                    onReportIssue = { reportingReturnId = item.id },
                )
            }
        }
    }
    returns?.firstOrNull { it.id == reportingReturnId }?.let { item ->
        ReturnIssueDialog(
            item = item,
            onDismiss = { reportingReturnId = null },
            onSubmit = { note, retryKey -> onReportIssue(item.id, note, retryKey) },
        )
    }
}

@Composable
private fun ReturnsToolbar(query: String, onQueryChange: (String) -> Unit, searchable: Boolean,
    loading: Boolean, onRefresh: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (searchable) {
            val label = appText(Res.string.returns_search)
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                placeholder = { Text(label, style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    unfocusedBorderColor = colors.outlineVariant,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
        }
        OutlinedButton(
            onClick = onRefresh,
            enabled = !loading,
            shape = CircleShape,
            modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
            border = BorderStroke(1.dp, colors.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.surface),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(appText(Res.string.orders_refresh), Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun ReturnReadFailure(failure: ApiFailure, checkedAt: String?, timezone: String, onRefresh: (() -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VendorInlineError(appText(failure.userMessage))
        checkedAt?.let { KeyValueRow(appText(Res.string.returns_last_checked), orderTimeLabel(it, timezone)) }
        if (onRefresh != null) TextButton(onClick = onRefresh) { Text(appText(Res.string.orders_refresh)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MerchantReturnCard(
    item: MerchantReturnSnapshot,
    timezone: String,
    expanded: Boolean,
    showSellerAction: Boolean,
    onExpand: () -> Unit,
    onOpenDetail: (() -> Unit)?,
    onReportIssue: () -> Unit,
) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            ReturnReferenceAndStatus(item)
            ReturnFacts(
                first = { ReturnFact(appText(Res.string.order_id)) { ReturnValue(item.displayOrderReference) } },
                second = {
                    ReturnFact(appText(Res.string.finance_return_requested_at)) {
                        ReturnValue(orderTimeLabel(item.requestedAt, timezone).substringBeforeLast(" · "))
                    }
                },
            )
            ReturnNextStep(item, showSellerAction)
            AffectedReturnItems(if (expanded) item.lines else item.lines.take(2))
            val action = appText(if (expanded) Res.string.returns_hide_timeline else Res.string.returns_show_timeline)
            val context = appText(Res.string.returns_action_for_reference)
                .replace("{action}", action).replace("{reference}", item.displayReference)
            val expansion = appText(if (expanded) Res.string.returns_details_expanded else Res.string.returns_details_collapsed)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onExpand,
                    modifier = Modifier.heightIn(min = SequoDesign.ControlHeight)
                        .semantics { stateDescription = expansion },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(action, Modifier.clearAndSetSemantics { text = AnnotatedString(context) })
                }
                if (expanded && onOpenDetail != null) {
                    TextButton(onClick = onOpenDetail) { Text(appText(Res.string.returns_details)) }
                }
            }
            if (expanded) {
                ReturnTimeline(item, timezone, detailed = false)
                if (onOpenDetail == null) ReturnCustodyFacts(item, timezone)
            }
            ReturnIssueAction(item.issueReport, showSellerAction, onReportIssue)
        }
    }
}

@Composable
private fun MerchantReturnDetail(
    item: MerchantReturnSnapshot, timezone: String, showSellerAction: Boolean, onReportIssue: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            ReturnReferenceAndStatus(item)
            SelectionContainer {
                Text(
                    "${appText(Res.string.order_id)} · ${item.displayOrderReference}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item.lines.forEach { ReturnItem(it, subdued = true) }
        }
        VendorCard {
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ReturnTimeline(item, timezone, detailed = true, showSellerAction = showSellerAction)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ReturnCustodyFacts(item, timezone)
                ReturnIssueAction(item.issueReport, showSellerAction, onReportIssue)
            }
        }
    }
}

@Composable
private fun ReturnReferenceAndStatus(item: MerchantReturnSnapshot) {
    val tone = when {
        item.refundComplete -> VendorStatusTone.Active
        item.status == "Rejected" -> VendorStatusTone.Critical
        item.sellerAction == "COORDINATE_CUSTOMER_MANAGED_RETURN" || item.hasDisputeHold ||
            item.status == "RefundPending" -> VendorStatusTone.Attention
        else -> VendorStatusTone.Neutral
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val reference: @Composable (Modifier) -> Unit = { modifier ->
            SelectionContainer(modifier) {
                Text(item.displayReference, Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        val label = appText(item.statusLabel())
        val availableWidth = maxWidth
        if (availableWidth.value / LocalDensity.current.fontScale < 270f) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                reference(Modifier)
                ReturnBadge(label, tone)
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                reference(Modifier.weight(1f))
                ReturnBadge(label, tone, Modifier.widthIn(max = availableWidth * 0.58f))
            }
        }
    }
}

@Composable
private fun ReturnBadge(label: String, tone: VendorStatusTone, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (container, text) = when (tone) {
        VendorStatusTone.Attention -> lerp(colors.tertiaryContainer, colors.surface, 0.56f) to colors.onTertiaryContainer
        VendorStatusTone.Active -> colors.primaryContainer to colors.onPrimaryContainer
        VendorStatusTone.Critical -> colors.errorContainer to colors.onErrorContainer
        VendorStatusTone.Neutral -> colors.surfaceContainerHigh to colors.onSurface
    }
    Surface(modifier, color = container, contentColor = text, shape = RoundedCornerShape(10.dp)) {
        Text(label, Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReturnNextStep(item: MerchantReturnSnapshot, showSellerAction: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(appText(Res.string.order_next_step), Modifier.semantics { heading() },
                color = colors.primary, style = MaterialTheme.typography.titleSmall)
            Text(appText(item.visibleNextStep(showSellerAction)), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun MerchantReturnSnapshot.visibleNextStep(showSellerAction: Boolean): StringResource =
    if (!showSellerAction && sellerAction == "COORDINATE_CUSTOMER_MANAGED_RETURN") Res.string.returns_next_check_support
    else sellerNextStep()

@Composable
private fun AffectedReturnItems(lines: List<MerchantReturnLine>) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(appText(Res.string.returns_affected_items), Modifier.semantics { heading() },
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (lines.isEmpty()) {
            Text(appText(Res.string.order_lines_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        lines.forEach { ReturnItem(it) }
    }
}

@Composable
private fun ReturnItem(line: MerchantReturnLine, subdued: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val spoken = appText(Res.string.returns_item_quantity)
        .replace("{name}", line.productName).replace("{quantity}", line.quantity.toString())
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (!subdued) {
            Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp),
                tint = colors.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${line.quantity} × ${line.productName}",
                Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) },
                style = MaterialTheme.typography.bodyMedium,
                color = if (subdued) colors.onSurfaceVariant else colors.onSurface,
                fontWeight = if (subdued) FontWeight.Normal else FontWeight.SemiBold)
            line.optionLabel?.takeIf(String::isNotBlank)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ReturnTimeline(item: MerchantReturnSnapshot, timezone: String, detailed: Boolean, showSellerAction: Boolean = true) {
    val steps = item.returnTimeline()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(appText(Res.string.returns_timeline), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Column {
            steps.forEachIndexed { index, step ->
                ReturnTimelineRow(
                    step = step,
                    timezone = timezone,
                    hasNext = index < steps.lastIndex,
                    currentDescription = if (detailed && step.state == ReturnStepState.InProgress) {
                        appText(item.visibleNextStep(showSellerAction))
                    } else null,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReturnTimelineRow(step: ReturnStep, timezone: String, hasNext: Boolean, currentDescription: String?) {
    val colors = MaterialTheme.colorScheme
    val state = appText(step.state.label)
    val current = step.state == ReturnStepState.InProgress
    val recorded = step.state == ReturnStepState.Recorded
    val lineColor = if (recorded) colors.primary.copy(alpha = 0.72f) else colors.outlineVariant
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics(mergeDescendants = true) { stateDescription = state },
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            Modifier.width(19.dp).fillMaxHeight().drawBehind {
                if (hasNext) {
                    drawLine(lineColor, Offset(center.x, 23.dp.toPx()), Offset(center.x, size.height - 2.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx())
                }
            },
        ) {
            Icon(
                imageVector = when (step.state) {
                    ReturnStepState.Recorded -> Icons.Filled.Check
                    ReturnStepState.InProgress -> Icons.Filled.Schedule
                    ReturnStepState.Upcoming -> Icons.Filled.RadioButtonUnchecked
                    ReturnStepState.Closed -> Icons.Filled.RemoveCircleOutline
                },
                contentDescription = null,
                modifier = Modifier.padding(top = 2.dp).size(18.dp),
                tint = if (current || recorded) colors.primary else colors.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f).padding(top = 2.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(appText(step.title), color = if (current) colors.primary else colors.onSurface,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (current) ReturnBadge(state, VendorStatusTone.Active, Modifier.clearAndSetSemantics {})
            }
            val description = step.recordedAt?.let { orderTimeLabel(it, timezone) }
                ?: currentDescription
                ?: state.takeIf { !current }
            if (description != null) {
                Text(description, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ReturnCustodyFacts(item: MerchantReturnSnapshot, timezone: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReturnFacts(
            first = { ReturnFact(appText(Res.string.returns_custody)) { ReturnValue(appText(item.custodyLabel())) } },
            second = {
                ReturnFact(appText(Res.string.returns_payout_state)) {
                    val payout = appText(item.payoutLabel())
                    when (item.payoutEffect) {
                        "RETURN_HOLD", "DISPUTE_HOLD", "BOTH_HOLDS" -> ReturnBadge(payout, VendorStatusTone.Attention)
                        else -> ReturnValue(payout)
                    }
                }
            },
        )
        val deadline = item.eligibility?.returnWindowEndsAt?.takeIf(String::isNotBlank)
        val instructedAt = item.refundInstructedAt?.takeIf(String::isNotBlank)
        val deadlineFact: @Composable () -> Unit = {
            if (deadline != null) ReturnFact(appText(Res.string.returns_request_deadline)) {
                ReturnValue(orderTimeLabel(deadline, timezone))
            }
        }
        val instructionFact: @Composable () -> Unit = {
            if (instructedAt != null) ReturnFact(appText(Res.string.returns_refund_instructed_at)) {
                ReturnValue(orderTimeLabel(instructedAt, timezone))
            }
        }
        if (deadline != null && instructedAt != null) ReturnFacts(deadlineFact, instructionFact)
        else if (deadline != null) deadlineFact()
        else if (instructedAt != null) instructionFact()
    }
}

@Composable
private fun ReturnFacts(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth.value / LocalDensity.current.fontScale < 250f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                first()
                second()
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { first() }
                Box(Modifier.weight(1f)) { second() }
            }
        }
    }
}

@Composable
private fun ReturnFact(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun ReturnValue(value: String) {
    SelectionContainer {
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReturnIssueAction(issue: MerchantReturnIssue?, showSellerAction: Boolean, onReportIssue: () -> Unit) {
    if (issue != null) {
        Text(appText(Res.string.returns_issue_recorded), style = MaterialTheme.typography.titleSmall)
        SelectionContainer { KeyValueRow(appText(Res.string.returns_issue_reference), issue.id) }
    } else if (showSellerAction) {
        TextButton(onClick = onReportIssue) { Text(appText(Res.string.returns_report_issue)) }
    }
}

private fun MerchantReturnSnapshot.statusLabel(): StringResource = if (refundComplete) Res.string.returns_refund_complete else when (status) {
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
