package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import kotlin.time.Instant

internal enum class CatalogListFilter {
    All,
    Active,
    Inactive,
    MissingPhoto,
    OutOfStock,
    Drafts,
}

internal fun List<CatalogProduct>.visibleCatalogProducts(): List<CatalogProduct> {
    val archivedIds = filter { it.status == CatalogProductStatus.ARCHIVED }.mapTo(mutableSetOf()) { it.id }
    return filterNot { it.id in archivedIds || it.draftTargetId in archivedIds }
}

internal fun filterCatalogProducts(
    products: List<CatalogProduct>,
    query: String,
    category: String?,
    filter: CatalogListFilter,
    displayCategory: (CatalogProduct) -> String = { "" },
): List<CatalogProduct> {
    val terms = query.searchKey().split(searchWhitespace).filter(String::isNotBlank)
    return products.filter { product ->
        (category == null || product.category == category) && product.matchesCatalogFilter(filter) &&
            (terms.isEmpty() || product.matches(terms, displayCategory(product)))
    }
}

internal fun CatalogProduct.isMissingPhoto(): Boolean =
    imageUrl.isNullOrBlank() && imageUrls.none(String::isNotBlank)

internal fun CatalogProduct.isOutOfStock(): Boolean =
    !isDraft() && (outOfStock || hasUnavailableRequiredOptions())

internal fun CatalogProduct.hasUnavailableRequiredOptions(): Boolean =
    status == CatalogProductStatus.ACTIVE && !isDraft() && foodOptionGroups.any { group ->
        group.active && group.options.count { it.available } < group.minSelections
    }

internal fun CatalogProduct.isDraft(): Boolean =
    status == CatalogProductStatus.DRAFT ||
        (status != CatalogProductStatus.ARCHIVED && syncState == CatalogProductSyncState.LOCAL_DRAFT)

internal fun CatalogProduct.matchesCatalogFilter(filter: CatalogListFilter): Boolean =
    when (filter) {
        CatalogListFilter.All -> true
        CatalogListFilter.Active -> status == CatalogProductStatus.ACTIVE && !isDraft()
        CatalogListFilter.Inactive -> !isDraft() && status != CatalogProductStatus.ACTIVE
        CatalogListFilter.MissingPhoto -> isMissingPhoto()
        CatalogListFilter.OutOfStock -> isOutOfStock()
        CatalogListFilter.Drafts -> isDraft()
    }

private fun CatalogProduct.matches(terms: List<String>, displayCategory: String): Boolean {
    val pack = productLibraryItem
    val searchable = (
        listOfNotNull(name, detail, category, subcategory, merchantReference, publicReference, productReference?.name,
            displayCategory, pack?.nameFr, pack?.brand, pack?.variant, pack?.barcode, pack?.packSummary) +
            productReference?.aliases.orEmpty()
        ).joinToString(" ").searchKey()
    return terms.all(searchable::contains)
}

private val searchWhitespace = Regex("\\s+")

internal fun String.searchKey(): String = buildString {
    for (character in this@searchKey.lowercase()) {
        when (character) {
            'à', 'á', 'â', 'ä', 'ã', 'å' -> append('a')
            'ç' -> append('c')
            'è', 'é', 'ê', 'ë' -> append('e')
            'ì', 'í', 'î', 'ï' -> append('i')
            'ñ' -> append('n')
            'ò', 'ó', 'ô', 'ö', 'õ' -> append('o')
            'ù', 'ú', 'û', 'ü' -> append('u')
            'ý', 'ÿ' -> append('y')
            'æ' -> append("ae")
            'œ' -> append("oe")
            else -> if (character.category != CharCategory.NON_SPACING_MARK) append(character)
        }
    }
}

internal data class VendorCatalogSnapshot(
    val products: List<CatalogProduct> = emptyList(),
    val lastLoadedAt: Instant? = null,
    val readFailure: ApiFailure? = null,
) {
    fun refreshed(
        result: ApiResult<List<CatalogProduct>>,
        localDrafts: List<CatalogProduct>,
        loadedAt: Instant,
    ): VendorCatalogSnapshot = when (result) {
        is ApiResult.Success -> VendorCatalogSnapshot(
            products = (result.value + localDrafts).distinctBy { it.id },
            lastLoadedAt = loadedAt,
        )
        is ApiResult.Failure -> when (result.error.kind) {
            ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired -> VendorCatalogSnapshot(readFailure = result.error)
            else -> copy(products = (products + localDrafts).distinctBy { it.id }, readFailure = result.error)
        }
    }
}
