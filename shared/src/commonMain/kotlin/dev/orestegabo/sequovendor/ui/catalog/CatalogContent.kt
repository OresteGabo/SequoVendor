package dev.orestegabo.sequovendor.ui.catalog

import dev.orestegabo.sequovendor.ui.components.SequoEmptyState
import dev.orestegabo.sequovendor.ui.components.EmptyStateVisual
import dev.orestegabo.sequovendor.ui.components.VendorChip
import dev.orestegabo.sequovendor.ui.components.VendorConfirmedMessage
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import sequovendor.shared.generated.resources.catalog_empty_title
import sequovendor.shared.generated.resources.catalog_empty_detail
import sequovendor.shared.generated.resources.catalog_filtered_empty_title
import sequovendor.shared.generated.resources.catalog_reset_filters
import sequovendor.shared.generated.resources.catalog_subcategory_choose
import sequovendor.shared.generated.resources.catalog_subcategory_none
import sequovendor.shared.generated.resources.catalog_listing_category_required
import sequovendor.shared.generated.resources.catalog_listing_advanced
import sequovendor.shared.generated.resources.catalog_listing_advanced_hide
import sequovendor.shared.generated.resources.catalog_listing_setup_options
import sequovendor.shared.generated.resources.catalog_listing_pack_quantity
import sequovendor.shared.generated.resources.catalog_listing_pack_invalid
import sequovendor.shared.generated.resources.catalog_listing_pack_hint
import sequovendor.shared.generated.resources.catalog_listing_kind_mismatch
import sequovendor.shared.generated.resources.catalog_listing_options_mismatch
import sequovendor.shared.generated.resources.catalog_listing_publication_blocked
import sequovendor.shared.generated.resources.catalog_listing_archive
import sequovendor.shared.generated.resources.catalog_listing_archive_detail
import sequovendor.shared.generated.resources.catalog_listing_required_choices
import sequovendor.shared.generated.resources.catalog_listing_shop_blocked
import sequovendor.shared.generated.resources.catalog_listing_food_options_blocked
import sequovendor.shared.generated.resources.catalog_listing_measurement_blocked
import sequovendor.shared.generated.resources.catalog_listing_size_color_blocked
import sequovendor.shared.generated.resources.catalog_listing_preparation_note_blocked
import sequovendor.shared.generated.resources.selling_options_title
import sequovendor.shared.generated.resources.catalog_editor_food_title
import sequovendor.shared.generated.resources.catalog_editor_publish_hint

import androidx.compose.runtime.saveable.rememberSaveable
import dev.orestegabo.sequo.design.SequoDesign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import dev.orestegabo.sequo.design.SequoActionButton as Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import dev.orestegabo.sequo.design.SequoOutlineButton as OutlinedButton
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import dev.orestegabo.sequovendor.core.catalog.CatalogListFilter
import dev.orestegabo.sequovendor.core.catalog.CatalogProductReference
import dev.orestegabo.sequovendor.core.catalog.CatalogProductGallery
import dev.orestegabo.sequovendor.core.catalog.VendorPhotoDrafts
import dev.orestegabo.sequovendor.core.catalog.filterCatalogProducts
import dev.orestegabo.sequovendor.core.catalog.hasUnavailableRequiredOptions
import dev.orestegabo.sequovendor.core.catalog.isDraft
import dev.orestegabo.sequovendor.core.catalog.isMissingPhoto
import sequovendor.shared.generated.resources.catalog_shared_selected
import sequovendor.shared.generated.resources.catalog_shared_unlink
import sequovendor.shared.generated.resources.catalog_shared_unavailable
import sequovendor.shared.generated.resources.catalog_shared_none
import sequovendor.shared.generated.resources.catalog_shared_loading
import sequovendor.shared.generated.resources.catalog_essentials_choose
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error as accessibilityError
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import sequovendor.shared.generated.resources.catalog_editor_name_required
import sequovendor.shared.generated.resources.catalog_editor_price_required
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.core.catalog.CatalogDraftState
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailabilityWriteResult
import dev.orestegabo.sequovendor.core.catalog.CatalogOptionsWriteResult
import dev.orestegabo.sequovendor.core.catalog.CatalogVariantMatrixRequest
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.model.CatalogCategory
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.formatCfaOrDash
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.Res
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlin.time.Clock
import kotlin.time.Instant
import sequovendor.shared.generated.resources.catalog_standard_product
import sequovendor.shared.generated.resources.catalog_photo_pending
import sequovendor.shared.generated.resources.catalog_photo_save_offer_first
import sequovendor.shared.generated.resources.catalog_photo_attached
import sequovendor.shared.generated.resources.catalog_add
import sequovendor.shared.generated.resources.catalog_camera_verified
import sequovendor.shared.generated.resources.catalog_category_all
import sequovendor.shared.generated.resources.catalog_empty
import sequovendor.shared.generated.resources.catalog_edit
import sequovendor.shared.generated.resources.catalog_editor_availability
import sequovendor.shared.generated.resources.catalog_availability_title
import sequovendor.shared.generated.resources.catalog_availability_listing
import sequovendor.shared.generated.resources.catalog_availability_activate
import sequovendor.shared.generated.resources.catalog_availability_deactivate
import sequovendor.shared.generated.resources.catalog_availability_listing_hint
import sequovendor.shared.generated.resources.catalog_availability_set_out_of_stock
import sequovendor.shared.generated.resources.catalog_availability_set_in_stock
import sequovendor.shared.generated.resources.catalog_availability_stock_hint
import sequovendor.shared.generated.resources.catalog_availability_stale
import sequovendor.shared.generated.resources.catalog_availability_invalid
import sequovendor.shared.generated.resources.catalog_availability_saving
import sequovendor.shared.generated.resources.catalog_in_stock
import sequovendor.shared.generated.resources.catalog_editor_bargaining
import sequovendor.shared.generated.resources.catalog_editor_bargaining_agreements
import sequovendor.shared.generated.resources.catalog_editor_bargaining_disabled
import sequovendor.shared.generated.resources.catalog_editor_bargaining_eligibility
import sequovendor.shared.generated.resources.catalog_editor_bargaining_enabled
import sequovendor.shared.generated.resources.catalog_editor_bargaining_floor
import sequovendor.shared.generated.resources.catalog_editor_bargaining_floor_clear
import sequovendor.shared.generated.resources.catalog_editor_bargaining_floor_help
import sequovendor.shared.generated.resources.catalog_editor_bargaining_floor_invalid
import sequovendor.shared.generated.resources.catalog_editor_bargaining_local_note
import sequovendor.shared.generated.resources.catalog_editor_bargaining_no_price_range
import sequovendor.shared.generated.resources.catalog_editor_bargaining_open_threads
import sequovendor.shared.generated.resources.catalog_editor_bargaining_saved
import sequovendor.shared.generated.resources.catalog_editor_bargaining_title
import sequovendor.shared.generated.resources.catalog_editor_bulky
import sequovendor.shared.generated.resources.catalog_editor_delivery_attributes
import sequovendor.shared.generated.resources.catalog_editor_delivery_weight_hint
import sequovendor.shared.generated.resources.catalog_editor_cancel
import sequovendor.shared.generated.resources.catalog_editor_category
import sequovendor.shared.generated.resources.catalog_editor_detail
import sequovendor.shared.generated.resources.catalog_editor_name
import sequovendor.shared.generated.resources.catalog_editor_original_price
import sequovendor.shared.generated.resources.catalog_editor_price
import sequovendor.shared.generated.resources.catalog_editor_save
import sequovendor.shared.generated.resources.catalog_editor_save_draft
import sequovendor.shared.generated.resources.catalog_editor_saved_local
import sequovendor.shared.generated.resources.catalog_editor_saved_server
import sequovendor.shared.generated.resources.catalog_local_draft_badge
import sequovendor.shared.generated.resources.catalog_editor_subcategory
import sequovendor.shared.generated.resources.catalog_editor_title
import sequovendor.shared.generated.resources.catalog_editor_unit_weight
import sequovendor.shared.generated.resources.catalog_editor_weight_invalid
import sequovendor.shared.generated.resources.catalog_filter_all
import sequovendor.shared.generated.resources.catalog_age_days
import sequovendor.shared.generated.resources.catalog_age_hours
import sequovendor.shared.generated.resources.catalog_age_just_now
import sequovendor.shared.generated.resources.catalog_age_minutes
import sequovendor.shared.generated.resources.catalog_cached_catalog
import sequovendor.shared.generated.resources.catalog_cached_drafts
import sequovendor.shared.generated.resources.catalog_filter_active_products
import sequovendor.shared.generated.resources.catalog_filter_drafts
import sequovendor.shared.generated.resources.catalog_filter_inactive
import sequovendor.shared.generated.resources.catalog_filter_missing_photo
import sequovendor.shared.generated.resources.catalog_filter_out_of_stock
import sequovendor.shared.generated.resources.catalog_last_refreshed
import sequovendor.shared.generated.resources.catalog_loading
import sequovendor.shared.generated.resources.catalog_missing_photo
import sequovendor.shared.generated.resources.catalog_needs_photo
import sequovendor.shared.generated.resources.catalog_options_unavailable
import sequovendor.shared.generated.resources.catalog_out_of_stock
import sequovendor.shared.generated.resources.catalog_product_missing
import sequovendor.shared.generated.resources.catalog_product_reference
import sequovendor.shared.generated.resources.catalog_refresh
import sequovendor.shared.generated.resources.catalog_refresh_short
import sequovendor.shared.generated.resources.catalog_refreshing
import sequovendor.shared.generated.resources.catalog_search
import sequovendor.shared.generated.resources.catalog_status_active
import sequovendor.shared.generated.resources.catalog_status_archived
import sequovendor.shared.generated.resources.catalog_status_draft
import sequovendor.shared.generated.resources.catalog_status_inactive
import sequovendor.shared.generated.resources.catalog_status_paused
import sequovendor.shared.generated.resources.catalog_stock
import sequovendor.shared.generated.resources.catalog_category_choose
import sequovendor.shared.generated.resources.catalog_category_load_failed
import sequovendor.shared.generated.resources.catalog_category_none
import sequovendor.shared.generated.resources.catalog_editor_available_for_sale
import sequovendor.shared.generated.resources.catalog_editor_create_pending
import sequovendor.shared.generated.resources.catalog_editor_create_retry
import sequovendor.shared.generated.resources.catalog_editor_description_invalid
import sequovendor.shared.generated.resources.catalog_editor_discard_draft
import sequovendor.shared.generated.resources.catalog_editor_discard_draft_detail
import sequovendor.shared.generated.resources.catalog_editor_draft_discarded
import sequovendor.shared.generated.resources.catalog_editor_draft_existing
import sequovendor.shared.generated.resources.catalog_editor_draft_media
import sequovendor.shared.generated.resources.catalog_editor_draft_unpublished
import sequovendor.shared.generated.resources.catalog_editor_invalid
import sequovendor.shared.generated.resources.catalog_editor_name_invalid
import sequovendor.shared.generated.resources.catalog_editor_option_hint
import sequovendor.shared.generated.resources.catalog_editor_preparation_guidance
import sequovendor.shared.generated.resources.catalog_editor_preparation_guidance_help
import sequovendor.shared.generated.resources.catalog_editor_preparation_guidance_note_help
import sequovendor.shared.generated.resources.catalog_editor_option_hint_invalid
import sequovendor.shared.generated.resources.catalog_editor_price_invalid
import sequovendor.shared.generated.resources.catalog_editor_refresh_offer
import sequovendor.shared.generated.resources.catalog_editor_review_latest
import sequovendor.shared.generated.resources.catalog_editor_review_note
import sequovendor.shared.generated.resources.catalog_editor_stale
import sequovendor.shared.generated.resources.catalog_editor_subcategory_invalid
import sequovendor.shared.generated.resources.catalog_editor_use_reviewed
import sequovendor.shared.generated.resources.catalog_pending_create_badge
import sequovendor.shared.generated.resources.catalog_resume_draft
import sequovendor.shared.generated.resources.catalog_review_pending
import sequovendor.shared.generated.resources.first_shop_cancel_jump
import sequovendor.shared.generated.resources.dashboard_stock_pending
import sequovendor.shared.generated.resources.first_shop_pending_editor
import sequovendor.shared.generated.resources.first_shop_preview_product
import sequovendor.shared.generated.resources.first_shop_product_missing

internal sealed interface CatalogEntryRequest {
    data object Add : CatalogEntryRequest
    data object Stock : CatalogEntryRequest
    data class Edit(val productId: String) : CatalogEntryRequest
}

internal data class CatalogEditorTarget(
    val productId: String,
    val draftTargetId: String? = null,
    val creating: Boolean = false,
)

@OptIn(ExperimentalUuidApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun CatalogContent(
    products: List<CatalogProduct>,
    isLoading: Boolean,
    readFailure: ApiFailure?,
    lastLoadedAt: Instant?,
    draftReadFailure: ApiFailure? = null,
    onRefresh: () -> Unit,
    onSaveProduct: (CatalogProduct) -> Unit,
    onSaveDraft: (CatalogProduct) -> Unit,
    onDiscardDraft: (CatalogProduct) -> Unit,
    onRetryCreate: (CatalogProduct) -> Unit,
    loadProductSuggestions: suspend (String) -> List<CatalogProductReference> = { emptyList() },
    loadEssentialProducts: suspend () -> List<CatalogProductReference> = { emptyList() },
    loadCategories: suspend () -> List<CatalogCategory> = { emptyList() },
    requiresClassification: Boolean = true,
    onSaveOptions: ((CatalogProduct, Long, List<CatalogFoodOptionGroup>, CatalogVariantMatrixRequest?) -> Unit)?,
    onAttachPhoto: ((CatalogProduct, PendingCameraPhoto) -> Unit)?,
    photoUpload: CatalogPhotoUpload? = null,
    photoDrafts: VendorPhotoDrafts? = null,
    loadConfirmedPhoto: (suspend (CatalogProduct) -> ByteArray?)? = null,
    saveInProgress: Boolean,
    lastSaveState: CatalogDraftState?,
    saveError: ApiFailure?,
    onClearSaveResult: () -> Unit,
    editorTarget: CatalogEditorTarget?,
    onEditorTargetChange: (CatalogEditorTarget) -> Unit,
    modifier: Modifier = Modifier,
    galleryActions: CatalogGalleryActions? = null,
    optionsWriteResult: CatalogOptionsWriteResult? = null,
    onSetProductActive: ((CatalogProduct, Boolean) -> Unit)? = null,
    onSetProductAvailability: ((CatalogProduct, Boolean) -> Unit)? = null,
    availabilityWriteResult: CatalogAvailabilityWriteResult? = null,
    entryRequest: CatalogEntryRequest? = null,
    onEntryRequestConsumed: (CatalogEntryRequest) -> Unit = {},
    publicPreviewProductIds: Set<String> = emptySet(),
    onPreviewProduct: ((String) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFilter by rememberSaveable { mutableStateOf(CatalogListFilter.All.name) }
    val catalogList = rememberLazyListState()
    val filtersList = rememberLazyListState()
    var taxonomy by remember { mutableStateOf<List<CatalogCategory>?>(null) }
    var taxonomyFailed by remember { mutableStateOf(false) }
    var taxonomyAttempt by remember { mutableStateOf(0) }
    val fetchTaxonomy by rememberUpdatedState(loadCategories)
    LaunchedEffect(taxonomyAttempt) {
        taxonomyFailed = false
        try {
            taxonomy = fetchTaxonomy().distinctBy(CatalogCategory::key)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            taxonomyFailed = true
        }
    }
    val french = LocalAppLanguage.current == AppLanguage.French


    fun openNewProduct() {
        onClearSaveResult()
        onEditorTargetChange(CatalogEditorTarget("local-product-${Uuid.random()}", creating = true))
    }

    fun openProduct(product: CatalogProduct) {
        onClearSaveResult()
        onEditorTargetChange(CatalogEditorTarget(product.id, product.draftTargetId))
    }

    val editorId = editorTarget?.productId
    val editingDraftTarget = editorTarget?.draftTargetId
    val addingProduct = editorTarget?.creating == true
    val requestedProduct = (entryRequest as? CatalogEntryRequest.Edit)?.let { request ->
        products.firstOrNull { it.id == request.productId }?.let { offer ->
            products.firstOrNull { it.draftTargetId == offer.id } ?: offer
        }
    }
    LaunchedEffect(entryRequest, editorId, requestedProduct?.id, saveInProgress) {
        val request = entryRequest ?: return@LaunchedEffect
        if (saveInProgress) return@LaunchedEffect
        if (editorId != null) {
            if (editorId == requestedProduct?.id || request == CatalogEntryRequest.Add && addingProduct) {
                onEntryRequestConsumed(request)
            }
            return@LaunchedEffect
        }
        when (request) {
            CatalogEntryRequest.Add -> openNewProduct()
            CatalogEntryRequest.Stock -> {
                query = ""
                selectedCategory = null
                selectedFilter = CatalogListFilter.OutOfStock.name
                catalogList.requestScrollToItem(0)
                filtersList.requestScrollToItem(CatalogListFilter.OutOfStock.ordinal)
            }
            is CatalogEntryRequest.Edit -> {
                val target = requestedProduct ?: return@LaunchedEffect
                openProduct(target)
            }
        }
        onEntryRequestConsumed(request)
    }

    val screen = modifier.padding(horizontal = SequoDesign.ScreenGutter)
    if (editorId != null) {
        val product = remember(editorId, editingDraftTarget, products, addingProduct) {
            products.firstOrNull { it.id == editorId }
                ?: products.firstOrNull { it.id == editingDraftTarget && it.syncState == CatalogProductSyncState.SERVER_SYNCED }
                ?: if (addingProduct) {
                    CatalogProduct(
                        id = editorId,
                        name = "",
                        status = CatalogProductStatus.INACTIVE,
                        syncState = CatalogProductSyncState.LOCAL_DRAFT,
                    )
                } else {
                    null
                }
        }
        val targetId = product?.draftTargetId ?: product?.takeIf {
            it.syncState == CatalogProductSyncState.SERVER_SYNCED
        }?.id
        val currentOffer = products.firstOrNull {
            it.id == targetId && it.syncState == CatalogProductSyncState.SERVER_SYNCED
        }
        Column(screen.imePadding(), verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap)) {
            if (entryRequest != null) {
                Column(verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap)) {
                    Text(
                        appText(if (entryRequest == CatalogEntryRequest.Stock) Res.string.dashboard_stock_pending else Res.string.first_shop_pending_editor),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = { onEntryRequestConsumed(entryRequest) }) {
                        Text(appText(Res.string.first_shop_cancel_jump))
                    }
                }
            }
            when {
                product != null -> ProductEditorCard(
                    product = product,
                    currentOffer = currentOffer,
                    loadProductSuggestions = loadProductSuggestions,
                    loadEssentialProducts = loadEssentialProducts,
                    taxonomy = taxonomy,
                    requiresClassification = requiresClassification,
                    taxonomyFailed = taxonomyFailed,
                    onReloadTaxonomy = { taxonomyAttempt++ },
                    onSave = onSaveProduct,
                    onSaveDraft = onSaveDraft,
                    onDiscardDraft = onDiscardDraft.takeUnless { addingProduct && products.none { it.id == product.id } },
                    onRetryCreate = onRetryCreate,
                    onSaveOptions = onSaveOptions?.let { save -> { revision, groups, matrix -> save(product, revision, groups, matrix) } },
                    optionsWriteResult = optionsWriteResult,
                    onSetProductActive = onSetProductActive,
                    onSetProductAvailability = onSetProductAvailability,
                    availabilityWriteResult = availabilityWriteResult,
                    onAttachPhoto = onAttachPhoto,
                    photoUpload = photoUpload,
                    photoDrafts = photoDrafts,
                    loadConfirmedPhoto = loadConfirmedPhoto,
                    galleryActions = galleryActions,
                    isSaving = saveInProgress,
                    saveError = saveError,
                    isRefreshing = isLoading,
                    readFailure = readFailure,
                    onRefresh = onRefresh,
                    onClearSaveResult = onClearSaveResult,
                    modifier = Modifier.weight(1f),
                    onPreviewProduct = currentOffer?.id?.takeIf { it in publicPreviewProductIds }
                        ?.let { id -> onPreviewProduct?.let { preview -> { preview(id) } } },
                )
                isLoading -> VendorLoadingIndicator(appText(Res.string.catalog_loading))
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VendorInlineError(appText(readFailure?.userMessage ?: Res.string.catalog_product_missing))
                    OutlinedButton(onClick = onRefresh) { Text(appText(Res.string.catalog_refresh)) }
                }
            }
        }
        return
    }

    val focusManager = LocalFocusManager.current
    val categories = remember(products, selectedCategory) {
        (products.mapNotNull { it.category?.takeIf(String::isNotBlank) } + listOfNotNull(selectedCategory)).distinct().sorted()
    }
    val filter = CatalogListFilter.valueOf(selectedFilter)
    val filteredProducts = remember(products, query, selectedCategory, filter) {
        filterCatalogProducts(products, query, selectedCategory, filter)
    }

    Column(screen.imePadding(), verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = ::openNewProduct,
                enabled = !saveInProgress,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(appText(Res.string.catalog_add), Modifier.padding(start = 6.dp))
            }
            androidx.compose.material3.OutlinedButton(
                onClick = onRefresh,
                enabled = !isLoading,
                modifier = Modifier.weight(1f).heightIn(min = SequoDesign.ControlHeight),
                shape = SequoDesign.ControlShape,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(appText(Res.string.catalog_refresh_short), Modifier.padding(start = 6.dp))
            }
        }
        lastSaveState?.let { state ->
            val message = appText(state.savedLabel())
            if (state == CatalogDraftState.SERVER_SYNCED) {
                VendorConfirmedMessage(message)
            } else {
                Text(
                    message,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (isLoading || readFailure != null || lastLoadedAt != null) {
            CatalogRefreshStatus(
                lastLoadedAt,
                isLoading,
                readFailure,
                hasDrafts = products.any { it.syncState == CatalogProductSyncState.LOCAL_DRAFT },
            )
        }
        draftReadFailure?.let { failure ->
            VendorInlineError(appText(failure.userMessage))
        }
        if (entryRequest is CatalogEntryRequest.Edit && requestedProduct == null && !isLoading) {
            VendorInlineError(appText(Res.string.first_shop_product_missing))
            TextButton(onClick = { onEntryRequestConsumed(entryRequest) }) {
                Text(appText(Res.string.first_shop_cancel_jump))
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = catalogList,
            contentPadding = PaddingValues(bottom = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (products.isNotEmpty()) {
                item(key = "filters") {
                    val searchLabel = appText(Res.string.catalog_search)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it.take(80) },
                            placeholder = { Text(searchLabel, style = MaterialTheme.typography.bodyMedium) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            singleLine = true,
                            shape = SequoDesign.ControlShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = searchLabel },
                        )
                        LazyRow(
                            modifier = Modifier.selectableGroup(),
                            state = filtersList,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(CatalogListFilter.entries, key = { it.name }) { option ->
                                VendorChip(appText(option.label()), filter == option, { selectedFilter = option.name }, shape = CircleShape)
                            }
                        }
                        if (categories.size > 1 || selectedCategory != null) {
                            LazyRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    VendorChip(appText(Res.string.catalog_category_all), selectedCategory == null,
                                        { selectedCategory = null }, shape = CircleShape)
                                }
                                items(categories, key = { it }) { category ->
                                    VendorChip(catalogCategoryLabel(category, taxonomy.orEmpty().categoryFor(category), french).orEmpty(),
                                        selectedCategory == category, { selectedCategory = category }, shape = CircleShape)
                                }
                            }
                        }
                    }
                }
            }
            when {
                !isLoading && readFailure == null && products.isEmpty() -> item(key = "empty-catalog") {
                    SequoEmptyState(
                        visual = EmptyStateVisual.Catalog,
                        title = appText(Res.string.catalog_empty_title),
                        detail = appText(Res.string.catalog_empty_detail),
                    )
                }
                products.isNotEmpty() && filteredProducts.isEmpty() -> item(key = "empty-results") {
                    SequoEmptyState(
                        visual = EmptyStateVisual.Search,
                        title = appText(Res.string.catalog_filtered_empty_title),
                        detail = appText(Res.string.catalog_empty),
                        actionLabel = appText(Res.string.catalog_reset_filters),
                        onAction = {
                            query = ""
                            selectedCategory = null
                            selectedFilter = CatalogListFilter.All.name
                        },
                        compact = true,
                    )
                }
            }
            items(filteredProducts, key = { "product-${it.id}" }) { product ->
                val draft = products.firstOrNull { it.draftTargetId == product.id }
                ProductCard(
                    product = product,
                    category = taxonomy.orEmpty().categoryFor(product.category),
                    hasEditDraft = draft != null,
                    loadThumbnail = galleryActions?.let { gallery ->
                        { source -> gallery.loadImage(product, product.id, source) }
                    },
                    onEdit = { if (!saveInProgress) openProduct(draft ?: product) },
                )
            }
        }
    }
}

@Composable
private fun CatalogRefreshStatus(lastLoadedAt: Instant?, isLoading: Boolean, readFailure: ApiFailure?, hasDrafts: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        if (isLoading) {
            val label = if (lastLoadedAt == null) Res.string.catalog_loading else Res.string.catalog_refreshing
            VendorLoadingIndicator(appText(label))
        }
        readFailure?.let { VendorInlineError(appText(it.userMessage)) }
        val update = when {
            lastLoadedAt != null -> {
                val label = if (readFailure == null) Res.string.catalog_last_refreshed else Res.string.catalog_cached_catalog
                appText(label).replace("{age}", catalogAge(lastLoadedAt))
            }
            readFailure != null && hasDrafts -> appText(Res.string.catalog_cached_drafts)
            else -> null
        }
        update?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun catalogAge(loadedAt: Instant): String {
    val now by produceState(Clock.System.now(), loadedAt) {
        while (true) {
            value = Clock.System.now()
            delay(30_000)
        }
    }
    val minutes = (now - loadedAt).inWholeMinutes.coerceAtLeast(0)
    return when {
        minutes == 0L -> appText(Res.string.catalog_age_just_now)
        minutes < 60 -> appText(Res.string.catalog_age_minutes).replace("{value}", minutes.toString())
        minutes < 1_440 -> appText(Res.string.catalog_age_hours).replace("{value}", (minutes / 60).toString())
        else -> appText(Res.string.catalog_age_days).replace("{value}", (minutes / 1_440).toString())
    }
}

internal fun CatalogProduct.photoStatusLabel() = when {
    isMissingPhoto() -> if (photoRequired) Res.string.catalog_needs_photo else Res.string.catalog_missing_photo
    cameraVerified -> Res.string.catalog_camera_verified
    else -> Res.string.catalog_photo_attached
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductCard(
    product: CatalogProduct,
    category: CatalogCategory?,
    hasEditDraft: Boolean,
    loadThumbnail: (suspend (String) -> ByteArray?)?,
    onEdit: () -> Unit,
) {
    val french = LocalAppLanguage.current == AppLanguage.French
    val localDraft = product.syncState == CatalogProductSyncState.LOCAL_DRAFT
    val status = if (product.isDraft()) CatalogProductStatus.DRAFT else product.status
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val thumbnail = product.thumbnailUrl
                if (!localDraft && loadThumbnail != null && !thumbnail.isNullOrBlank()) {
                    GalleryThumbnail(listOf(product.id, product.revision, thumbnail)) { loadThumbnail(thumbnail) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(product.name, modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(product.priceCfa.formatCfaOrDash(), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary)
                    val categoryLabel = catalogCategoryLabel(product.category, category, french)
                    val childLabel = category?.subcategories?.firstOrNull { it.matches(product.subcategory) }
                        ?.displayTitle(french) ?: product.subcategory
                    val reference = product.merchantReference?.takeIf(String::isNotBlank)?.let {
                        appText(Res.string.catalog_product_reference).replace("{reference}", it)
                    }
                    val details = listOfNotNull(categoryLabel, childLabel, reference)
                        .filter(String::isNotBlank).distinct().joinToString(" · ")
                    if (details.isNotEmpty()) {
                        Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VendorStatusBadge(
                    when {
                        product.pendingCreate -> appText(Res.string.catalog_pending_create_badge)
                        localDraft && status == CatalogProductStatus.DRAFT -> appText(Res.string.catalog_local_draft_badge)
                        else -> status.label()
                    },
                    when (status) {
                        CatalogProductStatus.ACTIVE -> VendorStatusTone.Active
                        CatalogProductStatus.INACTIVE, CatalogProductStatus.PAUSED -> VendorStatusTone.Attention
                        else -> VendorStatusTone.Neutral
                    },
                    icon = Icons.Filled.Check.takeIf { status == CatalogProductStatus.ACTIVE },
                )
                if (!product.isDraft()) {
                    VendorStatusBadge(
                        appText(product.stockLabel()),
                        if (product.outOfStock) VendorStatusTone.Attention else VendorStatusTone.Active,
                    )
                }
                VendorStatusBadge(
                    appText(product.photoStatusLabel()),
                    when {
                        product.isMissingPhoto() -> VendorStatusTone.Attention
                        product.cameraVerified -> VendorStatusTone.Active
                        else -> VendorStatusTone.Neutral
                    },
                    icon = Icons.Filled.Check.takeIf { product.cameraVerified && !product.isMissingPhoto() },
                )
            }
            if (!product.outOfStock && product.hasUnavailableRequiredOptions()) {
                Text(appText(Res.string.catalog_options_unavailable), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onEdit) {
                Text(appText(when {
                    product.pendingCreate -> Res.string.catalog_review_pending
                    localDraft || hasEditDraft -> Res.string.catalog_resume_draft
                    else -> Res.string.catalog_edit
                }))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null,
                    modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
        }
    }
}

@Composable
private fun catalogCategoryLabel(value: String?, category: CatalogCategory?, french: Boolean): String? =
    category?.displayTitle(french) ?: if (value == CatalogProductKind.GenericSealedItem.name) {
        appText(Res.string.catalog_standard_product)
    } else {
        value
    }

private enum class CatalogEditorField {
    Name, Detail, Category, Subcategory, OptionHint, Price, OriginalPrice, Weight, PackQuantity, BargainingFloor
}

@Composable
private fun ProductEditorCard(
    product: CatalogProduct,
    currentOffer: CatalogProduct?,
    loadProductSuggestions: suspend (String) -> List<CatalogProductReference>,
    loadEssentialProducts: suspend () -> List<CatalogProductReference>,
    taxonomy: List<CatalogCategory>?,
    requiresClassification: Boolean,
    taxonomyFailed: Boolean,
    onReloadTaxonomy: () -> Unit,
    onSave: (CatalogProduct) -> Unit,
    onSaveDraft: (CatalogProduct) -> Unit,
    onDiscardDraft: ((CatalogProduct) -> Unit)?,
    onRetryCreate: (CatalogProduct) -> Unit,
    onSaveOptions: ((Long, List<CatalogFoodOptionGroup>, CatalogVariantMatrixRequest?) -> Unit)?,
    optionsWriteResult: CatalogOptionsWriteResult?,
    onSetProductActive: ((CatalogProduct, Boolean) -> Unit)?,
    onSetProductAvailability: ((CatalogProduct, Boolean) -> Unit)?,
    availabilityWriteResult: CatalogAvailabilityWriteResult?,
    onAttachPhoto: ((CatalogProduct, PendingCameraPhoto) -> Unit)?,
    photoUpload: CatalogPhotoUpload?,
    photoDrafts: VendorPhotoDrafts?,
    loadConfirmedPhoto: (suspend (CatalogProduct) -> ByteArray?)?,
    galleryActions: CatalogGalleryActions?,
    isSaving: Boolean,
    saveError: ApiFailure?,
    isRefreshing: Boolean,
    readFailure: ApiFailure?,
    onRefresh: () -> Unit,
    onClearSaveResult: () -> Unit,
    onPreviewProduct: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (product.pendingCreate) {
        Column(modifier.verticalScroll(rememberScrollState())) {
            PendingProductCreate(product, isSaving, saveError, onRetry = { onRetryCreate(product) })
        }
        return
    }

    val isLocalDraft = product.syncState == CatalogProductSyncState.LOCAL_DRAFT
    val isNewOffer = isLocalDraft && product.draftTargetId == null
    var expectedRevision by rememberSaveable(product.id) { mutableStateOf(product.revision) }
    var offerBeforePhotoChange by remember(product.id) { mutableStateOf<CatalogProduct?>(null) }
    var offerBeforeAvailabilityChange by remember(product.id) { mutableStateOf<CatalogProduct?>(null) }
    var galleryMode by remember(product.id) { mutableStateOf<CatalogGalleryMode?>(null) }
    var confirmedGallery by remember(product.id) { mutableStateOf<CatalogProductGallery?>(null) }
    var reviewedOffer by remember(product.id) { mutableStateOf<CatalogProduct?>(null) }
    var confirmDiscard by remember(product.id) { mutableStateOf(false) }
    var confirmArchive by remember(product.id) { mutableStateOf(false) }
    var categoryPickerOpen by remember(product.id) { mutableStateOf(false) }
    var subcategoryPickerOpen by remember(product.id) { mutableStateOf(false) }
    var advancedOpen by rememberSaveable(product.id) { mutableStateOf(false) }
    var customizationOpen by rememberSaveable(product.id) { mutableStateOf(false) }
    var essentialsOpen by remember(product.id) { mutableStateOf(false) }

    val offerRevision = currentOffer?.revision
    val photoReceipt = photoUpload?.takeIf { it.productId == currentOffer?.id && !it.uploading && it.failure == null }
    val confirmedMediaRevision = photoReceipt?.confirmedRevision
    LaunchedEffect(confirmedMediaRevision, photoReceipt?.completedCaptureAt, currentOffer?.revision) {
        val before = offerBeforePhotoChange ?: return@LaunchedEffect
        val after = currentOffer ?: return@LaunchedEffect
        if (confirmedMediaRevision == null && photoReceipt?.completedCaptureAt == null) return@LaunchedEffect
        if (confirmedMediaRevision != null && confirmedMediaRevision != after.revision) return@LaunchedEffect
        if (before.revision == expectedRevision && before.withoutPhotoRevision() == after.withoutPhotoRevision()) {
            expectedRevision = after.revision
        }
        offerBeforePhotoChange = null
    }
    val optionsReceipt = optionsWriteResult?.takeIf { it.productId == currentOffer?.id && it.error == null }
    LaunchedEffect(optionsReceipt, offerRevision) {
        val confirmed = optionsReceipt?.confirmedRevision ?: return@LaunchedEffect
        if (confirmed == offerRevision && optionsReceipt.reviewedRevision == expectedRevision) {
            expectedRevision = confirmed
        }
    }
    val availabilityReceipt = availabilityWriteResult?.takeIf { it.productId == currentOffer?.id }
    LaunchedEffect(availabilityReceipt, offerRevision) {
        val before = offerBeforeAvailabilityChange ?: return@LaunchedEffect
        val after = currentOffer ?: return@LaunchedEffect
        val result = availabilityReceipt?.takeIf { it.reviewedRevision == before.revision } ?: return@LaunchedEffect
        if (result.confirmedRevision != null && result.confirmedRevision == after.revision &&
            before.revision == expectedRevision && before.withoutAvailabilityRevision() == after.withoutAvailabilityRevision()
        ) {
            expectedRevision = result.confirmedRevision
        }
        offerBeforeAvailabilityChange = null
    }

    val currentOfferChanged = !isNewOffer && offerRevision != null && offerRevision != expectedRevision
    val saveConflict = !isNewOffer && (saveError?.statusCode == 409 || saveError?.statusCode == 412)
    val mustReview = !isNewOffer && (currentOfferChanged || saveConflict || expectedRevision == null)
    val mayReview = currentOfferChanged && !isRefreshing && readFailure == null && !isSaving

    val initialStatusName = rememberSaveable(product.id) { (product.draftOfferStatus ?: product.status).name }
    val currentStatus = CatalogProductStatus.valueOf(initialStatusName)
    var selectedKind by rememberSaveable(product.id) { mutableStateOf(product.kind.name) }
    val kind = CatalogProductKind.valueOf(selectedKind)
    var name by rememberSaveable(product.id) { mutableStateOf(product.name) }
    var encodedReference by rememberSaveable(product.id) {
        mutableStateOf(product.productReference?.let { defaultNetworkJson.encodeToString(CatalogProductReference.serializer(), it) })
    }
    val sharedReference = remember(encodedReference) {
        encodedReference?.let { defaultNetworkJson.decodeFromString(CatalogProductReference.serializer(), it) }
    }
    var referenceCleared by rememberSaveable(product.id) { mutableStateOf(product.sharedReferenceCleared) }
    var showSuggestions by rememberSaveable(product.id) { mutableStateOf(false) }
    var category by rememberSaveable(product.id) { mutableStateOf(product.category.orEmpty()) }
    var subcategory by rememberSaveable(product.id) { mutableStateOf(product.subcategory.orEmpty()) }
    var taxonomyReviewed by rememberSaveable(product.id) { mutableStateOf(product.taxonomyReviewed) }
    val selectedTaxonomyCategory = taxonomy.orEmpty().categoryFor(category)
    val french = LocalAppLanguage.current == AppLanguage.French
    var packQuantityInput by rememberSaveable(product.id) { mutableStateOf(product.packQuantity?.toString().orEmpty()) }

    var detail by rememberSaveable(product.id) { mutableStateOf(product.detail.orEmpty()) }
    var optionHint by rememberSaveable(product.id) { mutableStateOf(product.optionHint.orEmpty()) }
    var price by rememberSaveable(product.id) { mutableStateOf(product.priceCfa?.toString().orEmpty()) }
    var originalPrice by rememberSaveable(product.id) { mutableStateOf(product.originalPriceCfa?.toString().orEmpty()) }
    var available by rememberSaveable(product.id) { mutableStateOf(currentStatus == CatalogProductStatus.ACTIVE) }
    var bargainingEnabled by rememberSaveable(product.id) { mutableStateOf(product.bargainingEnabled) }
    val initialBargainFloor = if (product.bargainFloorCleared) null
        else product.bargainFloorCfa ?: currentOffer?.bargainFloorCfa
    var changedBargainFloor by rememberSaveable(product.id) { mutableStateOf<String?>(null) }
    val bargainFloorInput = changedBargainFloor ?: initialBargainFloor?.toString().orEmpty()
    var weightInput by rememberSaveable(product.id) { mutableStateOf(product.unitDeliveryWeightGrams?.toString().orEmpty()) }
    var bulky by rememberSaveable(product.id) { mutableStateOf(product.bulky) }

    var suggestions by remember(product.id) { mutableStateOf<List<CatalogProductReference>>(emptyList()) }
    var suggestionsLoading by remember(product.id) { mutableStateOf(false) }
    var suggestionsFailed by remember(product.id) { mutableStateOf(false) }
    val suggest by rememberUpdatedState(loadProductSuggestions)
    LaunchedEffect(name, advancedOpen, showSuggestions) {
        suggestions = emptyList()
        suggestionsFailed = false
        suggestionsLoading = false
        if (advancedOpen && showSuggestions && name.trim().length >= 2 && !name.catalogTextInvalid(180)) {
            suggestionsLoading = true
            delay(300)
            try {
                suggestions = suggest(name.trim())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                suggestionsFailed = true
            } finally {
                suggestionsLoading = false
            }
        }
    }

    val editsListingWithDetails = isNewOffer || onSetProductActive == null
    val status = when {
        !editsListingWithDetails -> currentOffer?.status ?: currentStatus
        available -> CatalogProductStatus.ACTIVE
        currentStatus == CatalogProductStatus.ARCHIVED -> CatalogProductStatus.ARCHIVED
        else -> CatalogProductStatus.INACTIVE
    }
    val parsedPrice = price.catalogWholeNumber()
    val parsedOriginalPrice = originalPrice.catalogWholeNumber()
    val parsedBargainFloor = bargainFloorInput.catalogWholeNumber()
    val bargainFloorError = Res.string.catalog_editor_bargaining_floor_invalid
        .takeIf { bargainFloorInput.isNotBlank() && parsedBargainFloor == null }
    val unitWeight = weightInput.catalogWholeNumber()?.takeIf { it > 0 }
    val nameInvalid = name.catalogTextInvalid(180)
    val categoryInvalid = taxonomyReviewed && selectedTaxonomyCategory?.allowedKinds?.contains(kind) == false
    val packQuantity = packQuantityInput.catalogWholeNumber()?.takeIf { it in 2..10_000 }
    val packQuantityInvalid = packQuantityInput.isNotBlank() && packQuantity == null
    val offerHasMeasurement = (currentOffer ?: product).foodOptionGroups.any { it.active && it.type == "MEASURE" }
    val packMeasurementConflict = packQuantity != null && offerHasMeasurement
    val showPackField = !offerHasMeasurement && selectedTaxonomyCategory?.allowsPacks != false ||
        packQuantityInput.isNotBlank()
    val subcategoryInvalid = subcategory.catalogTextInvalid(128)
    val detailInvalid = detail.catalogTextInvalid(500)
    val optionHintInvalid = optionHint.catalogTextInvalid(240)
    val acceptsPreparationNotes = selectedTaxonomyCategory?.allowsPreparationNote ?: category.trim().equals("food", ignoreCase = true)
    val hasPreparationOptions = (currentOffer ?: product).foodOptionGroups.any { it.type == "PREPARATION" }
    val preparationGuidance = acceptsPreparationNotes || hasPreparationOptions
    val priceInvalid = price.isNotBlank() && parsedPrice == null
    val originalPriceInvalid = originalPrice.isNotBlank() && parsedOriginalPrice == null
    val weightInvalid = weightInput.isNotBlank() && unitWeight == null
    val priceRequired = isNewOffer || product.priceCfa != null ||
        (editsListingWithDetails && available && currentStatus != CatalogProductStatus.ACTIVE)
    var reviewRequiredName by rememberSaveable(product.id) { mutableStateOf(false) }
    var reviewRequiredPrice by rememberSaveable(product.id) { mutableStateOf(false) }
    var reviewRequiredCategory by rememberSaveable(product.id) { mutableStateOf(false) }
    var focusAfterOpening by remember(product.id) { mutableStateOf<CatalogEditorField?>(null) }
    val focusManager = LocalFocusManager.current
    val fieldFocus = remember(product.id) { CatalogEditorField.entries.associateWith { FocusRequester() } }
    val fieldErrors = mapOf(
        CatalogEditorField.Name to when {
            name.isBlank() -> Res.string.catalog_editor_name_required
            nameInvalid -> Res.string.catalog_editor_name_invalid
            else -> null
        },
        CatalogEditorField.Detail to Res.string.catalog_editor_description_invalid.takeIf { detailInvalid },
        CatalogEditorField.Category to when {
            isNewOffer && requiresClassification && selectedTaxonomyCategory == null ->
                Res.string.catalog_listing_category_required
            categoryInvalid -> Res.string.catalog_listing_kind_mismatch
            else -> null
        },
        CatalogEditorField.Subcategory to Res.string.catalog_editor_subcategory_invalid.takeIf { subcategoryInvalid },
        CatalogEditorField.OptionHint to Res.string.catalog_editor_option_hint_invalid.takeIf { optionHintInvalid },
        CatalogEditorField.Price to when {
            priceInvalid -> Res.string.catalog_editor_price_invalid
            priceRequired && price.isBlank() -> Res.string.catalog_editor_price_required
            else -> null
        },
        CatalogEditorField.OriginalPrice to Res.string.catalog_editor_price_invalid.takeIf { originalPriceInvalid },
        CatalogEditorField.Weight to Res.string.catalog_editor_weight_invalid.takeIf { weightInvalid },
        CatalogEditorField.PackQuantity to when {
            packMeasurementConflict -> Res.string.catalog_listing_options_mismatch
            packQuantityInvalid -> Res.string.catalog_listing_pack_invalid
            else -> null
        },
        CatalogEditorField.BargainingFloor to bargainFloorError,
    )
    fun validate(forOnlineSave: Boolean): Boolean {
        reviewRequiredName = true
        reviewRequiredPrice = forOnlineSave
        reviewRequiredCategory = forOnlineSave
        val firstInvalid = fieldErrors.entries.firstOrNull { (_, message) ->
            message != null && (forOnlineSave || message !in setOf(
                Res.string.catalog_editor_price_required, Res.string.catalog_listing_category_required,
            ))
        }?.key
        if (firstInvalid != null) {
            when (firstInvalid) {
                CatalogEditorField.Category -> categoryPickerOpen = true
                CatalogEditorField.Subcategory -> if (selectedTaxonomyCategory != null) subcategoryPickerOpen = true
                CatalogEditorField.Detail, CatalogEditorField.OptionHint, CatalogEditorField.OriginalPrice,
                CatalogEditorField.Weight, CatalogEditorField.PackQuantity, CatalogEditorField.BargainingFloor -> {
                    advancedOpen = true
                    focusAfterOpening = firstInvalid
                }
                else -> fieldFocus.getValue(firstInvalid).requestFocus()
            }
            return false
        }
        focusManager.clearFocus()
        return true
    }
    LaunchedEffect(focusAfterOpening, advancedOpen) {
        val field = focusAfterOpening ?: return@LaunchedEffect
        if (!advancedOpen) return@LaunchedEffect
        fieldFocus.getValue(field).requestFocus()
        focusAfterOpening = null
    }
    val photoState = currentOffer ?: product
    val photoRequired = if (isNewOffer) kind == CatalogProductKind.SellerSpecific else photoState.photoRequired
    val missingRequiredPhoto = photoRequired && photoState.imageUrl.isNullOrBlank()
    val statusAllowed = !editsListingWithDetails || !available || !missingRequiredPhoto ||
        currentOffer?.status == CatalogProductStatus.ACTIVE
    val canSaveOnline = !isSaving && statusAllowed && !mustReview && (isNewOffer || currentOffer != null)
    val canToggleAvailability = !isSaving && (!missingRequiredPhoto || currentOffer?.status == CatalogProductStatus.ACTIVE)

    fun chooseCategory(selected: CatalogCategory) {
        if (!selected.key.equals(category, ignoreCase = true)) subcategory = ""
        category = selected.key
        if (isNewOffer && kind !in selected.allowedKinds) {
            selectedKind = selected.allowedKinds.firstOrNull()?.name ?: selectedKind
            available = false
        }
        taxonomyReviewed = true
    }

    fun chooseReference(reference: CatalogProductReference) {
        if (name.isBlank() || name == sharedReference?.name) name = reference.name
        if (category.isBlank() || category == sharedReference?.category) {
            taxonomy.orEmpty().categoryFor(reference.category)?.let(::chooseCategory)
        }
        encodedReference = defaultNetworkJson.encodeToString(CatalogProductReference.serializer(), reference)
        referenceCleared = false
        showSuggestions = false
        focusManager.clearFocus()
    }

    fun editedProduct() = product.copy(
        name = name.trim(),
        productReference = sharedReference,
        sharedReferenceCleared = referenceCleared,
        kind = kind,
        category = category.trim().ifBlank { null },
        subcategory = subcategory.trim().ifBlank { null },
        detail = detail.trim().ifBlank { null },
        optionHint = optionHint.trim().ifBlank { null },
        priceCfa = parsedPrice,
        originalPriceCfa = parsedOriginalPrice,
        status = status,
        outOfStock = currentOffer?.outOfStock ?: product.outOfStock,
        bargainingEnabled = bargainingEnabled,
        bargainFloorCfa = parsedBargainFloor,
        bargainFloorCleared = bargainFloorInput.isBlank() &&
            (product.bargainFloorCleared || changedBargainFloor != null && initialBargainFloor != null),
        unitDeliveryWeightGrams = unitWeight,
        bulky = bulky,
        packQuantity = packQuantity,
        packQuantityCleared = packQuantity == null && (product.packQuantityCleared || product.packQuantity != null),
        taxonomyReviewed = taxonomyReviewed || (isNewOffer && selectedTaxonomyCategory != null),
        revision = expectedRevision,
    )

    if (essentialsOpen) {
        EssentialProductPicker(loadEssentialProducts, taxonomy.orEmpty(), onDismiss = { essentialsOpen = false }) { reference ->
            chooseReference(reference)
            essentialsOpen = false
        }
    }
    if (categoryPickerOpen) {
        CatalogCategoryPicker(taxonomy, taxonomyFailed, onReloadTaxonomy, category.trim(),
            editableKind = kind.takeUnless { isNewOffer }, onDismiss = { categoryPickerOpen = false }) { selected ->
            chooseCategory(selected)
            categoryPickerOpen = false
            subcategoryPickerOpen = selected.subcategories.isNotEmpty()
        }
    }
    if (subcategoryPickerOpen && selectedTaxonomyCategory != null) {
        CatalogSelectionSheet(Res.string.catalog_subcategory_choose, onDismiss = { subcategoryPickerOpen = false }) {
            item {
                VendorChip(appText(Res.string.catalog_subcategory_none), subcategory.isBlank(), onClick = {
                    subcategory = ""
                    taxonomyReviewed = true
                    subcategoryPickerOpen = false
                })
            }
            items(selectedTaxonomyCategory.subcategories.sortedBy { it.displayTitle(french) }, key = { it.key }) { child ->
                VendorChip(child.displayTitle(french), child.key.equals(subcategory, ignoreCase = true), onClick = {
                    subcategory = child.key
                    taxonomyReviewed = true
                    subcategoryPickerOpen = false
                })
            }
        }
    }
    if (confirmArchive && currentOffer != null) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text(appText(Res.string.catalog_listing_archive)) },
            text = { Text(appText(Res.string.catalog_listing_archive_detail)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmArchive = false
                    onSave(currentOffer.copy(status = CatalogProductStatus.ARCHIVED))
                }) { Text(appText(Res.string.catalog_listing_archive)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmArchive = false }) { Text(appText(Res.string.catalog_editor_cancel)) }
            },
        )
    }
    if (confirmDiscard && onDiscardDraft != null) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(appText(Res.string.catalog_editor_discard_draft)) },
            text = { Text(appText(Res.string.catalog_editor_discard_draft_detail)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscardDraft(product)
                }) { Text(appText(Res.string.catalog_editor_discard_draft)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(appText(Res.string.catalog_editor_cancel)) }
            },
        )
    }
    reviewedOffer?.let { offer ->
        CatalogOfferReview(
            offer,
            canUseRevision = mayReview && offer.revision == currentOffer?.revision,
            onUseRevision = {
                expectedRevision = offer.revision
                reviewedOffer = null
                onClearSaveResult()
            },
            onDismiss = { reviewedOffer = null },
        )
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (currentOffer != null) {
                if (readFailure != null && !isRefreshing &&
                    (confirmedGallery?.revision ?: Long.MIN_VALUE) > (currentOffer.revision ?: Long.MIN_VALUE)
                ) {
                    VendorInlineError(appText(readFailure.userMessage))
                    OutlinedButton(onClick = onRefresh, enabled = !isSaving) {
                        Text(appText(Res.string.catalog_editor_refresh_offer))
                    }
                }
                val offerImageUrl = currentOffer.imageUrl
                val previewLoader: (suspend (CatalogProduct) -> ByteArray?)? = if (offerImageUrl == "/api/catalog/products/${currentOffer.id}/image") {
                    loadConfirmedPhoto
                } else if (galleryActions != null && (offerImageUrl?.startsWith("https://") == true ||
                        offerImageUrl?.startsWith("/api/catalog/products/${currentOffer.id}/gallery/") == true)) {
                    { offer ->
                        val gallery = confirmedGallery?.takeIf { it.productId == offer.id && it.revision == offer.revision }
                            ?: (galleryActions.load(offer) as? ApiResult.Success)?.value
                        gallery?.images?.firstOrNull {
                            it.publicUrl == offerImageUrl && it.coverEligible && it.moderationStatus.equals("Approved", ignoreCase = true)
                        }?.let { approvedCover -> galleryActions.loadImage(offer, approvedCover.id, offerImageUrl) }
                    }
                } else null
                CatalogPhotoPanel(
                    product = currentOffer,
                    isEditingDraft = isLocalDraft,
                    isSaving = isSaving,
                    upload = photoUpload,
                    drafts = photoDrafts,
                    loadConfirmedPhoto = previewLoader,
                    onSubmit = onAttachPhoto?.let { upload ->
                        { capture ->
                            offerBeforePhotoChange = currentOffer
                            upload(currentOffer, capture)
                        }
                    },
                    onManageGallery = galleryActions?.let { { galleryMode = CatalogGalleryMode.Gallery } },
                    onChooseApprovedReference = galleryActions?.let { { galleryMode = CatalogGalleryMode.ApprovedReferences } },
                    editorState = if (isLocalDraft) appText(Res.string.catalog_local_draft_badge) else currentOffer.status.label(),
                    optionsLabel = if (!isLocalDraft && onSaveOptions != null &&
                        !customizationOpen && currentOffer.foodOptionGroups.isEmpty()
                    ) {
                        val savedCategory = taxonomy.orEmpty().categoryFor(currentOffer.category)
                        val food = savedCategory?.allowsFoodOptions ?: currentOffer.category.equals("food", ignoreCase = true)
                        appText(if (food) Res.string.catalog_editor_food_title else Res.string.selling_options_title)
                    } else null,
                    onOpenOptions = { customizationOpen = true },
                )
                val mode = galleryMode
                if (galleryActions != null && mode != null) {
                    CatalogGallerySheet(
                        product = currentOffer,
                        actions = galleryActions,
                        mode = mode,
                        onSaving = { before -> offerBeforePhotoChange = before },
                        onSaved = { saved -> confirmedGallery = saved },
                        onDismiss = { galleryMode = null },
                    )
                }
            }
            if (!isLocalDraft && currentOffer != null && onSaveOptions != null) {
                val savedCategory = taxonomy.orEmpty().categoryFor(currentOffer.category)
                if (customizationOpen || currentOffer.foodOptionGroups.isNotEmpty()) {
                    FoodOptionsEditor(currentOffer, isSaving, isRefreshing, optionsWriteResult, onRefresh, onSaveOptions,
                        category = savedCategory, galleryActions = galleryActions, photoDrafts = photoDrafts,
                        onGallerySaving = { offerBeforePhotoChange = currentOffer })
                }
            } else if (product.draftTargetId != null && currentOffer == null) {
                Text(appText(Res.string.catalog_editor_draft_media), style = MaterialTheme.typography.bodySmall)
            }
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(appText(Res.string.catalog_editor_title), modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (isLocalDraft) {
                        Text(
                            appText(if (product.draftTargetId != null) Res.string.catalog_editor_draft_existing else Res.string.catalog_editor_draft_unpublished),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (currentOffer != null && onSetProductActive != null && onSetProductAvailability != null) {
                        val failure = availabilityReceipt?.error
                        CatalogAvailabilityPanel(
                            offer = currentOffer,
                            enabled = !isSaving && !isRefreshing,
                            saving = isSaving && offerBeforeAvailabilityChange != null,
                            failure = failure,
                            awaitingRefresh = (failure?.statusCode == 409 || failure?.statusCode == 412) &&
                                availabilityReceipt.reviewedRevision == currentOffer.revision,
                            onSetActive = { active ->
                                offerBeforeAvailabilityChange = currentOffer
                                onSetProductActive(currentOffer, active)
                            },
                            onSetOutOfStock = { outOfStock ->
                                offerBeforeAvailabilityChange = currentOffer
                                onSetProductAvailability(currentOffer, outOfStock)
                            },
                            onRefresh = onRefresh,
                        )
                    }
                    if (onPreviewProduct != null) {
                        TextButton(onClick = onPreviewProduct, enabled = !isSaving) {
                            Text(appText(Res.string.first_shop_preview_product))
                        }
                    }

                    if (mustReview || (!isNewOffer && currentOffer == null)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                            if (currentOffer == null && isRefreshing) {
                                VendorLoadingIndicator(appText(Res.string.catalog_loading))
                            } else {
                                val message = if (currentOffer == null) {
                                    readFailure?.userMessage ?: Res.string.catalog_product_missing
                                } else Res.string.catalog_editor_stale
                                VendorInlineError(appText(message))
                                OutlinedButton(onClick = onRefresh, enabled = !isRefreshing && !isSaving) {
                                    Text(appText(Res.string.catalog_editor_refresh_offer))
                                }
                                if (mayReview && currentOffer != null) {
                                    Button(onClick = { reviewedOffer = currentOffer }) {
                                        Text(appText(Res.string.catalog_editor_review_latest))
                                    }
                                }
                            }
                        }
                    }

                    CatalogEditorInput(
                        name, { name = it; showSuggestions = true }, Res.string.catalog_editor_name,
                        modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Name)),
                        error = fieldErrors[CatalogEditorField.Name].takeIf { nameInvalid || reviewRequiredName }, enabled = !isSaving,
                    )
                    OutlinedButton(onClick = { focusManager.clearFocus(); categoryPickerOpen = true },
                        enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                        Text(selectedTaxonomyCategory?.displayTitle(french) ?: category.ifBlank { appText(Res.string.catalog_category_choose) })
                    }
                    fieldErrors[CatalogEditorField.Category]?.takeIf { reviewRequiredCategory || categoryInvalid }?.let {
                        VendorInlineError(appText(it))
                    }
                    if (selectedTaxonomyCategory?.subcategories?.isNotEmpty() == true || subcategory.isNotBlank()) {
                        val child = selectedTaxonomyCategory?.subcategories?.firstOrNull { it.matches(subcategory) }
                        OutlinedButton(onClick = { focusManager.clearFocus(); subcategoryPickerOpen = true },
                            enabled = !isSaving && selectedTaxonomyCategory?.subcategories?.isNotEmpty() == true,
                            modifier = Modifier.fillMaxWidth()) {
                            Text(child?.displayTitle(french) ?: subcategory.ifBlank { appText(Res.string.catalog_subcategory_choose) })
                        }
                    }
                    CatalogEditorInput(
                        price, { price = it }, Res.string.catalog_editor_price,
                        modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Price)),
                        error = fieldErrors[CatalogEditorField.Price].takeIf { priceInvalid || reviewRequiredPrice },
                        enabled = !isSaving, numeric = true,
                    )
                    if (isNewOffer && selectedTaxonomyCategory?.allowedKinds?.size == 2) {
                        CatalogCheckbox(Res.string.catalog_standard_product, kind == CatalogProductKind.GenericSealedItem, !isSaving) { checked ->
                            selectedKind = if (checked) CatalogProductKind.GenericSealedItem.name else CatalogProductKind.SellerSpecific.name
                            if (!checked) available = false
                        }
                    }
                    if (preparationGuidance) {
                        CatalogEditorInput(
                            optionHint, { optionHint = it.catalogSingleParagraph() }, Res.string.catalog_editor_preparation_guidance,
                            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.OptionHint)),
                            error = fieldErrors[CatalogEditorField.OptionHint], enabled = !isSaving,
                            help = if (acceptsPreparationNotes) Res.string.catalog_editor_preparation_guidance_note_help
                                else Res.string.catalog_editor_preparation_guidance_help,
                        )
                    }
                    TextButton(onClick = { focusManager.clearFocus(); advancedOpen = !advancedOpen }, enabled = !isSaving) {
                        Text(appText(if (advancedOpen) Res.string.catalog_listing_advanced_hide else Res.string.catalog_listing_advanced))
                    }
                    if (advancedOpen) {
                        sharedReference?.let { reference ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    appText(Res.string.catalog_shared_selected).replace("{name}", reference.name),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                TextButton(onClick = {
                                    encodedReference = null
                                    referenceCleared = true
                                    showSuggestions = false
                                }, enabled = !isSaving) { Text(appText(Res.string.catalog_shared_unlink)) }
                            }
                        }
                        if (showSuggestions && name.trim().length >= 2 && !nameInvalid) {
                            when {
                                suggestionsLoading -> Text(appText(Res.string.catalog_shared_loading), style = MaterialTheme.typography.bodySmall)
                                suggestionsFailed -> Text(appText(Res.string.catalog_shared_unavailable), style = MaterialTheme.typography.bodySmall)
                                suggestions.isEmpty() -> Text(appText(Res.string.catalog_shared_none), style = MaterialTheme.typography.bodySmall)
                                else -> suggestions.forEach { reference ->
                                    OutlinedButton(onClick = { chooseReference(reference) }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.fillMaxWidth()) {
                                            Text(reference.name, style = MaterialTheme.typography.titleSmall)
                                            Text(reference.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        OutlinedButton(onClick = { focusManager.clearFocus(); essentialsOpen = true }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.catalog_essentials_choose))
                        }
                        CatalogEditorInput(
                            detail, { detail = it.catalogSingleParagraph() }, Res.string.catalog_editor_detail,
                            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Detail)),
                            error = fieldErrors[CatalogEditorField.Detail], enabled = !isSaving, minLines = 3,
                        )
                        if (!preparationGuidance) CatalogEditorInput(
                            optionHint, { optionHint = it.catalogSingleParagraph() }, Res.string.catalog_editor_option_hint,
                            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.OptionHint)),
                            error = fieldErrors[CatalogEditorField.OptionHint], enabled = !isSaving,
                        )
                        CatalogEditorInput(
                            originalPrice, { originalPrice = it }, Res.string.catalog_editor_original_price,
                            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.OriginalPrice)),
                            error = fieldErrors[CatalogEditorField.OriginalPrice], enabled = !isSaving, numeric = true,
                        )
                        HorizontalDivider()
                        Text(appText(Res.string.catalog_editor_delivery_attributes), modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium)
                        CatalogEditorInput(
                            weightInput, { weightInput = it }, Res.string.catalog_editor_unit_weight,
                            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Weight)),
                            error = fieldErrors[CatalogEditorField.Weight], enabled = !isSaving, numeric = true,
                        )
                        Text(appText(Res.string.catalog_editor_delivery_weight_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        CatalogCheckbox(Res.string.catalog_editor_bulky, bulky, !isSaving, onCheckedChange = { bulky = it })
                        if (showPackField) {
                            CatalogEditorInput(
                                packQuantityInput, { packQuantityInput = it }, Res.string.catalog_listing_pack_quantity,
                                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.PackQuantity)),
                                error = fieldErrors[CatalogEditorField.PackQuantity], enabled = !isSaving, numeric = true,
                                help = Res.string.catalog_listing_pack_hint,
                            )
                        }
                        HorizontalDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(appText(Res.string.catalog_editor_bargaining_title), modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                            currentOffer?.let { confirmed ->
                                KeyValueRow(appText(Res.string.catalog_editor_bargaining_saved),
                                    appText(if (confirmed.bargainingEnabled) Res.string.catalog_editor_bargaining_enabled
                                        else Res.string.catalog_editor_bargaining_disabled))
                            }
                            CatalogSwitch(Res.string.catalog_editor_bargaining, bargainingEnabled, !isSaving) { bargainingEnabled = it }
                            Text(appText(Res.string.catalog_editor_bargaining_eligibility), style = MaterialTheme.typography.bodySmall)
                            CatalogEditorInput(
                                bargainFloorInput,
                                { changedBargainFloor = it },
                                Res.string.catalog_editor_bargaining_floor,
                                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.BargainingFloor)),
                                error = fieldErrors[CatalogEditorField.BargainingFloor],
                                enabled = !isSaving,
                                numeric = true,
                                help = Res.string.catalog_editor_bargaining_floor_help,
                            )
                            if (bargainFloorInput.isNotBlank()) {
                                TextButton(onClick = { changedBargainFloor = "" }, enabled = !isSaving) {
                                    Text(appText(Res.string.catalog_editor_bargaining_floor_clear))
                                }
                            }
                            if (bargainingEnabled && !priceInvalid && bargainFloorError == null &&
                                (parsedPrice == null || parsedPrice <= maxOf(1, parsedBargainFloor ?: 0))
                            ) {
                                Text(appText(Res.string.catalog_editor_bargaining_no_price_range), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (currentOffer != null) {
                                Text(appText(Res.string.catalog_editor_bargaining_open_threads), style = MaterialTheme.typography.bodySmall)
                                Text(appText(Res.string.catalog_editor_bargaining_agreements), style = MaterialTheme.typography.bodySmall)
                            }
                            if (currentOffer == null || bargainingEnabled != currentOffer.bargainingEnabled ||
                                parsedBargainFloor != currentOffer.bargainFloorCfa
                            ) {
                                Text(appText(Res.string.catalog_editor_bargaining_local_note), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (currentOffer != null && !isLocalDraft && currentOffer.status != CatalogProductStatus.ARCHIVED) {
                            TextButton(onClick = { confirmArchive = true }, enabled = !mustReview && !isSaving) {
                                Text(appText(Res.string.catalog_listing_archive))
                            }
                        }
                    }
                    if (editsListingWithDetails) {
                        CatalogSwitch(Res.string.catalog_editor_available_for_sale, available, canToggleAvailability) { available = it }
                    }
                    if (missingRequiredPhoto && currentOffer?.status != CatalogProductStatus.ACTIVE) {
                        Text(appText(if (isNewOffer) Res.string.catalog_photo_save_offer_first else Res.string.catalog_photo_pending),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (isNewOffer && selectedTaxonomyCategory != null) {
                        Text(appText(Res.string.catalog_listing_setup_options), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { if (validate(forOnlineSave = false)) onSaveDraft(editedProduct()) },
                        enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                        Text(appText(Res.string.catalog_editor_save_draft))
                    }
                    if (isLocalDraft && onDiscardDraft != null) {
                        TextButton(onClick = { confirmDiscard = true }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                            Text(appText(Res.string.catalog_editor_discard_draft))
                        }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (saveError != null && !saveConflict) {
                    val label = saveError.catalogPolicyMessage() ?: when (saveError.statusCode) {
                        400, 422 -> Res.string.catalog_editor_invalid
                        else -> saveError.userMessage
                    }
                    VendorInlineError(appText(label), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                }
                Button(onClick = { if (validate(forOnlineSave = true)) onSave(editedProduct()) },
                    enabled = canSaveOnline, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(appText(Res.string.catalog_editor_save))
                        if (status == CatalogProductStatus.ACTIVE) {
                            Text(appText(Res.string.catalog_editor_publish_hint), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private fun CatalogProduct.withoutPhotoRevision() = copy(
    cameraVerified = false,
    capturedAtLabel = null,
    imageUrl = null,
    imageUrls = emptyList(),
    thumbnailUrl = null,
    updatedAt = null,
    revision = null,
)

private fun CatalogProduct.withoutAvailabilityRevision() = copy(
    status = CatalogProductStatus.INACTIVE,
    outOfStock = false,
    stockSummary = null,
    revision = null,
    updatedAt = null,
)

private fun CatalogProduct.stockLabel() = if (outOfStock) Res.string.catalog_out_of_stock else Res.string.catalog_in_stock

@Composable
private fun CatalogAvailabilityPanel(
    offer: CatalogProduct,
    enabled: Boolean,
    saving: Boolean,
    failure: ApiFailure?,
    awaitingRefresh: Boolean,
    onSetActive: (Boolean) -> Unit,
    onSetOutOfStock: (Boolean) -> Unit,
    onRefresh: () -> Unit,
) {
    val active = offer.status == CatalogProductStatus.ACTIVE
    val conflict = failure?.statusCode == 409 || failure?.statusCode == 412
    val canChange = enabled && offer.revision != null && !awaitingRefresh
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(appText(Res.string.catalog_availability_title), style = MaterialTheme.typography.titleMedium)
        KeyValueRow(appText(Res.string.catalog_availability_listing), offer.status.label())
        Text(appText(Res.string.catalog_availability_listing_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            enabled = canChange && (active || !offer.photoRequired || !offer.imageUrl.isNullOrBlank()),
            onClick = { onSetActive(!active) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(appText(if (active) Res.string.catalog_availability_deactivate else Res.string.catalog_availability_activate))
        }

        KeyValueRow(appText(Res.string.catalog_stock), appText(offer.stockLabel()))
        Text(appText(Res.string.catalog_availability_stock_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (offer.hasUnavailableRequiredOptions()) {
            Text(appText(Res.string.catalog_options_unavailable), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
        }
        OutlinedButton(enabled = canChange, onClick = { onSetOutOfStock(!offer.outOfStock) }, modifier = Modifier.fillMaxWidth()) {
            Text(appText(if (offer.outOfStock) Res.string.catalog_availability_set_in_stock else Res.string.catalog_availability_set_out_of_stock))
        }
        if (saving) VendorLoadingIndicator(appText(Res.string.catalog_availability_saving))
        if (offer.revision == null || failure != null) {
            val label = failure?.catalogPolicyMessage() ?: when {
                offer.revision == null || conflict -> Res.string.catalog_availability_stale
                failure?.statusCode == 400 || failure?.statusCode == 422 -> Res.string.catalog_availability_invalid
                else -> failure?.userMessage ?: Res.string.catalog_availability_invalid
            }
            VendorInlineError(appText(label))
            TextButton(onClick = onRefresh, enabled = enabled) { Text(appText(Res.string.catalog_editor_refresh_offer)) }
        }
    }
}

@Composable
private fun PendingProductCreate(product: CatalogProduct, isSaving: Boolean, saveError: ApiFailure?, onRetry: () -> Unit) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VendorStatusBadge(appText(Res.string.catalog_pending_create_badge), VendorStatusTone.Attention)
            Text(appText(Res.string.catalog_editor_create_pending), style = MaterialTheme.typography.bodyMedium)
            CatalogOfferSummary(product)
            saveError?.let { VendorInlineError(appText(it.userMessage)) }
            Button(onClick = onRetry, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.catalog_editor_create_retry))
            }
        }
    }
}

@Composable
private fun CatalogOfferReview(offer: CatalogProduct, canUseRevision: Boolean, onUseRevision: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appText(Res.string.catalog_editor_review_latest)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(appText(Res.string.catalog_editor_review_note))
                CatalogOfferSummary(offer)
            }
        },
        confirmButton = {
            TextButton(onClick = onUseRevision, enabled = canUseRevision) {
                Text(appText(Res.string.catalog_editor_use_reviewed))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(appText(Res.string.catalog_editor_cancel)) } },
    )
}

@Composable
private fun CatalogOfferSummary(offer: CatalogProduct) {
    Text(offer.name, style = MaterialTheme.typography.titleMedium)
    offer.detail?.takeIf(String::isNotBlank)?.let { Text(it) }
    listOfNotNull(offer.category, offer.subcategory).takeIf { it.isNotEmpty() }?.let {
        KeyValueRow(appText(Res.string.catalog_editor_category), it.joinToString(" · "))
    }
    offer.optionHint?.takeIf(String::isNotBlank)?.let {
        val label = if (offer.category.equals("food", ignoreCase = true) ||
            offer.foodOptionGroups.any { group -> group.type == "PREPARATION" }
        ) Res.string.catalog_editor_preparation_guidance else Res.string.catalog_editor_option_hint
        KeyValueRow(appText(label), it)
    }
    offer.productReference?.let {
        Text(appText(Res.string.catalog_shared_selected).replace("{name}", it.name))
    }
    KeyValueRow(appText(Res.string.catalog_editor_price), offer.priceCfa.formatCfaOrDash())
    offer.originalPriceCfa?.let { KeyValueRow(appText(Res.string.catalog_editor_original_price), it.formatCfaOrDash()) }
    KeyValueRow(appText(Res.string.catalog_editor_availability), (offer.draftOfferStatus ?: offer.status).label())
    if (!offer.isDraft()) KeyValueRow(appText(Res.string.catalog_stock), appText(offer.stockLabel()))
    offer.unitDeliveryWeightGrams?.let { KeyValueRow(appText(Res.string.catalog_editor_unit_weight), it.toString()) }
    offer.packQuantity?.let { KeyValueRow(appText(Res.string.catalog_listing_pack_quantity), it.toString()) }
    if (offer.bulky) Text(appText(Res.string.catalog_editor_bulky))
    KeyValueRow(appText(Res.string.catalog_editor_bargaining_title),
        appText(if (offer.bargainingEnabled) Res.string.catalog_editor_bargaining_enabled else Res.string.catalog_editor_bargaining_disabled))
    offer.bargainFloorCfa?.let {
        KeyValueRow(appText(Res.string.catalog_editor_bargaining_floor), it.formatCfaOrDash())
    }
}

@Composable
private fun CatalogCategoryPicker(
    categories: List<CatalogCategory>?,
    failed: Boolean,
    onRetry: () -> Unit,
    selectedKey: String,
    editableKind: CatalogProductKind?,
    onDismiss: () -> Unit,
    onSelect: (CatalogCategory) -> Unit,
) {
    val french = LocalAppLanguage.current == AppLanguage.French
    CatalogSelectionSheet(Res.string.catalog_category_choose, onDismiss) {
        item {
            when {
                failed -> {
                    VendorInlineError(appText(Res.string.catalog_category_load_failed))
                    OutlinedButton(onClick = onRetry) { Text(appText(Res.string.catalog_refresh)) }
                }
                categories == null -> VendorLoadingIndicator(appText(Res.string.catalog_loading))
                categories.isEmpty() -> Text(appText(Res.string.catalog_category_none))
            }
        }
        items(categories.orEmpty().sortedBy { it.displayTitle(french) }, key = { it.key }) { category ->
            val compatible = editableKind == null || editableKind in category.allowedKinds
            OutlinedButton(onClick = { onSelect(category) }, enabled = compatible, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Text(category.displayTitle(french), fontWeight = if (selectedKey.equals(category.key, ignoreCase = true))
                        FontWeight.Bold else FontWeight.Normal)
                    if (!compatible) {
                        Text(appText(Res.string.catalog_listing_kind_mismatch), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogSelectionSheet(
    title: StringResource,
    onDismiss: () -> Unit,
    choices: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 500.dp).padding(horizontal = SequoDesign.ScreenGutter),
            contentPadding = PaddingValues(bottom = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text(appText(title), style = MaterialTheme.typography.headlineSmall) }
            choices()
            item { TextButton(onClick = onDismiss) { Text(appText(Res.string.catalog_editor_cancel)) } }
        }
    }
}

internal fun List<CatalogCategory>.categoryFor(value: String?) = firstOrNull { category ->
    sequenceOf(category.key, category.title, category.titleFr).plus(category.aliases)
        .any { it.equals(value, ignoreCase = true) }
}

internal fun ApiFailure.catalogPolicyMessage(): StringResource? {
    if (code != "catalog_classification_invalid" && code != "catalog_publication_blocked") return null
    return when (reason) {
        "CATEGORY", "SUBCATEGORY" -> Res.string.catalog_listing_category_required
        "KIND" -> Res.string.catalog_listing_kind_mismatch
        "PACK" -> Res.string.catalog_listing_options_mismatch
        "MEASUREMENT" -> Res.string.catalog_listing_measurement_blocked
        "FOOD_OPTIONS" -> Res.string.catalog_listing_food_options_blocked
        "SIZE_COLOR" -> Res.string.catalog_listing_size_color_blocked
        "PREPARATION_NOTE" -> Res.string.catalog_listing_preparation_note_blocked
        "OPTIONS" -> Res.string.catalog_listing_required_choices
        "SHOP" -> Res.string.catalog_listing_shop_blocked
        "PHOTO" -> Res.string.catalog_photo_pending
        "PRICE" -> Res.string.catalog_editor_price_required
        else -> Res.string.catalog_listing_publication_blocked
    }
}

@Composable
private fun CatalogEditorInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    modifier: Modifier = Modifier.fillMaxWidth(),
    error: StringResource? = null,
    enabled: Boolean,
    numeric: Boolean = false,
    minLines: Int = 1,
    help: StringResource? = null,
) {
    val message = error?.let { appText(it) }
    VendorTextField(
        value = value,
        onValueChange = { onValueChange(it.take(2_000)) },
        label = { Text(appText(label)) },
        singleLine = minLines == 1,
        minLines = minLines,
        enabled = enabled,
        isError = error != null,
        supportingText = when {
            message != null -> {
                { Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
            help != null -> {
                { Text(appText(help)) }
            }
            else -> null
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            imeAction = if (minLines == 1) ImeAction.Next else ImeAction.Default,
        ),
        modifier = if (message == null) modifier else modifier.semantics { accessibilityError(message) },
    )
}

@Composable
private fun CatalogSwitch(label: StringResource, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(appText(label), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun CatalogCheckbox(label: StringResource, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onCheckedChange,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(appText(label))
    }
}

private val wholeNumber = Regex("(?:[0-9]+|[0-9]{1,3}(?:[ \\u00a0\\u202f][0-9]{3})+)")

internal fun String.catalogWholeNumber(): Int? =
    trim().takeIf(wholeNumber::matches)?.filter { it in '0'..'9' }?.toIntOrNull()

private fun String.catalogTextInvalid(maxLength: Int): Boolean =
    trim().let { it.length > maxLength || it.any(Char::isISOControl) }

private fun String.catalogSingleParagraph(): String = replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')

private fun CatalogDraftState.savedLabel() =
    when (this) {
        CatalogDraftState.SERVER_SYNCED -> Res.string.catalog_editor_saved_server
        CatalogDraftState.LOCAL_DRAFT -> Res.string.catalog_editor_saved_local
        CatalogDraftState.DISCARDED -> Res.string.catalog_editor_draft_discarded
    }

private fun CatalogListFilter.label() =
    when (this) {
        CatalogListFilter.All -> Res.string.catalog_filter_all
        CatalogListFilter.Active -> Res.string.catalog_filter_active_products
        CatalogListFilter.Inactive -> Res.string.catalog_filter_inactive
        CatalogListFilter.MissingPhoto -> Res.string.catalog_filter_missing_photo
        CatalogListFilter.OutOfStock -> Res.string.catalog_filter_out_of_stock
        CatalogListFilter.Drafts -> Res.string.catalog_filter_drafts
    }

@Composable
private fun CatalogProductStatus.label(): String =
    when (this) {
        CatalogProductStatus.ACTIVE -> appText(Res.string.catalog_status_active)
        CatalogProductStatus.INACTIVE -> appText(Res.string.catalog_status_inactive)
        CatalogProductStatus.PAUSED -> appText(Res.string.catalog_status_paused)
        CatalogProductStatus.DRAFT -> appText(Res.string.catalog_status_draft)
        CatalogProductStatus.ARCHIVED -> appText(Res.string.catalog_status_archived)
    }
