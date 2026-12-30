package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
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
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationMessage
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.model.formatIsoTimestampOrDash
import dev.orestegabo.sequovendor.ui.catalog.CatalogThumbnail
import dev.orestegabo.sequovendor.ui.catalog.catalogAge
import dev.orestegabo.sequovendor.ui.catalog.catalogWholeNumber
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import dev.orestegabo.sequovendor.ui.components.WholeAmountTransformation
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*
import kotlin.time.Clock
import kotlin.time.Instant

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
    detailProduct: CatalogProduct?,
    loadProductPhoto: suspend (CatalogProduct) -> ByteArray?,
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
    var showHistory by rememberSaveable(selectedId) { mutableStateOf(false) }
    val filter = NegotiationInboxFilter.valueOf(filterName)
    val listState = rememberLazyListState()
    val pendingPrice = detail?.pendingBuyerPrice()
    val available = detail?.allowedActions.orEmpty()
    val actionTabs = listOf(
        VendorNegotiationAction.ACCEPT,
        VendorNegotiationAction.COUNTER_OFFER,
        VendorNegotiationAction.REJECT,
        VendorNegotiationAction.MESSAGE,
    ).filter {
        it in available && (it != VendorNegotiationAction.ACCEPT || pendingPrice != null)
    }
    val requested = selectedAction?.takeIf { it.pendingOfferId == detail?.pendingOfferId }?.action
    var selectedTab by rememberSaveable(selectedId, detail?.pendingOfferId, requested) {
        mutableStateOf(requested?.name)
    }
    val activeAction = actionTabs.firstOrNull { it.name == selectedTab } ?: actionTabs.firstOrNull()
    val counterSelected = activeAction == VendorNegotiationAction.COUNTER_OFFER
    val compactReply = counterSelected || activeAction == VendorNegotiationAction.MESSAGE
    LaunchedEffect(selectedId, filter, compactReply) { listState.requestScrollToItem(0) }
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
                    val pendingOffer = detail.messages.lastOrNull { it.id == detail.pendingOfferId && it.isPriceOffer() }
                    val latestOffer = pendingOffer ?: detail.messages.lastOrNull { it.isPriceOffer() }
                    val listedPrice = detail.catalogPriceCfa ?: detailProduct?.priceCfa?.takeIf { localMode }
                    val currentPrice = detail.pendingBuyerPrice() ?: detail.latestOfferCfa ?: latestOffer?.amountCfa
                    val showTimeline = listedPrice != null || latestOffer != null
                    item(key = "product-${detail.id}") {
                        NegotiationProductCard(detail, detailProduct, listedPrice, now, counterSelected, loadProductPhoto)
                    }
                    item(key = "attempts-${detail.id}") {
                        if (compactReply) {
                            VendorCard(shape = SequoDesign.ControlShape, shadowElevation = 0.dp) {
                                NegotiationAttemptBadges(detail, Modifier.padding(10.dp), showClock = true)
                            }
                        } else NegotiationAttemptBadges(detail)
                    }
                    val showSummary = currentPrice != null || detail.acceptedPriceCfa != null ||
                        detail.nextActor != null || detail.acceptedAt != null || detail.lockExpiresAt != null
                    if (!compactReply && showSummary) item(key = "offer-${detail.id}") {
                        NegotiationOfferSummary(detail, currentPrice, latestOffer, listedPrice, timezone)
                    }
                    if (!compactReply && showTimeline) item(key = "timeline-${detail.id}") {
                        NegotiationTimeline(listedPrice, latestOffer, timezone)
                    }
                    if (detail.allowedActions.isNotEmpty()) item(key = "reply-${detail.id}") {
                        NegotiationActions(
                            thread = detail,
                            draft = drafts.forOffer(detail),
                            listedPrice = listedPrice,
                            actionTabs = actionTabs,
                            activeAction = activeAction,
                            onSelect = { selectedTab = it.name },
                            enabled = actionsCurrent && !submitting && !pendingReply,
                            onSubmit = onSubmit,
                        )
                    }
                    if (compactReply) {
                        if (detail.messages.isNotEmpty()) {
                            item(key = "history-heading") {
                                Text(
                                    appText(Res.string.account_negotiation_history),
                                    Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            items(detail.messages.asReversed(), key = { "history-${it.id}" }) { entry ->
                                val received = entry.id == pendingOffer?.id && entry.actorType == "CUSTOMER" && entry.offerType == "OFFER"
                                NegotiationHistoryEntry(entry, timezone, received = received)
                            }
                        } else if (showSummary) item(key = "offer-${detail.id}") {
                            NegotiationOfferSummary(detail, currentPrice, latestOffer, listedPrice, timezone)
                        }
                    } else {
                        val visibleEvents = if (latestOffer == null) 0 else 1
                        if (detail.messages.size > visibleEvents) {
                            item(key = "history-toggle") {
                                TextButton(onClick = { showHistory = !showHistory }) {
                                    Text(appText(
                                        if (showHistory) Res.string.negotiations_hide_history
                                        else Res.string.negotiations_show_history,
                                    ))
                                }
                            }
                            if (showHistory) items(detail.messages, key = { "history-${it.id}" }) { entry ->
                                NegotiationHistoryEntry(entry, timezone)
                            }
                        }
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
private fun NegotiationProductCard(
    thread: VendorNegotiationThread,
    product: CatalogProduct?,
    listedPrice: Int?,
    now: Instant,
    counterSelected: Boolean,
    loadPhoto: suspend (CatalogProduct) -> ByteArray?,
) {
    val status = thread.statusAt(now)
    VendorCard {
        Row(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CatalogThumbnail(
                requestKey = product ?: thread.productId,
                modifier = Modifier.size(64.dp),
                load = { product?.let { loadPhoto(it) } },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    thread.displayProductName(),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                listedPrice?.let {
                    Text(
                        appText(Res.string.account_negotiation_catalog_price) + ": " + it.formatCfa(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                VendorStatusBadge(
                    label = appText(when {
                        counterSelected && thread.merchantActionAllowed -> Res.string.negotiations_counter_your_turn
                        NegotiationInboxFilter.ActionNeeded.includes(thread, now) -> Res.string.negotiations_detail_action_required
                        else -> status.label()
                    }),
                    tone = status.tone(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NegotiationAttemptBadges(
    thread: VendorNegotiationThread,
    modifier: Modifier = Modifier,
    showClock: Boolean = false,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (showClock) Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(appText(Res.string.negotiations_offers_remaining), style = MaterialTheme.typography.labelLarge)
        }
        val customer = appText(Res.string.account_negotiation_customer)
        val shop = appText(Res.string.account_negotiation_turn_merchant)
        val remaining = appText(Res.string.negotiations_offer_budget)
        VendorStatusBadge(
            label = remaining.replace("{actor}", customer)
                .replace("{count}", "${thread.customerAttemptsRemaining}/${thread.maxCustomerAttempts}"),
            tone = VendorStatusTone.Attention,
            showIcon = false,
        )
        VendorStatusBadge(
            label = remaining.replace("{actor}", shop)
                .replace("{count}", "${thread.merchantAttemptsRemaining}/${thread.maxMerchantAttempts}"),
            tone = VendorStatusTone.Active,
        )
    }
}

@Composable
private fun NegotiationOfferSummary(
    thread: VendorNegotiationThread,
    currentPrice: Int?,
    latest: VendorNegotiationMessage?,
    listedPrice: Int?,
    timezone: String,
) {
    val colors = MaterialTheme.colorScheme
    val agreedPrice = thread.acceptedPriceCfa
    val price = agreedPrice ?: currentPrice
    val turn = when (thread.nextActor) {
        "MERCHANT" -> Res.string.account_negotiation_turn_merchant
        "CUSTOMER" -> Res.string.account_negotiation_turn_customer
        else -> null
    }
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (price != null) {
                Text(
                    appText(if (agreedPrice == null) Res.string.negotiations_current_offer else Res.string.negotiations_agreed_price),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                )
                Text(price.formatCfa(), style = MaterialTheme.typography.headlineSmall, color = colors.primary)
            }
            if (agreedPrice == null && currentPrice != null && listedPrice != null && listedPrice > currentPrice && currentPrice > 0) {
                val difference = listedPrice.toLong() - currentPrice
                val percent = (difference * 100 + listedPrice / 2) / listedPrice
                val label = if (percent > 0) Res.string.negotiations_below_listed_percent else Res.string.negotiations_below_listed
                Text(
                    appText(label).replace("{amount}", difference.formatCfa()).replace("{percent}", percent.toString()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val offerOrigin = latest?.takeIf { agreedPrice == null }?.let {
                appText(Res.string.negotiations_offer_origin)
                    .replace("{actor}", appText(actorLabel(it.actorType)))
                    .replace("{time}", offerTimeLabel(it.createdAt, timezone))
            }
            val note = listOfNotNull(
                offerOrigin,
                turn?.let { appText(Res.string.account_negotiation_turn) + ": " + appText(it) },
            ).joinToString(" · ")
            if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            thread.acceptedAt?.let { KeyValueRow(appText(Res.string.account_negotiation_accepted_time), timeLabel(it, timezone)) }
            thread.lockExpiresAt?.let { KeyValueRow(appText(Res.string.account_negotiation_lock_expiry), timeLabel(it, timezone)) }
        }
    }
}

@Composable
private fun NegotiationTimeline(listedPrice: Int?, latest: VendorNegotiationMessage?, timezone: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        listedPrice?.let {
            NegotiationTimelineRow(
                title = appText(Res.string.account_negotiation_catalog_price) + ": " + it.formatCfa(),
                detail = appText(Res.string.negotiations_initial_listing),
                highlighted = false,
                connectsToNext = latest != null,
            )
        }
        latest?.let {
            val label = if (it.actorType == "CUSTOMER")
                Res.string.account_negotiation_customer_offer else Res.string.account_negotiation_seller_counter
            val title = appText(label) + it.amountCfa?.let { price -> ": ${price.formatCfa()}" }.orEmpty()
            NegotiationTimelineRow(
                title = title,
                detail = offerTimeLabel(it.createdAt, timezone),
                note = it.message?.takeIf(String::isNotBlank),
                highlighted = true,
                connectsToPrevious = listedPrice != null,
            )
        }
    }
}

@Composable
private fun NegotiationTimelineRow(
    title: String,
    detail: String,
    highlighted: Boolean,
    note: String? = null,
    connectsToPrevious: Boolean = false,
    connectsToNext: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val dotSize = 8.dp
    val dotTop = 6.dp
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val offset = dotSize.toPx() / 2f
            val x = if (layoutDirection == LayoutDirection.Ltr) offset else size.width - offset
            val center = dotTop.toPx() + offset
            if (connectsToPrevious || connectsToNext) {
                drawLine(
                    colors.outlineVariant,
                    Offset(x, if (connectsToPrevious) 0f else center),
                    Offset(x, if (connectsToNext) size.height else center),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.padding(top = dotTop).size(dotSize)
            .background(if (highlighted) colors.primary else colors.outline, CircleShape))
        Column(
            Modifier.weight(1f).padding(bottom = if (connectsToNext) 8.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall,
                color = if (highlighted) colors.onSurface else colors.onSurfaceVariant)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun VendorNegotiationMessage.isPriceOffer(): Boolean =
    offerType == "OFFER" || offerType == "COUNTER_OFFER"

@Composable
private fun offerTimeLabel(value: String, timezone: String): String {
    val createdAt = runCatching { Instant.parse(value) }.getOrNull()
    return if (createdAt != null && (Clock.System.now() - createdAt).inWholeHours in 0L..23L) {
        catalogAge(createdAt)
    } else timeLabel(value, timezone)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NegotiationActions(
    thread: VendorNegotiationThread,
    draft: NegotiationDraft,
    listedPrice: Int?,
    actionTabs: List<VendorNegotiationAction>,
    activeAction: VendorNegotiationAction?,
    onSelect: (VendorNegotiationAction) -> Unit,
    enabled: Boolean,
    onSubmit: (NegotiationReply) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pendingPrice = thread.pendingBuyerPrice()
    VendorCard {
        Column(Modifier.fillMaxWidth()) {
            if (activeAction != null && actionTabs.size > 1) {
                SecondaryTabRow(selectedTabIndex = actionTabs.indexOf(activeAction), containerColor = colors.surface) {
                    actionTabs.forEach { action ->
                        Tab(
                            selected = action == activeAction,
                            onClick = { onSelect(action) },
                            enabled = enabled,
                            text = { Text(appText(action.label()), textAlign = TextAlign.Center) },
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (enabled && thread.status == VendorNegotiationStatus.CUSTOMER_OFFERED && thread.merchantActionAllowed &&
                    VendorNegotiationAction.ACCEPT !in actionTabs
                ) {
                    Text(appText(Res.string.negotiations_accept_unavailable), style = MaterialTheme.typography.bodySmall,
                        color = colors.error)
                }
                when (activeAction) {
                    VendorNegotiationAction.ACCEPT -> if (pendingPrice != null) {
                        val formattedPrice = pendingPrice.formatCfa()
                        Text(
                            appText(Res.string.account_negotiation_accept_review).replace("{price}", formattedPrice),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            appText(Res.string.negotiations_accept_checkout_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        SequoActionButton(
                            onClick = { onSubmit(NegotiationReply(thread, VendorNegotiationAction.ACCEPT)) },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(appText(Res.string.account_negotiation_confirm_accept) + " · " + formattedPrice,
                                textAlign = TextAlign.Center)
                        }
                        if (VendorNegotiationAction.MESSAGE in actionTabs) {
                            HorizontalDivider(color = colors.outlineVariant)
                            TextButton(
                                onClick = { onSelect(VendorNegotiationAction.MESSAGE) },
                                enabled = enabled,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(appText(Res.string.negotiations_message_customer), Modifier.padding(start = 7.dp),
                                    textAlign = TextAlign.Center)
                            }
                        }
                    }
                    VendorNegotiationAction.REJECT -> {
                        NegotiationTextInput(draft.reason, { draft.reason = it }, Res.string.account_negotiation_optional_reason, enabled)
                        SequoOutlineButton(
                            onClick = {
                                onSubmit(NegotiationReply(thread, VendorNegotiationAction.REJECT, message = draft.reason.trim()))
                            },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(appText(Res.string.account_negotiation_confirm_reject)) }
                    }
                    VendorNegotiationAction.COUNTER_OFFER -> NegotiationCounterForm(thread, draft, listedPrice, enabled, onSubmit)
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NegotiationCounterForm(
    thread: VendorNegotiationThread,
    draft: NegotiationDraft,
    listedPrice: Int?,
    enabled: Boolean,
    onSubmit: (NegotiationReply) -> Unit,
) {
    val parsedAmount = draft.amount.catalogWholeNumber()
    val amount = parsedAmount?.takeIf { it > 0 && (listedPrice == null || it < listedPrice) }
    val belowListed = listedPrice?.let {
        appText(Res.string.negotiations_counter_ceiling).replace("{price}", it.formatCfa())
    }
    val invalid = draft.amount.isNotBlank() && amount == null
    val colors = MaterialTheme.colorScheme

    Text(
        appText(Res.string.negotiations_counter_heading),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
    Text(
        appText(Res.string.negotiations_counter_prompt).replace("{count}", thread.merchantAttemptsRemaining.toString()),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )
    VendorTextField(
        value = draft.amount,
        onValueChange = { input ->
            val typed = input.take(24)
            draft.amount = if (typed.catalogWholeNumber() != null) typed.filter { it in '0'..'9' } else typed
        },
        label = { Text(appText(Res.string.account_negotiation_counter_placeholder)) },
        suffix = { Text("CFA") },
        visualTransformation = WholeAmountTransformation,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = invalid,
        modifier = Modifier.fillMaxWidth(),
    )
    when {
        invalid -> Text(
            text = if (parsedAmount != null && parsedAmount > 0 && belowListed != null) belowListed
                else appText(Res.string.negotiations_counter_whole_amount),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )
        amount != null && listedPrice != null -> FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            VendorStatusBadge((amount.toLong() - listedPrice).formatCfa(), VendorStatusTone.Active)
            Text(
                appText(Res.string.negotiations_counter_listed_difference) + " · " + belowListed.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        belowListed != null -> Text(belowListed, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
    val label = appText(Res.string.account_negotiation_send_counter)
    SequoActionButton(
        onClick = {
            amount?.let { onSubmit(NegotiationReply(thread, VendorNegotiationAction.COUNTER_OFFER, it)) }
        },
        enabled = enabled && amount != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (amount != null) "$label · ${amount.formatCfa()}" else label, textAlign = TextAlign.Center)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NegotiationHistoryEntry(entry: VendorNegotiationMessage, timezone: String, received: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val event = when (entry.offerType) {
        "OFFER" -> Res.string.account_negotiation_customer_offer
        "COUNTER_OFFER" -> Res.string.account_negotiation_seller_counter
        "ACCEPT" -> Res.string.account_negotiation_status_accepted
        "REJECT" -> Res.string.account_negotiation_status_rejected
        else -> Res.string.account_negotiation_reply
    }
    VendorCard {
        Row(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                if (entry.amountCfa != null) Icons.Outlined.Handshake else Icons.AutoMirrored.Outlined.Chat,
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = colors.primary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(appText(actorLabel(entry.actorType)) + " · " + appText(event), style = MaterialTheme.typography.titleSmall)
                Text(timeLabel(entry.createdAt, timezone), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
                entry.amountCfa?.let {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(it.formatCfa(), style = MaterialTheme.typography.bodyLarge)
                        if (received) VendorStatusBadge(appText(Res.string.negotiations_offer_received), VendorStatusTone.Neutral)
                    }
                }
                entry.message?.takeIf(String::isNotBlank)?.let { Text(it) }
            }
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
