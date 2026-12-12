package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderAction
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseNotice
import dev.orestegabo.sequovendor.core.orders.IncomingOrderPresentation
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.spokenCfa
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

/** An incoming merchant order, using the existing server-owned accept/reject actions. */
@Composable
internal fun IncomingOrderDialog(
    presentation: IncomingOrderPresentation,
    onAccept: () -> Unit,
    onRefuse: (String) -> Unit,
    onSilence: () -> Unit,
    onOpenOrder: () -> Unit,
    responseDrafts: OrderResponseDrafts,
    soundEnabled: Boolean = true,
    responseNotice: VendorOrderResponseNotice? = null,
    responseActionInProgress: Boolean = false,
    onCheckResponse: (MerchantSubOrder) -> Unit = {},
    onRetryResponse: (MerchantSubOrder) -> Unit = {},
) = key(presentation.order.id) {
    val order = presentation.order
    val canRespond = presentation.remainingResponseMillis > 0 &&
        order.currentVendorAction() == VendorOrderAction.Accept &&
        !responseActionInProgress && !responseNotice.locksPendingResponse()
    Dialog(onDismissRequest = onSilence, properties = DialogProperties(
        usePlatformDefaultWidth = false, dismissOnClickOutside = false,
    )) {
        Box(Modifier.fillMaxSize().safeContentPadding().imePadding(), contentAlignment = Alignment.Center) {
            Surface(Modifier.padding(SequoDesign.ScreenGutter).widthIn(max = 520.dp).fillMaxWidth(),
                shape = SequoDesign.CardShape, color = MaterialTheme.colorScheme.surface) {
                LazyColumn(
                    contentPadding = PaddingValues(SequoDesign.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "incoming-summary") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(appText(Res.string.incoming_order_title), style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() }, textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold)
                            Text(order.displayReference, style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                            IncomingOrderTimer(Res.string.incoming_order_response_countdown,
                                presentation.remainingResponseMillis, important = true)
                        }
                    }
                    item(key = "incoming-open") {
                        SequoActionButton(onClick = onOpenOrder, modifier = Modifier.fillMaxWidth()) {
                            OrderActionLabel(appText(Res.string.incoming_order_open), order.displayReference)
                        }
                    }
                    item(key = "incoming-silence") {
                        TextButton(onClick = onSilence, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(if (soundEnabled) Res.string.incoming_order_silence else Res.string.incoming_order_close_alert))
                        }
                    }
                    item(key = "incoming-response") {
                        OrderResponseFeedbackContent(
                            notice = responseNotice,
                            enabled = !responseActionInProgress,
                            pendingResponse = responseActionInProgress,
                            onCheckStatus = { onCheckResponse(order) },
                            onRetryResponse = { onRetryResponse(order) },
                        )
                        SequoOutlineButton(onClick = onAccept, enabled = canRespond, modifier = Modifier.fillMaxWidth()) {
                            OrderActionLabel(appText(Res.string.incoming_order_accept), order.displayReference)
                        }
                    }
                    item(key = "incoming-refusal") {
                        RejectReasonBlock(
                            orderId = order.id,
                            orderReference = order.displayReference,
                            drafts = responseDrafts,
                            enabled = canRespond,
                            openLabel = Res.string.incoming_order_refuse,
                            onSubmit = onRefuse,
                        )
                    }
                    item(key = "incoming-alert-status") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            IncomingOrderTimer(Res.string.incoming_order_alert_countdown, presentation.remainingRingMillis)
                            if (!soundEnabled) {
                                Text(appText(Res.string.incoming_order_sound_off), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(appText(Res.string.incoming_order_stays_in_queue), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item(key = "incoming-subtotal") {
                        KeyValueRow(appText(Res.string.order_item_subtotal), order.itemSubtotalCfa.formatCfa(),
                            spokenValue = spokenCfa(order.itemSubtotalCfa.toLong()))
                    }
                    if (order.lines.isEmpty()) item(key = "incoming-empty") {
                        Text(appText(Res.string.incoming_order_no_lines))
                    }
                    itemsIndexed(order.lines, key = { index, line -> "incoming-line-${line.id}-$index" }) { _, line ->
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OrderLineTitle(line)
                            OrderLineSelections(line)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomingOrderTimer(label: StringResource, milliseconds: Long, important: Boolean = false) {
    val countdown = incomingOrderCountdown(label, milliseconds, LocalAppLanguage.current)
    Text(
        text = countdown.visible,
        modifier = Modifier.clearAndSetSemantics { contentDescription = countdown.spoken },
        style = if (important) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
        fontWeight = if (important) FontWeight.SemiBold else null,
        textAlign = if (important) TextAlign.Center else null,
        color = if (important) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal data class IncomingOrderCountdown(val visible: String, val spoken: String)

internal fun incomingOrderCountdown(
    label: StringResource,
    milliseconds: Long,
    language: AppLanguage,
): IncomingOrderCountdown {
    val totalSeconds = if (milliseconds > 0) 1L + (milliseconds - 1) / 1000 else 0L
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val spoken = buildList {
        if (minutes > 0) {
            val resource = if (minutes == 1L) Res.string.incoming_order_minute else Res.string.incoming_order_minutes
            add(appText(resource, language).replace("{count}", minutes.toString()))
        }
        if (seconds > 0 || totalSeconds == 0L) {
            val resource = if (seconds == 1L) Res.string.incoming_order_second else Res.string.incoming_order_seconds
            add(appText(resource, language).replace("{count}", seconds.toString()))
        }
    }.joinToString(" ")
    val template = appText(label, language)
    return IncomingOrderCountdown(
        visible = template.replace("{time}", "$minutes:${seconds.toString().padStart(2, '0')}"),
        spoken = template.replace("{time}", spoken),
    )
}
