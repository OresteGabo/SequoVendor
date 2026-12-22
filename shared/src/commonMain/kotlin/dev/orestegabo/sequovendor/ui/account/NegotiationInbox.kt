package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorChip
import dev.orestegabo.sequovendor.ui.components.VendorTitleStatusRow
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*
import kotlin.time.Clock
import kotlin.time.Instant

internal enum class NegotiationInboxFilter(val label: StringResource, val emptyTitle: StringResource) {
    ActionNeeded(Res.string.negotiations_filter_action, Res.string.negotiations_empty_action),
    Waiting(Res.string.negotiations_filter_waiting, Res.string.negotiations_empty_waiting),
    Accepted(Res.string.negotiations_filter_accepted, Res.string.negotiations_empty_accepted),
    All(Res.string.negotiations_filter_all, Res.string.negotiations_empty_title);

    fun includes(thread: VendorNegotiationThread, now: Instant): Boolean = when (this) {
        ActionNeeded -> thread.status == VendorNegotiationStatus.CUSTOMER_OFFERED &&
            thread.pendingOfferId != null && thread.allowedActions.any { it != VendorNegotiationAction.MESSAGE }
        Waiting -> thread.status in setOf(VendorNegotiationStatus.MERCHANT_COUNTERED, VendorNegotiationStatus.OPEN)
        Accepted -> thread.statusAt(now) == VendorNegotiationStatus.ACCEPTED
        All -> true
    }
}

internal fun VendorNegotiationThread.statusAt(now: Instant): VendorNegotiationStatus {
    val expiry = lockExpiresAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
    return if (status == VendorNegotiationStatus.ACCEPTED && expiry != null && expiry <= now) {
        VendorNegotiationStatus.EXPIRED
    } else status
}

internal fun VendorNegotiationThread.pendingBuyerPrice(): Int? =
    messages.firstOrNull { it.id == pendingOfferId && it.actorType == "CUSTOMER" && it.offerType == "OFFER" }?.amountCfa
        ?: latestOfferCfa?.takeIf { status == VendorNegotiationStatus.CUSTOMER_OFFERED }

internal data class NegotiationActionSelection(val action: VendorNegotiationAction, val pendingOfferId: String?)

@Composable
internal fun negotiationInboxSubtitle(threads: List<VendorNegotiationThread>): String {
    val now = Clock.System.now()
    val needsAction = threads.count { NegotiationInboxFilter.ActionNeeded.includes(it, now) }
    val waiting = threads.count { NegotiationInboxFilter.Waiting.includes(it, now) }
    return if (needsAction == 0 && waiting == 0) appText(Res.string.negotiations_inbox_subtitle)
    else listOfNotNull(
        appText(Res.string.negotiations_count_action).replace("{count}", needsAction.toString()).takeIf { needsAction > 0 },
        appText(Res.string.negotiations_count_waiting).replace("{count}", waiting.toString()).takeIf { waiting > 0 },
    ).joinToString(" · ")
}

@Composable
internal fun NegotiationFilters(
    selected: NegotiationInboxFilter,
    threads: List<VendorNegotiationThread>,
    now: Instant,
    onSelect: (NegotiationInboxFilter) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        contentPadding = PaddingValues(horizontal = SequoDesign.ScreenGutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(NegotiationInboxFilter.entries, key = { it.name }) { filter ->
            val count = threads.count { filter.includes(it, now) }
            VendorChip(
                label = appText(Res.string.negotiations_filter_count)
                    .replace("{label}", appText(filter.label)).replace("{count}", count.toString()),
                selected = filter == selected,
                onClick = { onSelect(filter) },
            )
        }
    }
}

@Composable
internal fun NegotiationInboxEmpty(
    filter: NegotiationInboxFilter,
    hasThreads: Boolean,
    onRules: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Surface(Modifier.size(88.dp), shape = CircleShape, color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Handshake, contentDescription = null, modifier = Modifier.size(42.dp))
                }
            }
            Text(
                appText(if (hasThreads) filter.emptyTitle else Res.string.negotiations_empty_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                appText(if (hasThreads) Res.string.negotiations_empty_filter_help else Res.string.negotiations_empty_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            SequoOutlineButton(onClick = onRules, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.negotiations_rules_open), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun NegotiationPrivatePriceCard() {
    val colors = MaterialTheme.colorScheme
    VendorCard {
        Row(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(Modifier.size(36.dp), shape = MaterialTheme.shapes.small, color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(19.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(appText(Res.string.negotiations_minimum_title), style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Text(appText(Res.string.negotiations_minimum_detail), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NegotiationInboxItem(
    thread: VendorNegotiationThread,
    timezone: String,
    now: Instant,
    quickActionsCurrent: Boolean,
    onOpen: (String, NegotiationActionSelection?) -> Unit,
) {
    val status = thread.statusAt(now)
    val needsAction = NegotiationInboxFilter.ActionNeeded.includes(thread, now)
    val pendingAmount = thread.pendingBuyerPrice()
    val quickActions = if (quickActionsCurrent && needsAction) listOf(
        VendorNegotiationAction.ACCEPT, VendorNegotiationAction.COUNTER_OFFER, VendorNegotiationAction.REJECT,
    ).filter { it in thread.allowedActions && (it != VendorNegotiationAction.ACCEPT || pendingAmount != null) }.take(2)
    else emptyList()
    val priceLabel = when (status) {
        VendorNegotiationStatus.ACCEPTED, VendorNegotiationStatus.EXPIRED -> Res.string.negotiations_agreed_price
        VendorNegotiationStatus.CUSTOMER_OFFERED -> Res.string.account_negotiation_customer_offer
        VendorNegotiationStatus.MERCHANT_COUNTERED -> Res.string.account_negotiation_seller_counter
        else -> Res.string.account_negotiation_latest
    }
    val price = when (status) {
        VendorNegotiationStatus.ACCEPTED, VendorNegotiationStatus.EXPIRED -> thread.acceptedPriceCfa
        VendorNegotiationStatus.CUSTOMER_OFFERED -> pendingAmount
        VendorNegotiationStatus.MERCHANT_COUNTERED -> thread.sellerCounterCfa ?: thread.latestOfferCfa
        else -> thread.latestOfferCfa
    }
    val extra = when {
        quickActionsCurrent && needsAction && VendorNegotiationAction.ACCEPT !in thread.allowedActions ->
            appText(Res.string.negotiations_accept_unavailable)
        status == VendorNegotiationStatus.CUSTOMER_OFFERED && thread.allowedActions.isEmpty() ->
            appText(Res.string.account_negotiation_replies_unavailable)
        status == VendorNegotiationStatus.MERCHANT_COUNTERED -> appText(Res.string.negotiations_waiting_customer)
        status == VendorNegotiationStatus.ACCEPTED -> thread.lockExpiresAt?.let {
            appText(Res.string.negotiations_valid_until).replace("{time}", timeLabel(it, timezone))
        }
        else -> null
    }
    val blockedAccept = quickActionsCurrent && needsAction && VendorNegotiationAction.ACCEPT !in thread.allowedActions
    val colors = MaterialTheme.colorScheme
    val detailsLabel = appText(Res.string.account_negotiation_open_thread)
    VendorCard {
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth()
                    .clickable(onClickLabel = detailsLabel, role = Role.Button, onClick = { onOpen(thread.id, null) })
                    .padding(SequoDesign.CardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VendorTitleStatusRow(
                    thread.displayProductName(),
                    appText(if (needsAction) Res.string.negotiations_offer_received else status.label()),
                    status.tone(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    thread.catalogPriceCfa?.let {
                        NegotiationPrice(Res.string.account_negotiation_catalog_price, it, emphasized = false)
                    }
                    price?.let { NegotiationPrice(priceLabel, it, emphasized = true) }
                }
                if (extra != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                        val tone = if (blockedAccept) colors.error else colors.onSurfaceVariant
                        Icon(if (blockedAccept) Icons.Outlined.WarningAmber else Icons.Outlined.Schedule,
                            contentDescription = null, modifier = Modifier.size(16.dp), tint = tone)
                        Text(extra, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = tone)
                    }
                }
            }
            if (quickActions.isNotEmpty()) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(
                    start = SequoDesign.CardPadding, end = SequoDesign.CardPadding, bottom = SequoDesign.CardPadding,
                )) {
                    val inline = maxWidth.value / LocalDensity.current.fontScale >= 295f
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        maxItemsInEachRow = if (inline) 2 else 1,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        quickActions.forEach { action ->
                            val onClick = { onOpen(thread.id, NegotiationActionSelection(action, thread.pendingOfferId)) }
                            val style = if (inline) Modifier.weight(1f) else Modifier.fillMaxWidth()
                            if (action == VendorNegotiationAction.ACCEPT && pendingAmount != null) {
                                SequoActionButton(onClick, modifier = style) {
                                    Text(appText(Res.string.negotiations_accept_price).replace("{price}", pendingAmount.formatCfa()),
                                        textAlign = TextAlign.Center)
                                }
                            } else {
                                SequoOutlineButton(onClick, modifier = style) { Text(appText(action.label())) }
                            }
                        }
                    }
                }
            } else {
                TextButton(onClick = { onOpen(thread.id, null) }, modifier = Modifier.padding(
                    start = SequoDesign.CardPadding - 8.dp, bottom = 4.dp,
                )) { Text(detailsLabel) }
            }
        }
    }
}

@Composable
private fun NegotiationPrice(label: StringResource, amount: Int, emphasized: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(appText(label), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Text(amount.formatCfa(), style = MaterialTheme.typography.titleSmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
            color = if (emphasized) colors.primary else colors.onSurface)
    }
}

@Composable
internal fun VendorNegotiationThread.displayProductName(): String =
    productName.takeIf { it.isNotBlank() && it != productId } ?: appText(Res.string.negotiations_product_unavailable)
