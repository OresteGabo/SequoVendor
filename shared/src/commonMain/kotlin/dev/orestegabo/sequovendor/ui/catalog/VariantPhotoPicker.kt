package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequovendor.core.catalog.CatalogGalleryImage
import dev.orestegabo.sequovendor.core.catalog.CatalogProductGallery
import dev.orestegabo.sequovendor.core.catalog.PendingPhotoDraft
import dev.orestegabo.sequovendor.core.catalog.VendorPhotoDrafts
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VariantPhotoPicker(
    product: CatalogProduct,
    choiceKey: String,
    color: String,
    selectedId: String?,
    actions: CatalogGalleryActions,
    photoDrafts: VendorPhotoDrafts?,
    canUpload: Boolean,
    onDismiss: () -> Unit,
    onGallerySaving: () -> Unit,
    onSelect: (CatalogGalleryImage?, Long?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latestProduct by rememberUpdatedState(product)
    val latestActions by rememberUpdatedState(actions)
    val draftKey = "variant:${product.id}:$choiceKey"
    var snapshot by remember(draftKey) { mutableStateOf<CatalogProductGallery?>(null) }
    var pending by remember(draftKey) { mutableStateOf<PendingCameraPhoto?>(null) }
    var uploaded by remember(draftKey) { mutableStateOf<String?>(null) }
    var loading by remember(draftKey) { mutableStateOf(true) }
    var writingDraft by remember(draftKey) { mutableStateOf(photoDrafts != null) }
    var uploading by remember(draftKey) { mutableStateOf(false) }
    var progress by remember(draftKey) { mutableStateOf<Float?>(null) }
    var failure by remember(draftKey) { mutableStateOf<StringResource?>(null) }
    var reload by remember(draftKey) { mutableStateOf(0) }
    val available = !loading && !writingDraft && !uploading

    LaunchedEffect(draftKey, reload) {
        loading = true
        when (val result = latestActions.load(latestProduct)) {
            is ApiResult.Success -> snapshot = result.value
            is ApiResult.Failure -> failure = result.error.userMessage
        }
        loading = false
    }
    LaunchedEffect(draftKey, photoDrafts) {
        try {
            val stored = photoDrafts?.read(draftKey)
            if (stored?.jpeg != null) {
                pending = PendingCameraPhoto(CatalogCameraResult.Captured(stored.jpeg, Instant.parse(stored.intent)),
                    stored.revision?.toLongOrNull())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure = Res.string.catalog_photo_upload_failed
        } finally { writingDraft = false }
    }

    suspend fun storeCapture(capture: PendingCameraPhoto?) {
        val storage = photoDrafts ?: return
        writingDraft = true
        try {
            storage.write(draftKey, capture?.let { PendingPhotoDraft(it.capture.jpeg, it.expectedRevision?.toString(), it.capture.capturedAt.toString()) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure = Res.string.catalog_photo_upload_failed
        } finally { writingDraft = false }
    }

    val openCamera = rememberCatalogCamera { result ->
        failure = result.notice()
        if (result is CatalogCameraResult.Captured) {
            val next = PendingCameraPhoto(result, snapshot?.revision ?: product.revision)
            pending = next
            scope.launch { storeCapture(next) }
        }
    }
    val requested = snapshot?.images.orEmpty().filter {
        it.moderationStatus.equals("Approved", ignoreCase = true) && it.publicUrl != null &&
            (it.id == "primary" || it.catalogImageId != null)
    }
    val upload = actions.appendCameraPhoto
    ModalBottomSheet(onDismissRequest = { if (!uploading && !writingDraft) onDismiss() }) {
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(appText(Res.string.selling_variant_photo_title).replace("{color}", color),
                    style = MaterialTheme.typography.titleLarge)
                failure?.let { VendorInlineError(appText(it)) }
                if (loading) VendorLoadingIndicator(appText(Res.string.catalog_gallery_loading))
                if (!loading && snapshot == null) {
                    TextButton(onClick = { failure = null; reload++ }) { Text(appText(Res.string.catalog_refresh)) }
                }
                if (!loading && requested.isEmpty()) Text(appText(Res.string.selling_variant_photo_empty))
                if (uploaded != null) Text(appText(Res.string.selling_variant_photo_uploaded), style = MaterialTheme.typography.bodySmall)
            }
            pending?.let { capture ->
                item {
                    val preview = rememberPhotoPreview(capture.capture.capturedAt) { capture.capture.jpeg }
                    if (preview is PhotoPreviewState.Ready) Surface(shape = MaterialTheme.shapes.medium) {
                        Image(preview.bitmap, null, Modifier.fillMaxWidth().size(140.dp), contentScale = ContentScale.Fit)
                    }
                    if (uploading) {
                        val fraction = progress
                        if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    }
                    if (upload != null) SequoActionButton(
                        onClick = {
                            failure = null
                            uploading = true
                            progress = null
                            onGallerySaving()
                            scope.launch {
                                try {
                                    when (val result = upload(latestProduct, capture) { progress = it.fraction }) {
                                        is ApiResult.Success -> {
                                            snapshot = result.value
                                            val id = result.value.uploadedImageId
                                            val choice = result.value.images.firstOrNull { id != null && (it.id == id || it.catalogImageId == id) }
                                            pending = null
                                            storeCapture(null)
                                            if (choice != null) onSelect(choice, result.value.revision)
                                            else uploaded = id
                                        }
                                        is ApiResult.Failure -> failure = result.error.userMessage
                                    }
                                } finally { uploading = false }
                            }
                        },
                        enabled = available && canUpload && capture.expectedRevision != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(appText(if (failure == null) Res.string.catalog_photo_upload else Res.string.catalog_photo_retry_upload)) }
                }
            }
            if (upload != null) item {
                TextButton(onClick = openCamera, enabled = available && canUpload && snapshot != null) {
                    Text(appText(if (pending == null) Res.string.catalog_capture_photo else Res.string.catalog_photo_retake))
                }
            }
            itemsIndexed(requested, key = { _, image -> image.id }) { index, image ->
                val association = if (image.id == "primary") "primary" else image.catalogImageId
                val chosen = association != null && (association == selectedId || association == uploaded || image.id == uploaded)
                val photoLabel = if (image.cover) appText(Res.string.selling_variant_photo_cover)
                else appText(Res.string.selling_variant_photo_option).replace("{number}", (index + 1).toString())
                val imagePath = image.thumbnailUrl ?: image.publicUrl
                val preview = rememberPhotoPreview(Triple(image.id, imagePath, snapshot?.revision)) {
                    imagePath?.let { latestActions.loadImage(latestProduct, image.id, it) }
                }
                Row(
                    Modifier.fillMaxWidth().selectable(chosen, enabled = available, role = Role.RadioButton,
                        onClick = { onSelect(image, snapshot?.revision?.takeIf { uploaded != null }) }).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(shape = MaterialTheme.shapes.small, modifier = Modifier.size(56.dp)) {
                        if (preview is PhotoPreviewState.Ready) Image(preview.bitmap, null, contentScale = ContentScale.Crop)
                        else Box(Modifier.size(56.dp))
                    }
                    Text(photoLabel, Modifier.weight(1f))
                    RadioButton(selected = chosen, onClick = null)
                }
            }
            item {
                if (selectedId != null) TextButton(onClick = { onSelect(null, null) }, enabled = available) {
                    Text(appText(Res.string.selling_variant_photo_remove))
                }
                TextButton(onClick = onDismiss, enabled = !uploading && !writingDraft) {
                    Text(appText(Res.string.catalog_editor_cancel))
                }
            }
        }
    }
}
