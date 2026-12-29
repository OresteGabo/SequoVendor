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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.catalog.CatalogApprovedReference
import dev.orestegabo.sequovendor.core.catalog.CatalogGalleryImage
import dev.orestegabo.sequovendor.core.catalog.CatalogProductGallery
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import kotlinx.coroutines.launch
import sequovendor.shared.generated.resources.*
import kotlin.time.Instant

internal data class CatalogGalleryActions(
    val load: suspend (CatalogProduct) -> ApiResult<CatalogProductGallery>,
    val save: suspend (CatalogProduct, Long, List<String>, String?) -> ApiResult<CatalogProductGallery>,
    val selectReference: suspend (CatalogProduct, Long, String) -> ApiResult<CatalogProductGallery>,
    val loadImage: suspend (CatalogProduct, String, String) -> ByteArray?,
    val appendCameraPhoto: (suspend (CatalogProduct, PendingCameraPhoto, (dev.orestegabo.sequovendor.core.catalog.MediaUploadProgress) -> Unit) -> ApiResult<CatalogProductGallery>)? = null,
)

internal data class PendingCameraPhoto(val capture: CatalogCameraResult.Captured, val expectedRevision: Long?)

internal enum class CatalogGalleryMode { Gallery, ApprovedReferences }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CatalogGallerySheet(
    product: CatalogProduct,
    actions: CatalogGalleryActions,
    mode: CatalogGalleryMode,
    onSaving: (CatalogProduct) -> Unit,
    onSaved: (CatalogProductGallery) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentActions by rememberUpdatedState(actions)
    val currentProduct by rememberUpdatedState(product)
    var confirmed by remember { mutableStateOf<CatalogProductGallery?>(null) }
    var stagedIds by remember { mutableStateOf(emptyList<String>()) }
    var stagedCover by remember { mutableStateOf<String?>(null) }
    var selectedReference by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var requiresRefresh by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<ApiFailure?>(null) }
    var reload by remember { mutableStateOf(0) }
    val isReferencePicker = mode == CatalogGalleryMode.ApprovedReferences
    fun applyConfirmed(gallery: CatalogProductGallery) {
        confirmed = gallery
        stagedIds = gallery.images.map { it.id }
        stagedCover = gallery.coverId
        selectedReference = null
        requiresRefresh = false
    }

    LaunchedEffect(product.id, reload) {
        loading = true
        failure = null
        try {
            when (val result = currentActions.load(currentProduct)) {
                is ApiResult.Success -> applyConfirmed(result.value)
                is ApiResult.Failure -> {
                    failure = result.error
                    requiresRefresh = true
                }
            }
        } finally {
            loading = false
        }
    }

    val snapshot = confirmed
    val galleryList = rememberLazyListState()
    LaunchedEffect(failure) {
        if (failure != null) galleryList.scrollToItem(0)
    }
    val imageById = remember(snapshot) { snapshot?.images.orEmpty().associateBy { it.id } }
    val approvedReferences = remember(snapshot) {
        snapshot?.approvedReferences.orEmpty().filter {
            it.source == "GenericCatalogReference" && it.moderationStatus.equals("Approved", ignoreCase = true)
        }
    }
    val changed = snapshot != null && (stagedCover != snapshot.coverId || stagedIds != snapshot.images.map { it.id })
    val canEdit = !loading && !saving && !requiresRefresh
    val hasValidSelection = if (isReferencePicker) {
        approvedReferences.any { it.id == selectedReference }
    } else changed

    fun save() {
        if (!canEdit || snapshot == null || !hasValidSelection) return
        val before = currentProduct
        val reference = selectedReference
        saving = true
        failure = null
        onSaving(before)
        scope.launch {
            try {
                val result = if (isReferencePicker && reference != null) {
                    currentActions.selectReference(before, snapshot.revision, reference)
                } else {
                    currentActions.save(before, snapshot.revision, stagedIds, stagedCover)
                }
                when (result) {
                    is ApiResult.Success -> {
                        applyConfirmed(result.value)
                        onSaved(result.value)
                        onDismiss()
                    }
                    is ApiResult.Failure -> {
                        failure = result.error
                        requiresRefresh = result.error.statusCode == 409 ||
                            result.error.code == "catalog_gallery_stale" ||
                            result.error.code == "catalog_gallery_reference_unavailable"
                    }
                }
            } finally {
                saving = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !saving || it != SheetValue.Hidden },
        ),
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.86f)
                .padding(start = SequoDesign.ScreenGutter, end = SequoDesign.ScreenGutter, top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f).then(if (isReferencePicker) Modifier.selectableGroup() else Modifier),
                state = galleryList,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                failure?.let { error ->
                    item {
                        VendorInlineError(galleryError(error), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                        if (requiresRefresh) {
                            SequoOutlineButton(onClick = { reload++ }, enabled = !loading && !saving, modifier = Modifier.fillMaxWidth()) {
                                Text(appText(Res.string.catalog_gallery_reload))
                            }
                        }
                    }
                }
                item {
                    Text(
                        appText(if (isReferencePicker) Res.string.catalog_gallery_reference_title else Res.string.catalog_gallery_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                item {
                    Text(
                        appText(if (isReferencePicker) Res.string.catalog_gallery_reference_hint else Res.string.catalog_gallery_order_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (loading || saving) item {
                    VendorLoadingIndicator(
                        appText(if (saving) Res.string.catalog_gallery_saving else Res.string.catalog_gallery_loading),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (snapshot != null && isReferencePicker && approvedReferences.isEmpty()) {
                    item { Text(appText(Res.string.catalog_gallery_no_references)) }
                } else if (snapshot != null && isReferencePicker) {
                    itemsIndexed(approvedReferences, key = { _, reference -> reference.id }) { _, reference ->
                        ApprovedReferenceRow(
                            product = product,
                            reference = reference,
                            selected = selectedReference == reference.id,
                            enabled = canEdit,
                            loadImage = actions.loadImage,
                            onSelect = { selectedReference = reference.id },
                        )
                    }
                } else if (snapshot != null && stagedIds.isEmpty()) {
                    item { Text(appText(Res.string.catalog_gallery_empty)) }
                } else if (snapshot != null) {
                    itemsIndexed(stagedIds, key = { _, id -> id }) { index, id ->
                        val image = imageById.getValue(id)
                        val firstMovableIndex = if (stagedCover == null) 0 else 1
                        GalleryImageRow(
                            product = product,
                            image = image,
                            version = snapshot.revision,
                            index = index,
                            cover = stagedCover == id,
                            enabled = canEdit,
                            canMoveUp = index > firstMovableIndex,
                            canMoveDown = index in firstMovableIndex until stagedIds.lastIndex,
                            loadImage = actions.loadImage,
                            moveUp = { stagedIds = stagedIds.moveImage(index, index - 1) },
                            moveDown = { stagedIds = stagedIds.moveImage(index, index + 1) },
                            setCover = {
                                stagedCover = id
                                stagedIds = listOf(id) + stagedIds.filterNot { it == id }
                            },
                            remove = {
                                if (stagedCover == id) stagedCover = null
                                stagedIds = stagedIds.filterNot { it == id }
                            },
                        )
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                val compact = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.4f
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = if (compact) 1 else 2,
                ) {
                    SequoOutlineButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.weight(1f)) {
                        Text(appText(Res.string.catalog_editor_cancel))
                    }
                    SequoActionButton(onClick = ::save, enabled = canEdit && hasValidSelection, modifier = Modifier.weight(1f)) {
                        Text(appText(if (isReferencePicker) Res.string.catalog_gallery_use_reference else Res.string.catalog_gallery_save))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalleryImageRow(
    product: CatalogProduct,
    image: CatalogGalleryImage,
    version: Long,
    index: Int,
    cover: Boolean,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    loadImage: suspend (CatalogProduct, String, String) -> ByteArray?,
    moveUp: () -> Unit,
    moveDown: () -> Unit,
    setCover: () -> Unit,
    remove: () -> Unit,
) {
    val position = index + 1
    val title = appText(Res.string.catalog_gallery_position).replace("{position}", position.toString())
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CatalogThumbnail(listOf(product.id, image.id, image.publicUrl, version)) {
                    if (image.moderationStatus.equals("Approved", ignoreCase = true)) {
                        image.publicUrl?.let { source -> loadImage(product, image.id, source) }
                    } else null
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        galleryTrustLabel(image.source, image.moderationStatus, image.cameraVerified),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    image.catalogImageId?.let { GalleryReferenceId(it) }
                    if (image.cameraVerified) {
                        image.capturedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }?.let { instant ->
                            Text(
                                appText(Res.string.catalog_photo_capture_when).replace("{age}", catalogAge(instant)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (cover) VendorStatusBadge(appText(Res.string.catalog_gallery_cover), VendorStatusTone.Active)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = moveUp, enabled = enabled && canMoveUp) {
                    Icon(Icons.Filled.ArrowUpward, appText(Res.string.catalog_gallery_move_up).replace("{position}", position.toString()))
                }
                IconButton(onClick = moveDown, enabled = enabled && canMoveDown) {
                    Icon(Icons.Filled.ArrowDownward, appText(Res.string.catalog_gallery_move_down).replace("{position}", position.toString()))
                }
                if (!cover && image.coverEligible) {
                    TextButton(onClick = setCover, enabled = enabled) {
                        Text(appText(Res.string.catalog_gallery_set_cover).replace("{position}", position.toString()))
                    }
                }
                TextButton(onClick = remove, enabled = enabled) {
                    Text(appText(Res.string.catalog_gallery_remove).replace("{position}", position.toString()))
                }
            }
        }
    }
}

@Composable
private fun ApprovedReferenceRow(
    product: CatalogProduct,
    reference: CatalogApprovedReference,
    selected: Boolean,
    enabled: Boolean,
    loadImage: suspend (CatalogProduct, String, String) -> ByteArray?,
    onSelect: () -> Unit,
) {
    VendorCard {
        Row(
            Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CatalogThumbnail(listOf(product.id, reference.id, reference.publicUrl)) {
                loadImage(product, reference.id, reference.publicUrl)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(galleryTrustLabel(reference.source, reference.moderationStatus), style = MaterialTheme.typography.titleSmall)
                GalleryReferenceId(reference.id)
            }
            RadioButton(selected = selected, enabled = enabled, onClick = null)
        }
    }
}

@Composable
private fun GalleryReferenceId(id: String) {
    Text(appText(Res.string.catalog_gallery_reference_id).replace("{id}", id), style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun CatalogThumbnail(
    requestKey: Any,
    modifier: Modifier = Modifier.size(72.dp),
    load: suspend () -> ByteArray?,
) {
    val preview = rememberPhotoPreview(requestKey, load)
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = SequoDesign.ControlShape,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (preview is PhotoPreviewState.Ready) {
                Image(preview.bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun galleryTrustLabel(source: String, moderation: String, cameraVerified: Boolean = false): String =
    appText(when {
        !moderation.equals("Approved", ignoreCase = true) -> Res.string.catalog_gallery_photo_unverified
        source == "LiveCamera" && cameraVerified -> Res.string.catalog_camera_verified
        source == "GenericCatalogReference" -> Res.string.catalog_gallery_approved_reference
        source == "SequoManaged" -> Res.string.catalog_gallery_managed_photo
        else -> Res.string.catalog_gallery_approved_image
    })

@Composable
private fun galleryError(error: ApiFailure): String = when (error.code) {
    "catalog_gallery_stale" -> appText(Res.string.catalog_gallery_stale)
    "catalog_gallery_invalid", "catalog_gallery_media_ineligible" -> appText(Res.string.catalog_gallery_media_rejected)
    "catalog_gallery_photo_required" -> appText(Res.string.catalog_gallery_photo_required)
    "catalog_gallery_reference_unavailable" -> appText(Res.string.catalog_gallery_reference_unavailable)
    else -> if (error.statusCode == 409) appText(Res.string.catalog_gallery_stale) else appText(error.userMessage)
}

private fun List<String>.moveImage(from: Int, to: Int): List<String> =
    toMutableList().apply { add(to, removeAt(from)) }
