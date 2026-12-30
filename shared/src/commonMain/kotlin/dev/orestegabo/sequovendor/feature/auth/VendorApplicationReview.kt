package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocument
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocumentKind
import dev.orestegabo.sequovendor.core.auth.VendorApplicationHistoryEntry
import dev.orestegabo.sequovendor.core.auth.VendorApplicationHistoryEvent
import dev.orestegabo.sequovendor.core.auth.VendorApplicationState
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStatus
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.core.auth.correctionSteps
import dev.orestegabo.sequovendor.core.platform.plainTextClipEntry
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.readableVendorTime
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorApplicationReview(
    application: VendorApplicationStatus,
    busy: Boolean,
    failure: String?,
    onRefresh: () -> Unit,
    onAccountChange: () -> Unit,
    onCorrect: (() -> Unit)? = null,
    correctionStarted: Boolean = false,
    documentUpload: VendorDocumentUpload? = null,
    documentFailure: Pair<VendorApplicationDocumentKind, StringResource>? = null,
    onSelectDocument: ((VendorApplicationDocument) -> Unit)? = null,
) {
    val documentReview = application.documentReview?.takeIf {
        it.required && (application.state == VendorApplicationState.PENDING || application.state == VendorApplicationState.ACTION_NEEDED)
    }
    val needsPhotos = documentReview?.documents?.any { it.acceptsPhoto } == true
    val (status, detail, tone) = when (application.state) {
        VendorApplicationState.PENDING -> Triple(
            if (needsPhotos) Res.string.vendor_application_action_needed else Res.string.vendor_application_pending,
            if (needsPhotos) Res.string.vendor_application_document_action_needed else Res.string.vendor_application_pending_detail,
            VendorStatusTone.Attention,
        )
        VendorApplicationState.ACTION_NEEDED -> Triple(
            Res.string.vendor_application_action_needed, Res.string.vendor_application_action_detail, VendorStatusTone.Attention,
        )
        VendorApplicationState.APPROVED -> Triple(
            Res.string.vendor_application_approved, Res.string.vendor_application_approved_detail, VendorStatusTone.Active,
        )
        VendorApplicationState.REJECTED -> Triple(
            Res.string.vendor_application_rejected, Res.string.vendor_application_rejected_detail, VendorStatusTone.Critical,
        )
        VendorApplicationState.NEW, VendorApplicationState.ALREADY_PROVISIONED -> return
    }

    Text(
        appText(Res.string.vendor_application_tracking_title),
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() },
    )
    VendorApplicationCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VendorStatusBadge(appText(status), tone, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            application.businessName?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            application.area?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(appText(detail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    documentReview?.let {
        VendorApplicationDocuments(it, busy, documentUpload, documentFailure, onSelectDocument, onRefresh)
    }
    if (application.state != VendorApplicationState.ACTION_NEEDED && documentReview == null) VendorApplicationIllustration()
    val message = application.applicantMessage?.takeIf(String::isNotBlank)
    if (message != null || application.state == VendorApplicationState.ACTION_NEEDED) {
        VendorCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(SequoDesign.CardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(appText(Res.string.vendor_application_message_from_sequo), style = MaterialTheme.typography.titleSmall)
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                val sections = application.correctionSteps()
                if (sections.isNotEmpty()) {
                    val labels = sections.map { appText(it.appearance().title) }.joinToString(", ")
                    Text(labels, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                onCorrect?.let { open ->
                    SequoActionButton(onClick = open, enabled = !busy && documentUpload == null, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(if (correctionStarted) Res.string.vendor_application_resume_correction
                            else Res.string.vendor_application_start_correction))
                    }
                }
            }
        }
    }
    ApplicationTimeline(
        if (needsPhotos && application.state == VendorApplicationState.PENDING) VendorApplicationState.ACTION_NEEDED
        else application.state,
    )
    if (application.history.isNotEmpty()) ApplicationHistory(application.history, message)
    application.applicationId?.takeIf(String::isNotBlank)?.let { ApplicationReference(it) }
    failure?.let { OnboardingError(it) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val controlsEnabled = !busy && documentUpload == null
        SequoActionButton(
            onClick = onRefresh,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(
                appText(when {
                    busy -> Res.string.vendor_application_review_checking
                    application.state == VendorApplicationState.APPROVED -> Res.string.auth_refresh_shop_access
                    else -> Res.string.vendor_application_review_refresh
                }),
                modifier = Modifier.padding(start = 8.dp),
                textAlign = TextAlign.Center,
            )
        }
        TextButton(
            onClick = onAccountChange, enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight),
        ) {
            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                appText(if (application.state == VendorApplicationState.APPROVED) Res.string.vendor_application_sign_in_again
                    else Res.string.auth_use_another_account),
                Modifier.padding(start = 8.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

private enum class StepStatus(val label: StringResource) {
    Completed(Res.string.vendor_application_step_done),
    UnderReview(Res.string.vendor_application_step_current),
    NeedsAction(Res.string.vendor_application_action_needed),
    Upcoming(Res.string.vendor_application_step_upcoming),
    CheckAccess(Res.string.vendor_application_step_check_access),
    Rejected(Res.string.vendor_application_rejected),
}

@Composable
private fun ApplicationTimeline(state: VendorApplicationState) {
    val rejected = state == VendorApplicationState.REJECTED
    val approved = state == VendorApplicationState.APPROVED
    Column {
        ApplicationStep(Res.string.vendor_application_step_submitted, StepStatus.Completed, first = true)
        ApplicationStep(
            Res.string.vendor_application_step_review,
            when {
                approved -> StepStatus.Completed
                rejected -> StepStatus.Rejected
                state == VendorApplicationState.ACTION_NEEDED -> StepStatus.NeedsAction
                else -> StepStatus.UnderReview
            },
            last = rejected,
        )
        if (!rejected) {
            ApplicationStep(
                Res.string.vendor_application_step_shop,
                if (approved) StepStatus.CheckAccess else StepStatus.Upcoming,
                last = true,
            )
        }
    }
}

@Composable
private fun ApplicationStep(
    label: StringResource,
    status: StepStatus,
    first: Boolean = false,
    last: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val (container, tint, icon) = when (status) {
        StepStatus.Completed -> Triple(colors.primary, colors.onPrimary, Icons.Filled.Check)
        StepStatus.UnderReview, StepStatus.NeedsAction ->
            Triple(colors.tertiaryContainer, colors.onTertiaryContainer, Icons.Filled.Schedule)
        StepStatus.Upcoming -> Triple(colors.surfaceContainerHigh, colors.onSurfaceVariant, Icons.Outlined.Storefront)
        StepStatus.CheckAccess -> Triple(colors.primaryContainer, colors.onPrimaryContainer, Icons.Outlined.Storefront)
        StepStatus.Rejected -> Triple(colors.errorContainer, colors.onErrorContainer, Icons.Filled.Close)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 45.dp).drawBehind {
            val x = 14.dp.toPx()
            val start = if (first) center.y else 0f
            val end = if (last) center.y else size.height
            drawLine(colors.outlineVariant, Offset(x, start), Offset(x, end), strokeWidth = 2.dp.toPx())
        }.padding(vertical = 5.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(28.dp).background(container, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Text(appText(label), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(
            appText(status.label),
            style = MaterialTheme.typography.labelMedium,
            color = when (status) {
                StepStatus.Completed, StepStatus.CheckAccess -> colors.primary
                StepStatus.UnderReview, StepStatus.NeedsAction -> colors.tertiary
                StepStatus.Rejected -> colors.error
                StepStatus.Upcoming -> colors.onSurfaceVariant
            },
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun ApplicationHistory(entries: List<VendorApplicationHistoryEntry>, currentMessage: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            appText(Res.string.vendor_application_history),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        entries.asReversed().forEachIndexed { index, event ->
            val title = when (event.type) {
                VendorApplicationHistoryEvent.SUBMITTED -> Res.string.vendor_application_step_submitted
                VendorApplicationHistoryEvent.CHANGES_REQUESTED -> Res.string.vendor_application_history_changes_requested
                VendorApplicationHistoryEvent.RESUBMITTED -> Res.string.vendor_application_history_resubmitted
                VendorApplicationHistoryEvent.APPROVED -> Res.string.vendor_application_approved
                VendorApplicationHistoryEvent.REJECTED -> Res.string.vendor_application_rejected
            }
            VendorCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(appText(title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        readableVendorTime(event.occurredAt, "Africa/Lome"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val sections = event.sections.orEmpty().filter { it != VendorApplicationStep.REVIEW }
                    if (sections.isNotEmpty()) {
                        val labels = sections.map { appText(it.appearance().title) }.joinToString(", ")
                        Text(labels, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    event.message?.takeIf(String::isNotBlank)?.takeUnless { index == 0 && it == currentMessage }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplicationReference(reference: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember(reference) { mutableStateOf<Boolean?>(null) }
    VendorCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, top = 8.dp, end = 6.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        appText(Res.string.vendor_application_reference),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(reference, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = {
                        scope.launch {
                            copied = try {
                                clipboard.setClipEntry(plainTextClipEntry(reference))
                                true
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                false
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
                ) {
                    Icon(
                        if (copied == true) Icons.Filled.Check else Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(appText(Res.string.vendor_application_copy), Modifier.padding(start = 5.dp))
                }
            }
            val feedback = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            when (copied) {
                true -> Text(
                    appText(Res.string.seller_help_copied),
                    modifier = feedback,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                false -> VendorInlineError(appText(Res.string.seller_help_copy_failed), feedback)
                null -> Unit
            }
        }
    }
}
