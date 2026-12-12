package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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
import dev.orestegabo.sequovendor.core.auth.CurrentUser
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationState
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStatus
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import dev.orestegabo.sequovendor.ui.navigation.VendorBackHandler
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorOnboardingContent(
    user: CurrentUser,
    application: VendorApplicationStatus?,
    isChecking: Boolean,
    isSubmitting: Boolean,
    failure: String?,
    onRefresh: () -> Unit,
    onSubmit: (VendorApplicationDraft) -> Unit,
    onAccountChange: () -> Unit,
) {
    var existingShop by remember(user.id) { mutableStateOf(false) }
    var draft by remember(user.id) {
        mutableStateOf(VendorApplicationDraft(
            displayName = user.backendDisplayName?.takeIf(String::isNotBlank) ?: user.name.orEmpty(),
            businessName = "",
            city = "",
            neighborhood = "",
            acknowledged = false,
        ))
    }
    val busy = isChecking || isSubmitting
    val provisioned = application?.state == VendorApplicationState.ALREADY_PROVISIONED
    val showExistingShop = existingShop || provisioned
    val hasApplicationForm = !showExistingShop &&
        application?.let { it.state == VendorApplicationState.NEW && it.contactAvailable } == true
    VendorBackHandler(enabled = existingShop && !provisioned && !busy, onBack = { existingShop = false })

    Box(
        Modifier.fillMaxSize().safeContentPadding().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(SequoDesign.ScreenGutter),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    appText(if (showExistingShop) Res.string.vendor_application_existing_title else Res.string.auth_no_shop_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                when {
                    showExistingShop -> OnboardingDescription(
                        if (provisioned) Res.string.vendor_application_provisioned else Res.string.vendor_application_existing_detail,
                    )
                    application?.state == VendorApplicationState.NEW -> {
                        OnboardingDescription(Res.string.vendor_application_intro)
                        TextButton(onClick = { existingShop = true }, enabled = !busy) {
                            Text(appText(Res.string.vendor_application_existing_action))
                        }
                    }
                }
            }

            VendorCard {
                Column(
                    Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!hasApplicationForm) failure?.let { OnboardingError(it) }
                    when {
                        showExistingShop -> {
                            SequoActionButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(appText(Res.string.auth_refresh_shop_access))
                            }
                            if (!provisioned) {
                                TextButton(onClick = { existingShop = false }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(appText(Res.string.vendor_application_back))
                                }
                            }
                        }
                        application == null -> {
                            if (!isChecking) {
                                SequoOutlineButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(appText(Res.string.vendor_application_refresh))
                                }
                            }
                        }
                        application.state == VendorApplicationState.NEW -> {
                            if (application.contactAvailable) {
                                VendorApplicationForm(draft, busy, failure, onDraftChange = { draft = it }, onSubmit = onSubmit)
                            } else {
                                OnboardingDescription(Res.string.onboarding_contact_required)
                            }
                        }
                        else -> {
                            VendorApplicationReview(application)
                            SequoActionButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                Text(appText(Res.string.vendor_application_refresh))
                            }
                        }
                    }
                    if (busy) {
                        VendorLoadingIndicator(
                            appText(if (isSubmitting) Res.string.vendor_application_submitting else Res.string.vendor_application_checking),
                        )
                    }
                }
            }

            TextButton(onClick = onAccountChange, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.auth_use_another_account))
            }
        }
    }
}

@Composable
private fun VendorApplicationReview(application: VendorApplicationStatus) {
    val (label, detail, tone) = when (application.state) {
        VendorApplicationState.PENDING -> Triple(Res.string.vendor_application_pending, Res.string.vendor_application_pending_detail, VendorStatusTone.Attention)
        VendorApplicationState.APPROVED -> Triple(Res.string.vendor_application_approved, Res.string.vendor_application_approved_detail, VendorStatusTone.Active)
        VendorApplicationState.REJECTED -> Triple(Res.string.vendor_application_rejected, Res.string.vendor_application_rejected_detail, VendorStatusTone.Critical)
        VendorApplicationState.NEW, VendorApplicationState.ALREADY_PROVISIONED -> return
    }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VendorStatusBadge(appText(label), tone)
        OnboardingDescription(detail)
        application.applicationId?.let { KeyValueRow(appText(Res.string.vendor_application_reference), it) }
    }
}

internal enum class VendorApplicationIssue { Name, Shop, City, Neighborhood, Confirmation }

internal fun VendorApplicationDraft.firstMissingRequiredField(): VendorApplicationIssue? = when {
    displayName.isBlank() -> VendorApplicationIssue.Name
    businessName.isBlank() -> VendorApplicationIssue.Shop
    city.isBlank() -> VendorApplicationIssue.City
    neighborhood.isBlank() -> VendorApplicationIssue.Neighborhood
    !acknowledged -> VendorApplicationIssue.Confirmation
    else -> null
}

@Composable
private fun VendorApplicationForm(
    draft: VendorApplicationDraft,
    busy: Boolean,
    failure: String?,
    onDraftChange: (VendorApplicationDraft) -> Unit,
    onSubmit: (VendorApplicationDraft) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val focusManager = LocalFocusManager.current
    val focusTargets = remember { VendorApplicationIssue.entries.associateWith { FocusRequester() } }
    var privacyUnavailable by remember { mutableStateOf(false) }
    var showValidation by remember { mutableStateOf(false) }
    val privacyUrl = appText(Res.string.vendor_application_privacy_url)
    val enabled = !busy

    Text(
        appText(Res.string.vendor_application_form_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    OnboardingDescription(Res.string.vendor_application_required_fields)
    ApplicationRequiredField(
        draft.displayName, { onDraftChange(draft.copy(displayName = it.take(160))) },
        Res.string.auth_full_name, focusTargets.getValue(VendorApplicationIssue.Name), enabled, showValidation,
    )
    ApplicationRequiredField(
        draft.businessName, { onDraftChange(draft.copy(businessName = it.take(160))) },
        Res.string.vendor_application_business, focusTargets.getValue(VendorApplicationIssue.Shop), enabled, showValidation,
    )
    ApplicationRequiredField(
        draft.city, { onDraftChange(draft.copy(city = it.take(128))) },
        Res.string.vendor_application_city, focusTargets.getValue(VendorApplicationIssue.City), enabled, showValidation,
    )
    ApplicationRequiredField(
        draft.neighborhood, { onDraftChange(draft.copy(neighborhood = it.take(128))) },
        Res.string.vendor_application_neighborhood, focusTargets.getValue(VendorApplicationIssue.Neighborhood), enabled, showValidation,
    )
    VendorTextField(
        value = draft.landmark.orEmpty(), onValueChange = { onDraftChange(draft.copy(landmark = it.take(500))) },
        modifier = Modifier.fillMaxWidth(), enabled = enabled,
        label = { Text(appText(Res.string.vendor_application_landmark)) }, minLines = 2,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    OnboardingDescription(Res.string.vendor_application_account_contact)
    val confirmationError = appText(Res.string.vendor_application_confirmation_required)
    Row(
        Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight)
            .focusRequester(focusTargets.getValue(VendorApplicationIssue.Confirmation))
            .toggleable(
                value = draft.acknowledged,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onDraftChange(draft.copy(acknowledged = it)) },
            )
            .semantics { if (showValidation && !draft.acknowledged) error(confirmationError) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = draft.acknowledged, onCheckedChange = null, enabled = enabled)
        Text(appText(Res.string.vendor_application_acknowledge), style = MaterialTheme.typography.bodyMedium)
    }
    if (showValidation && !draft.acknowledged) {
        Text(
            confirmationError,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    TextButton(
        onClick = { privacyUnavailable = runCatching { uriHandler.openUri(privacyUrl) }.isFailure },
        modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
    ) { Text(appText(Res.string.vendor_application_privacy)) }
    if (privacyUnavailable) OnboardingError(appText(Res.string.vendor_application_privacy_unavailable))
    failure?.let { OnboardingError(it) }
    SequoActionButton(
        onClick = {
            val issue = draft.firstMissingRequiredField()
            if (issue == null) {
                focusManager.clearFocus()
                onSubmit(draft.copy(landmark = draft.landmark?.takeIf(String::isNotBlank)))
            } else {
                showValidation = true
                focusTargets.getValue(issue).requestFocus()
            }
        },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(appText(Res.string.vendor_application_submit)) }
}

@Composable
private fun ApplicationRequiredField(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    focusRequester: FocusRequester,
    enabled: Boolean,
    showValidation: Boolean,
) {
    val invalid = showValidation && value.isBlank()
    val fieldError = appText(Res.string.vendor_application_required_field)
    VendorTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics { if (invalid) error(fieldError) },
        enabled = enabled,
        label = { Text(appText(label)) },
        supportingText = if (invalid) ({ Text(fieldError) }) else null,
        isError = invalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnboardingError(message: String) {
    val location = remember { BringIntoViewRequester() }
    VendorInlineError(message, Modifier.bringIntoViewRequester(location).semantics { liveRegion = LiveRegionMode.Polite })
    LaunchedEffect(message) { location.bringIntoView() }
}

@Composable
private fun OnboardingDescription(resource: StringResource) {
    Text(appText(resource), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}
