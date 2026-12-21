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
import io.ktor.client.statement.HttpResponse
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
        httpClient.get(NetworkConfig.apiUrl("catalog/taxonomy", baseUrl)).body<CatalogTaxonomyDto>().categories

    suspend fun essentialProducts(): List<CatalogProductReference> =
        httpClient.get(NetworkConfig.apiUrl("catalog/product-references/essentials", baseUrl)).body()

    suspend fun productSuggestions(query: String): List<CatalogProductReference> =
        httpClient.get(NetworkConfig.apiUrl("catalog/product-references", baseUrl)) {
            parameter("q", query); parameter("limit", 6)
        }.body()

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
    ): CatalogProduct = cameraPhotoResponse(merchantId, product, jpeg, deviceId, capturedAt, expectedRevision,
        appendToGallery = false, onProgress).body<CatalogProductDto>().toDomain()

    internal suspend fun appendCameraPhoto(
        merchantId: String,
        product: CatalogProduct,
        jpeg: ByteArray,
        deviceId: String,
        capturedAt: Instant,
        expectedRevision: Long,
        onProgress: (MediaUploadProgress) -> Unit,
    ): CatalogProductGallery = cameraPhotoResponse(merchantId, product, jpeg, deviceId, capturedAt, expectedRevision,
        appendToGallery = true, onProgress).body<CatalogProductGallery>().requireProduct(product.id)

    private suspend fun cameraPhotoResponse(
        merchantId: String,
        product: CatalogProduct,
        jpeg: ByteArray,
        deviceId: String,
        capturedAt: Instant,
        expectedRevision: Long?,
        appendToGallery: Boolean,
        onProgress: ((MediaUploadProgress) -> Unit)?,
    ): HttpResponse {
        require(jpeg.size in 1..MaxCatalogCameraPhotoBytes)
        val multipart = MultiPartFormDataContent(formData {
            append("file", jpeg, Headers.build {
                append(HttpHeaders.ContentType, "image/jpeg")
                append(HttpHeaders.ContentDisposition, "filename=\"camera.jpg\"")
            })
        })
        return httpClient.post(NetworkConfig.apiUrl("merchant/catalog/products/${product.id}/photos/camera", baseUrl)) {
            parameter("merchantId", merchantId)
            parameter("deviceId", deviceId)
            parameter("capturedAt", capturedAt.toString())
            parameter("expectedRevision", expectedRevision)
            if (appendToGallery) parameter("appendToGallery", true)
            timeout {
                requestTimeoutMillis = 120_000L
                socketTimeoutMillis = 120_000L
            }
            if (onProgress != null) onUpload { sent, total -> onProgress(MediaUploadProgress(sent, total)) }
            contentType(multipart.contentType)
            setBody(multipart)
        }
    }

    suspend fun confirmedPhoto(merchantId: String, productId: String, thumbnail: Boolean = false): ByteArray =
        httpClient.prepareGet(NetworkConfig.apiUrl("merchant/catalog/products/$productId/image", baseUrl)) {
            parameter("merchantId", merchantId)
            if (thumbnail) parameter("variant", "thumbnail")
            accept(ContentType.Image.JPEG)
        }.execute { response ->
            val bytes = response.bodyAsChannel().readRemaining(MaxCatalogCameraPhotoBytes.toLong() + 1).readByteArray()
            check(bytes.size in 1..MaxCatalogCameraPhotoBytes) { "Invalid confirmed catalog photo length." }
            bytes
        }

    internal suspend fun galleryCameraImage(merchantId: String, productId: String, imageId: String, thumbnail: Boolean): ByteArray =
        httpClient.prepareGet(NetworkConfig.apiUrl("merchant/catalog/products/$productId/gallery/$imageId/image", baseUrl)) {
            parameter("merchantId", merchantId)
            if (thumbnail) parameter("variant", "thumbnail")
            accept(ContentType.Image.JPEG)
        }.execute { response ->
            val bytes = response.bodyAsChannel().readRemaining(MaxCatalogCameraPhotoBytes.toLong() + 1).readByteArray()
            check(bytes.size in 1..MaxCatalogCameraPhotoBytes) { "Invalid confirmed catalog photo length." }
            bytes
        }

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
