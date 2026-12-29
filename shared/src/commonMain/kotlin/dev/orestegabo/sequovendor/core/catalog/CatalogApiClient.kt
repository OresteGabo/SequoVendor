package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.bindMerchant
import dev.orestegabo.sequovendor.model.CatalogCategory
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.onUpload
import io.ktor.client.plugins.timeout
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlin.time.Instant

internal const val MaxCatalogCameraPhotoBytes = 8 * 1024 * 1024

class CatalogApiClient(
    private val baseUrl: String = NetworkConfig.BaseUrl,
    private val httpClient: HttpClient = createSequoVendorHttpClient(baseUrl),
) {
    suspend fun categories(): List<CatalogCategory> =
        httpClient.get(NetworkConfig.apiUrl("catalog/categories", baseUrl)).body()

    internal suspend fun taxonomyCategories(): List<CatalogCategory> =
        httpClient.get(NetworkConfig.apiUrl("catalog/taxonomy", baseUrl)).body<CatalogTaxonomyDto>().categories

    suspend fun essentialProducts(): List<CatalogProductReference> =
        httpClient.get(NetworkConfig.apiUrl("catalog/product-references/essentials", baseUrl)).body()

    suspend fun productSuggestions(query: String): List<CatalogProductReference> =
        httpClient.get(NetworkConfig.apiUrl("catalog/product-references", baseUrl)) {
            parameter("q", query); parameter("limit", 6)
        }.body()

    internal suspend fun packagedItems(query: String, category: String?, page: Int): ProductLibraryPage =
        httpClient.get(NetworkConfig.apiUrl("catalog/packaged-items", baseUrl)) {
            parameter("q", query.trim().takeIf(String::isNotEmpty))
            parameter("category", category)
            parameter("page", page)
            parameter("limit", 20)
        }.body<ProductLibraryPage>().also { result ->
            check(result.page == page && result.items.all { it.status == "PUBLISHED" })
        }

    internal suspend fun lookupPackagedItemBarcode(code: String): ProductLibraryBarcodeLookup =
        httpClient.get(NetworkConfig.apiUrl("catalog/packaged-items/barcode", baseUrl)) {
            parameter("code", code)
        }.body<ProductLibraryBarcodeLookup>().also { result ->
            check(result.isValidFor(code))
        }

    internal suspend fun packagedItemRequests(merchantId: String): List<ProductLibraryRequest> =
        httpClient.get(NetworkConfig.apiUrl("merchant/catalog/packaged-item-requests", baseUrl)) {
            parameter("merchantId", merchantId)
        }.body<List<ProductLibraryRequest>>().also { requests ->
            check(requests.all { it.merchantId == merchantId })
        }

    internal suspend fun requestPackagedItem(merchantId: String, input: ProductLibraryRequestInput): ProductLibraryRequest =
        httpClient.post(NetworkConfig.apiUrl("merchant/catalog/packaged-item-requests", baseUrl)) {
            parameter("merchantId", merchantId)
            setBody(input)
        }.body<ProductLibraryRequest>().also { check(it.merchantId == merchantId) }

    suspend fun listMerchantProducts(merchantId: String): List<CatalogProduct> {
        val products = httpClient.get(NetworkConfig.apiUrl("merchant/catalog/products", baseUrl)) {
            parameter("merchantId", merchantId)
        }.body<List<CatalogProductDto>>()
        check(products.all { it.merchantId == merchantId }) { "Catalog response is outside the active workspace." }
        return products.map { it.toDomain() }
    }

    suspend fun createMerchantProduct(
        merchantId: String,
        product: CatalogProduct,
    ): CatalogProduct = createMerchantProduct(product.toManageCatalogProductRequest(merchantId))

    internal suspend fun createMerchantProduct(request: ManageCatalogProductRequest): CatalogProduct =
        httpClient.post(NetworkConfig.apiUrl("merchant/catalog/products", baseUrl)) {
            bindMerchant(request.merchantId)
            setBody(request)
        }.body<CatalogProductDto>()
            .toDomain()

    suspend fun updateMerchantProduct(product: CatalogProduct, merchantId: String? = product.merchantId): CatalogProduct =
        patchMerchantProduct(product.id, merchantId, product.toPatchCatalogProductRequest())

    internal suspend fun setProductAvailability(
        merchantId: String,
        productId: String,
        expectedRevision: Long,
        outOfStock: Boolean,
    ): CatalogProduct = patchMerchantProduct(
        productId,
        merchantId,
        PatchCatalogProductRequest(expectedRevision = expectedRevision, outOfStock = outOfStock),
    )

    internal suspend fun updateAvailability(
        merchantId: String,
        productId: String,
        request: CatalogAvailabilityRequest,
    ): CatalogProduct =
        httpClient.put(NetworkConfig.apiUrl("merchant/catalog/products/$productId/availability", baseUrl)) {
            parameter("merchantId", merchantId)
            setBody(request)
        }.body<CatalogProductDto>().toDomain()

    internal suspend fun patchMerchantProduct(
        productId: String,
        merchantId: String?,
        request: PatchCatalogProductRequest,
    ): CatalogProduct =
        httpClient.patch(NetworkConfig.apiUrl("merchant/catalog/products/$productId", baseUrl)) {
            parameter("merchantId", merchantId)
            setBody(request)
        }.body<CatalogProductDto>()
            .toDomain()

    internal suspend fun saveOptions(
        merchantId: String,
        productId: String,
        reviewedRevision: Long,
        groups: List<CatalogFoodOptionGroup>,
        variantMatrix: CatalogVariantMatrixRequest? = null,
    ): CatalogSavedOptions {
        val response = httpClient.put(NetworkConfig.apiUrl("merchant/catalog/products/$productId/customizations", baseUrl)) {
            parameter("merchantId", merchantId)
            setBody(groups.toOptionsRequest(reviewedRevision, variantMatrix))
        }
        val saved = response.body<List<CatalogOptionGroupDto>>().map { it.toDomain() }
        check(saved.all { group -> group.id.isNotBlank() && group.options.all { it.id.isNotBlank() } }) {
            "Saved selling options are missing their selection identifiers."
        }
        return CatalogSavedOptions(saved, response.headers["X-Catalog-Revision"]?.toLongOrNull())
    }

    suspend fun uploadCameraPhoto(
        merchantId: String,
        product: CatalogProduct,
        jpeg: ByteArray,
        deviceId: String,
        capturedAt: Instant,
        expectedRevision: Long? = product.revision,
        onProgress: ((MediaUploadProgress) -> Unit)? = null,
    ): CatalogProduct = sendCameraPhoto(merchantId, product, jpeg, deviceId, capturedAt, expectedRevision, gallery = false, onProgress = onProgress)

    internal suspend fun appendCameraPhoto(
        merchantId: String,
        product: CatalogProduct,
        jpeg: ByteArray,
        deviceId: String,
        capturedAt: Instant,
        expectedRevision: Long,
        onProgress: ((MediaUploadProgress) -> Unit)? = null,
    ): CatalogProduct = sendCameraPhoto(merchantId, product, jpeg, deviceId, capturedAt, expectedRevision, gallery = true, onProgress = onProgress)

    private suspend fun sendCameraPhoto(
        merchantId: String,
        product: CatalogProduct,
        jpeg: ByteArray,
        deviceId: String,
        capturedAt: Instant,
        expectedRevision: Long?,
        gallery: Boolean,
        onProgress: ((MediaUploadProgress) -> Unit)? = null,
    ): CatalogProduct {
        require(jpeg.size in 1..MaxCatalogCameraPhotoBytes)
        val multipart = MultiPartFormDataContent(formData {
            append("file", jpeg, Headers.build {
                append(HttpHeaders.ContentType, "image/jpeg")
                append(HttpHeaders.ContentDisposition, "filename=\"camera.jpg\"")
            })
        })
        val route = if (gallery) "gallery/photos/camera" else "photos/camera"
        return httpClient.post(NetworkConfig.apiUrl("merchant/catalog/products/${product.id}/$route", baseUrl)) {
            parameter("merchantId", merchantId)
            parameter("deviceId", deviceId)
            parameter("capturedAt", capturedAt.toString())
            parameter("expectedRevision", expectedRevision)
            timeout {
                requestTimeoutMillis = 120_000L
                socketTimeoutMillis = 120_000L
            }
            if (onProgress != null) onUpload { sent, total -> onProgress(MediaUploadProgress(sent, total)) }
            contentType(multipart.contentType)
            setBody(multipart)
        }.body<CatalogProductDto>().toDomain()
    }

    suspend fun confirmedPhoto(merchantId: String, productId: String): ByteArray =
        loadCameraPhoto(merchantId, "merchant/catalog/products/$productId/image")

    internal suspend fun confirmedGalleryPhoto(merchantId: String, productId: String, imageId: String): ByteArray =
        loadCameraPhoto(merchantId, "merchant/catalog/products/$productId/gallery/$imageId/image")

    private suspend fun loadCameraPhoto(merchantId: String, path: String, thumbnail: Boolean = false): ByteArray =
        httpClient.prepareGet(NetworkConfig.apiUrl(path, baseUrl)) {
            parameter("merchantId", merchantId)
            if (thumbnail) parameter("variant", "thumbnail")
            accept(ContentType.Image.JPEG)
        }.execute { response ->
            val bytes = response.bodyAsChannel().readRemaining(MaxCatalogCameraPhotoBytes.toLong() + 1).readByteArray()
            check(bytes.size in 1..MaxCatalogCameraPhotoBytes) { "Invalid confirmed catalog photo length." }
            bytes
        }

    internal suspend fun galleryCameraImage(merchantId: String, productId: String, imageId: String, thumbnail: Boolean): ByteArray =
        loadCameraPhoto(merchantId, "merchant/catalog/products/$productId/gallery/$imageId/image", thumbnail)

    internal suspend fun gallery(merchantId: String, productId: String): CatalogProductGallery =
        httpClient.get(NetworkConfig.apiUrl("merchant/catalog/products/$productId/gallery", baseUrl)) {
            parameter("merchantId", merchantId)
        }.body<CatalogProductGallery>().requireProduct(productId)

    internal suspend fun updateGallery(
        merchantId: String,
        productId: String,
        expectedRevision: Long,
        imageIds: List<String>,
        coverId: String?,
    ): CatalogProductGallery =
        httpClient.put(NetworkConfig.apiUrl("merchant/catalog/products/$productId/gallery", baseUrl)) {
            parameter("merchantId", merchantId)
            setBody(CatalogGalleryRequest(expectedRevision, imageIds, coverId))
        }.body<CatalogProductGallery>().requireProduct(productId)

    internal suspend fun selectGalleryReference(
        merchantId: String,
        productId: String,
        expectedRevision: Long,
        catalogImageId: String,
    ): CatalogProductGallery {
        httpClient.post(NetworkConfig.apiUrl("merchant/catalog/products/$productId/photos", baseUrl)) {
            bindMerchant(merchantId)
            setBody(GenericPhotoRequest(merchantId, catalogImageId, expectedRevision, "GenericCatalogReference"))
        }
        return gallery(merchantId, productId)
    }

    suspend fun activateMerchantProduct(
        productId: String,
        merchantId: String? = null,
        expectedRevision: Long? = null,
    ): CatalogProduct = setProductPublication(productId, "activate", merchantId, expectedRevision)

    suspend fun deactivateMerchantProduct(
        productId: String,
        merchantId: String? = null,
        expectedRevision: Long? = null,
    ): CatalogProduct = setProductPublication(productId, "deactivate", merchantId, expectedRevision)

    private suspend fun setProductPublication(
        productId: String,
        action: String,
        merchantId: String?,
        expectedRevision: Long?,
    ): CatalogProduct = httpClient.post(NetworkConfig.apiUrl("merchant/catalog/products/$productId/$action", baseUrl)) {
        parameter("merchantId", merchantId)
        parameter("expectedRevision", expectedRevision)
    }.body<CatalogProductDto>().toDomain()
}

private fun CatalogProductGallery.requireProduct(productId: String): CatalogProductGallery = apply {
    check(this.productId == productId) { "Gallery response is for a different product." }
}

@Serializable
private data class CatalogGalleryRequest(val expectedRevision: Long, val imageIds: List<String>, val coverId: String?)

@Serializable
private data class GenericPhotoRequest(
    val merchantId: String,
    val catalogImageId: String,
    val expectedRevision: Long,
    val source: String,
)
