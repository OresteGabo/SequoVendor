package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.catalog.MediaUploadProgress
import dev.orestegabo.sequovendor.core.catalog.PendingPhotoDraft
import dev.orestegabo.sequovendor.core.catalog.VendorPhotoDrafts
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.catalog_editor_gallery_options
import sequovendor.shared.generated.resources.catalog_editor_images_count
import sequovendor.shared.generated.resources.catalog_editor_image_count
import sequovendor.shared.generated.resources.catalog_editor_photo_verified
import sequovendor.shared.generated.resources.catalog_editor_capture_badge
import sequovendor.shared.generated.resources.catalog_photo_draft_issue
import sequovendor.shared.generated.resources.catalog_photo_saved_on_device
import sequovendor.shared.generated.resources.catalog_photo_upload_progress
import sequovendor.shared.generated.resources.catalog_camera_cancelled
import sequovendor.shared.generated.resources.catalog_camera_open_settings
import sequovendor.shared.generated.resources.catalog_camera_permission_denied
import sequovendor.shared.generated.resources.catalog_camera_read_failed
import sequovendor.shared.generated.resources.catalog_camera_settings_unavailable
import sequovendor.shared.generated.resources.catalog_camera_too_large
import sequovendor.shared.generated.resources.catalog_camera_unavailable
import sequovendor.shared.generated.resources.catalog_capture_photo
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
    val progress: MediaUploadProgress? = null,
)

internal data class PendingCameraPhoto(val capture: CatalogCameraResult.Captured, val expectedRevision: Long?)

internal fun CatalogCameraResult.notice(): StringResource? = when (this) {
    is CatalogCameraResult.Captured -> null
    CatalogCameraResult.Cancelled -> Res.string.catalog_camera_cancelled
    CatalogCameraResult.PermissionDenied -> Res.string.catalog_camera_permission_denied
    CatalogCameraResult.Unavailable -> Res.string.catalog_camera_unavailable
    CatalogCameraResult.ReadFailed -> Res.string.catalog_camera_read_failed
    CatalogCameraResult.TooLarge -> Res.string.catalog_camera_too_large
}

@Composable
internal fun CatalogPhotoPanel(
    product: CatalogProduct,
    isEditingDraft: Boolean,
    isSaving: Boolean,
    upload: CatalogPhotoUpload?,
    loadConfirmedPhoto: (suspend (CatalogProduct) -> ByteArray?)?,
    onSubmit: ((PendingCameraPhoto) -> Unit)?,
    drafts: VendorPhotoDrafts? = null,
    onManageGallery: (() -> Unit)? = null,
    onChooseApprovedReference: (() -> Unit)? = null,
    editorState: String,
    optionsLabel: String? = null,
    onOpenOptions: () -> Unit = {},
) {
    val uploadForOffer = upload?.takeIf { it.productId == product.id }
    val isUploading = uploadForOffer?.uploading == true
    val isGeneric = product.kind == CatalogProductKind.GenericSealedItem
    val scope = rememberCoroutineScope()
    var pending by remember(product.id) { mutableStateOf<PendingCameraPhoto?>(null) }
    var draftBusy by remember(product.id, drafts) { mutableStateOf(drafts != null && !isGeneric) }
    var draftFailed by remember(product.id) { mutableStateOf(false) }
    val canChangePhoto = onSubmit != null && !isSaving && !isUploading && !draftBusy
    LaunchedEffect(product.id, drafts) {
        try {
            if (!isGeneric && drafts != null) {
                val restored = drafts.read(product.id)
                val bytes = restored?.jpeg
                if (bytes != null) {
                    val capturedAt = Instant.parse(restored.intent)
                    val savedCapture = product.cameraVerified && product.capturedAtLabel?.let {
                        runCatching { Instant.parse(it) }.getOrNull()
                    } == capturedAt
                    if (savedCapture) drafts.write(product.id, null)
                    else pending = PendingCameraPhoto(
                        CatalogCameraResult.Captured(bytes, capturedAt), restored.revision?.toLongOrNull(),
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            draftFailed = true
        } finally {
            draftBusy = false
        }
    }

    fun saveCapture(next: PendingCameraPhoto?) {
        val previous = pending
        pending = next
        draftFailed = false
        if (drafts == null) return
        draftBusy = true
        scope.launch {
            try {
                drafts.write(product.id, next?.let {
                    PendingPhotoDraft(it.capture.jpeg, it.expectedRevision?.toString(), it.capture.capturedAt.toString())
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                draftFailed = true
                if (next == null) pending = previous
            } finally {
                draftBusy = false
            }
        }
    }
    var captureNotice by remember(product.id) { mutableStateOf<StringResource?>(null) }
    var settingsUnavailable by remember(product.id) { mutableStateOf(false) }
    val openCamera = rememberCatalogCamera { result ->
        settingsUnavailable = false
        if (result is CatalogCameraResult.Captured) saveCapture(PendingCameraPhoto(result, product.revision))
        captureNotice = result.notice()
    }
    val openCameraSettings = rememberOpenCatalogCameraSettings { settingsUnavailable = true }

    val completedCaptureAt = uploadForOffer?.completedCaptureAt
    LaunchedEffect(completedCaptureAt, pending?.capture?.capturedAt) {
        if (completedCaptureAt != null && completedCaptureAt == pending?.capture?.capturedAt) {
            pending = null
            captureNotice = null
        }
    }

    val submittedCapture = pending
    val failedUpload = uploadForOffer?.takeIf {
        it.failure != null && submittedCapture != null && it.attemptedCaptureAt == submittedCapture.capture.capturedAt
    }
    val captureFreshness = remember(product.cameraVerified, product.capturedAtLabel) {
        product.capturedAtLabel?.takeIf { product.cameraVerified }?.let {
            runCatching { Instant.parse(it) }.getOrNull()
        }
    }

    val galleryEnabled = !isSaving && !isUploading
    val imageCount = (product.imageUrls + listOfNotNull(product.imageUrl)).distinct().size
    val galleryDetail = imageCount.takeIf { it > 0 }?.let {
        appText(if (it == 1) Res.string.catalog_editor_image_count else Res.string.catalog_editor_images_count)
            .replace("{count}", it.toString())
    }
    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (submittedCapture != null) {
                val preview = rememberPhotoPreview(submittedCapture) { submittedCapture.capture.jpeg }
                val amountKb = ((submittedCapture.capture.jpeg.size + 500) / 1000).coerceAtLeast(1).toString()
                PhotoPreview(
                    Res.string.catalog_photo_pending_preview,
                    preview,
                    badge = appText(Res.string.catalog_editor_capture_badge).replace("{size}", amountKb)
                        .takeIf { drafts != null && !draftBusy && !draftFailed },
                )
                if (drafts != null && !draftBusy && !draftFailed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Text(appText(Res.string.catalog_photo_saved_on_device).replace("{size}", amountKb),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                CatalogMediaActionGroup(
                    first = if (failedUpload?.requiresNewCapture != true && onSubmit != null) {
                        { modifier ->
                            CatalogMediaAction(
                                appText(if (failedUpload == null) Res.string.catalog_photo_upload else Res.string.catalog_photo_retry_upload),
                                Icons.Outlined.Upload,
                                enabled = canChangePhoto && preview is PhotoPreviewState.Ready,
                                modifier = modifier,
                                prominent = true,
                                onClick = { onSubmit(submittedCapture) },
                            )
                        }
                    } else null,
                    second = { modifier ->
                        CatalogMediaAction(appText(Res.string.catalog_photo_retake), Icons.Outlined.CameraAlt,
                            canChangePhoto, modifier, onClick = { captureNotice = null; openCamera() })
                    },
                )
                TextButton(
                    onClick = { saveCapture(null); captureNotice = null },
                    enabled = canChangePhoto,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(appText(Res.string.catalog_photo_discard_capture), modifier = Modifier.padding(start = 8.dp))
                }
            } else {
                if (loadConfirmedPhoto != null && !product.imageUrl.isNullOrBlank()) {
                    ConfirmedPhotoPreview(product, loadConfirmedPhoto, editorState)
                } else {
                    KeyValueRow(appText(Res.string.catalog_editor_photo_status), appText(product.photoStatusLabel()))
                }
                if (captureFreshness != null) {
                    Text(appText(Res.string.catalog_photo_capture_when).replace("{age}", catalogAge(captureFreshness)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                CatalogMediaActionGroup(
                    first = when {
                        isGeneric && onChooseApprovedReference != null -> { modifier ->
                            CatalogMediaAction(appText(Res.string.catalog_generic_photo), Icons.Outlined.PhotoLibrary,
                                !isSaving, modifier, onClick = onChooseApprovedReference)
                        }
                        !isGeneric && onSubmit != null -> { modifier ->
                            CatalogMediaAction(appText(Res.string.catalog_capture_photo), Icons.Outlined.CameraAlt,
                                canChangePhoto, modifier, onClick = { captureNotice = null; openCamera() })
                        }
                        else -> null
                    },
                    second = if (onManageGallery != null) {
                        { modifier ->
                            CatalogMediaAction(appText(Res.string.catalog_gallery_manage), Icons.Outlined.PhotoLibrary,
                                galleryEnabled, modifier, detail = galleryDetail, onClick = onManageGallery)
                        }
                    } else null,
                )
            }
            if (isEditingDraft) {
                Text(appText(Res.string.catalog_photo_live_draft_hint), style = MaterialTheme.typography.bodySmall)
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
            if (draftFailed) VendorInlineError(appText(Res.string.catalog_photo_draft_issue))
            if (isUploading) PhotoUploadProgress(uploadForOffer.progress, uploadForOffer.confirming)
        }
    }
    val showGalleryShortcut = submittedCapture != null && onManageGallery != null
    if (showGalleryShortcut || optionsLabel != null) {
        VendorCard {
            Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(appText(Res.string.catalog_editor_gallery_options), modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
                if (showGalleryShortcut && onManageGallery != null) {
                    CatalogEditorShortcut(appText(Res.string.catalog_gallery_manage), Icons.Outlined.PhotoLibrary,
                        galleryEnabled, galleryDetail, onManageGallery)
                }
                if (optionsLabel != null) {
                    if (showGalleryShortcut) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CatalogEditorShortcut(optionsLabel, Icons.Outlined.Tune, !isSaving, onClick = onOpenOptions)
                }
            }
        }
    }
}

@Composable
private fun CatalogMediaActionGroup(
    first: (@Composable (Modifier) -> Unit)?,
    second: (@Composable (Modifier) -> Unit)?,
) {
    if (first == null || second == null) {
        (first ?: second)?.invoke(Modifier.fillMaxWidth())
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.2f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CatalogMediaAction(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier,
    prominent: Boolean = false,
    detail: String? = null,
    onClick: () -> Unit,
) {
    val padding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Column(Modifier.padding(start = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (prominent) SequoActionButton(onClick, modifier, enabled, contentPadding = padding, content = content)
    else SequoOutlineButton(onClick, modifier, enabled, contentPadding = padding, content = content)
}

@Composable
private fun CatalogEditorShortcut(
    label: String, icon: ImageVector, enabled: Boolean, detail: String? = null, onClick: () -> Unit,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

@Composable
private fun PhotoUploadFailure(upload: CatalogPhotoUpload) {
    val failure = upload.failure ?: return
    val label = when (failure.code) {
        "camera_capture_stale" -> Res.string.catalog_photo_recapture_required
        "capture_time_in_future" -> Res.string.catalog_photo_time_invalid
        "camera_photo_conflict" -> Res.string.catalog_photo_conflict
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
private fun ConfirmedPhotoPreview(
    product: CatalogProduct, loadPhoto: suspend (CatalogProduct) -> ByteArray?, editorState: String,
) {
    var retries by remember(product.id, product.imageUrl, product.capturedAtLabel) { mutableStateOf(0) }
    val requestKey = listOf(product.id, product.imageUrl, product.capturedAtLabel, product.cameraVerified, retries)
    val preview = rememberPhotoPreview(requestKey) { loadPhoto(product) }
    PhotoPreview(
        Res.string.catalog_photo_current,
        preview,
        contentScale = ContentScale.Crop,
        badge = if (product.cameraVerified) appText(Res.string.catalog_editor_photo_verified) else null,
        verified = product.cameraVerified,
        caption = listOf(product.name, editorState).filter { it.isNotBlank() }.joinToString(" · "),
    )
    if (preview is PhotoPreviewState.Unavailable) {
        TextButton(onClick = { retries++ }) { Text(appText(Res.string.catalog_photo_retry_preview)) }
    }
}

@Composable
internal fun PhotoUploadProgress(progress: MediaUploadProgress?, confirming: Boolean = false) {
    val fraction = progress?.fraction.takeUnless { confirming }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            if (fraction != null) appText(Res.string.catalog_photo_upload_progress).replace(
                "{percent}", (fraction * 100).toInt().toString(),
            ) else appText(if (confirming) Res.string.catalog_photo_confirming else Res.string.catalog_photo_uploading),
            style = MaterialTheme.typography.bodySmall,
        )
        if (fraction == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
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
    badge: String? = null,
    verified: Boolean = false,
    caption: String? = null,
) {
    val title = appText(label)
    Surface(
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        shape = SequoDesign.ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box(
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite; contentDescription = title },
            contentAlignment = Alignment.Center,
        ) {
            when (state) {
                PhotoPreviewState.Loading -> Text(appText(Res.string.catalog_photo_loading_preview), style = MaterialTheme.typography.bodySmall)
                is PhotoPreviewState.Ready -> Image(state.bitmap, null, Modifier.fillMaxSize(), contentScale = contentScale)
                PhotoPreviewState.Unavailable -> Text(appText(Res.string.catalog_photo_preview_unavailable), style = MaterialTheme.typography.bodySmall)
            }
            if (state is PhotoPreviewState.Ready && badge != null) {
                VendorStatusBadge(badge, if (verified) VendorStatusTone.Active else VendorStatusTone.Neutral,
                    Modifier.align(if (verified) Alignment.TopStart else Alignment.TopEnd).padding(10.dp))
            }
            if (state is PhotoPreviewState.Ready && !caption.isNullOrBlank()) {
                Text(caption, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                        .padding(horizontal = 12.dp, vertical = 10.dp))
            }
        }
    }
}
