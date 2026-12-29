package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.ui.components.VendorFormButton
import dev.orestegabo.sequovendor.core.catalog.CatalogCameraUploadTarget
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
import sequovendor.shared.generated.resources.catalog_add_gallery_photo
import sequovendor.shared.generated.resources.catalog_photo_add_to_gallery
import sequovendor.shared.generated.resources.catalog_photo_added_to_gallery
import sequovendor.shared.generated.resources.catalog_gallery_photo_limit
import sequovendor.shared.generated.resources.catalog_gallery_stale
import sequovendor.shared.generated.resources.catalog_edit_main_photo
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

// Capture bytes stay in memory while the seller moves between editor tabs.
internal class CatalogPhotoCaptureState {
    var target by mutableStateOf(CatalogCameraUploadTarget.Cover)
    var pending by mutableStateOf<CatalogCameraResult.Captured?>(null)
    var notice by mutableStateOf<StringResource?>(null)
    var settingsUnavailable by mutableStateOf(false)
    var openCamera: () -> Unit = {}
    var openSettings: () -> Unit = {}

    fun clearCapture() {
        pending = null
        notice = null
    }
}

@Composable
internal fun rememberCatalogPhotoCaptureState(productId: String): CatalogPhotoCaptureState = key(productId) {
    val state = remember { CatalogPhotoCaptureState() }
    val openCamera = rememberCatalogCamera { result ->
        state.settingsUnavailable = false
        if (result is CatalogCameraResult.Captured) state.pending = result
        state.notice = result.notice()
    }
    val openSettings = rememberOpenCatalogCameraSettings { state.settingsUnavailable = true }
    SideEffect {
        state.openCamera = openCamera
        state.openSettings = openSettings
    }
    state
}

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
    captureState: CatalogPhotoCaptureState,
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
    val completedCaptureAt = uploadForOffer?.completedCaptureAt
    LaunchedEffect(completedCaptureAt, captureState.pending?.capturedAt) {
        if (completedCaptureAt != null && completedCaptureAt == captureState.pending?.capturedAt) {
            captureState.clearCapture()
        }
    }

    val submittedCapture = captureState.pending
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
            Text(
                appText(if (hasCover) Res.string.catalog_photo_current else Res.string.catalog_editor_photo_status),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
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
        captureState.notice?.let { notice ->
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
                VendorFormButton(
                    onClick = {
                        captureState.settingsUnavailable = false
                        captureState.openSettings()
                    },
                    enabled = canChangePhoto,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(appText(Res.string.catalog_camera_open_settings))
                }
                if (captureState.settingsUnavailable) {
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
            PhotoPreview(preview, headingLabel = Res.string.catalog_photo_pending_preview)
            val uploadLabel = when {
                failedUpload?.requiresNewCapture == true || onSubmit == null -> null
                failedUpload != null -> appText(Res.string.catalog_photo_retry_upload)
                captureState.target == CatalogCameraUploadTarget.Gallery -> appText(Res.string.catalog_photo_add_to_gallery)
                else -> appText(Res.string.catalog_photo_upload)
            }
            CatalogPhotoActions(
                firstLabel = uploadLabel,
                secondLabel = appText(Res.string.catalog_photo_retake),
                firstAction = { label, modifier ->
                    VendorFormButton(
                        primary = true,
                        onClick = { onSubmit?.invoke(submittedCapture, captureState.target) },
                        enabled = canChangePhoto && preview is PhotoPreviewState.Ready,
                        modifier = modifier,
                        contentPadding = PhotoActionPadding,
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(label)
                    }
                },
                secondAction = { label, modifier ->
                    VendorFormButton(
                        onClick = {
                            captureState.notice = null
                            captureState.openCamera()
                        },
                        enabled = canChangePhoto,
                        modifier = modifier,
                        contentPadding = PhotoActionPadding,
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(label)
                    }
                },
            )
            TextButton(
                onClick = captureState::clearCapture,
                enabled = canChangePhoto,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                Text(appText(Res.string.catalog_photo_discard_capture))
            }
            if (onManageGallery != null) {
                CatalogManageGalleryButton(
                    label = appText(Res.string.catalog_gallery_manage),
                    onClick = onManageGallery,
                    enabled = !isSaving && !isUploading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            CatalogPhotoActions(
                firstLabel = if (onSubmit != null) {
                    appText(if (hasCover) Res.string.catalog_add_gallery_photo else Res.string.catalog_capture_photo)
                } else null,
                secondLabel = if (onManageGallery != null) appText(Res.string.catalog_gallery_manage) else null,
                firstAction = { label, modifier ->
                    VendorFormButton(
                        onClick = {
                            captureState.notice = null
                            captureState.target = if (hasCover) CatalogCameraUploadTarget.Gallery else CatalogCameraUploadTarget.Cover
                            captureState.openCamera()
                        },
                        enabled = canChangePhoto,
                        modifier = modifier,
                        contentPadding = PhotoActionPadding,
                    ) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                        Text(label)
                    }
                },
                secondAction = { label, modifier ->
                    if (onManageGallery != null) {
                        CatalogManageGalleryButton(label, onManageGallery, !isSaving && !isUploading, modifier)
                    }
                },
            )
            if (isGeneric && onChooseApprovedReference != null) {
                VendorFormButton(
                    onClick = onChooseApprovedReference,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text(appText(Res.string.catalog_generic_photo))
                }
            }
        }

        if (isUploading) {
            PhotoUploadProgress(uploadForOffer.confirming)
        }
    }
}

private val PhotoActionPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)

@Composable
private fun CatalogPhotoActions(
    firstLabel: String?,
    secondLabel: String?,
    firstAction: @Composable (String, Modifier) -> Unit,
    secondAction: @Composable (String, Modifier) -> Unit,
) {
    if (firstLabel == null && secondLabel == null) return
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val textStyle = MaterialTheme.typography.labelLarge
    val gap = 8.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        fun minButtonWidth(label: String?) = with(density) {
            // Text plus icon, its gap, horizontal padding and rounding room.
            measurer.measure(label.orEmpty(), textStyle).size.width.toDp() + 46.dp
        }
        val firstWidth = minButtonWidth(firstLabel)
        val secondWidth = minButtonWidth(secondLabel)
        val remaining = maxWidth - firstWidth - secondWidth - gap
        if (firstLabel != null && secondLabel != null && remaining >= 0.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                firstAction(firstLabel, Modifier.weight((firstWidth + remaining / 2).value))
                secondAction(secondLabel, Modifier.weight((secondWidth + remaining / 2).value))
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
                firstLabel?.let { firstAction(it, Modifier.fillMaxWidth()) }
                secondLabel?.let { secondAction(it, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun CatalogManageGalleryButton(label: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    VendorFormButton(onClick = onClick, enabled = enabled, modifier = modifier, contentPadding = PhotoActionPadding) {
        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
        Text(label)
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
    PhotoPreview(preview, cover = true)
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
    state: PhotoPreviewState,
    headingLabel: StringResource? = null,
    cover: Boolean = false,
) {
    headingLabel?.let { label ->
        Text(appText(label), modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier.fillMaxWidth().height((maxWidth * 0.625f).coerceIn(116.dp, 224.dp)),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Box(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                contentAlignment = Alignment.Center,
            ) {
                when (state) {
                    PhotoPreviewState.Loading -> Text(appText(Res.string.catalog_photo_loading_preview), style = MaterialTheme.typography.bodySmall)
                    is PhotoPreviewState.Ready -> {
                        Image(state.bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        if (cover) {
                            Surface(
                                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            ) {
                                Text(
                                    appText(Res.string.catalog_edit_main_photo),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                    PhotoPreviewState.Unavailable -> Text(appText(Res.string.catalog_photo_preview_unavailable), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
