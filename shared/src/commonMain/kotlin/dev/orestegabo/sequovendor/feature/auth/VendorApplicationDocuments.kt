package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocument
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocumentKind
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocumentReview
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocumentState
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal data class VendorDocumentUpload(
    val kind: VendorApplicationDocumentKind,
    val uploading: Boolean,
    val progress: Float? = null,
)

@Composable
internal fun VendorApplicationDocuments(
    review: VendorApplicationDocumentReview,
    busy: Boolean,
    upload: VendorDocumentUpload?,
    failure: Pair<VendorApplicationDocumentKind, StringResource>?,
    onSelect: ((VendorApplicationDocument) -> Unit)?,
    onRefresh: () -> Unit,
) {
    VendorApplicationCard {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                appText(Res.string.vendor_application_document_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (review.documents.isNotEmpty()) {
                val received = review.documents.count { it.state == VendorApplicationDocumentState.RECEIVED }
                Text(
                    appText(Res.string.vendor_application_document_summary)
                        .replace("{received}", received.toString())
                        .replace("{total}", review.documents.size.toString()),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Text(
                appText(Res.string.vendor_application_document_guidance),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            review.documents.forEach { document ->
                HorizontalDivider()
                VendorApplicationDocumentRow(
                    document,
                    upload = upload?.takeIf { it.kind == document.kind },
                    failure = failure?.takeIf { it.first == document.kind }?.second,
                    busy = busy || upload != null,
                    onSelect = onSelect,
                    onRefresh = onRefresh,
                )
            }
            if (onSelect == null && review.documents.any { it.acceptsPhoto }) {
                Text(
                    appText(Res.string.vendor_application_document_picker_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun VendorApplicationDocumentRow(
    document: VendorApplicationDocument,
    upload: VendorDocumentUpload?,
    failure: StringResource?,
    busy: Boolean,
    onSelect: ((VendorApplicationDocument) -> Unit)?,
    onRefresh: () -> Unit,
) {
    val (name, detail) = when (document.kind) {
        VendorApplicationDocumentKind.IDENTITY_PHOTO ->
            Res.string.vendor_application_document_identity to Res.string.vendor_application_document_identity_detail
        VendorApplicationDocumentKind.BUSINESS_REGISTRATION ->
            Res.string.vendor_application_document_registration to Res.string.vendor_application_document_registration_detail
        VendorApplicationDocumentKind.PICKUP_SITE_PROOF ->
            Res.string.vendor_application_document_pickup to Res.string.vendor_application_document_pickup_detail
        VendorApplicationDocumentKind.UNKNOWN -> Res.string.vendor_application_document_unknown to null
    }
    val (status, tone) = when (document.state) {
        VendorApplicationDocumentState.MISSING ->
            Res.string.vendor_application_document_missing to VendorStatusTone.Attention
        VendorApplicationDocumentState.RECEIVED ->
            Res.string.vendor_application_document_received to VendorStatusTone.Active
        VendorApplicationDocumentState.REPLACEMENT_REQUESTED ->
            Res.string.vendor_application_document_replacement to VendorStatusTone.Attention
        VendorApplicationDocumentState.UNKNOWN ->
            Res.string.vendor_application_document_unknown_status to VendorStatusTone.Attention
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(appText(name), style = MaterialTheme.typography.titleSmall)
        detail?.let {
            Text(appText(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        VendorStatusBadge(appText(status), tone, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        document.replacementReason?.takeIf {
            document.state == VendorApplicationDocumentState.REPLACEMENT_REQUESTED && it.isNotBlank()
        }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }

        if (upload != null) {
            DocumentUploadProgress(upload)
        } else if (document.acceptsPhoto && onSelect != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                if (failure == Res.string.vendor_application_document_stale ||
                    failure == Res.string.vendor_application_document_upload_failed
                ) {
                    TextButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.heightIn(min = SequoDesign.ControlHeight)) {
                        Text(appText(Res.string.vendor_application_review_refresh))
                    }
                } else {
                    TextButton(
                        onClick = { onSelect(document) }, enabled = !busy,
                        modifier = Modifier.heightIn(min = SequoDesign.ControlHeight),
                    ) {
                        Text(appText(if (document.state == VendorApplicationDocumentState.REPLACEMENT_REQUESTED)
                            Res.string.vendor_application_document_replace else Res.string.vendor_application_document_select))
                    }
                }
            }
        }
        failure?.let { OnboardingError(appText(it)) }
    }
}

@Composable
private fun DocumentUploadProgress(upload: VendorDocumentUpload) {
    Text(
        appText(if (upload.uploading) Res.string.vendor_application_document_uploading else Res.string.vendor_application_document_choosing),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (upload.uploading) {
        val progress = upload.progress
        if (progress != null && progress < 1f) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}
