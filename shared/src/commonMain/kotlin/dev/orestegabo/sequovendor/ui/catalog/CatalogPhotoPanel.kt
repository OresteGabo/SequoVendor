package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.catalog.isMissingPhoto
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.catalog_camera_cancelled
import sequovendor.shared.generated.resources.catalog_camera_open_settings
import sequovendor.shared.generated.resources.catalog_camera_permission_denied
import sequovendor.shared.generated.resources.catalog_camera_read_failed
import sequovendor.shared.generated.resources.catalog_camera_settings_unavailable
import sequovendor.shared.generated.resources.catalog_camera_too_large
import sequovendor.shared.generated.resources.catalog_camera_unavailable
import sequovendor.shared.generated.resources.catalog_capture_photo
import dev.orestegabo.sequovendor.core.catalog.CatalogCameraUploadTarget
import sequovendor.shared.generated.resources.catalog_add_gallery_photo
import sequovendor.shared.generated.resources.catalog_photo_add_to_gallery
import sequovendor.shared.generated.resources.catalog_photo_added_to_gallery
import sequovendor.shared.generated.resources.catalog_gallery_photo_limit
import sequovendor.shared.generated.resources.catalog_gallery_stale
import sequovendor.shared.generated.resources.catalog_editor_photo_status
import sequovendor.shared.generated.resources.catalog_generic_photo
import sequovendor.shared.generated.resources.catalog_gallery_manage
import sequovendor.shared.generated.resources.catalog_photo_capture_when
import sequovendor.shared.generated.resources.catalog_photo_confirming
import sequovendor.shared.generated.resources.catalog_photo_conflict
import sequovendor.shared.generated.resources.catalog_photo_current
import sequovendor.shared.generated.resources.catalog_photo_discard_capture
import sequovendor.shared.generated.resources.catalog_photo_live_draft_hint
import sequovendor.shared.generated.resources.catalog_photo_loading_preview
import sequovendor.shared.generated.resources.catalog_photo_pending_preview
import sequovendor.shared.generated.resources.catalog_photo_preview_unavailable
import sequovendor.shared.generated.resources.catalog_photo_recapture_required
import sequovendor.shared.generated.resources.catalog_photo_retake
import sequovendor.shared.generated.resources.catalog_photo_retry_preview
import sequovendor.shared.generated.resources.catalog_photo_retry_upload
import sequovendor.shared.generated.resources.catalog_photo_upload
import sequovendor.shared.generated.resources.catalog_photo_upload_failed
import sequovendor.shared.generated.resources.catalog_photo_uploading
import sequovendor.shared.generated.resources.catalog_photo_storage_unavailable
import sequovendor.shared.generated.resources.catalog_photo_time_invalid
import kotlin.time.Instant

internal data class CatalogPhotoUpload(
    val productId: String,
    val uploading: Boolean = false,
    val failure: ApiFailure? = null,
    val completedCaptureAt: Instant? = null,
    val requiresNewCapture: Boolean = false,
    val confirming: Boolean = false,
    val attemptedCaptureAt: Instant? = null,
    val confirmedRevision: Long? = null,
    val target: CatalogCameraUploadTarget = CatalogCameraUploadTarget.Cover,
)

internal fun CatalogCameraResult.notice(): StringResource? = when (this) {
    is CatalogCameraResult.Captured -> null
    CatalogCameraResult.Cancelled -> Res.string.catalog_camera_cancelled
    CatalogCameraResult.PermissionDenied -> Res.string.catalog_camera_permission_denied
    CatalogCameraResult.Unavailable -> Res.string.catalog_camera_unavailable
    CatalogCameraResult.ReadFailed -> Res.string.catalog_camera_read_failed
    CatalogCameraResult.TooLarge -> Res.string.catalog_camera_too_large
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatalogPhotoPanel(
    product: CatalogProduct,
    isEditingDraft: Boolean,
    isSaving: Boolean,
    upload: CatalogPhotoUpload?,
    loadConfirmedPhoto: (suspend (CatalogProduct) -> ByteArray?)?,
    onSubmit: ((CatalogCameraResult.Captured, CatalogCameraUploadTarget) -> Unit)?,
    onManageGallery: (() -> Unit)? = null,
    onChooseApprovedReference: (() -> Unit)? = null,
) {
    val uploadForOffer = upload?.takeIf { it.productId == product.id }
    val isUploading = uploadForOffer?.uploading == true
    val canChangePhoto = onSubmit != null && !isSaving && !isUploading
    val isGeneric = product.kind == CatalogProductKind.GenericSealedItem
    val hasCover = !product.imageUrl.isNullOrBlank()
    var captureTarget by remember(product.id) { mutableStateOf(CatalogCameraUploadTarget.Cover) }
    var pending by remember(product.id) { mutableStateOf<CatalogCameraResult.Captured?>(null) }
    var captureNotice by remember(product.id) { mutableStateOf<StringResource?>(null) }
    var settingsUnavailable by remember(product.id) { mutableStateOf(false) }
    val openCamera = rememberCatalogCamera { result ->
        settingsUnavailable = false
        if (result is CatalogCameraResult.Captured) pending = result
        captureNotice = result.notice()
    }
    val openCameraSettings = rememberOpenCatalogCameraSettings { settingsUnavailable = true }

    val completedCaptureAt = uploadForOffer?.completedCaptureAt
    LaunchedEffect(completedCaptureAt, pending?.capturedAt) {
        if (completedCaptureAt != null && completedCaptureAt == pending?.capturedAt) {
            pending = null
            captureNotice = null
        }
    }

    val submittedCapture = pending
    val failedUpload = uploadForOffer?.takeIf {
        it.failure != null && submittedCapture != null && it.attemptedCaptureAt == submittedCapture.capturedAt
    }
    val captureFreshness = remember(product.cameraVerified, product.capturedAtLabel) {
        product.capturedAtLabel?.takeIf { product.cameraVerified }?.let {
            runCatching { Instant.parse(it) }.getOrNull()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(appText(Res.string.catalog_editor_photo_status), style = MaterialTheme.typography.labelLarge)
            VendorStatusBadge(appText(product.photoStatusLabel()), when {
                product.isMissingPhoto() -> VendorStatusTone.Attention
                product.cameraVerified -> VendorStatusTone.Active
                else -> VendorStatusTone.Neutral
            })
        }
        if (captureFreshness != null) {
            Text(
                appText(Res.string.catalog_photo_capture_when).replace("{age}", catalogAge(captureFreshness)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isEditingDraft) {
            Text(appText(Res.string.catalog_photo_live_draft_hint), style = MaterialTheme.typography.bodySmall)
        }
        if (loadConfirmedPhoto != null && !product.imageUrl.isNullOrBlank()) {
            ConfirmedPhotoPreview(product, loadConfirmedPhoto)
        }
        captureNotice?.let { notice ->
            if (notice == Res.string.catalog_camera_cancelled) {
                Text(
                    appText(notice),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                VendorInlineError(
                    appText(notice),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
            if (notice == Res.string.catalog_camera_permission_denied) {
                SequoOutlineButton(
                    onClick = {
                        settingsUnavailable = false
                        openCameraSettings()
                    },
                    enabled = canChangePhoto,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(appText(Res.string.catalog_camera_open_settings))
                }
                if (settingsUnavailable) {
                    Text(
                        appText(Res.string.catalog_camera_settings_unavailable),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        if (failedUpload != null) PhotoUploadFailure(failedUpload)
        if (submittedCapture == null && completedCaptureAt != null && uploadForOffer.target == CatalogCameraUploadTarget.Gallery) {
            Text(
                appText(Res.string.catalog_photo_added_to_gallery),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (submittedCapture != null) {
            val preview = rememberPhotoPreview(submittedCapture) { submittedCapture.jpeg }
            PhotoPreview(Res.string.catalog_photo_pending_preview, preview)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (failedUpload?.requiresNewCapture != true && onSubmit != null) {
                    SequoActionButton(
                        onClick = { onSubmit(submittedCapture, captureTarget) },
                        enabled = canChangePhoto && preview is PhotoPreviewState.Ready,
                        modifier = Modifier.weight(1f).widthIn(min = 128.dp),
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(appText(when {
                            failedUpload != null -> Res.string.catalog_photo_retry_upload
                            captureTarget == CatalogCameraUploadTarget.Gallery -> Res.string.catalog_photo_add_to_gallery
                            else -> Res.string.catalog_photo_upload
                        }))
                    }
                }
                SequoOutlineButton(
                    onClick = { captureNotice = null; openCamera() },
                    enabled = canChangePhoto,
                    modifier = Modifier.weight(1f).widthIn(min = 128.dp),
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text(appText(Res.string.catalog_photo_retake))
                }
            }
            TextButton(
                onClick = { pending = null; captureNotice = null },
                enabled = canChangePhoto,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                Text(appText(Res.string.catalog_photo_discard_capture))
            }
        } else {
            if (onSubmit != null) {
                SequoOutlineButton(
                    onClick = {
                        captureNotice = null
                        captureTarget = if (hasCover) CatalogCameraUploadTarget.Gallery else CatalogCameraUploadTarget.Cover
                        openCamera()
                    },
                    enabled = canChangePhoto,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text(appText(if (hasCover) Res.string.catalog_add_gallery_photo else Res.string.catalog_capture_photo))
                }
            }
            if (isGeneric && onChooseApprovedReference != null) {
                SequoOutlineButton(
                    onClick = onChooseApprovedReference,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text(appText(Res.string.catalog_generic_photo))
                }
            }
        }
        if (onManageGallery != null) {
            SequoOutlineButton(onClick = onManageGallery, enabled = !isSaving && !isUploading, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                Text(appText(Res.string.catalog_gallery_manage))
            }
        }

        if (isUploading) {
            PhotoUploadProgress(uploadForOffer.confirming)
        }
    }
}

@Composable
private fun PhotoUploadFailure(upload: CatalogPhotoUpload) {
    val failure = upload.failure ?: return
    val label = when (failure.code) {
        "camera_capture_stale" -> Res.string.catalog_photo_recapture_required
        "capture_time_in_future" -> Res.string.catalog_photo_time_invalid
        "camera_photo_conflict" -> Res.string.catalog_photo_conflict
        "catalog_gallery_stale" -> Res.string.catalog_gallery_stale
        "catalog_gallery_photo_limit" -> Res.string.catalog_gallery_photo_limit
        "camera_storage_unavailable" -> Res.string.catalog_photo_storage_unavailable
        "media_too_large" -> Res.string.catalog_camera_too_large
        else -> when {
            failure.statusCode == 413 -> Res.string.catalog_camera_too_large
            upload.requiresNewCapture -> Res.string.catalog_photo_recapture_required
            else -> Res.string.catalog_photo_upload_failed
        }
    }
    VendorInlineError(appText(label), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
    if (label == Res.string.catalog_photo_upload_failed) {
        Text(appText(failure.userMessage), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ConfirmedPhotoPreview(product: CatalogProduct, loadPhoto: suspend (CatalogProduct) -> ByteArray?) {
    var retries by remember(product.id, product.imageUrl, product.capturedAtLabel) { mutableStateOf(0) }
    val requestKey = listOf(product.id, product.imageUrl, product.capturedAtLabel, product.cameraVerified, retries)
    val preview = rememberPhotoPreview(requestKey) { loadPhoto(product) }
    PhotoPreview(Res.string.catalog_photo_current, preview, ContentScale.Crop)
    if (preview is PhotoPreviewState.Unavailable) {
        TextButton(onClick = { retries++ }) { Text(appText(Res.string.catalog_photo_retry_preview)) }
    }
}

@Composable
private fun PhotoUploadProgress(confirming: Boolean) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            appText(if (confirming) Res.string.catalog_photo_confirming else Res.string.catalog_photo_uploading),
            style = MaterialTheme.typography.bodySmall,
        )
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

internal sealed interface PhotoPreviewState {
    data object Loading : PhotoPreviewState
    data class Ready(val bitmap: ImageBitmap) : PhotoPreviewState
    data object Unavailable : PhotoPreviewState
}

@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun rememberPhotoPreview(requestKey: Any, imageBytes: suspend () -> ByteArray?): PhotoPreviewState = key(requestKey) {
    val load by rememberUpdatedState(imageBytes)
    val preview by produceState<PhotoPreviewState>(PhotoPreviewState.Loading) {
        value = try {
            val bitmap = load()?.let { bytes -> withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() } }
            bitmap?.let { PhotoPreviewState.Ready(it) } ?: PhotoPreviewState.Unavailable
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            PhotoPreviewState.Unavailable
        }
    }
    preview
}

@Composable
private fun PhotoPreview(
    label: StringResource,
    state: PhotoPreviewState,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val title = appText(label)
    Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
    Surface(
        modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box(
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center,
        ) {
            when (state) {
                PhotoPreviewState.Loading -> Text(appText(Res.string.catalog_photo_loading_preview), style = MaterialTheme.typography.bodySmall)
                is PhotoPreviewState.Ready -> Image(state.bitmap, null, Modifier.fillMaxSize(), contentScale = contentScale)
                PhotoPreviewState.Unavailable -> Text(appText(Res.string.catalog_photo_preview_unavailable), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
