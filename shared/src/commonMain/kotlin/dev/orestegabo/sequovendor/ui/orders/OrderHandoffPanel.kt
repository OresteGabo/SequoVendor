package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.fulfillment.MerchantHandoffSnapshot
import dev.orestegabo.sequovendor.core.fulfillment.MerchantHandoffState
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun OrderHandoffPanel(
    order: MerchantSubOrder,
    handoff: ApiResult<MerchantHandoffSnapshot>?,
    offline: Boolean,
    canRefresh: Boolean,
    timezone: String,
    showNextStep: Boolean,
    onRefresh: () -> Unit,
) {
    val snapshot = (handoff as? ApiResult.Success)?.value?.takeUnless { offline }
    val copy = snapshot?.handoffCopy() ?: HandoffCopy(Res.string.order_handoff_unavailable, Res.string.order_handoff_unavailable_detail)
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(appText(Res.string.orders_handoff), modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            if (handoff == null && !offline) {
                VendorLoadingIndicator(appText(Res.string.order_handoff_checking))
            } else {
                Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(appText(copy.title), style = MaterialTheme.typography.titleSmall)
                    if (showNextStep) OrderNextStep(copy.detail)
                    else Text(appText(copy.detail), style = MaterialTheme.typography.bodyMedium)
                }
            }
            val count = snapshot?.packageCount ?: order.packageCount
            if (count > 0) KeyValueRow(appText(Res.string.order_packages), count.toString())
            SelectionContainer {
                KeyValueRow(appText(Res.string.order_packing_handoff_reference), snapshot?.reference ?: order.displayReference)
            }
            snapshot?.relayName?.takeIf(String::isNotBlank)?.let {
                KeyValueRow(appText(Res.string.order_handoff_relay_site), it)
            }
            snapshot?.deliveryReference?.takeIf(String::isNotBlank)?.let {
                SelectionContainer { KeyValueRow(appText(Res.string.order_handoff_delivery_ref), it) }
            }
            order.packedReadyAt?.takeIf(String::isNotBlank)?.let {
                KeyValueRow(appText(Res.string.order_packing_ready_at), orderTimeLabel(it, timezone))
            }
            snapshot?.collectedAt?.takeIf(String::isNotBlank)?.let {
                KeyValueRow(appText(Res.string.order_handoff_collected_at), orderTimeLabel(it, timezone))
            }
            SequoOutlineButton(onClick = onRefresh, enabled = canRefresh, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.order_handoff_refresh))
            }
        }
    }
}

internal data class HandoffCopy(val title: StringResource, val detail: StringResource)

internal fun MerchantHandoffSnapshot.handoffCopy(): HandoffCopy = when (handoffState) {
    MerchantHandoffState.NOT_READY -> HandoffCopy(
        Res.string.order_handoff_not_ready,
        if (reasonCode == "WAITING_FOR_OTHER_PACKAGES") Res.string.order_handoff_wait_packages_detail
        else Res.string.order_handoff_not_ready_detail,
    )
    MerchantHandoffState.WAITING_FOR_DISPATCH -> HandoffCopy(Res.string.order_handoff_wait_dispatch, Res.string.order_handoff_wait_dispatch_detail)
    MerchantHandoffState.WAITING_FOR_RIDER -> HandoffCopy(Res.string.order_handoff_wait_rider, Res.string.order_handoff_wait_rider_detail)
    MerchantHandoffState.WAITING_FOR_CONSOLIDATION -> HandoffCopy(
        Res.string.order_handoff_wait_grouped,
        if (reasonCode == "WAITING_FOR_OTHER_PACKAGES") Res.string.order_handoff_wait_packages_detail
        else Res.string.order_handoff_wait_grouped_detail,
    )
    MerchantHandoffState.READY_FOR_RIDER -> HandoffCopy(Res.string.order_handoff_ready_rider, when (mode) {
        "SEQUO_CONSOLIDATION" -> Res.string.order_handoff_ready_grouped_detail
        "RELAY_PICKUP" -> Res.string.order_handoff_ready_relay_detail
        else -> Res.string.order_handoff_ready_rider_detail
    })
    MerchantHandoffState.READY_FOR_CUSTOMER -> HandoffCopy(Res.string.order_handoff_ready_customer, Res.string.order_handoff_ready_customer_detail)
    MerchantHandoffState.COLLECTED -> HandoffCopy(
        Res.string.order_handoff_collected,
        if (mode == "CUSTOMER_PICKUP") Res.string.order_handoff_customer_collected_detail
        else Res.string.order_handoff_rider_collected_detail,
    )
    MerchantHandoffState.ON_HOLD -> HandoffCopy(
        Res.string.order_handoff_on_hold,
        if (reasonCode == "CANCELLATION_REVIEW") Res.string.order_handoff_cancel_review_detail
        else Res.string.order_handoff_ops_review_detail,
    )
    MerchantHandoffState.UNAVAILABLE -> HandoffCopy(
        Res.string.order_handoff_unavailable,
        if (reasonCode == "CUSTODY_UNVERIFIED") Res.string.order_handoff_unverified_custody
        else Res.string.order_handoff_unavailable_detail,
    )
}
