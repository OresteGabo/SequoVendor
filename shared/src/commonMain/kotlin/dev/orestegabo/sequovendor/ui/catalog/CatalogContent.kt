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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import dev.orestegabo.sequo.design.SequoDesign

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import dev.orestegabo.sequo.design.SequoActionButton as Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import dev.orestegabo.sequo.design.SequoOutlineButton as OutlinedButton
import dev.orestegabo.sequovendor.ui.components.VendorFieldLabel
import dev.orestegabo.sequovendor.ui.components.VendorFormFieldShape
import dev.orestegabo.sequovendor.ui.components.VendorLabeledTextField
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import dev.orestegabo.sequovendor.core.catalog.CatalogListFilter
import dev.orestegabo.sequovendor.core.catalog.CatalogProductReference
import dev.orestegabo.sequovendor.core.catalog.catalogProductCapabilities
import dev.orestegabo.sequovendor.core.catalog.catalogPackageVolumeInput
import dev.orestegabo.sequovendor.core.catalog.catalogPackageVolumeMl
import dev.orestegabo.sequovendor.core.catalog.compatibleWith
import dev.orestegabo.sequovendor.core.catalog.knownSubtype
import dev.orestegabo.sequovendor.core.catalog.usesAutomaticClothingDeliveryWeight
import dev.orestegabo.sequovendor.model.CatalogVolumeUnit
import sequovendor.shared.generated.resources.catalog_wizard_untitled
import sequovendor.shared.generated.resources.catalog_wizard_hide_keyboard
import sequovendor.shared.generated.resources.catalog_wizard_capacity
import sequovendor.shared.generated.resources.catalog_wizard_capacity_help
import sequovendor.shared.generated.resources.catalog_wizard_capacity_invalid
import sequovendor.shared.generated.resources.catalog_wizard_category_linked
import sequovendor.shared.generated.resources.catalog_wizard_category_mismatch
import sequovendor.shared.generated.resources.catalog_wizard_apply_reference_category
import dev.orestegabo.sequovendor.core.catalog.CatalogProductGallery
import dev.orestegabo.sequovendor.core.catalog.filterCatalogProducts
import dev.orestegabo.sequovendor.core.catalog.visibleCatalogProducts
import dev.orestegabo.sequovendor.core.catalog.CatalogCameraUploadTarget
import dev.orestegabo.sequovendor.core.catalog.managedGalleryPhotoId
import sequovendor.shared.generated.resources.catalog_remove_offer
import sequovendor.shared.generated.resources.catalog_remove_offer_title
import sequovendor.shared.generated.resources.catalog_remove_offer_detail
import sequovendor.shared.generated.resources.catalog_offer_removed
import sequovendor.shared.generated.resources.catalog_edit_bulky_hint
import sequovendor.shared.generated.resources.catalog_edit_original_price_example
import sequovendor.shared.generated.resources.catalog_edit_original_price_help
import sequovendor.shared.generated.resources.catalog_edit_negotiation_hint
import sequovendor.shared.generated.resources.catalog_edit_minimum_example
import sequovendor.shared.generated.resources.catalog_edit_minimum_help
import sequovendor.shared.generated.resources.catalog_edit_minimum_disabled
import sequovendor.shared.generated.resources.catalog_edit_listing_active
import sequovendor.shared.generated.resources.catalog_edit_listing_customer_visible
import sequovendor.shared.generated.resources.catalog_edit_note_example
import sequovendor.shared.generated.resources.catalog_edit_photo_tip_angles
import sequovendor.shared.generated.resources.catalog_edit_photo_tip_lighting
import sequovendor.shared.generated.resources.catalog_edit_photo_tip_real_item
import sequovendor.shared.generated.resources.catalog_edit_reference_shared
import sequovendor.shared.generated.resources.catalog_edit_photo_tips_title
import sequovendor.shared.generated.resources.catalog_edit_pick_essential
import sequovendor.shared.generated.resources.catalog_edit_shared_reference
import sequovendor.shared.generated.resources.catalog_edit_shared_reference_hint
import sequovendor.shared.generated.resources.catalog_edit_status_settings
import dev.orestegabo.sequovendor.core.catalog.hasUnavailableRequiredOptions
import dev.orestegabo.sequovendor.core.catalog.isDraft
import dev.orestegabo.sequovendor.core.catalog.isMissingPhoto
import dev.orestegabo.sequovendor.core.catalog.matchesCatalogFilter
import sequovendor.shared.generated.resources.catalog_shared_selected
import sequovendor.shared.generated.resources.catalog_shared_unlink
import sequovendor.shared.generated.resources.catalog_shared_unavailable
import sequovendor.shared.generated.resources.catalog_shared_none
import sequovendor.shared.generated.resources.catalog_shared_loading
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error as accessibilityError
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import sequovendor.shared.generated.resources.catalog_editor_name_required
import sequovendor.shared.generated.resources.catalog_editor_price_required
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryOfferAlreadyLinked
import sequovendor.shared.generated.resources.catalog_library_managed
import sequovendor.shared.generated.resources.catalog_library_already_linked
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.catalogCategoryLabel
import dev.orestegabo.sequovendor.feature.settings.catalogCategorySummary
import dev.orestegabo.sequovendor.ui.navigation.VendorBackHandler
import dev.orestegabo.sequovendor.core.catalog.CatalogDraftState
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailability
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailabilityChange
import dev.orestegabo.sequovendor.core.catalog.catalogAvailability
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailabilityWriteResult
import dev.orestegabo.sequovendor.core.catalog.CatalogOptionsWriteResult
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadiness
import dev.orestegabo.sequovendor.ui.moderation.ModerationSuspendedStatus
import sequovendor.shared.generated.resources.vendor_moderation_shop_suspended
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
import dev.orestegabo.sequovendor.ui.orders.VendorInboxIconButton
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.Res
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlin.time.Clock
import kotlin.time.Instant
import sequovendor.shared.generated.resources.catalog_photo_pending
import sequovendor.shared.generated.resources.catalog_photo_attached
import sequovendor.shared.generated.resources.catalog_add
import sequovendor.shared.generated.resources.catalog_camera_verified
import sequovendor.shared.generated.resources.catalog_category_all
import sequovendor.shared.generated.resources.catalog_category_enter_code
import sequovendor.shared.generated.resources.catalog_category_label
import sequovendor.shared.generated.resources.catalog_empty
import sequovendor.shared.generated.resources.catalog_edit
import sequovendor.shared.generated.resources.catalog_editor_availability
import sequovendor.shared.generated.resources.catalog_availability_title
import sequovendor.shared.generated.resources.catalog_availability_updated
import sequovendor.shared.generated.resources.catalog_availability_listing
import sequovendor.shared.generated.resources.catalog_availability_listing_hint
import sequovendor.shared.generated.resources.catalog_availability_set_out_of_stock
import sequovendor.shared.generated.resources.catalog_availability_set_in_stock
import sequovendor.shared.generated.resources.catalog_availability_stock_hint
import sequovendor.shared.generated.resources.catalog_availability_stale
import sequovendor.shared.generated.resources.catalog_availability_invalid
import sequovendor.shared.generated.resources.catalog_availability_saving
import sequovendor.shared.generated.resources.catalog_in_stock
import sequovendor.shared.generated.resources.catalog_editor_bargaining
import sequovendor.shared.generated.resources.catalog_editor_bargaining_disabled
import sequovendor.shared.generated.resources.catalog_editor_bargaining_enabled
import sequovendor.shared.generated.resources.catalog_editor_bargaining_floor
import sequovendor.shared.generated.resources.catalog_editor_bargaining_floor_clear
import sequovendor.shared.generated.resources.catalog_editor_bargaining_floor_invalid
import sequovendor.shared.generated.resources.catalog_editor_bargaining_no_price_range
import sequovendor.shared.generated.resources.catalog_editor_bargaining_open_threads
import sequovendor.shared.generated.resources.catalog_editor_bargaining_title
import sequovendor.shared.generated.resources.catalog_editor_bulky
import sequovendor.shared.generated.resources.catalog_editor_delivery_attributes
import sequovendor.shared.generated.resources.catalog_editor_delivery_weight_hint
import sequovendor.shared.generated.resources.catalog_wizard_automatic_clothing_weight
import sequovendor.shared.generated.resources.catalog_editor_cancel
import sequovendor.shared.generated.resources.catalog_editor_category
import sequovendor.shared.generated.resources.catalog_editor_detail
import sequovendor.shared.generated.resources.catalog_editor_name
import sequovendor.shared.generated.resources.catalog_editor_original_price
import sequovendor.shared.generated.resources.catalog_editor_price
import sequovendor.shared.generated.resources.catalog_editor_saved_local
import sequovendor.shared.generated.resources.catalog_editor_saved_server
import sequovendor.shared.generated.resources.catalog_local_draft_badge
import sequovendor.shared.generated.resources.catalog_editor_subcategory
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
import sequovendor.shared.generated.resources.catalog_editor_category_invalid
import sequovendor.shared.generated.resources.catalog_editor_create_pending
import sequovendor.shared.generated.resources.catalog_editor_create_retry
import sequovendor.shared.generated.resources.catalog_editor_description_invalid
import sequovendor.shared.generated.resources.catalog_editor_discard_draft
import sequovendor.shared.generated.resources.catalog_editor_discard_draft_detail
import sequovendor.shared.generated.resources.catalog_editor_draft_discarded
import sequovendor.shared.generated.resources.catalog_editor_draft_existing
import sequovendor.shared.generated.resources.catalog_editor_draft_media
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
import sequovendor.shared.generated.resources.first_shop_approval_pending
import sequovendor.shared.generated.resources.first_shop_preview_product
import sequovendor.shared.generated.resources.first_shop_product_missing
import sequovendor.shared.generated.resources.vendor_help_catalog_cover_required
import sequovendor.shared.generated.resources.vendor_help_catalog_disable_then_photo
import sequovendor.shared.generated.resources.vendor_help_catalog_publish_title
import sequovendor.shared.generated.resources.vendor_help_catalog_save_then_photo
import sequovendor.shared.generated.resources.vendor_help_catalog_shop_hidden
import sequovendor.shared.generated.resources.catalog_list_add_photo
import sequovendor.shared.generated.resources.catalog_list_filter_title
import sequovendor.shared.generated.resources.catalog_list_product_count_single
import sequovendor.shared.generated.resources.catalog_list_product_count_plural
import sequovendor.shared.generated.resources.nav_catalog_subtitle

internal sealed interface CatalogEntryRequest {
    data object Add : CatalogEntryRequest
    data object Stock : CatalogEntryRequest
    data class Edit(val productId: String) : CatalogEntryRequest
}

@OptIn(ExperimentalUuidApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogContent(
    catalogProducts: List<CatalogProduct>,
    isLoading: Boolean,
    readFailure: ApiFailure?,
    lastLoadedAt: Instant?,
    draftReadFailure: ApiFailure? = null,
    onRefresh: () -> Unit,
    onSaveProduct: (CatalogProduct) -> Unit,
    onSaveDraft: (CatalogProduct) -> Unit,
    onDiscardDraft: (CatalogProduct) -> Unit,
    onArchiveProduct: (CatalogProduct) -> Unit,
    onRetryCreate: (CatalogProduct) -> Unit,
    loadProductSuggestions: suspend (String) -> List<CatalogProductReference> = { emptyList() },
    loadEssentialProducts: suspend () -> List<CatalogProductReference> = { emptyList() },
    loadCategories: suspend () -> List<CatalogCategory> = { emptyList() },
    libraryActions: ProductLibraryActions? = null,
    onSaveOptions: ((CatalogProduct, Long, List<CatalogFoodOptionGroup>) -> Unit)?,
    onAttachPhoto: ((CatalogProduct, CatalogCameraResult.Captured, CatalogCameraUploadTarget) -> Unit)?,
    photoUpload: CatalogPhotoUpload? = null,
    loadConfirmedPhoto: (suspend (CatalogProduct) -> ByteArray?)? = null,
    saveInProgress: Boolean,
    lastSaveState: CatalogDraftState?,
    lastSavedProductId: String? = null,
    saveError: ApiFailure?,
    onClearSaveResult: () -> Unit,
    modifier: Modifier = Modifier,
    galleryActions: CatalogGalleryActions? = null,
    optionsWriteResult: CatalogOptionsWriteResult? = null,
    onSetProductActive: ((CatalogProduct, Boolean) -> Unit)? = null,
    onSetProductAvailability: ((CatalogProduct, Boolean) -> Unit)? = null,
    availabilityWriteResult: CatalogAvailabilityWriteResult? = null,
    onUpdateCatalogAvailability: ((CatalogProduct, CatalogAvailabilityChange) -> Unit)? = null,
    entryRequest: CatalogEntryRequest? = null,
    onEntryRequestConsumed: (CatalogEntryRequest) -> Unit = {},
    publicPreviewProductIds: Set<String> = emptySet(),
    onPreviewProduct: ((String) -> Unit)? = null,
    publicationReadiness: FirstShopReadiness? = null,
    header: @Composable (title: String?, subtitle: String?, onBack: (() -> Unit)?, backEnabled: Boolean) -> Unit = { _, _, _, _ -> },
) {
    val products = remember(catalogProducts) { catalogProducts.visibleCatalogProducts() }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFilter by rememberSaveable { mutableStateOf(CatalogListFilter.All.name) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var editingProductId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingDraftTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var addingProduct by rememberSaveable { mutableStateOf(false) }
    val catalogList = rememberLazyListState()
    var keepWizardOpen by rememberSaveable { mutableStateOf(false) }
    var jumpToSavedPhoto by rememberSaveable { mutableStateOf(false) }
    var photoTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSavedOfferNotice by rememberSaveable { mutableStateOf(false) }
    var availabilityTarget by remember { mutableStateOf<CatalogProduct?>(null) }
    var showAvailabilityNotice by rememberSaveable { mutableStateOf(false) }

    fun backToList() {
        editingProductId = null
        editingDraftTarget = null
        addingProduct = false
        keepWizardOpen = false
        jumpToSavedPhoto = false
        photoTargetId = null
    }

    fun closeEditor() {
        if (saveInProgress) return
        backToList()
        onClearSaveResult()
    }

    fun openNewProduct() {
        onClearSaveResult()
        showSavedOfferNotice = false
        showAvailabilityNotice = false
        editingDraftTarget = null
        photoTargetId = null
        addingProduct = true
        editingProductId = "local-product-${Uuid.random()}"
    }

    fun openProduct(product: CatalogProduct, showPhotos: Boolean = false) {
        onClearSaveResult()
        showSavedOfferNotice = false
        showAvailabilityNotice = false
        jumpToSavedPhoto = false
        addingProduct = false
        editingDraftTarget = product.draftTargetId
        editingProductId = product.id
        photoTargetId = if (showPhotos) product.draftTargetId ?: product.id else null
    }

    val editorId = editingProductId
    val requestedProduct = (entryRequest as? CatalogEntryRequest.Edit)?.let { request ->
        products.firstOrNull { it.id == request.productId }?.let { offer ->
            products.firstOrNull { it.draftTargetId == offer.id } ?: offer
        }
    }
    VendorBackHandler(enabled = editorId != null, onBack = ::closeEditor)
    LaunchedEffect(lastSaveState, lastSavedProductId) {
        val state = lastSaveState ?: return@LaunchedEffect
        if (state == CatalogDraftState.LOCAL_DRAFT && keepWizardOpen) {
            keepWizardOpen = false
            onClearSaveResult()
            return@LaunchedEffect
        }
        val saved = products.firstOrNull { it.id == lastSavedProductId }
        if (state == CatalogDraftState.SERVER_SYNCED && jumpToSavedPhoto && saved != null && saved.isMissingPhoto()) {
            openProduct(saved, showPhotos = true)
            showSavedOfferNotice = true
        } else backToList()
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
            }
            is CatalogEntryRequest.Edit -> {
                val target = requestedProduct ?: return@LaunchedEffect
                openProduct(target)
            }
        }
        onEntryRequestConsumed(request)
    }

    val screen = Modifier.padding(horizontal = SequoDesign.ScreenGutter)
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
        val newProductDraft = product?.syncState == CatalogProductSyncState.LOCAL_DRAFT && product.draftTargetId == null
        val editorList = rememberLazyListState()
        Column(modifier.imePadding()) {
            header(
                appText(if (addingProduct || newProductDraft) Res.string.catalog_add else Res.string.catalog_edit),
                product?.let { it.productLibraryItem?.displayOfferTitle(LocalAppLanguage.current) ?: it.name }?.takeIf(String::isNotBlank),
                ::closeEditor,
                !saveInProgress,
            )
            if (entryRequest != null) {
                Column(Modifier.padding(horizontal = SequoDesign.ScreenGutter), verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap)) {
                    Text(
                        appText(if (entryRequest == CatalogEntryRequest.Stock) Res.string.dashboard_stock_pending else Res.string.first_shop_pending_editor),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = { onEntryRequestConsumed(entryRequest) }) {
                        Text(appText(Res.string.first_shop_cancel_jump))
                    }
                }
            }
            if (product != null && !newProductDraft && !product.pendingCreate) {
                key(product.id) {
                    ProductEditorCard(
                        product = product,
                        currentOffer = currentOffer,
                        publicationReadiness = publicationReadiness,
                        loadProductSuggestions = loadProductSuggestions,
                        loadEssentialProducts = loadEssentialProducts,
                        loadCategories = loadCategories,
                        onSave = onSaveProduct,
                        onSaveDraft = onSaveDraft,
                        onDiscardDraft = onDiscardDraft.takeUnless { addingProduct && products.none { it.id == product.id } },
                        onArchiveProduct = onArchiveProduct,
                        onSaveOptions = onSaveOptions?.let { save -> { revision, groups -> save(product, revision, groups) } },
                        optionsWriteResult = optionsWriteResult,
                        onSetProductActive = onSetProductActive,
                        onSetProductAvailability = onSetProductAvailability,
                        availabilityWriteResult = availabilityWriteResult,
                        onAttachPhoto = onAttachPhoto,
                        photoUpload = photoUpload,
                        loadConfirmedPhoto = loadConfirmedPhoto,
                        galleryActions = galleryActions,
                        isSaving = saveInProgress,
                        saveError = saveError,
                        isRefreshing = isLoading,
                        readFailure = readFailure,
                        onRefresh = onRefresh,
                        onClearSaveResult = onClearSaveResult,
                        showPhotosOnOpen = photoTargetId != null && targetId == photoTargetId,
                        modifier = Modifier.weight(1f),
                        onPreviewProduct = currentOffer?.id?.takeIf { it in publicPreviewProductIds }
                            ?.let { id -> onPreviewProduct?.let { preview -> { preview(id) } } },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    state = editorList,
                    contentPadding = PaddingValues(
                        start = SequoDesign.ScreenGutter,
                        end = SequoDesign.ScreenGutter,
                        top = 8.dp,
                        bottom = SequoDesign.SectionGap,
                    ),
                    verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
                ) {
                    when {
                        newProductDraft && !product.pendingCreate -> item(key = product.id) {
                            NewProductEditor(
                                product = product,
                                publicationReadiness = publicationReadiness,
                                loadCategories = loadCategories,
                                loadSuggestions = loadProductSuggestions,
                                loadEssentials = loadEssentialProducts,
                                libraryActions = libraryActions,
                                onSave = {
                                    keepWizardOpen = false
                                    jumpToSavedPhoto = onAttachPhoto != null && it.productLibraryItemId == null
                                    onSaveProduct(it)
                                },
                                onSaveDraft = {
                                    keepWizardOpen = false
                                    jumpToSavedPhoto = false
                                    onSaveDraft(it)
                                },
                                onSaveStep = {
                                    keepWizardOpen = true
                                    jumpToSavedPhoto = false
                                    onSaveDraft(it)
                                },
                                onStepChanged = { editorList.requestScrollToItem(0) },
                                onDiscardDraft = onDiscardDraft.takeIf { products.any { it.id == product.id } }
                                    ?.let { discard -> { discard(product) } },
                                canAttachPhoto = onAttachPhoto != null,
                                isSaving = saveInProgress,
                                saveError = saveError,
                            )
                        }
                        product?.pendingCreate == true -> item(key = product.id) {
                            PendingProductCreate(product, saveInProgress, saveError, onRetry = { onRetryCreate(product) })
                        }
                        isLoading -> item { VendorLoadingIndicator(appText(Res.string.catalog_loading)) }
                        else -> item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                VendorInlineError(appText(readFailure?.userMessage ?: Res.string.catalog_product_missing))
                                OutlinedButton(onClick = onRefresh) { Text(appText(Res.string.catalog_refresh)) }
                            }
                        }
                    }
                }
            }
            if (newProductDraft && WindowInsets.ime.getBottom(LocalDensity.current) > 0) {
                val focus = LocalFocusManager.current
                val keyboard = LocalSoftwareKeyboardController.current
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(onClick = {
                        focus.clearFocus()
                        keyboard?.hide()
                    }) { Text(appText(Res.string.catalog_wizard_hide_keyboard)) }
                }
            }
        }
        return
    }

    val focusManager = LocalFocusManager.current
    val language = LocalAppLanguage.current
    val categories = remember(products, selectedCategory, language) {
        (products.mapNotNull { it.category?.takeIf(String::isNotBlank) } + listOfNotNull(selectedCategory))
            .distinct().sortedBy { catalogCategoryLabel(it, language) }
    }
    val filter = CatalogListFilter.valueOf(selectedFilter)
    val searchMatches = remember(products, query, selectedCategory, language) {
        filterCatalogProducts(products, query, selectedCategory, CatalogListFilter.All) { product ->
            catalogCategorySummary(product.category, product.subcategory, language)
        }
    }
    val counts = remember(searchMatches) {
        CatalogListFilter.entries.associateWith { option -> searchMatches.count { it.matchesCatalogFilter(option) } }
    }
    val filteredProducts = remember(searchMatches, filter) { searchMatches.filter { it.matchesCatalogFilter(filter) } }
    val productCount = remember(products) { products.distinctBy { it.draftTargetId ?: it.id }.size }
    val subtitle = if (lastLoadedAt != null || productCount > 0) {
        val countLabel = if (productCount == 1) Res.string.catalog_list_product_count_single
            else Res.string.catalog_list_product_count_plural
        "${appText(Res.string.nav_catalog_subtitle)} · ${appText(countLabel).replace("{count}", productCount.toString())}"
    } else null

    fun clearFilters() {
        query = ""
        selectedCategory = null
        selectedFilter = CatalogListFilter.All.name
    }

    availabilityTarget?.let { target ->
        val result = availabilityWriteResult?.takeIf {
            it.productId == target.id && it.reviewedRevision == target.revision
        }
        val confirmed = result?.confirmedRevision
        LaunchedEffect(confirmed) {
            if (confirmed != null) {
                availabilityTarget = null
                showAvailabilityNotice = true
            }
        }
        val current = products.firstOrNull { it.id == target.id }
        val failure = result?.error
        val stale = current?.revision != target.revision ||
            (failure?.statusCode == 409 || failure?.statusCode == 412) && failure.code != ProductLibraryOfferAlreadyLinked
        val message = when {
            confirmed != null -> null
            stale -> Res.string.catalog_availability_stale
            failure?.code == ProductLibraryOfferAlreadyLinked -> Res.string.catalog_library_already_linked
            failure?.statusCode == 400 || failure?.statusCode == 422 -> Res.string.catalog_availability_invalid
            else -> failure?.userMessage
        }
        CatalogAvailabilitySheet(
            product = target,
            saving = saveInProgress,
            error = message?.let { appText(it) },
            onDismiss = { availabilityTarget = null },
            onSave = { change -> onUpdateCatalogAvailability?.invoke(target, change) },
            onReload = if (stale) ({
                availabilityTarget = null
                onRefresh()
            }) else null,
        )
    }

    if (filtersOpen && products.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { filtersOpen = false }) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = SequoDesign.ScreenGutter, vertical = SequoDesign.SectionGap),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(appText(Res.string.catalog_list_filter_title), style = MaterialTheme.typography.titleLarge)
                CatalogStatusFilters(filter, counts) { selectedFilter = it.name }
                if (categories.isNotEmpty()) {
                    Text(appText(Res.string.catalog_category_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        modifier = Modifier.selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VendorChip(appText(Res.string.catalog_category_all), selectedCategory == null, { selectedCategory = null })
                        categories.forEach { category ->
                            VendorChip(catalogCategoryLabel(category, language), selectedCategory == category, { selectedCategory = category })
                        }
                    }
                }
                if (query.isNotBlank() || selectedCategory != null || filter != CatalogListFilter.All) {
                    TextButton(onClick = ::clearFilters) { Text(appText(Res.string.catalog_reset_filters)) }
                }
            }
        }
    }

    Column(modifier.imePadding()) {
        header(null, subtitle, null, true)
        LazyColumn(
            modifier = screen.fillMaxWidth().weight(1f),
            state = catalogList,
            contentPadding = PaddingValues(top = 8.dp, bottom = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            item(key = "catalog-actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Button(
                            onClick = ::openNewProduct,
                            enabled = !saveInProgress,
                            modifier = Modifier.weight(1f).heightIn(min = SequoDesign.ControlHeight),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(appText(Res.string.catalog_add))
                        }
                        VendorInboxIconButton(
                            Icons.Filled.Refresh,
                            appText(Res.string.catalog_refresh_short),
                            onClick = onRefresh,
                            enabled = !isLoading,
                        )
                    }
                    if (isLoading || readFailure != null || lastLoadedAt != null) {
                        CatalogRefreshStatus(
                            lastLoadedAt,
                            isLoading,
                            readFailure,
                            hasDrafts = products.any { it.syncState == CatalogProductSyncState.LOCAL_DRAFT },
                        )
                    }
                }
            }
            if (showAvailabilityNotice) item(key = "availability-notice") {
                VendorConfirmedMessage(appText(Res.string.catalog_availability_updated))
            }
            val saveNotice = lastSaveState ?: CatalogDraftState.SERVER_SYNCED.takeIf { showSavedOfferNotice }
            if (saveNotice != null) item(key = "save-notice") {
                val message = appText(saveNotice.savedLabel())
                if (saveNotice == CatalogDraftState.SERVER_SYNCED || saveNotice == CatalogDraftState.ARCHIVED) {
                    VendorConfirmedMessage(message)
                }
                else Text(
                    message,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (draftReadFailure != null) item(key = "draft-read-failure") {
                VendorInlineError(appText(draftReadFailure.userMessage))
            }
            if (entryRequest is CatalogEntryRequest.Edit && requestedProduct == null && !isLoading) item(key = "missing-product") {
                Column {
                    VendorInlineError(appText(Res.string.first_shop_product_missing))
                    TextButton(onClick = { onEntryRequestConsumed(entryRequest) }) {
                        Text(appText(Res.string.first_shop_cancel_jump))
                    }
                }
            }
            if (products.isNotEmpty()) item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val searchLabel = appText(Res.string.catalog_search)
                    val filterLabel = appText(Res.string.catalog_list_filter_title)
                    VendorTextField(
                        value = query,
                        onValueChange = { query = it.take(80) },
                        placeholder = { Text(searchLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = searchLabel },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = {
                                focusManager.clearFocus()
                                filtersOpen = true
                            }) {
                                Icon(
                                    Icons.Outlined.Tune,
                                    contentDescription = filterLabel,
                                    tint = if (selectedCategory == null) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                    )
                    selectedCategory?.let { category ->
                        Text(
                            catalogCategoryLabel(category, language),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    CatalogStatusFilters(filter, counts) { selectedFilter = it.name }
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
                        onAction = ::clearFilters,
                        compact = true,
                    )
                }
            }
            items(filteredProducts, key = { "product-${it.id}" }) { product ->
                val draft = products.firstOrNull { it.draftTargetId == product.id }
                val canAddPhoto = !saveInProgress && onAttachPhoto != null &&
                    product.productLibraryItemId == null &&
                    !product.isDraft() && product.syncState == CatalogProductSyncState.SERVER_SYNCED &&
                    product.status != CatalogProductStatus.ARCHIVED && product.isMissingPhoto()
                ProductCard(
                    product = product,
                    hasEditDraft = draft != null,
                    loadConfirmedPhoto = loadConfirmedPhoto,
                    enabled = !saveInProgress,
                    onEdit = { openProduct(draft ?: product) },
                    onAvailability = if (onUpdateCatalogAvailability != null &&
                        product.syncState == CatalogProductSyncState.SERVER_SYNCED && product.revision != null
                    ) ({
                        focusManager.clearFocus()
                        onClearSaveResult()
                        showSavedOfferNotice = false
                        showAvailabilityNotice = false
                        availabilityTarget = product
                    }) else null,
                    onAddPhoto = if (canAddPhoto) ({ openProduct(draft ?: product, showPhotos = true) }) else null,
                )
            }
        }
    }
}

@Composable
private fun CatalogStatusFilters(
    selected: CatalogListFilter,
    counts: Map<CatalogListFilter, Int>,
    onSelect: (CatalogListFilter) -> Unit,
) {
    LazyRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(CatalogListFilter.entries, key = { it.name }) { option ->
            VendorChip(
                label = "${appText(option.label())} (${counts.getValue(option)})",
                selected = selected == option,
                onClick = { onSelect(option) },
                compact = true,
            )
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
    hasEditDraft: Boolean,
    loadConfirmedPhoto: (suspend (CatalogProduct) -> ByteArray?)?,
    enabled: Boolean,
    onEdit: () -> Unit,
    onAvailability: (() -> Unit)?,
    onAddPhoto: (() -> Unit)?,
) {
    val localDraft = product.syncState == CatalogProductSyncState.LOCAL_DRAFT
    val isDraft = product.isDraft()
    val missingPhoto = product.isMissingPhoto()
    val status = when {
        isDraft -> CatalogProductStatus.DRAFT
        product.catalogAvailability() == CatalogAvailability.PAUSED -> CatalogProductStatus.PAUSED
        else -> product.status
    }
    val action = appText(when {
        product.pendingCreate -> Res.string.catalog_review_pending
        localDraft || hasEditDraft -> Res.string.catalog_resume_draft
        else -> Res.string.catalog_edit
    })
    val colors = MaterialTheme.colorScheme
    val availabilityLabel = appText(Res.string.catalog_availability_title)
    val interaction = if (onAvailability != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            onClickLabel = action,
            onClick = onEdit,
            onLongClickLabel = availabilityLabel,
            onLongClick = onAvailability,
        )
    } else Modifier
    VendorCard {
        Column(
            Modifier.fillMaxWidth().then(interaction).padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (onAddPhoto != null) {
                    CatalogAddPhotoTile(onAddPhoto)
                } else {
                    val hasManagedCover = product.syncState == CatalogProductSyncState.SERVER_SYNCED &&
                        (product.imageUrl == "/api/catalog/products/${product.id}/image" ||
                            product.imageUrl.managedGalleryPhotoId(product.id) != null)
                    CatalogThumbnail(
                        requestKey = listOf(product.id, product.imageUrl, product.capturedAtLabel, hasManagedCover),
                        modifier = Modifier.size(78.dp),
                    ) {
                        if (hasManagedCover) loadConfirmedPhoto?.invoke(product) else null
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        (product.productLibraryItem?.displayOfferTitle(LocalAppLanguage.current) ?: product.name)
                            .ifBlank { appText(Res.string.catalog_wizard_untitled) },
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val category = catalogCategorySummary(product.category, product.subcategory, LocalAppLanguage.current)
                    if (category.isNotEmpty()) {
                        Text(category, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    val productReference = product.merchantReference?.takeIf(String::isNotBlank)
                        ?: product.publicReference?.takeIf(String::isNotBlank)
                    productReference?.let { reference ->
                        Text(
                            appText(Res.string.catalog_product_reference).replace("{reference}", reference),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    FlowRow(
                        modifier = Modifier.padding(top = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        VendorStatusBadge(
                            when {
                                product.pendingCreate -> appText(Res.string.catalog_pending_create_badge)
                                localDraft && isDraft -> appText(Res.string.catalog_local_draft_badge)
                                else -> status.label()
                            },
                            when (status) {
                                CatalogProductStatus.ACTIVE -> VendorStatusTone.Active
                                CatalogProductStatus.INACTIVE, CatalogProductStatus.PAUSED -> VendorStatusTone.Attention
                                else -> VendorStatusTone.Neutral
                            },
                            showActiveDot = status == CatalogProductStatus.ACTIVE,
                        )
                        if (!isDraft && status != CatalogProductStatus.PAUSED) {
                            VendorStatusBadge(
                                appText(product.stockLabel()),
                                if (product.outOfStock) VendorStatusTone.Attention else VendorStatusTone.Active,
                            )
                        }
                    }
                    if (!product.outOfStock && product.hasUnavailableRequiredOptions()) {
                        Text(
                            appText(Res.string.catalog_options_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    VendorStatusBadge(
                        appText(product.photoStatusLabel()),
                        when {
                            missingPhoto -> VendorStatusTone.Critical
                            product.cameraVerified -> VendorStatusTone.Active
                            else -> VendorStatusTone.Neutral
                        },
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                if (onAvailability != null) {
                    IconButton(onClick = onAvailability, enabled = enabled) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = availabilityLabel, tint = colors.onSurfaceVariant)
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = .55f))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    product.priceCfa.formatCfaOrDash(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = onEdit,
                    enabled = enabled,
                    contentPadding = PaddingValues(start = 4.dp),
                ) {
                    Text(action, modifier = Modifier.weight(1f, fill = false))
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.padding(start = 6.dp).size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogAddPhotoTile(onAddPhoto: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val radius = 10.dp
    val shape = RoundedCornerShape(radius)
    Column(
        Modifier.width(78.dp).heightIn(min = 78.dp).clip(shape)
            .background(colors.surfaceContainerLow)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = colors.outlineVariant,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .clickable(role = Role.Button, onClick = onAddPhoto)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(26.dp),
            tint = colors.onSurfaceVariant)
        Text(appText(Res.string.catalog_list_add_photo), style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

private enum class CatalogEditorField(val tab: CatalogEditorTab) {
    Name(CatalogEditorTab.Basics),
    Detail(CatalogEditorTab.Basics),
    Category(CatalogEditorTab.Basics),
    Subcategory(CatalogEditorTab.Basics),
    OptionHint(CatalogEditorTab.Basics),
    Price(CatalogEditorTab.Pricing),
    OriginalPrice(CatalogEditorTab.Pricing),
    Weight(CatalogEditorTab.Stock),
    BargainingFloor(CatalogEditorTab.Pricing),
    Volume(CatalogEditorTab.Stock),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductEditorCard(
    product: CatalogProduct,
    currentOffer: CatalogProduct?,
    publicationReadiness: FirstShopReadiness?,
    loadProductSuggestions: suspend (String) -> List<CatalogProductReference>,
    loadEssentialProducts: suspend () -> List<CatalogProductReference>,
    loadCategories: suspend () -> List<CatalogCategory>,
    onSave: (CatalogProduct) -> Unit,
    onSaveDraft: (CatalogProduct) -> Unit,
    onDiscardDraft: ((CatalogProduct) -> Unit)?,
    onArchiveProduct: (CatalogProduct) -> Unit,
    onSaveOptions: ((Long, List<CatalogFoodOptionGroup>) -> Unit)?,
    optionsWriteResult: CatalogOptionsWriteResult?,
    onSetProductActive: ((CatalogProduct, Boolean) -> Unit)?,
    onSetProductAvailability: ((CatalogProduct, Boolean) -> Unit)?,
    availabilityWriteResult: CatalogAvailabilityWriteResult?,
    onAttachPhoto: ((CatalogProduct, CatalogCameraResult.Captured, CatalogCameraUploadTarget) -> Unit)?,
    photoUpload: CatalogPhotoUpload?,
    loadConfirmedPhoto: (suspend (CatalogProduct) -> ByteArray?)?,
    galleryActions: CatalogGalleryActions?,
    isSaving: Boolean,
    saveError: ApiFailure?,
    isRefreshing: Boolean,
    readFailure: ApiFailure?,
    onRefresh: () -> Unit,
    onClearSaveResult: () -> Unit,
    showPhotosOnOpen: Boolean = false,
    onPreviewProduct: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isLocalDraft = product.syncState == CatalogProductSyncState.LOCAL_DRAFT
    val linkedPack = (currentOffer?.productLibraryItemId ?: product.productLibraryItemId) != null
    val libraryItem = currentOffer?.productLibraryItem ?: product.productLibraryItem
    var activeTabName by rememberSaveable(product.id) {
        mutableStateOf((if (showPhotosOnOpen) CatalogEditorTab.Photos else CatalogEditorTab.Basics).name)
    }
    val activeTab = CatalogEditorTab.valueOf(activeTabName)
    val tabState = rememberSaveableStateHolder()
    val captureState = rememberCatalogPhotoCaptureState(product.id)
    var expectedRevision by rememberSaveable(product.id) { mutableStateOf(product.revision) }
    var offerBeforePhotoChange by remember(product.id) { mutableStateOf<CatalogProduct?>(null) }
    var offerBeforeAvailabilityChange by remember(product.id) { mutableStateOf<CatalogProduct?>(null) }
    var galleryMode by remember(product.id) { mutableStateOf<CatalogGalleryMode?>(null) }
    var confirmedGallery by remember(product.id) { mutableStateOf<CatalogProductGallery?>(null) }
    var reviewedOffer by remember(product.id) { mutableStateOf<CatalogProduct?>(null) }
    var confirmDiscard by remember(product.id) { mutableStateOf(false) }
    var removalTarget by remember(product.id) { mutableStateOf<CatalogProduct?>(null) }
    var categoryPickerOpen by remember(product.id) { mutableStateOf(false) }
    var editCategoryCode by rememberSaveable(product.id) { mutableStateOf(false) }
    val language = LocalAppLanguage.current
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

    val currentOfferChanged = offerRevision != null && offerRevision != expectedRevision
    val saveConflict = saveError?.statusCode == 409 || saveError?.statusCode == 412
    val mustReview = currentOfferChanged || saveConflict || expectedRevision == null
    val mayReview = currentOfferChanged && !isRefreshing && readFailure == null && !isSaving

    val initialStatusName = rememberSaveable(product.id) { (product.draftOfferStatus ?: product.status).name }
    val currentStatus = CatalogProductStatus.valueOf(initialStatusName)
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
    var detail by rememberSaveable(product.id) { mutableStateOf(product.detail.orEmpty()) }
    var optionHint by rememberSaveable(product.id) { mutableStateOf(product.optionHint.orEmpty()) }
    var price by rememberSaveable(product.id) { mutableStateOf(product.priceCfa?.toString().orEmpty()) }
    var originalPrice by rememberSaveable(product.id) { mutableStateOf(product.originalPriceCfa?.toString().orEmpty()) }
    var available by rememberSaveable(product.id) { mutableStateOf(currentStatus == CatalogProductStatus.ACTIVE) }
    var bargainingEnabled by rememberSaveable(product.id) { mutableStateOf(product.bargainingEnabled) }
    val initialBargainFloor = if (product.bargainFloorCleared) null
        else product.bargainFloorCfa ?: currentOffer?.bargainFloorCfa
    var changedBargainFloor by rememberSaveable(product.id) { mutableStateOf<String?>(null) }
    val initialBargainFloorInput = initialBargainFloor?.toString().orEmpty()
    val draftBargainFloor = changedBargainFloor ?: initialBargainFloorInput
    val bargainFloorInput = if (!bargainingEnabled && draftBargainFloor.isNotBlank() && draftBargainFloor.catalogWholeNumber() == null) {
        initialBargainFloorInput
    } else draftBargainFloor
    var weightInput by rememberSaveable(product.id) { mutableStateOf(product.unitDeliveryWeightGrams?.toString().orEmpty()) }
    var bulky by rememberSaveable(product.id) { mutableStateOf(product.bulky) }

    var suggestions by remember(product.id) { mutableStateOf<List<CatalogProductReference>>(emptyList()) }
    var suggestionsLoading by remember(product.id) { mutableStateOf(false) }
    var suggestionsFailed by remember(product.id) { mutableStateOf(false) }
    val suggest by rememberUpdatedState(loadProductSuggestions)
    LaunchedEffect(name, showSuggestions) {
        suggestions = emptyList()
        suggestionsFailed = false
        suggestionsLoading = false
        if (showSuggestions && name.trim().length >= 2 && !name.catalogTextInvalid(180)) {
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

    val editsListingWithDetails = onSetProductActive == null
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
    val categoryInvalid = category.isNotBlank() && !categoryCode.matches(category.trim())
    val linkedCategoryMismatch = !linkedPack && sharedReference?.compatibleWith(category) == false
    val originalOffer = currentOffer ?: product
    val automaticDeliveryWeight = weightInput.isBlank() && originalOffer.usesAutomaticClothingDeliveryWeight(
        category = category,
        subcategory = subcategory,
        reference = sharedReference,
        bulky = bulky,
        linkedPack = linkedPack,
    )
    val changedLinkedClassification = category.trim() != originalOffer.category.orEmpty() ||
        sharedReference?.id != originalOffer.productReference?.id
    val capacityAllowed = !linkedPack && catalogProductCapabilities(category, subcategory, sharedReference).allowsPackagedVolume
    var volumeUnit by rememberSaveable(product.id) { mutableStateOf(CatalogVolumeUnit.ML) }
    var volumeText by rememberSaveable(product.id) {
        mutableStateOf(catalogPackageVolumeInput(product.packageVolumeMl, CatalogVolumeUnit.ML))
    }
    val changedVolume = catalogPackageVolumeMl(volumeText, volumeUnit)
    val packageVolume = changedVolume.takeIf { capacityAllowed }
    val invalidVolume = capacityAllowed && volumeText.isNotBlank() && changedVolume == null
    val subcategoryInvalid = subcategory.catalogTextInvalid(128)
    val detailInvalid = detail.catalogTextInvalid(500)
    val optionHintInvalid = optionHint.catalogTextInvalid(240)
    val acceptsPreparationNotes = category.trim().equals("food", ignoreCase = true)
    val hasPreparationOptions = (currentOffer ?: product).foodOptionGroups.any { it.type == "PREPARATION" }
    val preparationGuidance = acceptsPreparationNotes || hasPreparationOptions
    val priceInvalid = price.isNotBlank() && parsedPrice == null
    val originalPriceInvalid = originalPrice.isNotBlank() && parsedOriginalPrice == null
    val weightInvalid = weightInput.isNotBlank() && unitWeight == null
    val priceRequired = product.priceCfa != null ||
        (editsListingWithDetails && available && currentStatus != CatalogProductStatus.ACTIVE)
    var reviewRequiredName by rememberSaveable(product.id) { mutableStateOf(false) }
    var reviewRequiredPrice by rememberSaveable(product.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var fieldToFocus by remember(product.id) { mutableStateOf<CatalogEditorField?>(null) }
    fun selectTab(tab: CatalogEditorTab) {
        if (tab == activeTab) return
        focusManager.clearFocus()
        keyboard?.hide()
        showSuggestions = false
        fieldToFocus = null
        activeTabName = tab.name
    }
    val fieldFocus = remember(product.id) { CatalogEditorField.entries.associateWith { FocusRequester() } }
    val fieldErrors = mapOf(
        CatalogEditorField.Name to when {
            linkedPack -> null
            name.isBlank() -> Res.string.catalog_editor_name_required
            nameInvalid -> Res.string.catalog_editor_name_invalid
            else -> null
        },
        CatalogEditorField.Detail to Res.string.catalog_editor_description_invalid.takeIf { !linkedPack && detailInvalid },
        CatalogEditorField.Category to Res.string.catalog_editor_category_invalid.takeIf { !linkedPack && categoryInvalid },
        CatalogEditorField.Subcategory to Res.string.catalog_editor_subcategory_invalid.takeIf { !linkedPack && subcategoryInvalid },
        CatalogEditorField.OptionHint to Res.string.catalog_editor_option_hint_invalid.takeIf { optionHintInvalid },
        CatalogEditorField.Price to when {
            priceInvalid -> Res.string.catalog_editor_price_invalid
            priceRequired && price.isBlank() -> Res.string.catalog_editor_price_required
            else -> null
        },
        CatalogEditorField.OriginalPrice to Res.string.catalog_editor_price_invalid.takeIf { originalPriceInvalid },
        CatalogEditorField.Weight to Res.string.catalog_editor_weight_invalid.takeIf { weightInvalid },
        CatalogEditorField.BargainingFloor to bargainFloorError,
    )
    fun validate(forOnlineSave: Boolean): Boolean {
        reviewRequiredName = true
        reviewRequiredPrice = forOnlineSave
        if (!invalidVolume && forOnlineSave && linkedCategoryMismatch && changedLinkedClassification) {
            selectTab(CatalogEditorTab.Basics)
            return false
        }
        val firstInvalid = if (invalidVolume) CatalogEditorField.Volume else fieldErrors.entries.firstOrNull { (_, message) ->
            message != null && (forOnlineSave || message != Res.string.catalog_editor_price_required)
        }?.key
        if (firstInvalid != null) {
            selectTab(firstInvalid.tab)
            fieldToFocus = firstInvalid
            return false
        }
        focusManager.clearFocus()
        return true
    }
    LaunchedEffect(activeTab, fieldToFocus) {
        val field = fieldToFocus?.takeIf { it.tab == activeTab } ?: return@LaunchedEffect
        withFrameNanos { }
        fieldFocus.getValue(field).requestFocus()
        fieldToFocus = null
    }
    val photoState = currentOffer ?: product
    val missingRequiredPhoto = photoState.photoRequired && photoState.imageUrl.isNullOrBlank()
    val statusAllowed = !editsListingWithDetails || !available || !missingRequiredPhoto ||
        currentOffer?.status == CatalogProductStatus.ACTIVE
    val canSaveOnline = !isSaving && statusAllowed && !mustReview && currentOffer != null
    val canToggleAvailability = !isSaving && (available || !missingRequiredPhoto || currentOffer?.status == CatalogProductStatus.ACTIVE)
    val shopPublicationBlocker = when {
        publicationReadiness?.storeStatus == ModerationSuspendedStatus -> Res.string.vendor_moderation_shop_suspended
        publicationReadiness?.approvalStatus == "NOT_APPROVED" -> Res.string.first_shop_approval_pending
        publicationReadiness?.requirements?.contains("STOREFRONT_HIDDEN") == true -> Res.string.vendor_help_catalog_shop_hidden
        else -> null
    }
    val confirmedPhotoRequired = publicationReadiness?.products?.any { readiness ->
        offerRevision != null && readiness.productId == currentOffer?.id && readiness.revision == offerRevision &&
            readiness.photoRequired && !readiness.photoReady
    } == true
    val activationBlocker = shopPublicationBlocker
        ?: Res.string.catalog_wizard_category_mismatch.takeIf {
            !linkedPack &&
            currentOffer?.let { it.productReference?.compatibleWith(it.category) == false } == true
        }
        ?: Res.string.vendor_help_catalog_cover_required.takeIf { missingRequiredPhoto || confirmedPhotoRequired }
    fun chooseReference(reference: CatalogProductReference) {
        if (name.isBlank() || name == sharedReference?.name) name = reference.name
        if (category != reference.category) subcategory = ""
        category = reference.category
        reference.knownSubtype()?.let { subcategory = it }
        encodedReference = defaultNetworkJson.encodeToString(CatalogProductReference.serializer(), reference)
        referenceCleared = false
        showSuggestions = false
        focusManager.clearFocus()
    }

    fun editedProduct() = product.copy(
        name = if (linkedPack) currentOffer?.name ?: product.name else name.trim(),
        productLibraryItemId = currentOffer?.productLibraryItemId ?: product.productLibraryItemId,
        productLibraryItem = libraryItem,
        productReference = sharedReference,
        sharedReferenceCleared = referenceCleared,
        category = if (linkedPack) currentOffer?.category ?: product.category else category.trim().ifBlank { null },
        subcategory = if (linkedPack) currentOffer?.subcategory ?: product.subcategory else subcategory.trim().ifBlank { null },
        detail = if (linkedPack) currentOffer?.detail ?: product.detail else detail.trim().ifBlank { null },
        optionHint = optionHint.trim().ifBlank { null },
        priceCfa = parsedPrice,
        originalPriceCfa = parsedOriginalPrice,
        status = status,
        outOfStock = currentOffer?.outOfStock ?: product.outOfStock,
        bargainingEnabled = bargainingEnabled,
        bargainFloorCfa = parsedBargainFloor,
        bargainFloorCleared = bargainFloorInput.isBlank() &&
            (product.bargainFloorCleared || changedBargainFloor?.isBlank() == true && initialBargainFloor != null),
        unitDeliveryWeightGrams = unitWeight,
        packageVolumeMl = if (linkedPack) currentOffer?.packageVolumeMl ?: product.packageVolumeMl else packageVolume,
        packageVolumeCleared = !linkedPack && packageVolume == null &&
            (product.packageVolumeCleared || originalOffer.packageVolumeMl != null),
        bulky = bulky,
        revision = expectedRevision,
    )

    if (!linkedPack && essentialsOpen) {
        EssentialProductPicker(loadEssentialProducts, onDismiss = { essentialsOpen = false }) { reference ->
            chooseReference(reference)
            essentialsOpen = false
        }
    }
    if (!linkedPack && categoryPickerOpen) {
        CatalogCategoryPicker(
            loadCategories,
            category.trim(),
            onDismiss = { categoryPickerOpen = false },
            onEnterCode = {
                editCategoryCode = true
                categoryPickerOpen = false
            },
        ) { key ->
            if (category != key) subcategory = ""
            category = key
            editCategoryCode = false
            categoryPickerOpen = false
        }
    }
    removalTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removalTarget = null },
            title = { Text(appText(Res.string.catalog_remove_offer_title)) },
            text = { Text(appText(Res.string.catalog_remove_offer_detail).replace("{name}", target.name)) },
            confirmButton = {
                TextButton(
                    onClick = { removalTarget = null; onArchiveProduct(target) },
                    enabled = !isSaving,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(appText(Res.string.catalog_remove_offer)) }
            },
            dismissButton = {
                TextButton(onClick = { removalTarget = null }) { Text(appText(Res.string.catalog_editor_cancel)) }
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
            canUseRevision = mayReview && offer.revision == currentOffer.revision,
            onUseRevision = {
                expectedRevision = offer.revision
                reviewedOffer = null
                onClearSaveResult()
            },
            onDismiss = { reviewedOffer = null },
        )
    }

    val mode = galleryMode
    if (!linkedPack && currentOffer != null && galleryActions != null && mode != null) {
        CatalogGallerySheet(
            product = currentOffer,
            actions = galleryActions,
            mode = mode,
            onSaving = { before -> offerBeforePhotoChange = before },
            onSaved = { saved -> confirmedGallery = saved },
            onDismiss = { galleryMode = null },
        )
    }

    Column(modifier.fillMaxWidth()) {
        CatalogEditorTabBar(activeTab, ::selectTab)
        tabState.SaveableStateProvider(activeTab.name) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(
                    start = SequoDesign.ScreenGutter,
                    end = SequoDesign.ScreenGutter,
                    top = 6.dp,
                    bottom = SequoDesign.SectionGap,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mustReview || currentOffer == null) {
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
                if (saveError != null && !saveConflict) {
                    val label = when (saveError.statusCode) {
                        400, 422 -> Res.string.catalog_editor_invalid
                        else -> saveError.userMessage
                    }
                    VendorInlineError(appText(label), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                }
                when (activeTab) {
                    CatalogEditorTab.Basics -> {
                        if (isLocalDraft) {
                            Text(
                                appText(Res.string.catalog_editor_draft_existing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        CatalogEditorSection {
                            CatalogEditorStepHeading(activeTab)
                            if (linkedPack) {
                                Text(appText(Res.string.catalog_library_managed), style = MaterialTheme.typography.labelLarge)
                                if (libraryItem != null) {
                                    ProductLibraryPackDetails(libraryItem)
                                    val description = libraryItem.descriptionFr?.takeIf { language == AppLanguage.French }
                                        ?: libraryItem.description
                                    description?.takeIf(String::isNotBlank)?.let { Text(it) }
                                } else {
                                    Text(currentOffer?.name ?: product.name, style = MaterialTheme.typography.titleMedium)
                                }
                            } else {
                                CatalogEditorInput(
                                    name, { name = it; showSuggestions = true }, Res.string.catalog_editor_name,
                                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Name)),
                                    error = fieldErrors[CatalogEditorField.Name].takeIf { nameInvalid || reviewRequiredName },
                                    enabled = !isSaving, compact = true, required = true,
                                )
                                if (showSuggestions && name.trim().length >= 2 && !nameInvalid) {
                                    when {
                                        suggestionsLoading -> Text(appText(Res.string.catalog_shared_loading), style = MaterialTheme.typography.bodySmall)
                                        suggestionsFailed -> Text(appText(Res.string.catalog_shared_unavailable), style = MaterialTheme.typography.bodySmall)
                                        suggestions.isEmpty() -> Text(appText(Res.string.catalog_shared_none), style = MaterialTheme.typography.bodySmall)
                                        else -> suggestions.forEach { reference ->
                                            OutlinedButton(onClick = { chooseReference(reference) }, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                                                Column(Modifier.fillMaxWidth()) {
                                                    Text(reference.name, style = MaterialTheme.typography.titleSmall)
                                                    Text(catalogCategoryLabel(reference.category, language),
                                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                                CatalogEditorReferencePanel(
                                    referenceName = sharedReference?.name,
                                    enabled = !isSaving,
                                    onUnlink = {
                                        encodedReference = null
                                        referenceCleared = true
                                        showSuggestions = false
                                    },
                                    onChooseEssential = {
                                        focusManager.clearFocus()
                                        essentialsOpen = true
                                    },
                                )
                                if (editCategoryCode || categoryInvalid) {
                                    CatalogEditorInput(
                                        category, { category = it }, Res.string.catalog_editor_category,
                                        modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Category)),
                                        error = fieldErrors[CatalogEditorField.Category], enabled = !isSaving && sharedReference == null,
                                        compact = true,
                                    )
                                }
                                CatalogEditorCategoryFields(
                                    categoryField = {
                                        val displayCategory = category.takeIf { it.isNotBlank() && !editCategoryCode && !categoryInvalid }
                                            ?.let { catalogCategoryLabel(it, language) }
                                        CatalogEditorCategoryField(
                                            value = displayCategory,
                                            enabled = !isSaving,
                                            onChoose = if (sharedReference == null) ({
                                                focusManager.clearFocus()
                                                categoryPickerOpen = true
                                            }) else null,
                                        )
                                    },
                                    subcategoryField = {
                                        CatalogEditorInput(
                                            subcategory, { subcategory = it }, Res.string.catalog_editor_subcategory,
                                            modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Subcategory)),
                                            error = fieldErrors[CatalogEditorField.Subcategory], enabled = !isSaving,
                                            compact = true, muted = sharedReference != null,
                                        )
                                    },
                                )
                                if (sharedReference != null) {
                                    Text(appText(Res.string.catalog_wizard_category_linked), style = MaterialTheme.typography.bodySmall)
                                    if (linkedCategoryMismatch) {
                                        OutlinedButton(onClick = { chooseReference(sharedReference) }, enabled = !isSaving) {
                                            Text(appText(Res.string.catalog_wizard_apply_reference_category))
                                        }
                                    }
                                }
                                CatalogEditorInput(
                                    detail, { detail = it.catalogSingleParagraph() }, Res.string.catalog_editor_detail,
                                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Detail)),
                                    error = fieldErrors[CatalogEditorField.Detail], enabled = !isSaving, minLines = 2,
                                    compact = true,
                                )
                            }
                            CatalogEditorInput(
                                optionHint, { optionHint = it.catalogSingleParagraph() },
                                if (preparationGuidance) Res.string.catalog_editor_preparation_guidance else Res.string.catalog_editor_option_hint,
                                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.OptionHint)),
                                error = fieldErrors[CatalogEditorField.OptionHint], enabled = !isSaving,
                                compact = true,
                                placeholder = Res.string.catalog_edit_note_example.takeUnless { preparationGuidance },
                                help = when {
                                    acceptsPreparationNotes -> Res.string.catalog_editor_preparation_guidance_note_help
                                    hasPreparationOptions -> Res.string.catalog_editor_preparation_guidance_help
                                    else -> null
                                },
                            )
                            if (linkedCategoryMismatch) {
                                VendorInlineError(appText(Res.string.catalog_wizard_category_mismatch))
                            }
                        }
                        currentOffer?.let { offer ->
                            CatalogEditorSection {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                ) {
                                    VendorStatusBadge(offer.status.label(), when (offer.status) {
                                        CatalogProductStatus.ACTIVE -> VendorStatusTone.Active
                                        CatalogProductStatus.INACTIVE, CatalogProductStatus.PAUSED -> VendorStatusTone.Attention
                                        CatalogProductStatus.DRAFT, CatalogProductStatus.ARCHIVED -> VendorStatusTone.Neutral
                                    })
                                    VendorStatusBadge(appText(offer.stockLabel()),
                                        if (offer.outOfStock) VendorStatusTone.Attention else VendorStatusTone.Active)
                                    offer.priceCfa?.let { VendorStatusBadge(it.formatCfaOrDash(), VendorStatusTone.Neutral) }
                                    TextButton(onClick = { selectTab(CatalogEditorTab.Stock) }) {
                                        Text(appText(Res.string.catalog_edit_status_settings))
                                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null,
                                            modifier = Modifier.padding(start = 4.dp).size(16.dp))
                                    }
                                }
                            }
                        }
                        if (onPreviewProduct != null) {
                            TextButton(onClick = onPreviewProduct, enabled = !isSaving) {
                                Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.padding(end = 7.dp).size(18.dp))
                                Text(appText(Res.string.first_shop_preview_product))
                            }
                        }
                    }
                    CatalogEditorTab.Pricing -> {
                        CatalogEditorSection(contentSpacing = 14.dp) {
                            CatalogEditorStepHeading(activeTab)
                            CatalogEditorInput(
                                price, { price = it }, Res.string.catalog_editor_price,
                                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Price)),
                                error = fieldErrors[CatalogEditorField.Price].takeIf { priceInvalid || reviewRequiredPrice },
                                enabled = !isSaving, numeric = true, compact = true, required = priceRequired, unit = "CFA",
                            )
                            CatalogEditorInput(
                                originalPrice, { originalPrice = it }, Res.string.catalog_editor_original_price,
                                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.OriginalPrice)),
                                error = fieldErrors[CatalogEditorField.OriginalPrice], enabled = !isSaving, numeric = true,
                                compact = true, unit = "CFA",
                                placeholder = Res.string.catalog_edit_original_price_example,
                                help = Res.string.catalog_edit_original_price_help,
                            )
                        }
                        CatalogEditorSection(contentSpacing = 14.dp) {
                            Text(
                                appText(Res.string.catalog_editor_bargaining_title),
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            CatalogSwitch(
                                Res.string.catalog_editor_bargaining, bargainingEnabled, !isSaving,
                                help = Res.string.catalog_edit_negotiation_hint,
                            ) {
                                if (!it) focusManager.clearFocus()
                                bargainingEnabled = it
                            }
                            val clearMinimum: (@Composable () -> Unit)? = if (bargainingEnabled && bargainFloorInput.isNotBlank()) {
                                {
                                    IconButton(onClick = { changedBargainFloor = "" }, enabled = !isSaving) {
                                        Icon(Icons.Filled.Close, contentDescription = appText(Res.string.catalog_editor_bargaining_floor_clear))
                                    }
                                }
                            } else null
                            CatalogEditorInput(
                                bargainFloorInput, { changedBargainFloor = it }, Res.string.catalog_editor_bargaining_floor,
                                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.BargainingFloor)),
                                error = fieldErrors[CatalogEditorField.BargainingFloor],
                                enabled = bargainingEnabled && !isSaving, numeric = true,
                                help = if (bargainingEnabled) Res.string.catalog_edit_minimum_help else Res.string.catalog_edit_minimum_disabled,
                                compact = true, muted = !bargainingEnabled, unit = "CFA",
                                placeholder = Res.string.catalog_edit_minimum_example,
                                trailingIcon = clearMinimum,
                            )
                            if (bargainingEnabled && !priceInvalid && bargainFloorError == null &&
                                (parsedPrice == null || parsedPrice <= maxOf(1, parsedBargainFloor ?: 0))
                            ) {
                                Text(
                                    appText(Res.string.catalog_editor_bargaining_no_price_range),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!bargainingEnabled && currentOffer?.bargainingEnabled == true) {
                                Text(
                                    appText(Res.string.catalog_editor_bargaining_open_threads),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    CatalogEditorTab.Photos -> {
                        CatalogEditorSection {
                            CatalogEditorStepHeading(activeTab)
                            if (linkedPack) {
                                PublishedPackPhotos(currentOffer, loadConfirmedPhoto)
                            } else if (currentOffer != null) {
                                if (readFailure != null && !isRefreshing &&
                                    (confirmedGallery?.revision ?: Long.MIN_VALUE) > (currentOffer.revision ?: Long.MIN_VALUE)
                                ) {
                                    VendorInlineError(appText(readFailure.userMessage))
                                    OutlinedButton(onClick = onRefresh, enabled = !isSaving) {
                                        Text(appText(Res.string.catalog_editor_refresh_offer))
                                    }
                                }
                                val offerImageUrl = currentOffer.imageUrl
                                val previewLoader: (suspend (CatalogProduct) -> ByteArray?)? = if (offerImageUrl?.startsWith("/api/catalog/products/") == true) {
                                    loadConfirmedPhoto
                                } else if (offerImageUrl?.startsWith("https://") == true && galleryActions != null) {
                                    { offer ->
                                        val gallery = confirmedGallery?.takeIf { it.productId == offer.id && it.revision == offer.revision }
                                            ?: (galleryActions.load(offer) as? ApiResult.Success)?.value
                                        val coverId = gallery?.coverId
                                        val cover = gallery?.images?.firstOrNull {
                                            it.id == coverId && it.moderationStatus.equals("Approved", ignoreCase = true)
                                        }
                                        cover?.let { approvedCover ->
                                            approvedCover.publicUrl?.takeIf { it == offerImageUrl }
                                                ?.let { source -> galleryActions.loadImage(offer, approvedCover.id, source) }
                                        }
                                    }
                                } else null
                                CatalogPhotoPanel(
                                    product = currentOffer,
                                    captureState = captureState,
                                    isEditingDraft = isLocalDraft,
                                    isSaving = isSaving,
                                    upload = photoUpload,
                                    loadConfirmedPhoto = previewLoader,
                                    onSubmit = onAttachPhoto?.let { upload ->
                                        { capture, destination ->
                                            offerBeforePhotoChange = currentOffer
                                            upload(currentOffer, capture, destination)
                                        }
                                    },
                                    onManageGallery = galleryActions?.let { { galleryMode = CatalogGalleryMode.Gallery } },
                                    onChooseApprovedReference = galleryActions?.let { { galleryMode = CatalogGalleryMode.ApprovedReferences } },
                                )
                                if (onAttachPhoto != null) CatalogEditorPhotoTips()
                            } else {
                                Text(appText(Res.string.catalog_editor_draft_media), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    CatalogEditorTab.Stock -> {
                        CatalogEditorSection {
                            CatalogEditorStepHeading(activeTab)
                            Text(
                                appText(Res.string.catalog_editor_availability),
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (currentOffer != null && onSetProductActive != null && onSetProductAvailability != null) {
                                val failure = availabilityReceipt?.error
                                CatalogAvailabilityPanel(
                                    offer = currentOffer,
                                    publicationBlocker = activationBlocker,
                                    enabled = !isSaving && !isRefreshing,
                                    saving = isSaving && offerBeforeAvailabilityChange != null,
                                    failure = failure,
                                    awaitingRefresh = failure?.code != ProductLibraryOfferAlreadyLinked &&
                                        (failure?.statusCode == 409 || failure?.statusCode == 412) &&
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
                            if (editsListingWithDetails) {
                                CatalogSwitch(Res.string.catalog_editor_available_for_sale, available, canToggleAvailability) { available = it }
                            }
                            if (missingRequiredPhoto && currentOffer?.status != CatalogProductStatus.ACTIVE) {
                                Text(appText(Res.string.catalog_photo_pending), style = MaterialTheme.typography.bodySmall)
                            }
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            Text(appText(Res.string.catalog_editor_delivery_attributes), modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                            if (capacityAllowed) {
                                CatalogEditorInput(
                                    volumeText, { volumeText = it }, Res.string.catalog_wizard_capacity,
                                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Volume)),
                                    enabled = !isSaving, decimal = true,
                                    error = Res.string.catalog_wizard_capacity_invalid.takeIf { invalidVolume },
                                    help = Res.string.catalog_wizard_capacity_help,
                                    compact = true, unit = if (volumeUnit == CatalogVolumeUnit.ML) "mL" else "L",
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CatalogVolumeUnit.entries.forEach { unit ->
                                        VendorChip(if (unit == CatalogVolumeUnit.ML) "mL" else "L", volumeUnit == unit, {
                                            if (!isSaving && unit != volumeUnit) {
                                                volumeText = changedVolume?.let { catalogPackageVolumeInput(it, unit) } ?: volumeText
                                                volumeUnit = unit
                                            }
                                        })
                                    }
                                }
                            }
                            if (automaticDeliveryWeight) {
                                Text(appText(Res.string.catalog_wizard_automatic_clothing_weight),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                CatalogEditorInput(
                                    weightInput, { weightInput = it }, Res.string.catalog_editor_unit_weight,
                                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus.getValue(CatalogEditorField.Weight)),
                                    error = fieldErrors[CatalogEditorField.Weight], enabled = !isSaving, numeric = true,
                                    help = Res.string.catalog_editor_delivery_weight_hint,
                                    compact = true, unit = "g",
                                )
                            }
                            CatalogCheckbox(Res.string.catalog_editor_bulky, bulky, !isSaving,
                                help = Res.string.catalog_edit_bulky_hint, onCheckedChange = { bulky = it })
                            if (!linkedPack && !isLocalDraft && currentOffer != null && onSaveOptions != null) {
                                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                FoodOptionsEditor(currentOffer, isSaving, isRefreshing, optionsWriteResult, onRefresh, onSaveOptions)
                            } else if (product.draftTargetId != null && currentOffer == null) {
                                Text(appText(Res.string.catalog_editor_draft_media), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) {
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter),
                horizontalArrangement = Arrangement.Center,
            ) {
                TextButton(onClick = { focusManager.clearFocus(); keyboard?.hide() }) {
                    Text(appText(Res.string.catalog_wizard_hide_keyboard))
                }
            }
        } else {
            CatalogEditorStepActions(
                activeTab = activeTab,
                onSelectStep = ::selectTab,
                onSaveOffer = { if (validate(forOnlineSave = true)) onSave(editedProduct()) },
                onSaveDraft = { if (validate(forOnlineSave = false)) onSaveDraft(editedProduct()) },
                onDiscardDraft = if (isLocalDraft && onDiscardDraft != null) ({ confirmDiscard = true }) else null,
                onRemove = currentOffer?.takeIf { it.revision != null && !isRefreshing && readFailure == null }
                    ?.let { offer -> { removalTarget = offer } },
                canSaveOffer = canSaveOnline,
                saving = isSaving,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogEditorReferencePanel(
    referenceName: String?,
    enabled: Boolean,
    onUnlink: () -> Unit,
    onChooseEssential: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                appText(Res.string.catalog_edit_shared_reference),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            HorizontalDivider()
            if (referenceName != null) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(referenceName, style = MaterialTheme.typography.bodyLarge)
                    VendorStatusBadge(appText(Res.string.catalog_edit_reference_shared), VendorStatusTone.Neutral)
                }
            }
            Text(appText(Res.string.catalog_edit_shared_reference_hint),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            HorizontalDivider()
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (referenceName != null) Arrangement.SpaceBetween else Arrangement.Start,
            ) {
                if (referenceName != null) {
                    TextButton(onClick = onUnlink, enabled = enabled,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                        Text(appText(Res.string.catalog_shared_unlink))
                    }
                }
                TextButton(onClick = onChooseEssential, enabled = enabled) {
                    Text(appText(Res.string.catalog_edit_pick_essential))
                }
            }
        }
    }
}

@Composable
private fun CatalogEditorCategoryField(value: String?, enabled: Boolean, onChoose: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val interaction = if (onChoose == null) Modifier else {
        Modifier.clip(VendorFormFieldShape).clickable(enabled = enabled, role = Role.Button, onClick = onChoose)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        VendorFieldLabel(appText(Res.string.catalog_category_label))
        Surface(
            modifier = Modifier.fillMaxWidth().then(interaction),
            shape = VendorFormFieldShape,
            color = if (onChoose == null) colors.surfaceContainerLow else colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(
                Modifier.heightIn(min = SequoDesign.ControlHeight).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    value ?: appText(Res.string.catalog_category_choose).takeIf { onChoose != null }.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (onChoose == null || value == null) colors.onSurfaceVariant else colors.onSurface,
                )
            }
        }
    }
}

@Composable
private fun CatalogEditorCategoryFields(
    categoryField: @Composable () -> Unit,
    subcategoryField: @Composable () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth.value / fontScale >= 265f) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) { categoryField() }
                Column(Modifier.weight(1f)) { subcategoryField() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                categoryField()
                subcategoryField()
            }
        }
    }
}

@Composable
private fun CatalogEditorPhotoTips() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.tertiary)
                Text(appText(Res.string.catalog_edit_photo_tips_title), style = MaterialTheme.typography.titleSmall)
            }
            for (tip in listOf(Res.string.catalog_edit_photo_tip_angles, Res.string.catalog_edit_photo_tip_lighting,
                Res.string.catalog_edit_photo_tip_real_item)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(appText(tip), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

// A confirmed photo-only change can advance the active form revision without discarding typed edits.
private fun CatalogProduct.withoutPhotoRevision() = copy(
    cameraVerified = false,
    capturedAtLabel = null,
    imageUrl = null,
    imageUrls = emptyList(),
    updatedAt = null,
    revision = null,
)

private fun CatalogProduct.withoutAvailabilityRevision() = copy(
    status = CatalogProductStatus.INACTIVE,
    outOfStock = false,
    availability = null,
    estimatedRestockDate = null,
    pauseReason = null,
    stockSummary = null,
    revision = null,
    updatedAt = null,
)

private fun CatalogProduct.stockLabel() = if (outOfStock) Res.string.catalog_out_of_stock else Res.string.catalog_in_stock

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogAvailabilityPanel(
    offer: CatalogProduct,
    publicationBlocker: StringResource?,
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
    val canSetActive = canChange && (active || !offer.photoRequired || !offer.imageUrl.isNullOrBlank())
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = active, enabled = canSetActive, role = Role.Switch, onValueChange = onSetActive),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(appText(if (active) Res.string.catalog_edit_listing_active else Res.string.catalog_availability_listing),
                style = MaterialTheme.typography.titleSmall)
            val visibility = when {
                active -> appText(Res.string.catalog_edit_listing_customer_visible)
                offer.catalogAvailability() == CatalogAvailability.PAUSED -> CatalogProductStatus.PAUSED.label()
                else -> offer.status.label()
            }
            Text(visibility,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = active, onCheckedChange = null, enabled = canSetActive)
    }
    Text(appText(Res.string.catalog_availability_listing_hint),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (!active && !saving && publicationBlocker != null) CatalogPublishingHelp(publicationBlocker)
    HorizontalDivider()
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(appText(Res.string.catalog_stock), style = MaterialTheme.typography.titleSmall)
            VendorStatusBadge(appText(offer.stockLabel()),
                if (offer.outOfStock) VendorStatusTone.Attention else VendorStatusTone.Active)
        }
        OutlinedButton(enabled = canChange, onClick = { onSetOutOfStock(!offer.outOfStock) }) {
            Text(appText(if (offer.outOfStock) Res.string.catalog_availability_set_in_stock else Res.string.catalog_availability_set_out_of_stock))
        }
    }
    Text(appText(Res.string.catalog_availability_stock_hint),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (offer.hasUnavailableRequiredOptions()) {
        Text(appText(Res.string.catalog_options_unavailable), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error)
    }
    if (saving) VendorLoadingIndicator(appText(Res.string.catalog_availability_saving))
    if (offer.revision == null || failure != null) {
        val label = when {
            failure?.code == ProductLibraryOfferAlreadyLinked -> Res.string.catalog_library_already_linked
            offer.revision == null || conflict -> Res.string.catalog_availability_stale
            failure?.statusCode == 400 || failure?.statusCode == 422 -> Res.string.catalog_availability_invalid
            else -> failure?.userMessage ?: Res.string.catalog_availability_invalid
        }
        VendorInlineError(appText(label))
        TextButton(onClick = onRefresh, enabled = enabled) { Text(appText(Res.string.catalog_editor_refresh_offer)) }
    }
}

@Composable
private fun CatalogPublishingHelp(detail: StringResource) {
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(appText(Res.string.vendor_help_catalog_publish_title), style = MaterialTheme.typography.labelLarge)
        Text(appText(detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val category = catalogCategorySummary(offer.category, offer.subcategory, LocalAppLanguage.current)
    if (category.isNotEmpty()) {
        KeyValueRow(appText(Res.string.catalog_category_label), category)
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
    if (offer.bulky) Text(appText(Res.string.catalog_editor_bulky))
    KeyValueRow(appText(Res.string.catalog_editor_bargaining_title),
        appText(if (offer.bargainingEnabled) Res.string.catalog_editor_bargaining_enabled else Res.string.catalog_editor_bargaining_disabled))
    offer.bargainFloorCfa?.let {
        KeyValueRow(appText(Res.string.catalog_editor_bargaining_floor), it.formatCfaOrDash())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogCategoryPicker(
    loadCategories: suspend () -> List<CatalogCategory>,
    selectedKey: String,
    onDismiss: () -> Unit,
    onEnterCode: (() -> Unit)? = null,
    onSelect: (String) -> Unit,
) {
    val language = LocalAppLanguage.current
    var categories by remember { mutableStateOf<List<CatalogCategory>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    val load by rememberUpdatedState(loadCategories)
    LaunchedEffect(attempt) {
        failed = false
        try {
            categories = load().distinctBy { it.key }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 500.dp).padding(horizontal = SequoDesign.ScreenGutter),
            contentPadding = PaddingValues(bottom = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text(appText(Res.string.catalog_category_choose), style = MaterialTheme.typography.headlineSmall) }
            item {
                when {
                    failed -> {
                        VendorInlineError(appText(Res.string.catalog_category_load_failed))
                        OutlinedButton(onClick = { attempt++ }) { Text(appText(Res.string.catalog_refresh)) }
                    }
                    categories == null -> VendorLoadingIndicator(appText(Res.string.catalog_loading))
                    categories.orEmpty().isEmpty() -> Text(appText(Res.string.catalog_category_none))
                }
            }
            items(
                categories.orEmpty().sortedBy { catalogCategoryLabel(it.key, language, it.title) },
                key = { it.key },
            ) { category ->
                VendorChip(
                    catalogCategoryLabel(category.key, language, category.title),
                    selectedKey == category.key,
                    onClick = { onSelect(category.key) },
                )
            }
            if (onEnterCode != null) {
                item { TextButton(onClick = onEnterCode) { Text(appText(Res.string.catalog_category_enter_code)) } }
            }
            item { TextButton(onClick = onDismiss) { Text(appText(Res.string.catalog_editor_cancel)) } }
        }
    }
}

@Composable
internal fun CatalogEditorInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: StringResource,
    modifier: Modifier = Modifier.fillMaxWidth(),
    error: StringResource? = null,
    enabled: Boolean,
    numeric: Boolean = false,
    minLines: Int = 1,
    help: StringResource? = null,
    decimal: Boolean = false,
    compact: Boolean = false,
    required: Boolean = false,
    muted: Boolean = false,
    unit: String? = null,
    placeholder: StringResource? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val message = error?.let { appText(it) }
    val fieldModifier = if (message == null) modifier else modifier.semantics { accessibilityError(message) }
    val supportingText: (@Composable () -> Unit)? = when {
        message != null -> {
            { Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
        help != null -> {
            { Text(appText(help)) }
        }
        else -> null
    }
    val keyboard = KeyboardOptions(
        keyboardType = when {
            decimal -> KeyboardType.Decimal
            numeric -> KeyboardType.Number
            else -> KeyboardType.Text
        },
        imeAction = if (minLines == 1) ImeAction.Next else ImeAction.Default,
    )
    val labelText = appText(label)
    if (compact) {
        VendorLabeledTextField(
            value = value,
            onValueChange = { onValueChange(it.take(2_000)) },
            label = labelText,
            modifier = fieldModifier,
            enabled = enabled,
            required = required,
            muted = muted,
            unit = unit,
            placeholder = placeholder?.let { appText(it) },
            trailingIcon = trailingIcon,
            isError = error != null,
            supportingText = supportingText,
            keyboardOptions = keyboard,
            minLines = minLines,
            groupWholeAmount = numeric && unit == "CFA",
        )
    } else {
        VendorTextField(
            value = value,
            onValueChange = { onValueChange(it.take(2_000)) },
            label = { Text(labelText) },
            trailingIcon = trailingIcon,
            singleLine = minLines == 1,
            minLines = minLines,
            enabled = enabled,
            isError = error != null,
            supportingText = supportingText,
            keyboardOptions = keyboard,
            modifier = fieldModifier,
        )
    }
}

@Composable
internal fun CatalogSwitch(
    label: StringResource,
    checked: Boolean,
    enabled: Boolean,
    help: StringResource? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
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
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(appText(label))
            if (help != null) {
                Text(
                    appText(help), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun CatalogCheckbox(
    label: StringResource,
    checked: Boolean,
    enabled: Boolean,
    help: StringResource? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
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
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(appText(label))
            if (help != null) {
                Text(appText(help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val categoryCode = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")
private val wholeNumber = Regex("(?:[0-9]+|[0-9]{1,3}(?:[ \\u00a0\\u202f][0-9]{3})+)")

internal fun String.catalogWholeNumber(): Int? =
    trim().takeIf(wholeNumber::matches)?.filter { it in '0'..'9' }?.toIntOrNull()

internal fun String.catalogTextInvalid(maxLength: Int): Boolean =
    trim().let { it.length > maxLength || it.any(Char::isISOControl) }

internal fun String.catalogSingleParagraph(): String = replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')

private fun CatalogDraftState.savedLabel() =
    when (this) {
        CatalogDraftState.SERVER_SYNCED -> Res.string.catalog_editor_saved_server
        CatalogDraftState.LOCAL_DRAFT -> Res.string.catalog_editor_saved_local
        CatalogDraftState.DISCARDED -> Res.string.catalog_editor_draft_discarded
        CatalogDraftState.ARCHIVED -> Res.string.catalog_offer_removed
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
