package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.catalog.CatalogProductReference
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryItem
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryItemUnavailable
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryOfferAlreadyLinked
import dev.orestegabo.sequovendor.core.catalog.catalogDraftSubtype
import dev.orestegabo.sequovendor.core.catalog.catalogDraftVariantGroups
import dev.orestegabo.sequovendor.core.catalog.catalogDraftVariantInput
import dev.orestegabo.sequovendor.core.catalog.catalogPackageVolumeInput
import dev.orestegabo.sequovendor.core.catalog.catalogPackageVolumeMl
import dev.orestegabo.sequovendor.core.catalog.catalogProductCapabilities
import dev.orestegabo.sequovendor.core.catalog.compatibleWith
import dev.orestegabo.sequovendor.core.catalog.knownSubtype
import dev.orestegabo.sequovendor.core.catalog.parseCatalogDraftVariantInput
import dev.orestegabo.sequovendor.core.catalog.usesAutomaticClothingDeliveryWeight
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.catalogCategoryLabel
import dev.orestegabo.sequovendor.feature.settings.catalogCategorySummary
import dev.orestegabo.sequovendor.feature.settings.catalogSubcategoryLabel
import dev.orestegabo.sequovendor.model.CatalogCategory
import dev.orestegabo.sequovendor.model.CatalogDraftStep
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.CatalogVolumeUnit
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadiness
import dev.orestegabo.sequovendor.ui.moderation.ModerationSuspendedStatus
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorChip
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Serializable
private enum class ProductSource { Library, Custom }

@Serializable
private data class ProductForm(
    val step: CatalogDraftStep,
    val name: String,
    val reference: CatalogProductReference?,
    val referenceCleared: Boolean,
    val category: String,
    val subtype: String,
    val detail: String,
    val note: String,
    val price: String,
    val originalPrice: String,
    val bargaining: Boolean,
    val minimumOffer: String,
    val deliveryWeight: String,
    val volume: String,
    val volumeUnit: CatalogVolumeUnit,
    val sealed: Boolean,
    val bulky: Boolean,
    val available: Boolean,
    val showVariants: Boolean,
    val sizes: String,
    val colors: String,
    val source: ProductSource? = null,
    val libraryItem: ProductLibraryItem? = null,
    val outOfStock: Boolean = false,
) {
    val effectiveSubtype: String
        get() = catalogDraftSubtype(category, subtype, reference)

    companion object {
        fun from(product: CatalogProduct): ProductForm {
            val sizes = catalogDraftVariantInput(product.foodOptionGroups, "SIZE")
            val colors = catalogDraftVariantInput(product.foodOptionGroups, "COLOR")
            return ProductForm(
                step = product.draftEditorStep,
                name = product.name,
                reference = product.productReference,
                referenceCleared = product.sharedReferenceCleared,
                category = product.category.orEmpty(),
                subtype = product.subcategory.orEmpty(),
                detail = product.detail.orEmpty(),
                note = product.optionHint.orEmpty(),
                price = product.priceCfa?.toString().orEmpty(),
                originalPrice = product.originalPriceCfa?.toString().orEmpty(),
                bargaining = product.bargainingEnabled,
                minimumOffer = product.bargainFloorCfa?.toString().orEmpty(),
                deliveryWeight = product.unitDeliveryWeightGrams?.toString().orEmpty(),
                volume = product.draftPackageVolumeAmount.ifBlank {
                    product.packageVolumeMl?.let { catalogPackageVolumeInput(it, product.draftPackageVolumeUnit) }.orEmpty()
                },
                volumeUnit = product.draftPackageVolumeUnit,
                sealed = product.kind == CatalogProductKind.GenericSealedItem,
                bulky = product.bulky,
                available = (product.draftOfferStatus ?: product.status) == CatalogProductStatus.ACTIVE,
                showVariants = sizes.isNotBlank() || colors.isNotBlank(),
                sizes = sizes,
                colors = colors,
                source = when {
                    product.productLibraryItemId != null -> ProductSource.Library
                    product.name.isNotBlank() || !product.category.isNullOrBlank() ||
                        product.draftEditorStep != CatalogDraftStep.BASICS -> ProductSource.Custom
                    else -> null
                },
                libraryItem = product.productLibraryItem,
                outOfStock = product.outOfStock,
            )
        }
    }
}

private val productFormSaver = Saver<ProductForm, String>(
    save = { defaultNetworkJson.encodeToString(ProductForm.serializer(), it) },
    restore = { defaultNetworkJson.decodeFromString(ProductForm.serializer(), it) },
)

@Composable
internal fun NewProductEditor(
    product: CatalogProduct,
    publicationReadiness: FirstShopReadiness?,
    loadCategories: suspend () -> List<CatalogCategory>,
    loadSuggestions: suspend (String) -> List<CatalogProductReference>,
    loadEssentials: suspend () -> List<CatalogProductReference>,
    libraryActions: ProductLibraryActions?,
    onSave: (CatalogProduct) -> Unit,
    onSaveDraft: (CatalogProduct) -> Unit,
    onSaveStep: (CatalogProduct) -> Unit,
    onStepChanged: () -> Unit,
    onDiscardDraft: (() -> Unit)?,
    canAttachPhoto: Boolean,
    isSaving: Boolean,
    saveError: ApiFailure?,
) {
    var form by rememberSaveable(product.id, stateSaver = productFormSaver) {
        mutableStateOf(ProductForm.from(product))
    }
    var showEssentials by rememberSaveable(product.id) { mutableStateOf(false) }
    var showLibrary by rememberSaveable(product.id) { mutableStateOf(false) }
    var chooseSource by rememberSaveable(product.id) { mutableStateOf(false) }
    var showCategories by rememberSaveable(product.id) { mutableStateOf(false) }
    var showSuggestions by rememberSaveable(product.id) { mutableStateOf(false) }
    var validation by rememberSaveable(product.id) { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var categoryLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var suggestions by remember { mutableStateOf<List<CatalogProductReference>>(emptyList()) }
    val fetchSuggestions by rememberUpdatedState(loadSuggestions)
    val fetchCategories by rememberUpdatedState(loadCategories)
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) {
        try {
            categoryLabels = fetchCategories().associate { it.key to it.title }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A linked reference and the explicit picker retry work without the label list.
        }
    }
    LaunchedEffect(form.name, showSuggestions) {
        suggestions = emptyList()
        if (!showSuggestions || form.name.trim().length < 2 || form.name.catalogTextInvalid(180)) return@LaunchedEffect
        delay(300)
        try {
            suggestions = fetchSuggestions(form.name.trim()).take(4)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Reference lookup is optional for unlinked products.
        }
    }

    val source = form.source ?: ProductSource.Custom.takeIf {
        libraryActions == null || form.name.isNotBlank() || form.step != CatalogDraftStep.BASICS
    }
    val isLinked = source == ProductSource.Library
    val selectedPack = form.libraryItem.takeIf { isLinked }
    val unavailablePack = isLinked && selectedPack == null &&
        (product.productLibraryItemId != null || saveError?.code == ProductLibraryItemUnavailable)
    LaunchedEffect(saveError?.code) {
        if (isLinked && saveError?.code == ProductLibraryItemUnavailable) {
            focus.clearFocus()
            form = form.copy(step = CatalogDraftStep.BASICS, libraryItem = null)
            validation = false
            onStepChanged()
        }
    }
    val caps = catalogProductCapabilities(form.category, form.effectiveSubtype, form.reference)
    val allowSealed = !isLinked && (form.category == "grocery" || form.category in setOf("home", "beauty", "baby", "pharmacy"))
    val sealed = isLinked || form.sealed && allowSealed
    val needsPhoto = !sealed
    val publicationNote = when {
        publicationReadiness?.storeStatus == ModerationSuspendedStatus -> Res.string.vendor_moderation_shop_suspended
        publicationReadiness?.approvalStatus == "NOT_APPROVED" -> Res.string.first_shop_approval_pending
        publicationReadiness?.requirements?.contains("STOREFRONT_HIDDEN") == true -> Res.string.vendor_help_catalog_shop_hidden
        else -> null
    }
    val price = form.price.catalogWholeNumber()
    val originalPrice = form.originalPrice.catalogWholeNumber()
    val minimumOffer = form.minimumOffer.catalogWholeNumber()
    val volume = catalogPackageVolumeMl(form.volume, form.volumeUnit)
    val deliveryWeight = form.deliveryWeight.catalogWholeNumber()?.takeIf { it > 0 }
    val automaticDeliveryWeight = form.deliveryWeight.isBlank() && product.usesAutomaticClothingDeliveryWeight(
        category = form.category,
        subcategory = form.effectiveSubtype,
        reference = form.reference,
        bulky = form.bulky,
        linkedPack = isLinked,
    )
    val sizes = parseCatalogDraftVariantInput(form.sizes)
    val colors = parseCatalogDraftVariantInput(form.colors)
    val variantEligible = !isLinked && (caps.allowsSizes || caps.allowsColors)
    val variantsActive = variantEligible && form.showVariants
    val sizeGroupName = appText(if (caps.sizesAreForShoes) Res.string.catalog_wizard_shoe_sizes else Res.string.selling_type_size)
    val colorGroupName = appText(Res.string.selling_type_color)

    fun errorFor(step: CatalogDraftStep, required: Boolean): StringResource? = when (step) {
        CatalogDraftStep.BASICS -> when {
            isLinked -> when {
                selectedPack == null && (required || product.productLibraryItemId == null) -> Res.string.catalog_library_choose_required
                form.note.catalogTextInvalid(240) -> Res.string.catalog_editor_option_hint_invalid
                else -> null
            }
            form.name.catalogTextInvalid(180) -> Res.string.catalog_editor_name_invalid
            form.name.isBlank() && required -> Res.string.catalog_editor_name_required
            form.reference?.compatibleWith(form.category) == false && required -> Res.string.catalog_wizard_category_mismatch
            form.category.isBlank() && required -> Res.string.catalog_wizard_category_required
            form.effectiveSubtype.catalogTextInvalid(128) -> Res.string.catalog_editor_subcategory_invalid
            form.detail.catalogTextInvalid(500) -> Res.string.catalog_editor_description_invalid
            form.note.catalogTextInvalid(240) -> Res.string.catalog_editor_option_hint_invalid
            else -> null
        }
        CatalogDraftStep.PRICING -> when {
            form.price.isBlank() && required -> Res.string.catalog_editor_price_required
            form.price.isNotBlank() && (price == null || price <= 0) -> Res.string.catalog_wizard_positive_price
            form.originalPrice.isNotBlank() && (originalPrice == null || originalPrice <= 0 ||
                required && price != null && originalPrice <= price) -> Res.string.catalog_wizard_original_price_invalid
            form.bargaining && form.minimumOffer.isNotBlank() &&
                (minimumOffer == null || required && price != null && minimumOffer >= price) -> Res.string.catalog_wizard_minimum_invalid
            else -> null
        }
        CatalogDraftStep.DELIVERY -> when {
            !isLinked && caps.allowsPackagedVolume && form.volume.isNotBlank() && volume == null -> Res.string.catalog_wizard_capacity_invalid
            form.deliveryWeight.isNotBlank() && deliveryWeight == null -> Res.string.catalog_editor_weight_invalid
            variantsActive && ((caps.allowsSizes && sizes == null) || (caps.allowsColors && colors == null)) ->
                Res.string.catalog_wizard_variant_invalid
            variantsActive && required && (!caps.allowsSizes || sizes.orEmpty().isEmpty()) &&
                (!caps.allowsColors || colors.orEmpty().isEmpty()) ->
                Res.string.catalog_wizard_variant_required
            else -> null
        }
    }

    fun offer(step: CatalogDraftStep = form.step): CatalogProduct {
        val status = if (form.available && !needsPhoto && publicationNote == null) CatalogProductStatus.ACTIVE
            else CatalogProductStatus.INACTIVE
        return product.copy(
            name = if (isLinked) selectedPack?.name ?: product.name else form.name.trim(),
            productReference = form.reference.takeUnless { isLinked },
            productLibraryItemId = if (isLinked) selectedPack?.id ?: product.productLibraryItemId else null,
            productLibraryItem = selectedPack,
            sharedReferenceCleared = !isLinked && form.referenceCleared,
            category = if (isLinked) selectedPack?.category else form.category.trim().ifBlank { null },
            subcategory = if (isLinked) selectedPack?.subcategory else form.effectiveSubtype.trim().ifBlank { null },
            detail = if (isLinked) selectedPack?.description else form.detail.trim().ifBlank { null },
            optionHint = form.note.trim().ifBlank { null },
            kind = if (sealed) CatalogProductKind.GenericSealedItem else CatalogProductKind.SellerSpecific,
            status = status,
            draftOfferStatus = status,
            priceCfa = price,
            originalPriceCfa = originalPrice,
            bargainingEnabled = form.bargaining,
            bargainFloorCfa = minimumOffer.takeIf { form.bargaining },
            unitDeliveryWeightGrams = deliveryWeight,
            bulky = form.bulky,
            packageVolumeMl = volume.takeIf { !isLinked && caps.allowsPackagedVolume },
            draftPackageVolumeAmount = form.volume.takeIf { !isLinked && caps.allowsPackagedVolume }.orEmpty(),
            draftPackageVolumeUnit = form.volumeUnit,
            draftEditorStep = step,
            outOfStock = if (isLinked) form.outOfStock else product.outOfStock,
            foodOptionGroups = if (isLinked) emptyList() else catalogDraftVariantGroups(
                original = product.foodOptionGroups,
                sizes = if (variantsActive && caps.allowsSizes) sizes else emptyList(),
                colors = if (variantsActive && caps.allowsColors) colors else emptyList(),
                sizeGroupName = sizeGroupName,
                colorGroupName = colorGroupName,
            ),
        )
    }

    fun moveTo(step: CatalogDraftStep, save: Boolean) {
        focus.clearFocus()
        validation = false
        form = form.copy(step = step)
        onStepChanged()
        if (save && CatalogDraftStep.entries.all { errorFor(it, required = false) == null }) onSaveStep(offer(step))
    }

    fun chooseReference(reference: CatalogProductReference) {
        val categoryChanged = form.category != reference.category
        form = form.copy(
            name = if (form.name.isBlank() || form.name == form.reference?.name) reference.name else form.name,
            reference = reference,
            referenceCleared = false,
            category = reference.category,
            subtype = reference.knownSubtype() ?: form.subtype.takeUnless { categoryChanged }.orEmpty(),
        )
        showEssentials = false
        showSuggestions = false
        focus.clearFocus()
    }

    fun submit() {
        val step = form.step
        if (step != CatalogDraftStep.DELIVERY) {
            if (errorFor(step, required = true) != null) {
                validation = true
                return
            }
            moveTo(CatalogDraftStep.entries[step.ordinal + 1], save = true)
            return
        }
        val invalidStep = CatalogDraftStep.entries.firstOrNull { errorFor(it, required = true) != null }
        if (invalidStep != null) {
            if (invalidStep != step) moveTo(invalidStep, save = false)
            validation = true
            return
        }
        focus.clearFocus()
        onSave(offer())
    }

    val language = LocalAppLanguage.current
    fun label(key: String) = catalogCategoryLabel(key, language, categoryLabels[key])
    if (showLibrary && libraryActions != null) {
        ProductLibraryPicker(libraryActions, loadCategories, onDismiss = { showLibrary = false }) { pack ->
            form = form.copy(source = ProductSource.Library, libraryItem = pack)
            showLibrary = false
            chooseSource = false
        }
    }
    if (source == null || chooseSource) {
        ProductSourceChoice(
            enabled = !isSaving,
            onLibrary = {
                form = form.copy(source = ProductSource.Library)
                showLibrary = true
                chooseSource = false
            },
            onCustom = {
                form = form.copy(source = ProductSource.Custom, libraryItem = null)
                chooseSource = false
            },
        )
        return
    }
    if (!isLinked && showCategories && form.reference == null) {
        CatalogCategoryPicker(loadCategories, form.category, onDismiss = { showCategories = false }) { category ->
            form = form.copy(category = category, subtype = form.subtype.takeIf { category == form.category }.orEmpty())
            showCategories = false
        }
    }
    if (!isLinked && showEssentials) EssentialProductPicker(loadEssentials, onDismiss = { showEssentials = false }, onSelected = ::chooseReference)
    if (confirmDiscard && onDiscardDraft != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(appText(Res.string.catalog_editor_discard_draft)) },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onDiscardDraft() }) {
                    Text(appText(Res.string.catalog_editor_discard_draft))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(appText(Res.string.catalog_editor_cancel)) }
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap)) {
        AddProductProgress(form.step.ordinal)
        Text(
            appText(when (form.step) {
                CatalogDraftStep.BASICS -> Res.string.catalog_add_basics_title
                CatalogDraftStep.PRICING -> Res.string.catalog_add_pricing_title
                CatalogDraftStep.DELIVERY -> Res.string.catalog_add_delivery_title
            }),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        when (form.step) {
            CatalogDraftStep.BASICS -> {
                if (libraryActions != null) {
                    TextButton(onClick = { focus.clearFocus(); chooseSource = true }, enabled = !isSaving) {
                        Text(appText(Res.string.catalog_library_change_source))
                    }
                }
                if (isLinked) {
                    WizardPanel {
                        if (unavailablePack) {
                            VendorInlineError(appText(Res.string.catalog_library_item_unavailable), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                        selectedPack?.let { pack ->
                            val image = pack.imageUrl?.takeIf { it.startsWith("/api/catalog/packaged-items/${pack.id}/images/") }
                            if (image != null && libraryActions != null) {
                                CatalogThumbnail(image, Modifier.size(92.dp)) { libraryActions.loadImage(image) }
                            }
                            ProductLibraryPackDetails(pack)
                            WizardHelp(Res.string.catalog_library_managed)
                        }
                        if (libraryActions != null) {
                            SequoOutlineButton(onClick = { showLibrary = true }, Modifier.fillMaxWidth(), enabled = !isSaving) {
                                Text(appText(if (selectedPack == null) Res.string.catalog_library_choose else Res.string.catalog_library_change))
                            }
                        }
                        CatalogEditorInput(form.note, { form = form.copy(note = it.catalogSingleParagraph()) },
                            Res.string.catalog_wizard_note_optional, enabled = !isSaving)
                    }
                } else {
                    WizardPanel {
                        CatalogEditorInput(form.name, {
                            form = form.copy(name = it)
                            showSuggestions = form.reference == null
                        }, Res.string.catalog_editor_name, enabled = !isSaving)
                        val reference = form.reference
                        val categoryLine = catalogCategorySummary(form.category, form.effectiveSubtype, language, categoryLabels[form.category])
                        if (reference == null) {
                            ProductReferenceOptions(
                                suggestions = suggestions,
                                categoryLabel = ::label,
                                selectedCategory = categoryLine,
                                enabled = !isSaving,
                                onSelect = ::chooseReference,
                                onChooseCategory = {
                                    focus.clearFocus()
                                    showCategories = true
                                },
                                onChooseEssential = {
                                    focus.clearFocus()
                                    showEssentials = true
                                },
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    appText(Res.string.catalog_shared_selected).replace("{name}", reference.name),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                TextButton(
                                    onClick = {
                                        form = form.copy(reference = null, referenceCleared = true)
                                        showSuggestions = false
                                    },
                                    enabled = !isSaving,
                                ) { Text(appText(Res.string.catalog_shared_unlink)) }
                            }
                            Text(categoryLine.ifEmpty { label(reference.category) }, style = MaterialTheme.typography.titleMedium)
                            WizardHelp(Res.string.catalog_wizard_category_linked)
                            if (!reference.compatibleWith(form.category)) {
                                SequoOutlineButton(onClick = { chooseReference(reference) }, enabled = !isSaving) {
                                    Text(appText(Res.string.catalog_wizard_apply_reference_category))
                                }
                            }
                        }
                        ProductTypePicker(form, !isSaving) { form = form.copy(subtype = it) }
                    }
                    WizardPanel {
                        CatalogEditorInput(form.detail, { form = form.copy(detail = it.catalogSingleParagraph()) },
                            Res.string.catalog_wizard_description_optional, minLines = 2, enabled = !isSaving)
                        CatalogEditorInput(form.note, { form = form.copy(note = it.catalogSingleParagraph()) },
                            Res.string.catalog_wizard_note_optional, enabled = !isSaving)
                    }
                }
            }
            CatalogDraftStep.PRICING -> {
                WizardPanel {
                    CatalogEditorInput(form.price, { form = form.copy(price = it) }, Res.string.catalog_editor_price,
                        numeric = true, enabled = !isSaving, compact = true, required = true, unit = "CFA")
                    CatalogEditorInput(form.originalPrice, { form = form.copy(originalPrice = it) }, Res.string.catalog_editor_original_price,
                        numeric = true, enabled = !isSaving, compact = true, unit = "CFA")
                }
                WizardPanel {
                    CatalogSwitch(Res.string.catalog_editor_bargaining, form.bargaining, !isSaving) {
                        form = form.copy(bargaining = it)
                    }
                    if (form.bargaining) {
                        WizardHelp(Res.string.catalog_editor_bargaining_eligibility)
                        CatalogEditorInput(form.minimumOffer, { form = form.copy(minimumOffer = it) },
                            Res.string.catalog_editor_bargaining_floor, numeric = true,
                            help = Res.string.catalog_editor_bargaining_floor_help, enabled = !isSaving, compact = true, unit = "CFA")
                    }
                }
            }
            CatalogDraftStep.DELIVERY -> {
                if (!isLinked && caps.allowsPackagedVolume) WizardPanel {
                    CatalogEditorInput(form.volume, { form = form.copy(volume = it) }, Res.string.catalog_wizard_capacity,
                        enabled = !isSaving, decimal = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogVolumeUnit.entries.forEach { unit ->
                            VendorChip(if (unit == CatalogVolumeUnit.ML) "mL" else "L", form.volumeUnit == unit, {
                                if (!isSaving && unit != form.volumeUnit) {
                                    val converted = volume?.let { catalogPackageVolumeInput(it, unit) } ?: form.volume
                                    form = form.copy(volume = converted, volumeUnit = unit)
                                }
                            })
                        }
                    }
                    WizardHelp(Res.string.catalog_wizard_capacity_help)
                }
                WizardPanel {
                    CatalogCheckbox(Res.string.catalog_editor_bulky, form.bulky, !isSaving) { form = form.copy(bulky = it) }
                    if (automaticDeliveryWeight) {
                        WizardHelp(Res.string.catalog_wizard_automatic_clothing_weight)
                    } else {
                        CatalogEditorInput(form.deliveryWeight, { form = form.copy(deliveryWeight = it) },
                            Res.string.catalog_wizard_weight_optional, numeric = true,
                            help = Res.string.catalog_wizard_weight_details, enabled = !isSaving)
                    }
                    if (isLinked) {
                        CatalogSwitch(Res.string.catalog_out_of_stock, form.outOfStock, !isSaving) {
                            form = form.copy(outOfStock = it)
                        }
                    }
                    if (allowSealed) {
                        CatalogCheckbox(Res.string.catalog_standard_product, sealed, !isSaving) {
                            form = form.copy(sealed = it, available = it && form.available)
                        }
                        WizardHelp(Res.string.catalog_wizard_sealed_help)
                    }
                }
                if (variantEligible) WizardPanel {
                    CatalogSwitch(
                        when {
                            caps.allowsSizes && caps.allowsColors -> Res.string.catalog_wizard_variants
                            caps.allowsSizes -> Res.string.catalog_wizard_size_only
                            else -> Res.string.catalog_wizard_color_only
                        },
                        variantsActive,
                        !isSaving,
                    ) { form = form.copy(showVariants = it) }
                    if (variantsActive && caps.allowsSizes) {
                        CatalogEditorInput(
                            form.sizes,
                            { form = form.copy(sizes = it) },
                            if (caps.sizesAreForShoes) Res.string.catalog_wizard_shoe_sizes else Res.string.catalog_wizard_sizes,
                            enabled = !isSaving,
                            help = if (caps.sizesAreForShoes) Res.string.catalog_wizard_shoe_sizes_hint else Res.string.catalog_wizard_sizes_hint,
                        )
                    }
                    if (variantsActive && caps.allowsColors) {
                        CatalogEditorInput(form.colors, { form = form.copy(colors = it) }, Res.string.catalog_wizard_colors,
                            enabled = !isSaving, help = Res.string.catalog_wizard_colors_hint)
                    }
                }
                WizardPanel {
                    if (!needsPhoto && publicationNote == null) {
                        CatalogSwitch(Res.string.catalog_editor_available_for_sale, form.available, !isSaving) {
                            form = form.copy(available = it)
                        }
                    }
                    publicationNote?.let { WizardHelp(it) }
                    if (needsPhoto) WizardHelp(Res.string.catalog_wizard_photo_next)
                }
            }
        }
        if (validation) {
            val error = errorFor(form.step, required = false) ?: errorFor(form.step, required = true)
                ?: CatalogDraftStep.entries.firstNotNullOfOrNull { errorFor(it, required = false) }
            error?.let { VendorInlineError(appText(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
        saveError?.takeUnless { it.code == ProductLibraryItemUnavailable }?.let {
            val label = when {
                it.code == ProductLibraryOfferAlreadyLinked -> Res.string.catalog_library_already_linked
                it.statusCode == 400 || it.statusCode == 422 -> Res.string.catalog_editor_invalid
                else -> it.userMessage
            }
            VendorInlineError(
                appText(label),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        AddProductActions(
            step = form.step.ordinal,
            onPrimary = ::submit,
            onSaveDraft = {
                val invalid = CatalogDraftStep.entries.firstOrNull { errorFor(it, required = false) != null }
                if (invalid != null) {
                    if (form.step != invalid) moveTo(invalid, save = false)
                    validation = true
                } else {
                    focus.clearFocus()
                    onSaveDraft(offer())
                }
            },
            onBack = if (form.step != CatalogDraftStep.BASICS) ({
                moveTo(CatalogDraftStep.entries[form.step.ordinal - 1], save = true)
            }) else null,
            saving = isSaving,
            draftSaved = product.status == CatalogProductStatus.DRAFT &&
                offer().copy(status = CatalogProductStatus.DRAFT) == product,
            primaryLabel = Res.string.catalog_wizard_save_for_photo.takeIf {
                form.step == CatalogDraftStep.DELIVERY && needsPhoto && canAttachPhoto
            },
        )
        if (onDiscardDraft != null) {
            TextButton(onClick = { confirmDiscard = true }, enabled = !isSaving) {
                Text(appText(Res.string.catalog_editor_discard_draft))
            }
        }
    }
}

@Composable
private fun ProductSourceChoice(enabled: Boolean, onLibrary: () -> Unit, onCustom: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(appText(Res.string.catalog_library_source_title), style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() })
        WizardPanel {
            SequoActionButton(onClick = onLibrary, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.catalog_library_source_library))
            }
            WizardHelp(Res.string.catalog_library_source_library_hint)
        }
        WizardPanel {
            SequoOutlineButton(onClick = onCustom, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.catalog_library_source_custom))
            }
            WizardHelp(Res.string.catalog_library_source_custom_hint)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductTypePicker(form: ProductForm, enabled: Boolean, onSelect: (String) -> Unit) {
    if (form.category.isBlank() || form.reference?.knownSubtype() != null) return
    val presets = when (form.category) {
        "grocery", "food" -> listOf("Beverages")
        "fashion" -> listOf("Clothing", "Shoes")
        else -> emptyList()
    }
    var custom by rememberSaveable(form.category) {
        mutableStateOf(form.subtype.isNotBlank() && form.subtype !in presets)
    }
    val language = LocalAppLanguage.current
    Text(appText(Res.string.catalog_wizard_product_type), style = MaterialTheme.typography.titleSmall)
    if (presets.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            presets.forEach { preset ->
                VendorChip(catalogSubcategoryLabel(form.category, preset, language), form.subtype == preset && !custom, {
                    if (enabled) {
                        custom = false
                        onSelect(if (form.subtype == preset) "" else preset)
                    }
                })
            }
            VendorChip(appText(Res.string.catalog_wizard_other_type), custom, {
                if (enabled) {
                    custom = !custom
                    onSelect("")
                }
            })
        }
    }
    if (presets.isEmpty() || custom) {
        CatalogEditorInput(form.subtype, onSelect, Res.string.catalog_editor_subcategory, enabled = enabled)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductReferenceOptions(
    suggestions: List<CatalogProductReference>,
    categoryLabel: (String) -> String,
    selectedCategory: String,
    enabled: Boolean,
    onSelect: (CatalogProductReference) -> Unit,
    onChooseCategory: () -> Unit,
    onChooseEssential: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (suggestions.isNotEmpty()) {
        Column {
            ReferenceSectionHeading(Res.string.catalog_wizard_suggestions)
            suggestions.forEach { suggestion ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = enabled, role = Role.Button) { onSelect(suggestion) }
                        .heightIn(min = SequoDesign.ControlHeight)
                        .alpha(if (enabled) 1f else 0.38f)
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (suggestion.category.equals("fashion", ignoreCase = true)) ApparelSuggestionIcon
                        else Icons.Outlined.Inventory2,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = colors.primary,
                    )
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(suggestion.name, style = MaterialTheme.typography.bodyLarge)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        ) {
                            Text(
                                categoryLabel(suggestion.category),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ReferenceSectionHeading(Res.string.catalog_wizard_other_options)
        ReferencePickerRow(
            icon = Icons.Outlined.FolderOpen,
            title = appText(
                if (selectedCategory.isBlank()) Res.string.catalog_wizard_choose_category_manually
                else Res.string.catalog_category_label,
            ),
            description = selectedCategory.ifBlank { appText(Res.string.catalog_wizard_browse_categories) },
            enabled = enabled,
            onClick = onChooseCategory,
        )
        ReferencePickerRow(
            icon = Icons.Outlined.AutoAwesome,
            title = appText(Res.string.catalog_essentials_choose),
            description = appText(Res.string.catalog_wizard_essentials_hint),
            enabled = enabled,
            onClick = onChooseEssential,
        )
    }
}

@Composable
private fun ReferenceSectionHeading(title: StringResource) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            appText(title).uppercase(),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.outlineVariant)
    }
}

@Composable
private fun ReferencePickerRow(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerLow)
            .border(1.dp, colors.outlineVariant, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = SequoDesign.ControlHeight)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = colors.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.primary,
        )
    }
}

@Composable
private fun WizardPanel(content: @Composable ColumnScope.() -> Unit) {
    VendorCard {
        Column(
            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun WizardHelp(resource: StringResource) {
    Text(appText(resource), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val ApparelSuggestionIcon = ImageVector.Builder(
    name = "Apparel suggestion",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).path(
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 1.65f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
) {
    moveTo(8f, 4f)
    lineTo(5f, 5f)
    lineTo(1.75f, 8.25f)
    lineTo(4.5f, 11.5f)
    lineTo(7f, 10.1f)
    verticalLineTo(21f)
    horizontalLineTo(17f)
    verticalLineTo(10.1f)
    lineTo(19.5f, 11.5f)
    lineTo(22.25f, 8.25f)
    lineTo(19f, 5f)
    lineTo(16f, 4f)
    curveTo(14.5f, 5.5f, 9.5f, 5.5f, 8f, 4f)
    close()
    moveTo(8f, 4f)
    curveTo(8.5f, 7.3f, 15.5f, 7.3f, 16f, 4f)
}.build()
