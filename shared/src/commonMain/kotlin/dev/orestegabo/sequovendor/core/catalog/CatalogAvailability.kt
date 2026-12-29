package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import kotlinx.serialization.Serializable

@Serializable
enum class CatalogAvailability { IN_STOCK, OUT_OF_STOCK, PAUSED, ARCHIVED }

@Serializable
enum class CatalogPauseReason { SHOP_PAUSE, LOGISTICS, SUPPLIER_DELAY, SEASONAL, OTHER }

data class CatalogAvailabilityChange(
    val availability: CatalogAvailability,
    val estimatedRestockDate: String? = null,
    val pauseReason: CatalogPauseReason? = null,
) {
    internal fun matches(product: CatalogProduct): Boolean =
        product.catalogAvailability() == availability &&
            product.estimatedRestockDate == estimatedRestockDate &&
            product.pauseReason == pauseReason
}

internal fun CatalogProduct.catalogAvailability(): CatalogAvailability? = availability ?: when (status) {
    CatalogProductStatus.ACTIVE -> if (outOfStock) CatalogAvailability.OUT_OF_STOCK else CatalogAvailability.IN_STOCK
    CatalogProductStatus.PAUSED -> CatalogAvailability.PAUSED
    CatalogProductStatus.ARCHIVED -> CatalogAvailability.ARCHIVED
    CatalogProductStatus.INACTIVE, CatalogProductStatus.DRAFT -> null
}
