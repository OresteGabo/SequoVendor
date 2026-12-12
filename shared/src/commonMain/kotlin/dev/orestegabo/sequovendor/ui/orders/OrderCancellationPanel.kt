package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAction
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAttempt
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationEligibility
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationOperation
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationOutcome
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationReasonMaxLength
import dev.orestegabo.sequovendor.core.fulfillment.isValidMerchantCancellationReason
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal data class OrderCancellationPanelState(
    val eligibility: MerchantCancellationEligibility? = null,
    val operation: MerchantCancellationOperation? = null,
    val attempt: MerchantCancellationAttempt? = null,
    val busy: Boolean = false,
    val statusChanged: Boolean = false,
    val failure: ApiFailure? = null,
    val canRetry: Boolean = false,
) {
    val holdsFulfillment: Boolean get() = operation != null || attempt != null
}

internal fun MerchantSubOrder.mayHaveCancellation(): Boolean = when (status) {
    MerchantSubOrderStatus.ACCEPTED, MerchantSubOrderStatus.PREPARING,
    MerchantSubOrderStatus.PACKED_READY, MerchantSubOrderStatus.CANCELLED -> true
    else -> false
}

internal fun MerchantCancellationOperation.outcomeLabel(): StringResource = when (outcome) {
    MerchantCancellationOutcome.CANCELLED -> Res.string.order_cancel_recorded
    MerchantCancellationOutcome.REVIEW_REQUESTED -> Res.string.order_cancel_review_pending
}

@Composable
internal fun OrderCancellationPanel(
    state: OrderCancellationPanelState,
    enabled: Boolean,
    canCheck: Boolean,
    timezone: String,
    onConfirm: (MerchantCancellationAction) -> Unit,
    onCheck: () -> Unit,
    onRetry: () -> Unit,
) {
    val action = state.eligibility?.action?.takeUnless { it == MerchantCancellationAction.NONE }
    if (action == null && state.operation == null && state.attempt == null &&
        state.failure == null && !state.statusChanged && !state.busy
    ) return

    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.statusChanged) Text(appText(Res.string.order_cancel_state_changed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            state.operation?.let { operation ->
                Text(
                    appText(operation.outcomeLabel()),
                    Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(appText(if (operation.outcome == MerchantCancellationOutcome.CANCELLED)
                    Res.string.order_cancel_recorded_detail else Res.string.order_cancel_review_pending_detail))
                SelectionContainer { KeyValueRow(appText(Res.string.order_cancel_support_reference), operation.id) }
                KeyValueRow(appText(Res.string.order_cancel_recorded_at), orderTimeLabel(operation.createdAt, timezone))
                KeyValueRow(appText(Res.string.order_cancel_reason), operation.reason)
            }
            if (state.busy) VendorLoadingIndicator(appText(Res.string.order_cancel_checking))
            if (state.operation == null && !state.busy) {
                if (state.attempt != null) {
                    Text(appText(Res.string.order_cancel_unconfirmed), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    SequoOutlineButton(onClick = onCheck, enabled = canCheck, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.order_cancel_check_status))
                    }
                    if (state.canRetry) {
                        SequoOutlineButton(onClick = onRetry, enabled = canCheck, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.order_cancel_retry_same))
                        }
                    }
                } else {
                    if (state.statusChanged && state.eligibility == null) SequoOutlineButton(
                        onClick = onCheck, enabled = canCheck, modifier = Modifier.fillMaxWidth(),
                    ) { Text(appText(Res.string.order_cancel_check_status)) }
                    if (action != null) SequoOutlineButton(
                        onClick = { onConfirm(action) }, enabled = enabled && state.failure == null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(appText(action.actionLabel())) }
                }
                state.failure?.let { failure ->
                    VendorInlineError(appText(if (failure.statusCode == 400) Res.string.order_cancel_invalid_reason else failure.userMessage))
                    if (state.attempt == null && state.eligibility == null && failure.kind != ApiFailureKind.PermissionDenied &&
                        failure.kind != ApiFailureKind.SessionExpired
                    ) SequoOutlineButton(onClick = onCheck, enabled = canCheck, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.order_cancel_check_status))
                    }
                }
            }
        }
    }
}

@Composable
internal fun OrderCancellationConfirmation(
    action: MerchantCancellationAction,
    reason: String,
    enabled: Boolean,
    statusChanged: Boolean,
    onReasonChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val hideKeyboard = {
        keyboard?.hide()
        focusManager.clearFocus()
    }
    val dismiss = {
        hideKeyboard()
        onDismiss()
    }
    var wasFocused by remember(action) { mutableStateOf(false) }
    var visited by remember(action) { mutableStateOf(false) }
    val valid = isValidMerchantCancellationReason(reason)
    val invalid = (visited || reason.isNotEmpty()) && !valid
    val hint = appText(if (invalid) Res.string.order_cancel_invalid_reason else Res.string.order_cancel_reason_required)
    val reasonLabel = if (action == MerchantCancellationAction.CANCEL) Res.string.order_cancel_reason
        else Res.string.order_cancel_review_reason
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(appText(action.actionLabel()), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(appText(if (action == MerchantCancellationAction.CANCEL)
                    Res.string.order_cancel_confirm_detail else Res.string.order_cancel_review_confirm_detail))
                if (statusChanged) Text(appText(Res.string.order_cancel_state_changed),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                VendorTextField(
                    value = reason,
                    onValueChange = { onReasonChange(it.replace('\n', ' ').replace('\r', ' ').take(MerchantCancellationReasonMaxLength)) },
                    label = { Text(appText(reasonLabel)) },
                    supportingText = { Text(hint) },
                    isError = invalid,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { hideKeyboard() }),
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                        .onFocusChanged {
                            if (it.isFocused) wasFocused = true else if (wasFocused) visited = true
                        }
                        .semantics { if (invalid) error(hint) },
                )
            }
        },
        confirmButton = {
            SequoActionButton(
                onClick = {
                    hideKeyboard()
                    onSubmit()
                },
                enabled = enabled && valid,
                colors = if (action == MerchantCancellationAction.CANCEL) ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ) else ButtonDefaults.buttonColors(),
            ) { Text(appText(if (action == MerchantCancellationAction.CANCEL)
                Res.string.order_cancel_confirm else Res.string.order_cancel_review_confirm)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(appText(Res.string.order_cancel_back)) } },
    )
}

private fun MerchantCancellationAction.actionLabel(): StringResource =
    if (this == MerchantCancellationAction.CANCEL) Res.string.order_cancel_action else Res.string.order_cancel_review_action
