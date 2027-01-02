package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStatus
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorApplicationAnswers(
    scrollState: ScrollState,
    draft: VendorApplicationDraft,
    application: VendorApplicationStatus,
    busy: Boolean,
    draftSaved: Boolean,
    failure: String?,
    stepOrder: List<VendorApplicationStep>,
    canGoBack: Boolean,
    isCorrection: Boolean,
    correctionPending: Boolean,
    status: StringResource?,
    onRetrySave: (() -> Unit)?,
    onBack: () -> Unit,
    onSaveAndExit: () -> Unit,
    onDraftChange: (VendorApplicationDraft) -> Unit,
    onEdit: (VendorApplicationStep) -> Unit,
    onRefresh: () -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val steps = stepOrder.dropLast(1)
    val missing = steps.filter { draft.firstMissingInStep(it, isCorrection) != null }
    val uriHandler = LocalUriHandler.current
    val privacyUrl = appText(Res.string.vendor_application_privacy_url)
    var privacyUnavailable by remember { mutableStateOf(false) }

    VendorApplicationPage(scrollState) {
        ProfileStepNavigation(
            enabled = !busy,
            onBack = onBack,
            onSaveAndExit = onSaveAndExit,
            step = VendorApplicationStep.REVIEW,
            stepLabel = Res.string.vendor_application_review_step,
            estimate = Res.string.vendor_application_review_estimate,
            steps = stepOrder,
            backEnabled = !busy && canGoBack,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                appText(Res.string.vendor_application_review_answers),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                appText(Res.string.vendor_application_step_review_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        onRetrySave?.let { VendorApplicationDraftSaveError(busy, it) }
        VendorApplicationCard {
            Column {
                steps.forEach { step ->
                    ApplicationAnswerRow(
                        step = step,
                        draft = draft,
                        isCorrection = isCorrection,
                        incomplete = step in missing,
                        onEdit = if (correctionPending) null else ({ onEdit(step) }),
                        enabled = !busy,
                    )
                    HorizontalDivider(color = colors.outlineVariant)
                }
                Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        appText(Res.string.vendor_application_account_contact),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    val contacts = listOfNotNull(application.accountEmail, application.accountPhone)
                        .filter(String::isNotBlank)
                    if (contacts.isNotEmpty()) {
                        Text(contacts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (missing.isNotEmpty()) {
                    Text(
                        appText(Res.string.vendor_application_complete_steps),
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight)
                            .toggleable(
                                value = draft.acknowledged,
                                enabled = !busy && !correctionPending,
                                role = Role.Checkbox,
                                onValueChange = { onDraftChange(draft.copy(acknowledged = it)) },
                            ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = draft.acknowledged, onCheckedChange = null, enabled = !busy && !correctionPending)
                        Text(appText(Res.string.vendor_application_acknowledge), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                TextButton(
                    onClick = { privacyUnavailable = runCatching { uriHandler.openUri(privacyUrl) }.isFailure },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
                    contentPadding = PaddingValues(end = 8.dp),
                ) {
                    Text(appText(Res.string.vendor_application_privacy), Modifier.weight(1f, fill = false))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.padding(start = 6.dp).size(18.dp),
                    )
                }
                if (privacyUnavailable) OnboardingError(appText(Res.string.vendor_application_privacy_unavailable))
            }
        }
        if (!isCorrection) {
            Text(
                appText(Res.string.vendor_application_document_next),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        failure?.let { OnboardingError(it) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SequoActionButton(
                onClick = onSubmit,
                enabled = !busy && missing.isEmpty() && draft.acknowledged,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    appText(when {
                        correctionPending -> Res.string.vendor_application_retry_correction
                        isCorrection -> Res.string.vendor_application_submit_correction
                        else -> Res.string.vendor_application_submit
                    }),
                    textAlign = TextAlign.Center,
                )
            }
            if (correctionPending) {
                TextButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(appText(Res.string.vendor_application_review_refresh))
                }
            }
            if (status != null) VendorLoadingIndicator(appText(status))
            else if (draftSaved) ProfileSavedDraft()
        }
    }
}

@Composable
private fun ApplicationAnswerRow(
    step: VendorApplicationStep,
    draft: VendorApplicationDraft,
    isCorrection: Boolean,
    incomplete: Boolean,
    onEdit: (() -> Unit)?,
    enabled: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val appearance = step.appearance()
    val title = appText(appearance.title)
    val summary = if (incomplete) {
        appText(Res.string.vendor_application_complete_section).replace("{section}", title)
    } else {
        when (step) {
            VendorApplicationStep.ACCOUNT -> {
                val role = shopRoleLabels[draft.shopRole]?.takeUnless { isCorrection }?.let { appText(it) }
                listOfNotNull(draft.structuredDisplayName ?: draft.displayName, role).joinToString(" · ")
            }
            VendorApplicationStep.SHOP -> {
                val role = shopRoleLabels[draft.shopRole]?.takeIf { isCorrection }?.let { appText(it) }
                val categories = draft.categories.mapNotNull(shopCategoryLabels::get).map { appText(it) }.joinToString(", ")
                listOfNotNull(draft.businessName, role, categories.takeIf(String::isNotBlank)).joinToString(" · ")
            }
            VendorApplicationStep.AREA -> listOf(draft.city, draft.neighborhood).joinToString(", ")
            VendorApplicationStep.PICKUP -> draft.landmark.orEmpty()
            VendorApplicationStep.REVIEW -> return
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(32.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                if (step == VendorApplicationStep.PICKUP) Icons.Outlined.Map else appearance.icon,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (step == VendorApplicationStep.PICKUP && draft.latitude != null && draft.longitude != null) {
                Text(
                    appText(Res.string.vendor_application_pin_attached),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        onEdit?.let {
            val editDescription = appText(Res.string.vendor_application_edit_section_label).replace("{section}", title)
            OutlinedButton(
                onClick = it,
                enabled = enabled,
                modifier = Modifier.defaultMinSize(minWidth = 44.dp).semantics { contentDescription = editDescription },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, colors.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(appText(Res.string.vendor_application_edit_section))
            }
        }
    }
}
