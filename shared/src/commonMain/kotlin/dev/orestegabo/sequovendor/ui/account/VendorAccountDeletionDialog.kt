package dev.orestegabo.sequovendor.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal sealed interface VendorAccountDeletionState {
    data object Confirming : VendorAccountDeletionState
    data object Submitting : VendorAccountDeletionState
    data class Failed(val message: StringResource) : VendorAccountDeletionState
    data class Received(val reference: String, val accessRevocationDeferred: Boolean) : VendorAccountDeletionState
}

@Composable
internal fun VendorAccountDeletionAction(
    onRequestAccountDeletion: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (onRequestAccountDeletion == null) return
    TextButton(
        onClick = onRequestAccountDeletion,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
        Text(appText(Res.string.vendor_account_deletion_action), textAlign = TextAlign.Center)
    }
}

@Composable
internal fun VendorAccountDeletionDialog(
    state: VendorAccountDeletionState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val submitting = state == VendorAccountDeletionState.Submitting
    val received = state is VendorAccountDeletionState.Received
    val title = if (received) Res.string.vendor_account_deletion_received_title else Res.string.vendor_account_deletion_confirm_title
    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !submitting, dismissOnClickOutside = !submitting),
        title = { Text(appText(title), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (state) {
                    is VendorAccountDeletionState.Received -> {
                        Text(appText(Res.string.vendor_account_deletion_received_detail),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(appText(Res.string.vendor_account_deletion_reference), style = MaterialTheme.typography.labelLarge)
                            SelectionContainer {
                                Text(state.reference, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (state.accessRevocationDeferred) {
                            Text(appText(Res.string.vendor_account_deletion_deferred), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    VendorAccountDeletionState.Confirming, VendorAccountDeletionState.Submitting, is VendorAccountDeletionState.Failed -> {
                        Text(appText(Res.string.vendor_account_deletion_account_scope))
                        Text(appText(Res.string.vendor_account_deletion_shop_continuity))
                        Text(appText(Res.string.vendor_account_deletion_retention), style = MaterialTheme.typography.bodySmall)
                        when (state) {
                            VendorAccountDeletionState.Submitting -> VendorLoadingIndicator(appText(Res.string.vendor_account_deletion_submitting))
                            is VendorAccountDeletionState.Failed -> VendorInlineError(appText(state.message),
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            else -> Unit
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (!received) {
                TextButton(onClick = onDismiss, enabled = !submitting) {
                    Text(appText(Res.string.vendor_account_deletion_cancel))
                }
            }
        },
        confirmButton = {
            if (received) {
                SequoActionButton(onClick = onDismiss) { Text(appText(Res.string.vendor_account_deletion_done)) }
            } else {
                SequoActionButton(
                    onClick = onConfirm,
                    enabled = !submitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(appText(if (state is VendorAccountDeletionState.Failed) Res.string.vendor_account_deletion_retry
                        else Res.string.vendor_account_deletion_send))
                }
            }
        },
    )
}
