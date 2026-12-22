package dev.orestegabo.sequovendor.core.catalog

import kotlinx.serialization.Serializable

internal const val ProductLibraryOfferAlreadyLinked = "catalog_library_offer_already_linked"
internal const val ProductLibraryItemUnavailable = "catalog_library_item_unavailable"

@Serializable
data class ProductLibraryItem(
    val id: String,
    val name: String,
    val familyId: String? = null,
    val category: String? = null,
    val subcategory: String? = null,
    val nameFr: String? = null,
    val brandId: String? = null,
    val brand: String? = null,
    val unbranded: Boolean = false,
    val variant: String? = null,
    val packType: String? = null,
    val netQuantity: Double? = null,
    val netUnit: String? = null,
    val packCount: Int? = null,
    val barcode: String? = null,
    val description: String? = null,
    val descriptionFr: String? = null,
    val imageUrl: String? = null,
    val imageUrls: List<String> = emptyList(),
    val status: String? = null,
    val revision: Long? = null,
    val packSummary: String? = null,
)

@Serializable
internal data class ProductLibraryPage(
    val items: List<ProductLibraryItem>,
    val page: Int,
    val limit: Int,
    val hasMore: Boolean,
)

@Serializable
internal enum class ProductLibraryBarcodeStatus { MATCHED, NOT_FOUND, CONFLICT }

@Serializable
internal data class ProductLibraryBarcodeLookup(
    val status: ProductLibraryBarcodeStatus,
    val item: ProductLibraryItem? = null,
) {
    fun isValidFor(code: String): Boolean {
        if (status != ProductLibraryBarcodeStatus.MATCHED) return item == null
        val verifiedCode = item?.barcode ?: return false
        return item.status == "PUBLISHED" && verifiedCode.isProductLibraryBarcode() &&
            verifiedCode.padStart(14, '0') == code.padStart(14, '0') &&
            item.packCount?.let { it > 0 } == true
    }
}

internal enum class ProductLibraryPackLevel {
    Single, Multipack;

    fun matches(count: Int): Boolean = when (this) {
        Single -> count == 1
        Multipack -> count > 1
    }
}

@Serializable
internal data class ProductLibraryRequestInput(
    val name: String,
    val idempotencyKey: String,
    val category: String? = null,
    val brand: String? = null,
    val variant: String? = null,
    val packType: String? = null,
    val netQuantity: Double? = null,
    val netUnit: String? = null,
    val packCount: Int? = null,
    val barcode: String? = null,
)

@Serializable
internal data class ProductLibraryRequest(
    val id: String,
    val merchantId: String,
    val name: String,
    val status: String,
    val linkedItemId: String? = null,
    val message: String? = null,
)

internal fun String.isProductLibraryBarcode(): Boolean {
    if (length !in setOf(8, 12, 13, 14) || any { it !in '0'..'9' } || all { it == '0' }) return false
    val sum = dropLast(1).reversed().mapIndexed { index, digit ->
        digit.digitToInt() * if (index % 2 == 0) 3 else 1
    }.sum()
    return (10 - sum % 10) % 10 == last().digitToInt()
}
