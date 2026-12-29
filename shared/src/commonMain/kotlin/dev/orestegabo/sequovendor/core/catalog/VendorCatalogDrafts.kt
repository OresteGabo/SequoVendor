package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class VendorCatalogDraft(
    val product: CatalogProduct,
    val createRequest: ManageCatalogProductRequest? = null,
    val patchRequest: PatchCatalogProductRequest? = null,
) {
    fun forDisplay(): CatalogProduct = product.copy(pendingCreate = createRequest != null)
}

internal class VendorCatalogDrafts(
    private val store: VendorCatalogDraftStore? = null,
    private val scope: VendorCatalogDraftScope? = null,
) {
    init {
        require((store == null) == (scope == null))
    }

    private var loaded = store == null
    private var entries = emptyList<VendorCatalogDraft>()

    fun accepts(merchantId: String): Boolean = merchantId.isNotBlank() && (scope == null || scope.merchantId == merchantId)

    fun list(merchantId: String): List<VendorCatalogDraft> =
        entries.filter { it.product.merchantId == merchantId }

    suspend fun load(): ApiResult<Unit> = localOperation {
        if (loaded) return@localOperation
        val draftScope = requireNotNull(scope)
        val stored = requireNotNull(store).read(draftScope)
        val restored = stored?.let { json.decodeFromString<List<VendorCatalogDraft>>(it) }.orEmpty()
        check(restored.all { entry ->
            entry.product.merchantId == draftScope.merchantId &&
                entry.product.syncState == CatalogProductSyncState.LOCAL_DRAFT &&
                entry.createRequest?.let { request ->
                    request.merchantId == draftScope.merchantId &&
                        request.idempotencyKey == entry.product.id && entry.product.draftTargetId == null
                } != false &&
                entry.patchRequest?.let { request ->
                    entry.createRequest == null && !entry.product.draftTargetId.isNullOrBlank() &&
                        request.expectedRevision != null && request.expectedRevision >= 0 &&
                        request.expectedRevision == entry.product.revision
                } != false
        })
        entries = restored
        loaded = true
    }

    suspend fun put(entry: VendorCatalogDraft): ApiResult<Unit> = localOperation {
        val withoutPrevious = entries.filterNot { it.product.sameDraft(entry.product) }
        persist(withoutPrevious + entry)
    }

    suspend fun remove(merchantId: String, id: String): ApiResult<Unit> = localOperation {
        val remaining = entries.filterNot { it.product.merchantId == merchantId && it.product.id == id }
        if (remaining.size != entries.size) persist(remaining)
    }

    suspend fun removeForOffer(merchantId: String, productId: String): ApiResult<Unit> = localOperation {
        val remaining = entries.filterNot { it.product.merchantId == merchantId && it.product.draftTargetId == productId }
        if (remaining.size != entries.size) persist(remaining)
    }

    suspend fun removeConfirmedPatches(merchantId: String, products: List<CatalogProduct>): ApiResult<Unit> = localOperation {
        val confirmed = products.associateBy { it.id }
        val remaining = entries.filterNot { entry ->
            val saved = entry.product.draftTargetId?.let(confirmed::get)
            val patch = entry.patchRequest
            entry.product.merchantId == merchantId && saved != null && patch != null &&
                patch.confirmedBy(saved)
        }
        if (remaining.size != entries.size) persist(remaining)
    }

    private suspend fun persist(updated: List<VendorCatalogDraft>) {
        check(loaded)
        if (store != null) {
            val payload = updated.takeIf(List<VendorCatalogDraft>::isNotEmpty)?.let { json.encodeToString(it) }
            store.write(requireNotNull(scope), payload)
        }
        entries = updated
    }

    private suspend fun localOperation(block: suspend () -> Unit): ApiResult<Unit> = try {
        block()
        ApiResult.Success(Unit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        ApiResult.Failure(ApiFailure(ApiFailureKind.LocalStorageUnavailable))
    }

    private fun CatalogProduct.sameDraft(other: CatalogProduct): Boolean =
        merchantId == other.merchantId && id == other.id

    private companion object {
        val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
    }
}

internal fun PatchCatalogProductRequest.confirmedBy(product: CatalogProduct): Boolean =
    expectedRevision != null && product.revision != null && product.revision > expectedRevision &&
        sortOrder == null && cameraVerified == null && capturedAtLabel == null &&
        name.matchesServerText(product.name) && (status == null || status == product.status.name) &&
        category.matchesServerText(product.category) && subcategory.matchesServerText(product.subcategory) &&
        detail.matchesServerText(product.detail) && optionHint.matchesServerText(product.optionHint) &&
        productReferenceId.matchesServerText(product.productReference?.id) &&
        basePriceCfa.matchesServerNumber(product.priceCfa) &&
        originalPriceCfa.matchesServerNumber(product.originalPriceCfa, "originalPriceCfa" in clearFields) &&
        bargainFloorCfa.matchesServerNumber(product.bargainFloorCfa, "bargainFloorCfa" in clearFields) &&
        unitDeliveryWeightGrams.matchesServerNumber(product.unitDeliveryWeightGrams, "unitDeliveryWeightGrams" in clearFields) &&
        packageVolumeMl.matchesServerNumber(product.packageVolumeMl, "packageVolumeMl" in clearFields) &&
        packQuantity.matchesServerNumber(product.packQuantity, "packQuantity" in clearFields) &&
        (bargainingEnabled == null || bargainingEnabled == product.bargainingEnabled) &&
        (bulky == null || bulky == product.bulky) && (outOfStock == null || outOfStock == product.outOfStock)

private fun String?.matchesServerText(value: String?): Boolean =
    this == null || trim().takeIf(String::isNotEmpty) == value

private fun Int?.matchesServerNumber(value: Int?, cleared: Boolean = false): Boolean =
    if (cleared) value == null else this == null || this == value
