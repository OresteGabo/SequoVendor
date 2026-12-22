package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorApplicationPickup(
    scrollState: ScrollState,
    draft: VendorApplicationDraft,
    busy: Boolean,
    draftSaved: Boolean,
    failure: String?,
    onRetrySave: (() -> Unit)?,
    status: StringResource?,
    onDraftChange: (VendorApplicationDraft) -> Unit,
    onBack: () -> Unit,
    onSaveAndExit: () -> Unit,
    onNext: () -> Unit,
) {
    var showValidation by rememberSaveable { mutableStateOf(false) }
    val directionsFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val enabled = !busy

    VendorApplicationPage(scrollState) {
        ProfileStepNavigation(
            enabled,
            onBack,
            onSaveAndExit,
            step = VendorApplicationStep.PICKUP,
            stepLabel = Res.string.vendor_application_pickup_step,
            estimate = Res.string.vendor_application_pickup_estimate,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                appText(Res.string.vendor_application_pickup_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                appText(Res.string.vendor_application_pickup_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        onRetrySave?.let { VendorApplicationDraftSaveError(busy, it) }
        failure?.let { OnboardingError(it) }

        VendorApplicationCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PickupDirectionsField(
                    value = draft.landmark.orEmpty(),
                    onValueChange = { onDraftChange(draft.copy(landmark = it.take(500))) },
                    enabled = enabled,
                    focusRequester = directionsFocus,
                    showError = showValidation && draft.landmark.isNullOrBlank(),
                )
                PickupDirectionsExample()
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        appText(Res.string.vendor_application_pickup_pin_label),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    VendorApplicationLocationField(draft, enabled, onDraftChange)
                }
            }
        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SequoActionButton(
                onClick = {
                    if (draft.firstMissingInStep(VendorApplicationStep.PICKUP) == null) {
                        focusManager.clearFocus()
                        onNext()
                    } else {
                        showValidation = true
                        directionsFocus.requestFocus()
                    }
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    appText(Res.string.vendor_application_review_answers),
                    modifier = Modifier.weight(1f, fill = false),
                    textAlign = TextAlign.Center,
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp),
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onBack, enabled = enabled) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp).size(18.dp),
                    )
                    Text(appText(Res.string.vendor_application_previous_step))
                }
                TextButton(onClick = onNext, enabled = enabled) {
                    Text(appText(Res.string.vendor_application_skip_step))
                }
            }
            if (status != null) VendorLoadingIndicator(appText(status))
            else if (draftSaved) ProfileSavedDraft()
        }
    }
}

@Composable
private fun PickupDirectionsField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    focusRequester: FocusRequester,
    showError: Boolean,
) {
    val label = appText(Res.string.vendor_application_pickup_directions)
    val missing = appText(Res.string.vendor_application_required_field)
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, modifier = Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleSmall)
        Text(
            appText(Res.string.vendor_application_pickup_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics {
                contentDescription = label
                if (showError) error(missing)
            },
            enabled = enabled,
            isError = showError,
            minLines = 3,
            maxLines = 6,
            shape = MaterialTheme.shapes.medium,
            supportingText = if (showError) ({ Text(missing) }) else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                errorContainerColor = colors.surface,
                unfocusedBorderColor = colors.outlineVariant,
            ),
        )
    }
}

@Composable
private fun PickupDirectionsExample() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(19.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(appText(Res.string.vendor_application_pickup_example_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    appText(Res.string.vendor_application_pickup_example),
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                )
            }
        }
    }
}
