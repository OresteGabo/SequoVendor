package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.negotiation.VendorNegotiationPendingReply
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.store.storeLocalTimestamp
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationMessage
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.model.formatIsoTimestampOrDash
import dev.orestegabo.sequovendor.ui.catalog.catalogWholeNumber
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import dev.orestegabo.sequovendor.ui.components.VendorTitleStatusRow
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*
import kotlin.time.Clock

internal data class NegotiationReply(
    val thread: VendorNegotiationThread,
    val action: VendorNegotiationAction,
    val amountCfa: Int? = null,
    val message: String = "",
)

internal class NegotiationDrafts {
    private val drafts = mutableMapOf<Pair<String, String?>, NegotiationDraft>()

    fun forOffer(thread: VendorNegotiationThread): NegotiationDraft =
        drafts.getOrPut(thread.id to thread.pendingOfferId, ::NegotiationDraft)

    fun clear(reply: NegotiationReply) =
        clearReply(reply.thread.id, reply.thread.pendingOfferId, reply.action)

    fun clearRetriedReply(threadId: String, reply: VendorNegotiationPendingReply) =
        clearReply(threadId, reply.reviewedOfferId, reply.action)

    private fun clearReply(threadId: String, reviewedOfferId: String?, action: VendorNegotiationAction) {
        val key = threadId to reviewedOfferId
        if (action == VendorNegotiationAction.MESSAGE) {
            drafts[key]?.message = ""
        } else {
            drafts.remove(key)
        }
    }
}

internal class NegotiationDraft {
    var amount by mutableStateOf("")
    var reason by mutableStateOf("")
    var message by mutableStateOf("")
}

@Composable
internal fun NegotiationsContent(
    threads: List<VendorNegotiationThread>,
    selectedId: String?,
    detail: VendorNegotiationThread?,
    loading: Boolean,
    failure: ApiFailure?,
    actionFailure: ApiFailure?,
    submitting: Boolean,
    actionsCurrent: Boolean,
    pendingReply: Boolean,
    localMode: Boolean,
    timezone: String,
    drafts: NegotiationDrafts,
    selectedAction: NegotiationActionSelection?,
    onOpenThread: (String, NegotiationActionSelection?) -> Unit,
    onSubmit: (NegotiationReply) -> Unit,
    onRetry: () -> Unit,
    onReviewCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filterName by rememberSaveable { mutableStateOf(NegotiationInboxFilter.ActionNeeded.name) }
    var showRules by rememberSaveable { mutableStateOf(false) }
    val filter = NegotiationInboxFilter.valueOf(filterName)
    val listState = rememberLazyListState()
    LaunchedEffect(selectedId, filter) { listState.requestScrollToItem(0) }
    val now = Clock.System.now()
    val visible = if (selectedId == null) threads.filter { filter.includes(it, now) } else emptyList()
    if (showRules) NegotiationRulesSheet(onDismiss = { showRules = false })

    Column(modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selectedId == null && (threads.isNotEmpty() || !loading && failure == null)) {
            NegotiationFilters(filter, threads, now) { filterName = it.name }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            state = listState,
            contentPadding = PaddingValues(
                start = SequoDesign.ScreenGutter,
                end = SequoDesign.ScreenGutter,
                bottom = SequoDesign.SectionGap,
            ),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (localMode) item(key = "demo") {
                Text(appText(Res.string.account_negotiation_demo), style = MaterialTheme.typography.bodySmall)
            }
            if (loading) item(key = "loading") {
                VendorLoadingIndicator(appText(Res.string.account_negotiation_loading))
            }
            if (submitting) item(key = "submitting") {
                VendorLoadingIndicator(appText(Res.string.account_negotiation_saving))
            }
            if (failure != null) item(key = "read-error") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    VendorInlineError(appText(failure.userMessage))
                    if (detail != null || selectedId == null && threads.isNotEmpty()) {
                        Text(appText(Res.string.account_negotiation_cached), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (selectedId == null) {
                if (visible.isEmpty() && !loading && failure == null) {
                    item(key = "empty") { NegotiationInboxEmpty(filter, threads.isNotEmpty()) { showRules = true } }
                    if (threads.isEmpty() && !localMode) item(key = "private-price") { NegotiationPrivatePriceCard() }
                } else if (visible.isNotEmpty()) {
                    item(key = "rules-shortcut") {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                            TextButton(onClick = { showRules = true }) { Text(appText(Res.string.negotiations_rules_open)) }
                        }
                    }
                }
                items(visible, key = { "negotiation-${it.id}" }) { thread ->
                    NegotiationInboxItem(thread, timezone, now, !loading && failure == null, onOpenThread)
                }
            } else {
                if (actionFailure != null || pendingReply) item(key = "response-error") {
                    NegotiationRecovery(actionFailure, pendingReply, actionsCurrent, submitting || loading, onRetry, onReviewCurrent)
                }
                if (detail != null) {
                    item(key = "summary-${detail.id}") { NegotiationOfferSummary(detail, timezone) }
                    if (detail.allowedActions.isNotEmpty()) item(key = "reply-${detail.id}") {
                        NegotiationActions(detail, drafts.forOffer(detail), selectedAction,
                            actionsCurrent && !submitting && !pendingReply, onSubmit)
                    }
                    if (detail.messages.isNotEmpty()) item(key = "history-heading") {
                        Text(appText(Res.string.account_negotiation_history), Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium)
                    }
                    items(detail.messages, key = { "history-${it.id}" }) { entry ->
                        NegotiationHistoryEntry(entry, timezone)
                    }
                }
            }
        }
        if (selectedId != null && WindowInsets.ime.getBottom(LocalDensity.current) > 0) {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            Column(Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter), horizontalAlignment = Alignment.End) {
                TextButton(onClick = {
                    focus.clearFocus()
                    keyboard?.hide()
                }) { Text(appText(Res.string.catalog_wizard_hide_keyboard)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NegotiationRulesSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(
                start = SequoDesign.ScreenGutter, end = SequoDesign.ScreenGutter, bottom = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(appText(Res.string.negotiations_rules_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge)
            val rules = listOf(
                Res.string.negotiations_rules_products to Res.string.negotiations_rules_products_detail,
                Res.string.negotiations_minimum_title to Res.string.negotiations_minimum_detail,
                Res.string.negotiations_rules_attempts to Res.string.negotiations_rules_attempts_detail,
                Res.string.negotiations_rules_agreement to Res.string.negotiations_rules_agreement_detail,
            )
            rules.forEach { (title, detail) ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(appText(title), style = MaterialTheme.typography.titleSmall)
                    Text(appText(detail), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SequoOutlineButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.negotiations_close_rules))
            }
        }
    }
}

@Composable
private fun NegotiationOfferSummary(thread: VendorNegotiationThread, timezone: String) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val status = thread.statusAt(Clock.System.now())
            VendorTitleStatusRow(thread.displayProductName(), appText(status.label()), status.tone())
            thread.publicReference?.takeIf(String::isNotBlank)?.let {
                SelectionContainer { KeyValueRow(appText(Res.string.account_negotiation_reference), it) }
            }
            thread.catalogPriceCfa?.let { KeyValueRow(appText(Res.string.account_negotiation_catalog_price), it.formatCfa()) }
            thread.latestOfferCfa?.let { price ->
                val latest = thread.messages.lastOrNull { it.id == thread.pendingOfferId }
                    ?: thread.messages.lastOrNull { it.offerType == "OFFER" || it.offerType == "COUNTER_OFFER" }
                val offerDescription = latest?.let { entry ->
                    appText(actorLabel(entry.actorType)) + " · " + price.formatCfa()
                } ?: price.formatCfa()
                KeyValueRow(appText(Res.string.account_negotiation_latest), offerDescription)
            }
            NegotiationTurn(thread)
            KeyValueRow(appText(Res.string.account_negotiation_customer_attempts), "${thread.customerAttemptsRemaining}/${thread.maxCustomerAttempts}")
            KeyValueRow(appText(Res.string.account_negotiation_attempts), "${thread.merchantAttemptsRemaining}/${thread.maxMerchantAttempts}")
            thread.acceptedPriceCfa?.let { KeyValueRow(appText(Res.string.negotiations_agreed_price), it.formatCfa()) }
            thread.acceptedAt?.let { KeyValueRow(appText(Res.string.account_negotiation_accepted_time), timeLabel(it, timezone)) }
            thread.lockExpiresAt?.let { KeyValueRow(appText(Res.string.account_negotiation_lock_expiry), timeLabel(it, timezone)) }
        }
    }
}

@Composable
private fun NegotiationTurn(thread: VendorNegotiationThread) {
    val turn = when (thread.nextActor) {
        "MERCHANT" -> Res.string.account_negotiation_turn_merchant
        "CUSTOMER" -> Res.string.account_negotiation_turn_customer
        else -> null
    }
    turn?.let { KeyValueRow(appText(Res.string.account_negotiation_turn), appText(it)) }
}

@Composable
private fun NegotiationRecovery(
    failure: ApiFailure?,
    uncertain: Boolean,
    actionsCurrent: Boolean,
    submitting: Boolean,
    onRetry: () -> Unit,
    onReviewCurrent: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val label = when {
            uncertain -> Res.string.account_negotiation_uncertain
            failure?.code == "bargaining_offer_stale" -> Res.string.account_negotiation_offer_changed
            failure?.code == "bargaining_conflict" -> Res.string.account_negotiation_reply_conflict
            failure?.code == "bargaining_unavailable" -> Res.string.account_negotiation_replies_unavailable
            failure?.code in setOf("bargaining_offer_invalid", "bargaining_invalid_offer") ||
                failure?.statusCode == 400 -> Res.string.account_negotiation_offer_invalid
            failure?.statusCode == 409 -> Res.string.account_negotiation_offer_changed
            else -> failure?.userMessage ?: return
        }
        VendorInlineError(appText(label))
        if (uncertain) {
            failure?.takeIf { it.kind in setOf(ApiFailureKind.RateLimited, ApiFailureKind.LocalStorageUnavailable) }?.let {
                VendorInlineError(appText(it.userMessage))
            }
            SequoOutlineButton(onClick = onRetry, enabled = !submitting && actionsCurrent, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.account_negotiation_retry_response))
            }
            if (actionsCurrent) TextButton(onClick = onReviewCurrent, enabled = !submitting) {
                Text(appText(Res.string.account_negotiation_refresh))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NegotiationActions(
    thread: VendorNegotiationThread,
    draft: NegotiationDraft,
    selectedAction: NegotiationActionSelection?,
    enabled: Boolean,
    onSubmit: (NegotiationReply) -> Unit,
) {
    var action by remember(thread.id, thread.pendingOfferId, selectedAction) {
        mutableStateOf(selectedAction?.takeIf { it.pendingOfferId == thread.pendingOfferId }?.action)
    }
    val available = thread.allowedActions
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (enabled && thread.status == VendorNegotiationStatus.CUSTOMER_OFFERED && thread.merchantActionAllowed &&
                VendorNegotiationAction.ACCEPT !in available
            ) {
                Text(appText(Res.string.negotiations_accept_unavailable), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VendorNegotiationAction.entries.filter { it in available }.forEach { item ->
                    TextButton(onClick = { action = item }, enabled = enabled) { Text(appText(item.label())) }
                }
            }
            when (action?.takeIf { it in available }) {
                VendorNegotiationAction.ACCEPT -> {
                    val amount = thread.pendingBuyerPrice()
                    if (amount != null) {
                        Text(appText(Res.string.account_negotiation_accept_review).replace("{price}", amount.formatCfa()))
                        SequoActionButton(
                            onClick = {
                                action = null
                                onSubmit(NegotiationReply(thread, VendorNegotiationAction.ACCEPT))
                            },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(appText(Res.string.account_negotiation_confirm_accept)) }
                    }
                }
                VendorNegotiationAction.REJECT -> {
                    NegotiationTextInput(draft.reason, { draft.reason = it }, Res.string.account_negotiation_optional_reason, enabled)
                    SequoOutlineButton(
                        onClick = {
                            action = null
                            onSubmit(NegotiationReply(thread, VendorNegotiationAction.REJECT, message = draft.reason.trim()))
                        },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(appText(Res.string.account_negotiation_confirm_reject)) }
                }
                VendorNegotiationAction.COUNTER_OFFER -> {
                    val amount = draft.amount.catalogWholeNumber()
                    val valid = amount != null && amount > 0 && thread.catalogPriceCfa?.let { amount < it } != false
                    VendorTextField(
                        value = draft.amount,
                        onValueChange = { draft.amount = it.take(24) },
                        label = { Text(appText(Res.string.account_negotiation_counter_placeholder)) },
                        enabled = enabled,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = draft.amount.isNotBlank() && !valid,
                        supportingText = { Text(appText(Res.string.account_negotiation_counter_invalid)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SequoActionButton(
                        onClick = {
                            if (amount != null) onSubmit(NegotiationReply(thread, VendorNegotiationAction.COUNTER_OFFER, amount))
                        },
                        enabled = enabled && valid,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(appText(Res.string.account_negotiation_send_counter)) }
                }
                VendorNegotiationAction.MESSAGE -> {
                    NegotiationTextInput(draft.message, { draft.message = it }, Res.string.account_negotiation_reply, enabled)
                    SequoOutlineButton(
                        onClick = { onSubmit(NegotiationReply(thread, VendorNegotiationAction.MESSAGE, message = draft.message.trim())) },
                        enabled = enabled && draft.message.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(appText(Res.string.account_negotiation_send)) }
                }
                null -> Unit
            }
        }
    }
}

@Composable
private fun NegotiationTextInput(value: String, onChange: (String) -> Unit, label: StringResource, enabled: Boolean) {
    VendorTextField(
        value = value,
        onValueChange = { input ->
            onChange(input.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').filterNot(Char::isISOControl).take(500))
        },
        label = { Text(appText(label)) },
        enabled = enabled,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NegotiationHistoryEntry(entry: VendorNegotiationMessage, timezone: String) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val event = when (entry.offerType) {
                "OFFER" -> Res.string.account_negotiation_customer_offer
                "COUNTER_OFFER" -> Res.string.account_negotiation_seller_counter
                "ACCEPT" -> Res.string.account_negotiation_status_accepted
                "REJECT" -> Res.string.account_negotiation_status_rejected
                else -> Res.string.account_negotiation_reply
            }
            Text(appText(actorLabel(entry.actorType)) + " · " + appText(event), style = MaterialTheme.typography.titleSmall)
            Text(timeLabel(entry.createdAt, timezone), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            entry.amountCfa?.let { Text(it.formatCfa()) }
            entry.message?.takeIf(String::isNotBlank)?.let { Text(it) }
        }
    }
}

private fun actorLabel(actor: String): StringResource = when (actor) {
    "CUSTOMER" -> Res.string.account_negotiation_customer
    "MERCHANT" -> Res.string.account_negotiation_merchant
    else -> Res.string.account_negotiation_platform
}

internal fun timeLabel(iso: String, timezone: String): String =
    storeLocalTimestamp(iso, timezone)?.let { "$it · $timezone" } ?: iso.formatIsoTimestampOrDash()

internal fun VendorNegotiationAction.label(): StringResource = when (this) {
    VendorNegotiationAction.ACCEPT -> Res.string.account_negotiation_accept
    VendorNegotiationAction.REJECT -> Res.string.account_negotiation_reject
    VendorNegotiationAction.COUNTER_OFFER -> Res.string.account_negotiation_counter
    VendorNegotiationAction.MESSAGE -> Res.string.account_negotiation_reply
}

internal fun VendorNegotiationStatus.label(): StringResource = when (this) {
    VendorNegotiationStatus.CUSTOMER_OFFERED -> Res.string.account_negotiation_status_customer_offer
    VendorNegotiationStatus.MERCHANT_COUNTERED -> Res.string.account_negotiation_status_countered
    VendorNegotiationStatus.ACCEPTED -> Res.string.account_negotiation_status_accepted
    VendorNegotiationStatus.REJECTED -> Res.string.account_negotiation_status_rejected
    VendorNegotiationStatus.EXPIRED -> Res.string.account_negotiation_status_expired
    VendorNegotiationStatus.OPEN -> Res.string.account_negotiation_status_open
    VendorNegotiationStatus.LOCKED -> Res.string.account_negotiation_status_locked
    VendorNegotiationStatus.CANCELLED -> Res.string.account_negotiation_status_cancelled
    VendorNegotiationStatus.UNKNOWN -> Res.string.account_negotiation_status_unknown
}

internal fun VendorNegotiationStatus.tone(): VendorStatusTone = when (this) {
    VendorNegotiationStatus.CUSTOMER_OFFERED -> VendorStatusTone.Attention
    VendorNegotiationStatus.MERCHANT_COUNTERED -> VendorStatusTone.InTransit
    VendorNegotiationStatus.ACCEPTED -> VendorStatusTone.Active
    else -> VendorStatusTone.Neutral
}
