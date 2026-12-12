package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingAttempt
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingFeedback
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingNotice
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorConfirmedMessage
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import sequovendor.shared.generated.resources.*

internal data class OrderPackingState(
    val countText: String = "",
    val running: Boolean = false,
    val attempt: VendorPackingAttempt? = null,
    val notice: VendorPackingNotice? = null,
    val submissionFailure: ApiFailure? = null,
) {
    val holdsFulfillment: Boolean get() = running || attempt != null
}

@Composable
internal fun OrderPackingFeedbackContent(
    state: OrderPackingState,
    enabled: Boolean,
    onCheck: () -> Unit,
    onRetry: () -> Unit,
) {
    if (state.running) {
        VendorLoadingIndicator(appText(Res.string.order_packing_checking))
        return
    }
    val notice = state.notice ?: return
    val message = when (notice.feedback) {
        VendorPackingFeedback.PreparationStarted -> Res.string.order_packing_preparation_recorded
        VendorPackingFeedback.Ready -> Res.string.order_packing_ready_recorded
        VendorPackingFeedback.InvalidPackageCount -> Res.string.order_package_count_invalid
        VendorPackingFeedback.Changed -> Res.string.order_packing_changed
        VendorPackingFeedback.Unconfirmed -> if (notice.canRetry) Res.string.order_packing_can_retry
            else Res.string.order_packing_unconfirmed
        VendorPackingFeedback.Failed -> notice.error?.userMessage ?: Res.string.orders_action_failed
    }
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (notice.feedback) {
            VendorPackingFeedback.InvalidPackageCount, VendorPackingFeedback.Failed -> VendorInlineError(appText(message))
            VendorPackingFeedback.PreparationStarted, VendorPackingFeedback.Ready -> VendorConfirmedMessage(appText(message))
            else -> Text(appText(message), style = MaterialTheme.typography.bodyMedium)
        }
        state.attempt?.packageCount?.let { KeyValueRow(appText(Res.string.order_packing_pending_count), it.toString()) }
        if (notice.canCheckStatus) SequoOutlineButton(onClick = onCheck, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(appText(Res.string.order_packing_check_status))
        }
        if (notice.canRetry) SequoOutlineButton(onClick = onRetry, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text(appText(Res.string.order_packing_retry))
        }
    }
}
