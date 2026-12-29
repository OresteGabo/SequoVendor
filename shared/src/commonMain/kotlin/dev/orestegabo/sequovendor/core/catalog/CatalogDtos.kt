package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogCategory
import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import dev.orestegabo.sequovendor.model.CatalogVariantMatrix
import kotlinx.serialization.Serializable

@Serializable
internal data class CatalogTaxonomyDto(val categories: List<CatalogCategory>)

@Serializable
data class CatalogProductDto(
    val id: String,
    val merchantId: String? = null,
    val name: String,
    val kind: String = "SellerSpecific",
    val status: String = "ACTIVE",
    val category: String? = null,
    val subcategory: String? = null,
    val detail: String? = null,
    val priceCfa: Int? = null,
    val optionHint: String? = null,
    val originalPriceCfa: Int? = null,
    val hasDiscount: Boolean = false,
    val bargainingEnabled: Boolean = false,
    val bargainFloorCfa: Int? = null,
    val cameraVerified: Boolean = false,
    val capturedAtLabel: String? = null,
    val photoRequired: Boolean = false,
    val imageUrl: String? = null,
    val customizations: List<CatalogOptionGroupDto> = emptyList(),
    val productReference: CatalogProductReference? = null,
    val unitDeliveryWeightGrams: Int? = null,
    val bulky: Boolean = false,
    val imageUrls: List<String> = emptyList(),
    val merchantReference: String? = null,
    val publicReference: String? = null,
    val revision: Long? = null,
    val outOfStock: Boolean = false,
    val canAcceptOrders: Boolean? = null,
    val packageVolumeMl: Int? = null,
    val productLibraryItemId: String? = null,
    val productLibraryItem: ProductLibraryItem? = null,
    val thumbnailUrl: String? = null,
    val packQuantity: Int? = null,
    val variantMatrix: CatalogVariantMatrix? = null,
    val availability: CatalogAvailability? = null,
    val estimatedRestockDate: String? = null,
    val pauseReason: CatalogPauseReason? = null,
)

@Serializable
internal data class CatalogAvailabilityRequest(
    val expectedRevision: Long,
    val availability: CatalogAvailability,
    val estimatedRestockDate: String? = null,
    val pauseReason: CatalogPauseReason? = null,
)

@Serializable
data class ManageCatalogProductRequest(
    val merchantId: String,
    val name: String,
    val kind: String = "SellerSpecific",
    val status: String = "ACTIVE",
    val category: String? = null,
    val subcategory: String? = null,
    val detail: String? = null,
    val basePriceCfa: Int? = null,
    val optionHint: String? = null,
    val originalPriceCfa: Int? = null,
    val bargainingEnabled: Boolean = false,
    val bargainFloorCfa: Int? = null,
    val cameraVerified: Boolean = false,
    val capturedAtLabel: String? = null,
    val sortOrder: Int = 0,
    val idempotencyKey: String? = null,
    val productReferenceId: String? = null,
    val unitDeliveryWeightGrams: Int? = null,
    val bulky: Boolean? = null,
    val packageVolumeMl: Int? = null,
    val options: List<CatalogOptionGroupDto>? = null,
    val productLibraryItemId: String? = null,
    val outOfStock: Boolean? = null,
    val packQuantity: Int? = null,
    val taxonomyVersion: Int? = null,
)

@Serializable
data class PatchCatalogProductRequest(
    val name: String? = null,
    val status: String? = null,
    val category: String? = null,
    val subcategory: String? = null,
    val detail: String? = null,
    val basePriceCfa: Int? = null,
    val optionHint: String? = null,
    val originalPriceCfa: Int? = null,
    val bargainingEnabled: Boolean? = null,
    val bargainFloorCfa: Int? = null,
    val cameraVerified: Boolean? = null,
    val capturedAtLabel: String? = null,
    val sortOrder: Int? = null,
    val productReferenceId: String? = null,
    val unitDeliveryWeightGrams: Int? = null,
    val bulky: Boolean? = null,
    val expectedRevision: Long? = null,
    val clearFields: List<String> = emptyList(),
    val outOfStock: Boolean? = null,
    val packageVolumeMl: Int? = null,
    val packQuantity: Int? = null,
    val taxonomyVersion: Int? = null,
)

fun CatalogProductDto.toDomain(): CatalogProduct =
    CatalogProduct(
        id = id,
        name = name,
        priceCfa = priceCfa,
        status = status.toCatalogProductStatus(),
        cameraVerified = cameraVerified,
        merchantId = merchantId,
        kind = kind.toCatalogProductKind(),
        category = category,
        subcategory = subcategory,
        detail = detail,
        optionHint = optionHint,
        originalPriceCfa = originalPriceCfa,
        hasDiscount = hasDiscount,
        bargainingEnabled = bargainingEnabled,
        bargainFloorCfa = bargainFloorCfa,
        capturedAtLabel = capturedAtLabel,
        updatedAt = capturedAtLabel,
        preparationTimeMinutes = null,
        returnEligible = false,
        syncState = CatalogProductSyncState.SERVER_SYNCED,
        foodOptionGroups = customizations.map { it.toDomain() },
        photoRequired = photoRequired,
        imageUrl = imageUrl,
        thumbnailUrl = thumbnailUrl,
        productReference = productReference,
        productLibraryItemId = productLibraryItemId ?: productLibraryItem?.id,
        productLibraryItem = productLibraryItem,
        unitDeliveryWeightGrams = unitDeliveryWeightGrams,
        packageVolumeMl = packageVolumeMl,
        bulky = bulky,
        imageUrls = imageUrls,
        merchantReference = merchantReference,
        publicReference = publicReference,
        revision = revision,
        outOfStock = outOfStock,
        packQuantity = packQuantity,
        variantMatrix = variantMatrix,
        availability = availability,
        estimatedRestockDate = estimatedRestockDate,
        pauseReason = pauseReason,
    )

private fun String.toCatalogProductStatus(): CatalogProductStatus =
    when (uppercase()) {
        "ACTIVE" -> CatalogProductStatus.ACTIVE
        "INACTIVE" -> CatalogProductStatus.INACTIVE
        "DRAFT" -> CatalogProductStatus.DRAFT
        "PAUSED" -> CatalogProductStatus.PAUSED
        "ARCHIVED" -> CatalogProductStatus.ARCHIVED
        else -> CatalogProductStatus.INACTIVE
    }

private fun String.toCatalogProductKind(): CatalogProductKind =
    when (uppercase()) {
        "GENERICSEALEDITEM", "GENERIC_SEALED_ITEM" -> CatalogProductKind.GenericSealedItem
        else -> CatalogProductKind.SellerSpecific
    }

fun CatalogProduct.toManageCatalogProductRequest(merchantId: String): ManageCatalogProductRequest =
    ManageCatalogProductRequest(
        merchantId = merchantId,
        name = name,
        kind = kind.toApiValue(),
        status = status.toApiValue(),
        category = category.takeUnless { productLibraryItemId != null },
        subcategory = subcategory.takeUnless { productLibraryItemId != null },
        detail = detail.takeUnless { productLibraryItemId != null },
        basePriceCfa = priceCfa,
        optionHint = optionHint,
        originalPriceCfa = originalPriceCfa,
        bargainingEnabled = bargainingEnabled,
        bargainFloorCfa = bargainFloorCfa.takeUnless { bargainFloorCleared },
        idempotencyKey = id.takeIf { it.isNotBlank() },
        productReferenceId = (productReference?.id ?: "".takeIf { sharedReferenceCleared }).takeUnless { productLibraryItemId != null },
        unitDeliveryWeightGrams = unitDeliveryWeightGrams,
        bulky = bulky,
        packageVolumeMl = packageVolumeMl.takeUnless { packageVolumeCleared || productLibraryItemId != null },
        options = foodOptionGroups.takeIf { productLibraryItemId == null && it.isNotEmpty() }?.toOptionsRequest()?.groups,
        productLibraryItemId = productLibraryItemId,
        outOfStock = outOfStock.takeIf { productLibraryItemId != null },
        packQuantity = packQuantity.takeUnless { productLibraryItemId != null },
        taxonomyVersion = 1.takeIf { taxonomyReviewed && productLibraryItemId == null },
    )

fun CatalogProduct.toPatchCatalogProductRequest(): PatchCatalogProductRequest =
    PatchCatalogProductRequest(
        name = name.takeUnless { productLibraryItemId != null },
        productReferenceId = (productReference?.id ?: "".takeIf { sharedReferenceCleared }).takeUnless { productLibraryItemId != null },
        status = status.toApiValue(),
        category = category.orEmpty().takeUnless { productLibraryItemId != null },
        subcategory = subcategory.orEmpty().takeUnless { productLibraryItemId != null },
        detail = detail.orEmpty().takeUnless { productLibraryItemId != null },
        basePriceCfa = priceCfa,
        optionHint = optionHint.orEmpty(),
        originalPriceCfa = originalPriceCfa,
        bargainingEnabled = bargainingEnabled,
        bargainFloorCfa = bargainFloorCfa.takeUnless { bargainFloorCleared },
        unitDeliveryWeightGrams = unitDeliveryWeightGrams,
        bulky = bulky,
        expectedRevision = revision,
        packageVolumeMl = packageVolumeMl.takeUnless { packageVolumeCleared || productLibraryItemId != null },
        packQuantity = packQuantity.takeUnless { packQuantityCleared || productLibraryItemId != null },
        taxonomyVersion = 1.takeIf { taxonomyReviewed && productLibraryItemId == null },
        clearFields = if (revision == null) emptyList() else buildList {
            if (originalPriceCfa == null) add("originalPriceCfa")
            if (bargainFloorCleared) add("bargainFloorCfa")
            if (unitDeliveryWeightGrams == null) add("unitDeliveryWeightGrams")
            if (packageVolumeCleared && productLibraryItemId == null) add("packageVolumeMl")
            if (packQuantityCleared && productLibraryItemId == null) add("packQuantity")
        },
    )

private fun CatalogProductKind.toApiValue(): String =
    when (this) {
        CatalogProductKind.SellerSpecific -> "SellerSpecific"
        CatalogProductKind.GenericSealedItem -> "GenericSealedItem"
    }

private fun CatalogProductStatus.toApiValue(): String =
    when (this) {
        CatalogProductStatus.ACTIVE -> "ACTIVE"
        CatalogProductStatus.INACTIVE,
        CatalogProductStatus.PAUSED,
        CatalogProductStatus.DRAFT,
        -> "INACTIVE"
        CatalogProductStatus.ARCHIVED -> "ARCHIVED"
    }

@Serializable
data class CatalogOptionDto(
    val id: String? = null,
    val name: String,
    val priceDeltaCfa: Int = 0,
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val measureAmount: String? = null,
    val catalogImageId: String? = null,
    val imageUrl: String? = null,
    val clearPhoto: Boolean = false,
)

@Serializable
data class CatalogOptionGroupDto(
    val id: String? = null,
    val name: String,
    val minChoices: Int = 0,
    val maxChoices: Int = 1,
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val options: List<CatalogOptionDto>,
    val type: String? = null,
    val unit: String? = null,
)

@Serializable
internal data class SaveCatalogOptionsRequest(
    val groups: List<CatalogOptionGroupDto>,
    val expectedRevision: Long? = null,
    val variantMatrix: CatalogVariantMatrixRequest? = null,
)

@Serializable
internal data class CatalogVariantMatrixRequest(
    val combinations: List<CatalogVariantCombinationRequest>,
    val defaultColorOptionName: String? = null,
    val enforceCombinations: Boolean,
) {
    fun matches(product: CatalogProduct): Boolean {
        val matrix = product.variantMatrix
        if (!enforceCombinations && defaultColorOptionName == null && combinations.isEmpty()) {
            return matrix == null || (!matrix.enforceCombinations && matrix.defaultColorOptionId == null && matrix.combinations.isEmpty())
        }
        if (matrix == null || matrix.enforceCombinations != enforceCombinations) return false
        val sizes = product.foodOptionGroups.filter { it.type == "SIZE" && it.active }
            .flatMap { it.options }.associate { it.label to it.id }
        val colors = product.foodOptionGroups.filter { it.type == "COLOR" && it.active }
            .flatMap { it.options }.associate { it.label to it.id }
        if (matrix.defaultColorOptionId != defaultColorOptionName?.let(colors::get)) return false
        val pairs = matrix.combinations.associateBy { it.sizeOptionId to it.colorOptionId }
        return combinations.size == pairs.size && combinations.all { combination ->
            val size = sizes[combination.sizeOptionName] ?: return@all false
            val color = colors[combination.colorOptionName] ?: return@all false
            val saved = pairs[size to color] ?: return@all false
            saved.available == combination.available && saved.priceDeltaCfa == combination.priceDeltaCfa
        }
    }
}

@Serializable
internal data class CatalogVariantCombinationRequest(
    val sizeOptionName: String,
    val colorOptionName: String,
    val available: Boolean,
    val priceDeltaCfa: Int,
)

internal fun CatalogOptionGroupDto.toDomain() = CatalogFoodOptionGroup(
    id = id.orEmpty(),
    name = name,
    required = minChoices > 0,
    maxSelections = maxChoices,
    minSelections = minChoices,
    active = active,
    options = options.map { CatalogFoodOption(it.id.orEmpty(), it.name, it.priceDeltaCfa, it.active, it.measureAmount,
        it.catalogImageId, it.imageUrl) },
    type = type ?: "PREPARATION", unit = unit,
)

internal fun List<CatalogFoodOptionGroup>.toOptionsRequest(
    expectedRevision: Long? = null,
    variantMatrix: CatalogVariantMatrixRequest? = null,
) = SaveCatalogOptionsRequest(mapIndexed { index, group ->
    CatalogOptionGroupDto(
        id = group.id.ifBlank { null },
        name = group.name,
        minChoices = group.minSelections,
        maxChoices = group.maxSelections,
        sortOrder = index,
        active = group.active,
        type = group.type, unit = group.unit,
        options = group.options.mapIndexed { sort, option ->
            CatalogOptionDto(option.id.ifBlank { null }, option.label, option.priceDeltaCfa, sort, option.available,
                option.measureAmount, option.catalogImageId, clearPhoto = option.clearPhoto)
        },
    )
}, expectedRevision, variantMatrix)

@Serializable
data class CatalogProductReference(
    val id: String,
    val name: String,
    val category: String,
    val aliases: List<String> = emptyList(),
    val suggestedSubcategory: String? = null,
)
