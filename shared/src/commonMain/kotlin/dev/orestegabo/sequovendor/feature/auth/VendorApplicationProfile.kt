package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationNameMaxLength
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorApplicationProfile(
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
    val firstNameFocus = remember { FocusRequester() }
    val lastNameFocus = remember { FocusRequester() }
    val roleFocus = remember { FocusRequester() }
    val enabled = !busy

    VendorApplicationPage(scrollState) {
        ProfileStepNavigation(enabled, onBack, onSaveAndExit)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                appText(Res.string.vendor_application_profile_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            ProfileDescription(Res.string.vendor_application_profile_detail)
        }
        onRetrySave?.let { VendorApplicationDraftSaveError(busy, it) }
        failure?.let { OnboardingError(it) }

        ProfileLegalName(
            draft = draft,
            onDraftChange = onDraftChange,
            firstNameFocus = firstNameFocus,
            lastNameFocus = lastNameFocus,
            showValidation = showValidation,
            enabled = enabled,
        )
        ProfileRolePicker(
            selectedRole = draft.shopRole,
            onSelect = { onDraftChange(draft.copy(shopRole = it)) },
            focusRequester = roleFocus,
            showError = showValidation && profileRoles.none { it.code == draft.shopRole },
            enabled = enabled,
        )
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Button(
                onClick = {
                    when (draft.firstMissingInStep(VendorApplicationStep.ACCOUNT)) {
                        VendorApplicationIssue.FirstName -> {
                            showValidation = true
                            firstNameFocus.requestFocus()
                        }
                        VendorApplicationIssue.LastName, VendorApplicationIssue.NameLength -> {
                            showValidation = true
                            lastNameFocus.requestFocus()
                        }
                        VendorApplicationIssue.Role -> {
                            showValidation = true
                            roleFocus.requestFocus()
                        }
                        else -> onNext()
                    }
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight),
                shape = SequoDesign.ControlShape,
            ) {
                Text(
                    appText(if (returningToReview) Res.string.vendor_application_review_answers
                        else Res.string.vendor_application_profile_continue_shop),
                    modifier = Modifier.weight(1f, fill = false),
                    textAlign = TextAlign.Center,
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp),
                )
            }
            TextButton(onClick = onNext, enabled = enabled) {
                Text(appText(Res.string.vendor_application_profile_skip), textAlign = TextAlign.Center)
            }
            if (status != null) VendorLoadingIndicator(appText(status))
            else if (draftSaved) ProfileSavedDraft()
        }
    }
}

@Composable
internal fun ProfileStepNavigation(
    enabled: Boolean,
    onBack: () -> Unit,
    onSaveAndExit: () -> Unit,
    step: VendorApplicationStep = VendorApplicationStep.ACCOUNT,
    stepLabel: StringResource = Res.string.vendor_application_profile_step,
    estimate: StringResource = Res.string.vendor_application_profile_estimate,
    steps: List<VendorApplicationStep> = VendorApplicationStep.entries,
    backEnabled: Boolean = enabled,
) {
    val colors = MaterialTheme.colorScheme
    val stepCount = steps.size
    val stepIndex = steps.indexOf(step)
    val position = appText(Res.string.vendor_application_step_position)
        .replace("{current}", (stepIndex + 1).toString())
        .replace("{total}", stepCount.toString())

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack, enabled = backEnabled, modifier = Modifier.size(44.dp)) {
                Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    contentColor = if (backEnabled) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.38f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(Res.string.cd_back), modifier = Modifier.size(18.dp))
                    }
                }
            }
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$position · ${appText(stepLabel)}", style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.background(colors.primaryContainer, CircleShape).padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Timer, null, Modifier.size(14.dp), tint = colors.onPrimaryContainer)
                    Text(
                        appText(estimate),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onPrimaryContainer,
                    )
                }
            }
            TextButton(
                onClick = onSaveAndExit,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(appText(Res.string.vendor_application_profile_save_exit), textAlign = TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(stepCount) { index ->
                Box(
                    Modifier.weight(1f).height(8.dp)
                        .background(if (index <= stepIndex) colors.primary else colors.outlineVariant, CircleShape),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (index == stepIndex && index < stepCount - 1) {
                        Box(Modifier.padding(end = 4.dp).size(4.dp).background(colors.inversePrimary, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileLegalName(
    draft: VendorApplicationDraft,
    onDraftChange: (VendorApplicationDraft) -> Unit,
    firstNameFocus: FocusRequester,
    lastNameFocus: FocusRequester,
    showValidation: Boolean,
    enabled: Boolean,
) {
    val focusManager = LocalFocusManager.current
    val firstName = draft.firstName.orEmpty()
    val lastName = draft.lastName.orEmpty()
    val required = Res.string.vendor_application_required_field
    val lastNameError = when {
        !showValidation -> null
        lastName.isBlank() -> required
        (draft.structuredDisplayName?.length ?: 0) > VendorApplicationNameMaxLength ->
            Res.string.vendor_application_profile_name_too_long
        else -> null
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(appText(Res.string.vendor_application_profile_legal_name), style = MaterialTheme.typography.titleSmall)
            ProfileDescription(Res.string.vendor_application_profile_name_hint, small = true)
            if (draft.structuredDisplayName == null && draft.displayName.isNotBlank()) {
                Text(
                    appText(Res.string.vendor_application_profile_name_on_file).replace("{name}", draft.displayName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ProfileNameField(
            value = firstName,
            onValueChange = { onDraftChange(draft.copy(firstName = it)) },
            label = Res.string.vendor_application_profile_first_name,
            fieldError = required.takeIf { showValidation && firstName.isBlank() },
            focusRequester = firstNameFocus,
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(onNext = { lastNameFocus.requestFocus() }),
            enabled = enabled,
        )
        ProfileNameField(
            value = lastName,
            onValueChange = { onDraftChange(draft.copy(lastName = it)) },
            label = Res.string.vendor_application_profile_last_name,
            fieldError = lastNameError,
            focusRequester = lastNameFocus,
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            enabled = enabled,
        )
    }
}

@Composable
private fun ProfileNameField(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    fieldError: StringResource?,
    focusRequester: FocusRequester,
    imeAction: ImeAction,
    keyboardActions: KeyboardActions,
    enabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val errorMessage = fieldError?.let { appText(it) }
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.take(VendorApplicationNameMaxLength)) },
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics {
            if (errorMessage != null) error(errorMessage)
        },
        label = { Text(appText(label)) },
        enabled = enabled,
        isError = errorMessage != null,
        singleLine = true,
        textStyle = MaterialTheme.typography.titleSmall,
        shape = SequoDesign.ControlShape,
        leadingIcon = {
            Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(20.dp))
        },
        trailingIcon = if (value.isNotBlank() && errorMessage == null) ({
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
        }) else null,
        supportingText = if (errorMessage != null) ({ Text(errorMessage) }) else null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = imeAction),
        keyboardActions = keyboardActions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
            errorContainerColor = colors.surface,
            unfocusedBorderColor = colors.outlineVariant,
            focusedLeadingIconColor = colors.primary,
            unfocusedLeadingIconColor = colors.primary,
            focusedTrailingIconColor = colors.primary,
            unfocusedTrailingIconColor = colors.primary,
        ),
    )
}

private data class ApplicationProfileRole(
    val code: String,
    val title: StringResource,
    val description: StringResource,
    val icon: ImageVector,
)

private val profileRoles = listOf(
    ApplicationProfileRole(
        "OWNER", Res.string.vendor_application_profile_owner_label,
        Res.string.vendor_application_profile_owner_detail, Icons.Outlined.WorkspacePremium,
    ),
    ApplicationProfileRole(
        "MANAGER", Res.string.vendor_application_role_manager,
        Res.string.vendor_application_profile_manager_detail, Icons.Outlined.BusinessCenter,
    ),
    ApplicationProfileRole(
        "REPRESENTATIVE", Res.string.vendor_application_role_representative,
        Res.string.vendor_application_profile_representative_detail, Icons.Outlined.Balance,
    ),
)

@Composable
private fun ProfileRolePicker(
    selectedRole: String?,
    onSelect: (String) -> Unit,
    focusRequester: FocusRequester,
    showError: Boolean,
    enabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val missing = appText(Res.string.vendor_application_choose_option)
    Column(
        modifier = Modifier.selectableGroup().semantics { if (showError) error(missing) },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(appText(Res.string.vendor_application_profile_role_question), style = MaterialTheme.typography.titleSmall)
        profileRoles.forEachIndexed { index, option ->
            val selected = selectedRole == option.code
            Surface(
                selected = selected,
                onClick = { onSelect(option.code) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
                    .then(if (index == 0) Modifier.focusRequester(focusRequester) else Modifier)
                    .semantics { role = Role.RadioButton },
                shape = SequoDesign.ControlShape,
                color = if (selected) lerp(colors.surface, colors.primaryContainer, 0.42f) else colors.surface,
                border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
                shadowElevation = if (selected) 0.dp else 1.dp,
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(32.dp)
                            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            option.icon, contentDescription = null, modifier = Modifier.size(18.dp),
                            tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(appText(option.title), style = MaterialTheme.typography.titleSmall)
                        ProfileDescription(option.description, small = true)
                    }
                    Icon(
                        if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (selected) colors.primary else colors.outline,
                    )
                }
            }
        }
        if (showError) {
            Text(
                missing, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.error, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun ProfileSavedDraft() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = color)
            ProfileDescription(Res.string.vendor_application_draft_saved, small = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Lock, null, Modifier.size(14.dp), tint = color)
            ProfileDescription(Res.string.vendor_application_profile_encrypted, small = true)
        }
    }
}

@Composable
private fun ProfileDescription(resource: StringResource, small: Boolean = false) {
    Text(
        appText(resource),
        style = if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
