package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.safeApiCall
import dev.orestegabo.sequovendor.model.CatalogCategory
import dev.orestegabo.sequovendor.model.CatalogDraftStep
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

interface VendorCatalogRepository {
    suspend fun categories(): List<CatalogCategory> = emptyList()
    suspend fun essentialProducts(): List<CatalogProductReference> = emptyList()
    suspend fun productSuggestions(query: String): List<CatalogProductReference> = emptyList()
    suspend fun listServerProducts(merchantId: String): ApiResult<List<CatalogProduct>>
    suspend fun loadDrafts(merchantId: String): ApiResult<Unit> = ApiResult.Success(Unit)
    fun localDrafts(merchantId: String): List<CatalogProduct> = emptyList()

    suspend fun saveDraftLocally(
        merchantId: String,
        product: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult>

    suspend fun saveProduct(
        merchantId: String,
        product: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult> =
        saveDraftLocally(merchantId, product)

    suspend fun retryCreate(merchantId: String, draftId: String): ApiResult<VendorCatalogDraftResult> =
        ApiResult.Failure(ApiFailure(ApiFailureKind.NotFound))

    suspend fun discardDraft(merchantId: String, draftId: String): ApiResult<Unit>

    suspend fun archiveProduct(merchantId: String, product: CatalogProduct): ApiResult<VendorCatalogDraftResult>

    suspend fun setProductAvailability(
        merchantId: String,
        product: CatalogProduct,
        outOfStock: Boolean,
    ): ApiResult<CatalogProduct>

    suspend fun setProductActive(
        merchantId: String,
        product: CatalogProduct,
        active: Boolean,
    ): ApiResult<CatalogProduct>

    suspend fun updateAvailability(
        merchantId: String,
        product: CatalogProduct,
        change: CatalogAvailabilityChange,
    ): ApiResult<VendorCatalogDraftResult>

    suspend fun deactivateDraftLocally(
        merchantId: String,
        product: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult> =
        saveDraftLocally(merchantId, product.copy(status = CatalogProductStatus.ARCHIVED))

    suspend fun listProducts(merchantId: String): ApiResult<List<CatalogProduct>> =
        listServerProducts(merchantId)
}

data class VendorCatalogDraftResult(
    val product: CatalogProduct,
    val state: CatalogDraftState = CatalogDraftState.LOCAL_DRAFT,
    val cleanupFailure: ApiFailure? = null,
)

enum class CatalogDraftState {
    SERVER_SYNCED,
    LOCAL_DRAFT,
    DISCARDED,
    ARCHIVED,
}

class NetworkVendorCatalogRepository internal constructor(
    private val apiClient: CatalogApiClient,
    private val drafts: VendorCatalogDrafts,
) : VendorCatalogRepository {
    constructor(apiClient: CatalogApiClient) : this(apiClient, VendorCatalogDrafts())

    override suspend fun categories() = apiClient.categories()

    override suspend fun essentialProducts() = apiClient.essentialProducts()

    override suspend fun productSuggestions(query: String) = apiClient.productSuggestions(query)

    internal suspend fun packagedItems(query: String, category: String?, page: Int): ApiResult<ProductLibraryPage> =
        safeApiCall { apiClient.packagedItems(query, category, page) }

    internal suspend fun lookupPackagedItemBarcode(code: String): ApiResult<ProductLibraryBarcodeLookup> =
        safeApiCall { apiClient.lookupPackagedItemBarcode(code) }

    internal suspend fun packagedItemRequests(merchantId: String): ApiResult<List<ProductLibraryRequest>> {
        if (!drafts.accepts(merchantId)) return permissionDenied()
        return safeApiCall { apiClient.packagedItemRequests(merchantId) }
    }

    internal suspend fun requestPackagedItem(merchantId: String, input: ProductLibraryRequestInput): ApiResult<ProductLibraryRequest> {
        if (!drafts.accepts(merchantId)) return permissionDenied()
        return safeApiCall { apiClient.requestPackagedItem(merchantId, input) }
    }

    override suspend fun listServerProducts(merchantId: String): ApiResult<List<CatalogProduct>> {
        if (!drafts.accepts(merchantId)) return permissionDenied()
        val result = safeApiCall { apiClient.listMerchantProducts(merchantId) }
        if (result is ApiResult.Success) drafts.removeConfirmedPatches(merchantId, result.value)
        return result
    }

    override suspend fun loadDrafts(merchantId: String): ApiResult<Unit> =
        if (drafts.accepts(merchantId)) drafts.load() else permissionDenied()

    override fun localDrafts(merchantId: String): List<CatalogProduct> =
        drafts.list(merchantId).map(VendorCatalogDraft::forDisplay)

    override suspend fun saveDraftLocally(
        merchantId: String,
        product: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult> {
        if (!owns(merchantId, product)) return permissionDenied()
        val loaded = loadDrafts(merchantId)
        if (loaded is ApiResult.Failure) return loaded
        val targetId = product.targetId
        val earlierDraft = drafts.list(merchantId).firstOrNull {
            it.product.id == product.id || (targetId != null && it.product.draftTargetId == targetId)
        }
        if (earlierDraft?.createRequest != null) return draftConflict()
        val saved = product.asLocalDraft(merchantId, earlierDraft?.product?.id)
        return when (val write = drafts.put(VendorCatalogDraft(saved))) {
            is ApiResult.Success -> ApiResult.Success(VendorCatalogDraftResult(saved))
            is ApiResult.Failure -> write
        }
    }

    override suspend fun saveProduct(
        merchantId: String,
        product: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult> {
        if (!owns(merchantId, product)) return permissionDenied()
        if (product.status == CatalogProductStatus.DRAFT) return saveDraftLocally(merchantId, product)
        val targetId = product.targetId
        if (targetId == null) return createProduct(merchantId, product)
        val reviewedRevision = product.revision ?: return productConflict()
        val loaded = loadDrafts(merchantId)
        if (loaded is ApiResult.Failure) return loaded
        val previous = drafts.list(merchantId).firstOrNull { it.product.draftTargetId == targetId }
        val request = product.toPatchCatalogProductRequest()
        if (previous != null && previous.patchRequest == request) {
            when (val current = readPatchedProduct(merchantId, targetId)) {
                is ApiResult.Failure -> return current
                is ApiResult.Success -> {
                    if (current.value.productLibraryItemId == previous.product.productLibraryItemId && request.confirmedBy(current.value)) {
                        return finishSave(merchantId, previous, current.value)
                    }
                    if (current.value.revision != reviewedRevision) return productConflict()
                }
            }
        }

        val entry = VendorCatalogDraft(product.asLocalDraft(merchantId, previous?.product?.id), patchRequest = request)
        val staged = drafts.put(entry)
        if (staged is ApiResult.Failure) return staged
        val serverResult = safeApiCall {
            val saved = apiClient.patchMerchantProduct(targetId, merchantId, request)
            check(saved.merchantId == merchantId && saved.id == targetId)
            check(saved.productLibraryItemId == product.productLibraryItemId)
            saved
        }
        return when (serverResult) {
            is ApiResult.Success -> finishSave(merchantId, entry, serverResult.value)
            is ApiResult.Failure -> {
                if (!serverResult.error.mayHaveSavedCatalogWrite()) return serverResult
                val confirmed = (readPatchedProduct(merchantId, targetId) as? ApiResult.Success)?.value
                if (confirmed != null && confirmed.productLibraryItemId == product.productLibraryItemId && request.confirmedBy(confirmed)) {
                    finishSave(merchantId, entry, confirmed)
                }
                else serverResult
            }
        }
    }

    private suspend fun readPatchedProduct(merchantId: String, productId: String): ApiResult<CatalogProduct> =
        when (val result = safeApiCall { apiClient.listMerchantProducts(merchantId) }) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> result.value.singleOrNull { it.id == productId }?.let { ApiResult.Success(it) }
                ?: ApiResult.Failure(ApiFailure(ApiFailureKind.NotFound))
        }

    private suspend fun finishSave(
        merchantId: String,
        entry: VendorCatalogDraft,
        saved: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult> {
        val cleanup = drafts.remove(merchantId, entry.product.id)
        return ApiResult.Success(VendorCatalogDraftResult(
            saved,
            CatalogDraftState.SERVER_SYNCED,
            (cleanup as? ApiResult.Failure)?.error,
        ))
    }

    private suspend fun createProduct(merchantId: String, product: CatalogProduct): ApiResult<VendorCatalogDraftResult> {
        val loaded = loadDrafts(merchantId)
        if (loaded is ApiResult.Failure) return loaded
        val draft = product.asLocalDraft(merchantId)
        val request = product.copy(id = draft.id).toManageCatalogProductRequest(merchantId)
        val pending = drafts.list(merchantId).firstOrNull { it.product.id == draft.id && it.createRequest != null }
        if (pending != null) return if (pending.createRequest == request) submitCreate(pending) else draftConflict()
        val entry = VendorCatalogDraft(draft, request)
        val written = drafts.put(entry)
        if (written is ApiResult.Failure) return written
        return submitCreate(entry)
    }

    override suspend fun retryCreate(merchantId: String, draftId: String): ApiResult<VendorCatalogDraftResult> {
        val loaded = loadDrafts(merchantId)
        if (loaded is ApiResult.Failure) return loaded
        val pending = drafts.list(merchantId).firstOrNull { it.product.id == draftId && it.createRequest != null }
            ?: return ApiResult.Failure(ApiFailure(ApiFailureKind.NotFound))
        return submitCreate(pending)
    }

    private suspend fun submitCreate(entry: VendorCatalogDraft): ApiResult<VendorCatalogDraftResult> {
        val request = requireNotNull(entry.createRequest)
        val result = catalogMediaApiCall {
            apiClient.createMerchantProduct(request).also { saved ->
                check(saved.merchantId == request.merchantId && saved.id.isNotBlank())
                check(saved.productLibraryItemId == request.productLibraryItemId)
            }
        }
        return when (result) {
            is ApiResult.Success -> finishSave(request.merchantId, entry, result.value)
            is ApiResult.Failure -> {
                val packUnavailable = result.error.code == ProductLibraryItemUnavailable
                if (result.error.statusCode == 400 || result.error.statusCode == 422 ||
                    result.error.code == ProductLibraryOfferAlreadyLinked || packUnavailable
                ) {
                    // Keep the link type and seller fields, but a rejected pack must be selected again.
                    val product = if (packUnavailable) entry.product.copy(
                        productLibraryItem = null,
                        draftEditorStep = CatalogDraftStep.BASICS,
                    ) else entry.product
                    val released = drafts.put(entry.copy(product = product, createRequest = null))
                    if (released is ApiResult.Failure) return released
                }
                result
            }
        }
    }

    override suspend fun discardDraft(merchantId: String, draftId: String): ApiResult<Unit> {
        val loaded = loadDrafts(merchantId)
        if (loaded is ApiResult.Failure) return loaded
        if (drafts.list(merchantId).any { it.product.id == draftId && it.createRequest != null }) return draftConflict()
        return drafts.remove(merchantId, draftId)
    }

    private fun owns(merchantId: String, product: CatalogProduct): Boolean =
        drafts.accepts(merchantId) && (product.merchantId == null || product.merchantId == merchantId)

    override suspend fun setProductAvailability(
        merchantId: String,
        product: CatalogProduct,
        outOfStock: Boolean,
    ): ApiResult<CatalogProduct> = updateOffer(merchantId, product) { revision ->
        apiClient.setProductAvailability(merchantId, product.id, revision, outOfStock).also {
            check(it.outOfStock == outOfStock)
        }
    }

    override suspend fun setProductActive(
        merchantId: String,
        product: CatalogProduct,
        active: Boolean,
    ): ApiResult<CatalogProduct> = updateOffer(merchantId, product) { revision ->
        val saved = if (active) apiClient.activateMerchantProduct(product.id, merchantId, revision)
        else apiClient.deactivateMerchantProduct(product.id, merchantId, revision)
        check(saved.status == publicationStatus(active))
        saved
    }

    override suspend fun archiveProduct(merchantId: String, product: CatalogProduct): ApiResult<VendorCatalogDraftResult> {
        val result = updateOffer(merchantId, product) { revision ->
            apiClient.patchMerchantProduct(
                product.id,
                merchantId,
                PatchCatalogProductRequest(status = CatalogProductStatus.ARCHIVED.name, expectedRevision = revision),
            ).also { check(it.status == CatalogProductStatus.ARCHIVED) }
        }
        val archived = when (result) {
            is ApiResult.Success -> result.value
            is ApiResult.Failure -> {
                if (!result.error.mayHaveSavedCatalogWrite()) return result
                val confirmed = (readPatchedProduct(merchantId, product.id) as? ApiResult.Success)?.value
                val revision = product.revision ?: return result
                confirmed?.takeIf {
                    it.merchantId == merchantId && it.status == CatalogProductStatus.ARCHIVED &&
                        it.revision?.let { saved -> saved >= revision } == true
                } ?: return result
            }
        }
        return finishArchive(merchantId, archived)
    }

    override suspend fun updateAvailability(
        merchantId: String,
        product: CatalogProduct,
        change: CatalogAvailabilityChange,
    ): ApiResult<VendorCatalogDraftResult> {
        val result = updateOffer(merchantId, product) { revision ->
            val request = CatalogAvailabilityRequest(
                expectedRevision = revision,
                availability = change.availability,
                estimatedRestockDate = change.estimatedRestockDate,
                pauseReason = change.pauseReason,
            )
            apiClient.updateAvailability(merchantId, product.id, request).also { check(change.matches(it)) }
        }
        val confirmed = when (result) {
            is ApiResult.Success -> result.value
            is ApiResult.Failure -> {
                if (!result.error.mayHaveSavedCatalogWrite()) return result
                val revision = product.revision ?: return result
                (readPatchedProduct(merchantId, product.id) as? ApiResult.Success)?.value?.takeIf {
                    it.merchantId == merchantId && it.revision?.let { saved -> saved >= revision } == true && change.matches(it)
                } ?: return result
            }
        }
        return if (change.availability == CatalogAvailability.ARCHIVED) finishArchive(merchantId, confirmed)
        else ApiResult.Success(VendorCatalogDraftResult(confirmed, CatalogDraftState.SERVER_SYNCED))
    }

    private suspend fun finishArchive(merchantId: String, archived: CatalogProduct): ApiResult<VendorCatalogDraftResult> {
        val cleanup = when (val loaded = loadDrafts(merchantId)) {
            is ApiResult.Failure -> loaded
            is ApiResult.Success -> drafts.removeForOffer(merchantId, archived.id)
        }
        return ApiResult.Success(VendorCatalogDraftResult(
            archived, CatalogDraftState.ARCHIVED, (cleanup as? ApiResult.Failure)?.error,
        ))
    }

    private suspend fun updateOffer(
        merchantId: String,
        product: CatalogProduct,
        write: suspend (Long) -> CatalogProduct,
    ): ApiResult<CatalogProduct> {
        if (!owns(merchantId, product) || product.merchantId != merchantId) return permissionDenied()
        if (product.isLocalOnly) return productConflict()
        val revision = product.revision ?: return productConflict()
        return catalogMediaApiCall {
            write(revision).also { saved ->
                check(saved.merchantId == merchantId && saved.id == product.id)
                check(saved.revision != null && saved.revision >= revision)
            }
        }
    }

    internal suspend fun saveOptions(
        merchantId: String,
        product: CatalogProduct,
        reviewedRevision: Long,
        groups: List<CatalogFoodOptionGroup>,
        variantMatrix: CatalogVariantMatrixRequest? = null,
    ): ApiResult<CatalogSavedOptions> {
        if (!owns(merchantId, product)) return permissionDenied()
        return safeApiCall { apiClient.saveOptions(merchantId, product.id, reviewedRevision, groups, variantMatrix) }
    }

    internal suspend fun appendCameraPhoto(
        merchantId: String,
        product: CatalogProduct,
        jpeg: ByteArray,
        deviceId: String,
        capturedAt: Instant,
        expectedRevision: Long,
        onProgress: (MediaUploadProgress) -> Unit,
    ): ApiResult<CatalogProductGallery> {
        if (!owns(merchantId, product)) return permissionDenied()
        return catalogMediaApiCall {
            apiClient.appendCameraPhoto(merchantId, product, jpeg, deviceId, capturedAt, expectedRevision, onProgress)
            apiClient.gallery(merchantId, product.id)
        }
    }

    internal suspend fun galleryCameraImage(
        merchantId: String, product: CatalogProduct, imageId: String, thumbnail: Boolean,
    ): ApiResult<ByteArray> {
        if (!owns(merchantId, product)) return permissionDenied()
        return catalogMediaApiCall { apiClient.galleryCameraImage(merchantId, product.id, imageId, thumbnail) }
    }

    internal suspend fun gallery(merchantId: String, product: CatalogProduct): ApiResult<CatalogProductGallery> {
        if (!owns(merchantId, product)) return permissionDenied()
        return catalogMediaApiCall { apiClient.gallery(merchantId, product.id) }
    }

    internal suspend fun updateGallery(
        merchantId: String,
        product: CatalogProduct,
        expectedRevision: Long,
        imageIds: List<String>,
        coverId: String?,
    ): ApiResult<CatalogProductGallery> {
        if (!owns(merchantId, product)) return permissionDenied()
        val result = catalogMediaApiCall { apiClient.updateGallery(merchantId, product.id, expectedRevision, imageIds, coverId) }
        return confirmGalleryWrite(merchantId, product, expectedRevision, result) {
            it.coverId == coverId && it.images.map { image -> image.id } == imageIds
        }
    }

    internal suspend fun selectGalleryReference(
        merchantId: String,
        product: CatalogProduct,
        expectedRevision: Long,
        catalogImageId: String,
    ): ApiResult<CatalogProductGallery> {
        if (!owns(merchantId, product)) return permissionDenied()
        val result = catalogMediaApiCall { apiClient.selectGalleryReference(merchantId, product.id, expectedRevision, catalogImageId) }
        return confirmGalleryWrite(merchantId, product, expectedRevision, result) { confirmed ->
            confirmed.images.singleOrNull { it.id == confirmed.coverId }?.catalogImageId == catalogImageId
        }
    }

    private suspend fun confirmGalleryWrite(
        merchantId: String,
        product: CatalogProduct,
        expectedRevision: Long,
        result: ApiResult<CatalogProductGallery>,
        matches: (CatalogProductGallery) -> Boolean,
    ): ApiResult<CatalogProductGallery> {
        fun isConfirmed(gallery: CatalogProductGallery) = gallery.revision >= expectedRevision && matches(gallery)
        return when (result) {
            is ApiResult.Success -> if (isConfirmed(result.value)) result else galleryConflict()
            is ApiResult.Failure -> {
                if (!result.error.mayHaveSavedCatalogWrite()) return result
                val confirmed = gallery(merchantId, product)
                if (confirmed is ApiResult.Success) {
                    if (isConfirmed(confirmed.value)) return confirmed
                    if (confirmed.value.revision != expectedRevision) return galleryConflict()
                }
                result
            }
        }
    }

    internal suspend fun confirmedPhoto(
        merchantId: String,
        product: CatalogProduct,
        source: String? = product.imageUrl,
    ): ApiResult<ByteArray> {
        if (!owns(merchantId, product)) return permissionDenied()
        val galleryId = source.managedGalleryPhotoId(product.id)
        return catalogMediaApiCall {
            if (galleryId == null) apiClient.confirmedPhoto(merchantId, product.id)
            else apiClient.confirmedGalleryPhoto(merchantId, product.id, galleryId)
        }
    }

    internal suspend fun attachCameraPhoto(
        merchantId: String,
        product: CatalogProduct,
        jpeg: ByteArray,
        deviceId: String,
        capturedAt: Instant,
        expectedRevision: Long?,
        target: CatalogCameraUploadTarget = CatalogCameraUploadTarget.Cover,
        onReadback: () -> Unit = {},
    ): ApiResult<CatalogProduct> {
        if (!owns(merchantId, product)) return permissionDenied()
        if (jpeg.size !in 1..MaxCatalogCameraPhotoBytes) {
            return ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, 413))
        }
        val append = target == CatalogCameraUploadTarget.Gallery
        if (append && expectedRevision == null) return galleryConflict()
        val upload = catalogMediaApiCall {
            val saved = if (append) {
                apiClient.appendCameraPhoto(merchantId, product, jpeg, deviceId, capturedAt, requireNotNull(expectedRevision))
            } else {
                apiClient.uploadCameraPhoto(merchantId, product, jpeg, deviceId, capturedAt, expectedRevision)
            }
            check(saved.merchantId == merchantId && saved.id == product.id)
            saved
        }
        if (upload is ApiResult.Failure && !upload.error.mayHaveSavedCameraPhoto()) return upload

        // A dropped response can follow a committed upload. Confirm from scoped server state.
        onReadback()
        val galleryConfirmation = if (append) {
            when (val loaded = gallery(merchantId, product)) {
                is ApiResult.Success -> loaded.value
                is ApiResult.Failure -> return (upload as? ApiResult.Failure) ?: loaded
            }
        } else null
        val source = galleryConfirmation?.confirmedCameraPhotoUrl(product.id, capturedAt)
        val readback = catalogMediaApiCall {
            apiClient.listMerchantProducts(merchantId).single { it.id == product.id }
        }
        if (readback is ApiResult.Success) {
            val saved = readback.value
            val minimumRevision = galleryConfirmation?.revision ?: expectedRevision
            val revisionConfirmed = minimumRevision == null ||
                saved.revision?.let { it >= minimumRevision } == true
            val captureConfirmed = if (append) {
                source != null && (source == saved.imageUrl || source in saved.imageUrls)
            } else {
                saved.confirmsCameraCapture(capturedAt)
            }
            if (revisionConfirmed && captureConfirmed) return readback
        }
        if (upload is ApiResult.Failure) return upload
        if (readback is ApiResult.Failure) return readback
        return ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, 409, code = "camera_photo_conflict"))
    }

    override suspend fun listProducts(merchantId: String): ApiResult<List<CatalogProduct>> {
        loadDrafts(merchantId)
        return when (val result = listServerProducts(merchantId)) {
            is ApiResult.Success -> ApiResult.Success((result.value + localDrafts(merchantId)).distinctBy { it.id })
            is ApiResult.Failure -> result
        }
    }
}

class FakeVendorCatalogRepository(
    products: List<CatalogProduct>,
) : VendorCatalogRepository {
    private var localProducts = products.map {
        if (it.syncState == CatalogProductSyncState.SERVER_SYNCED) it.copy(revision = it.revision ?: 0L) else it
    }

    override suspend fun listServerProducts(merchantId: String): ApiResult<List<CatalogProduct>> =
        ApiResult.Success(localProducts.filter { it.merchantId == null || it.merchantId == merchantId })

    override fun localDrafts(merchantId: String): List<CatalogProduct> =
        localProducts.filter { it.merchantId == merchantId && it.syncState == CatalogProductSyncState.LOCAL_DRAFT }

    override suspend fun saveDraftLocally(
        merchantId: String,
        product: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult> {
        val existing = localProducts.firstOrNull {
            it.merchantId == merchantId && product.targetId != null && it.draftTargetId == product.targetId
        }
        val saved = product.asLocalDraft(merchantId, existing?.id)
        localProducts = localProducts.filterNot { it.id == saved.id } + saved
        return ApiResult.Success(VendorCatalogDraftResult(saved))
    }

    override suspend fun saveProduct(
        merchantId: String,
        product: CatalogProduct,
    ): ApiResult<VendorCatalogDraftResult> =
        saveDraftLocally(merchantId, product)

    override suspend fun setProductAvailability(
        merchantId: String,
        product: CatalogProduct,
        outOfStock: Boolean,
    ): ApiResult<CatalogProduct> = updateOffer(merchantId, product) {
        it.copy(
            availability = null,
            outOfStock = outOfStock,
            estimatedRestockDate = it.estimatedRestockDate.takeIf { _ -> outOfStock },
        )
    }

    override suspend fun setProductActive(
        merchantId: String,
        product: CatalogProduct,
        active: Boolean,
    ): ApiResult<CatalogProduct> = updateOffer(merchantId, product) {
        it.copy(
            status = publicationStatus(active),
            availability = null,
            estimatedRestockDate = it.estimatedRestockDate.takeIf { _ -> active },
            pauseReason = null,
        )
    }

    override suspend fun archiveProduct(merchantId: String, product: CatalogProduct): ApiResult<VendorCatalogDraftResult> =
        updateAvailability(merchantId, product, CatalogAvailabilityChange(CatalogAvailability.ARCHIVED))

    override suspend fun updateAvailability(
        merchantId: String,
        product: CatalogProduct,
        change: CatalogAvailabilityChange,
    ): ApiResult<VendorCatalogDraftResult> {
        val status = when (change.availability) {
            CatalogAvailability.IN_STOCK, CatalogAvailability.OUT_OF_STOCK -> CatalogProductStatus.ACTIVE
            CatalogAvailability.PAUSED -> CatalogProductStatus.INACTIVE
            CatalogAvailability.ARCHIVED -> CatalogProductStatus.ARCHIVED
        }
        return when (val result = updateOffer(merchantId, product) {
            it.copy(
                status = status,
                availability = change.availability,
                outOfStock = change.availability == CatalogAvailability.OUT_OF_STOCK,
                estimatedRestockDate = change.estimatedRestockDate,
                pauseReason = change.pauseReason,
            )
        }) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val state = if (status == CatalogProductStatus.ARCHIVED) {
                    localProducts = localProducts.filterNot { it.merchantId == merchantId && it.draftTargetId == product.id }
                    CatalogDraftState.ARCHIVED
                } else CatalogDraftState.SERVER_SYNCED
                ApiResult.Success(VendorCatalogDraftResult(result.value, state))
            }
        }
    }

    private fun updateOffer(
        merchantId: String,
        product: CatalogProduct,
        update: (CatalogProduct) -> CatalogProduct,
    ): ApiResult<CatalogProduct> {
        val stored = localProducts.firstOrNull { it.id == product.id && (it.merchantId == null || it.merchantId == merchantId) }
            ?: return ApiResult.Failure(ApiFailure(ApiFailureKind.NotFound))
        if (stored.isLocalOnly) return productConflict()
        val confirmation = update(stored)
        if (confirmation == stored) return ApiResult.Success(stored)
        val revision = stored.revision ?: return productConflict()
        if (revision != product.revision) return productConflict()
        val saved = confirmation.copy(revision = revision + 1)
        localProducts = localProducts.map { if (it.id == saved.id) saved else it }
        return ApiResult.Success(saved)
    }

    override suspend fun listProducts(merchantId: String): ApiResult<List<CatalogProduct>> =
        listServerProducts(merchantId)

    override suspend fun discardDraft(merchantId: String, draftId: String): ApiResult<Unit> {
        localProducts = localProducts.filterNot {
            it.id == draftId && it.merchantId == merchantId && it.syncState == CatalogProductSyncState.LOCAL_DRAFT
        }
        return ApiResult.Success(Unit)
    }
}

@OptIn(ExperimentalUuidApi::class)
private fun CatalogProduct.asLocalDraft(merchantId: String, existingDraftId: String? = null): CatalogProduct =
    copy(
        id = existingDraftId ?: id.takeIf { isLocalOnly && it.isNotBlank() } ?: "local-product-${Uuid.random()}",
        merchantId = merchantId,
        status = if (status == CatalogProductStatus.ARCHIVED && targetId == null) status else CatalogProductStatus.DRAFT,
        updatedAt = null,
        syncState = CatalogProductSyncState.LOCAL_DRAFT,
        draftTargetId = targetId,
        draftOfferStatus = if (status == CatalogProductStatus.DRAFT) draftOfferStatus else status,
        pendingCreate = false,
    )

private val CatalogProduct.isLocalOnly: Boolean
    get() = id.isBlank() || syncState == CatalogProductSyncState.LOCAL_DRAFT || id.startsWith("local-product-")

private val CatalogProduct.targetId: String?
    get() = draftTargetId ?: id.takeUnless { isLocalOnly }

private fun permissionDenied() = ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
private fun draftConflict() = ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, 409))
private fun productConflict() = ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, 409, code = "catalog_product_stale"))
private fun galleryConflict() = ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, 409, code = "catalog_gallery_stale"))
private fun publicationStatus(active: Boolean) = if (active) CatalogProductStatus.ACTIVE else CatalogProductStatus.INACTIVE
