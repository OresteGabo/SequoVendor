package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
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
internal fun VendorApplicationArea(
    scrollState: ScrollState,
    draft: VendorApplicationDraft,
    busy: Boolean,
    returningToReview: Boolean,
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
    val cityFocus = remember { FocusRequester() }
    val neighborhoodFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val enabled = !busy

    VendorApplicationPage(scrollState) {
        ProfileStepNavigation(
            enabled,
            onBack,
            onSaveAndExit,
            step = VendorApplicationStep.AREA,
            stepLabel = Res.string.vendor_application_area_step,
            estimate = Res.string.vendor_application_area_estimate,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                appText(Res.string.vendor_application_area_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                appText(Res.string.vendor_application_area_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        onRetrySave?.let { VendorApplicationDraftSaveError(busy, it) }
        failure?.let { OnboardingError(it) }

        VendorApplicationCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                VendorApplicationCurrentLocation(
                    draft = draft,
                    enabled = enabled,
                    onDraftChange = onDraftChange,
                    modifier = Modifier.fillMaxWidth(),
                )
                ManualAreaDivider()
                AreaTextField(
                    value = draft.city,
                    onValueChange = { onDraftChange(draft.copy(city = it.take(128))) },
                    label = Res.string.vendor_application_city,
                    hint = Res.string.vendor_application_area_city_hint,
                    icon = Icons.Outlined.Apartment,
                    focusRequester = cityFocus,
                    enabled = enabled,
                    showError = showValidation && draft.city.isBlank(),
                    imeAction = ImeAction.Next,
                    onImeAction = { neighborhoodFocus.requestFocus() },
                )
                AreaTextField(
                    value = draft.neighborhood,
                    onValueChange = { onDraftChange(draft.copy(neighborhood = it.take(128))) },
                    label = Res.string.vendor_application_area_neighborhood_label,
                    hint = Res.string.vendor_application_area_neighborhood_hint,
                    icon = Icons.Outlined.Place,
                    focusRequester = neighborhoodFocus,
                    enabled = enabled,
                    showError = showValidation && draft.neighborhood.isBlank(),
                    imeAction = ImeAction.Done,
                    onImeAction = { focusManager.clearFocus() },
                    clearLabel = Res.string.vendor_application_area_clear_neighborhood,
                )
            }
        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SequoActionButton(
                onClick = {
                    val issue = draft.firstMissingInStep(VendorApplicationStep.AREA)
                    if (issue == null) {
                        focusManager.clearFocus()
                        onNext()
                    } else {
                        showValidation = true
                        when (issue) {
                            VendorApplicationIssue.City -> cityFocus.requestFocus()
                            VendorApplicationIssue.Neighborhood -> neighborhoodFocus.requestFocus()
                            else -> Unit
                        }
                    }
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    appText(
                        if (returningToReview) Res.string.vendor_application_review_answers
                        else Res.string.vendor_application_area_continue_pickup,
                    ),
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
private fun ManualAreaDivider() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.outlineVariant)
        Text(
            appText(Res.string.vendor_application_area_manual),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.outlineVariant)
    }
}

@Composable
private fun AreaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    hint: StringResource,
    icon: ImageVector,
    focusRequester: FocusRequester,
    enabled: Boolean,
    showError: Boolean,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    clearLabel: StringResource? = null,
) {
    val title = appText(label)
    val missing = appText(Res.string.vendor_application_required_field)
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, modifier = Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics {
                contentDescription = title
                if (showError) error(missing)
            },
            enabled = enabled,
            isError = showError,
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            leadingIcon = {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            },
            trailingIcon = if (clearLabel != null && value.isNotBlank()) {
                {
                    IconButton(onClick = { onValueChange("") }, enabled = enabled) {
                        Icon(Icons.Filled.Close, appText(clearLabel), modifier = Modifier.size(18.dp))
                    }
                }
            } else null,
            supportingText = if (showError) ({ Text(missing) }) else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = imeAction),
            keyboardActions = KeyboardActions(onNext = { onImeAction() }, onDone = { onImeAction() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                errorContainerColor = colors.surface,
                unfocusedBorderColor = colors.outlineVariant,
                focusedLeadingIconColor = colors.primary,
                unfocusedLeadingIconColor = colors.onSurfaceVariant,
            ),
        )
        Text(appText(hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}
