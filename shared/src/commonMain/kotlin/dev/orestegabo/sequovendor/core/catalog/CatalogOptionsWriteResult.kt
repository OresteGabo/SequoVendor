package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup

internal data class CatalogSavedOptions(
    val groups: List<CatalogFoodOptionGroup>,
    val revision: Long?,
)

internal data class CatalogOptionsWriteResult(
    val productId: String,
    val reviewedRevision: Long,
    val confirmedRevision: Long? = null,
    val error: ApiFailure? = null,
)

internal data class CatalogAvailabilityWriteResult(
    val productId: String,
    val reviewedRevision: Long,
    val confirmedRevision: Long? = null,
    val error: ApiFailure? = null,
)
