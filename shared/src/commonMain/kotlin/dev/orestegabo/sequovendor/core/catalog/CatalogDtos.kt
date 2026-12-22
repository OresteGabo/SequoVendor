package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import kotlinx.serialization.Serializable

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
        clearFields = if (revision == null) emptyList() else buildList {
            if (originalPriceCfa == null) add("originalPriceCfa")
            if (bargainFloorCleared) add("bargainFloorCfa")
            if (unitDeliveryWeightGrams == null) add("unitDeliveryWeightGrams")
            if (packageVolumeCleared && productLibraryItemId == null) add("packageVolumeMl")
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
internal data class SaveCatalogOptionsRequest(val groups: List<CatalogOptionGroupDto>, val expectedRevision: Long? = null)

internal fun CatalogOptionGroupDto.toDomain() = CatalogFoodOptionGroup(
    id = id.orEmpty(),
    name = name,
    required = minChoices > 0,
    maxSelections = maxChoices,
    minSelections = minChoices,
    active = active,
    options = options.map { CatalogFoodOption(it.id.orEmpty(), it.name, it.priceDeltaCfa, it.active, it.measureAmount) },
    type = type ?: "PREPARATION", unit = unit,
)

internal fun List<CatalogFoodOptionGroup>.toOptionsRequest(expectedRevision: Long? = null) = SaveCatalogOptionsRequest(mapIndexed { index, group ->
    CatalogOptionGroupDto(
        id = group.id.ifBlank { null },
        name = group.name,
        minChoices = group.minSelections,
        maxChoices = group.maxSelections,
        sortOrder = index,
        active = group.active,
        type = group.type, unit = group.unit,
        options = group.options.mapIndexed { sort, option ->
            CatalogOptionDto(option.id.ifBlank { null }, option.label, option.priceDeltaCfa, sort, option.available, option.measureAmount)
        },
    )
}, expectedRevision)

@Serializable
data class CatalogProductReference(val id: String, val name: String, val category: String,
    val aliases: List<String> = emptyList())
