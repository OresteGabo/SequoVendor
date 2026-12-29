package dev.orestegabo.sequovendor.core.store

import dev.orestegabo.sequovendor.core.catalog.MediaUploadProgress
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.onUpload
import io.ktor.client.plugins.timeout
import io.ktor.client.request.accept
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable

private const val ProfilePath = "merchant/storefront/profile"
const val MaxStorefrontPhotoBytes = 8 * 1024 * 1024
const val StorefrontPhotoEdge = 2048

sealed interface StorefrontPhotoSelection {
    data class Selected(val jpeg: ByteArray) : StorefrontPhotoSelection
    data object Cancelled : StorefrontPhotoSelection
    data object Failed : StorefrontPhotoSelection
}

internal enum class StorefrontImageKind(val path: String) { Logo("logo"), Cover("cover") }

@Serializable
internal data class MerchantStorefrontProfile(
    val merchantId: String,
    val name: String,
    val area: String? = null,
    val description: String? = null,
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    val logoUrl: String? = null,
    val coverUrl: String? = null,
    val revision: String,
    val canEdit: Boolean,
    val logoThumbnailUrl: String? = null,
    val coverThumbnailUrl: String? = null,
) {
    val fields: StorefrontFields get() = StorefrontFields(name, area.orEmpty(), description.orEmpty(), contactEmail.orEmpty(), contactPhone.orEmpty())
    fun imageUrl(kind: StorefrontImageKind): String? = if (kind == StorefrontImageKind.Logo) logoUrl else coverUrl
    fun thumbnailUrl(kind: StorefrontImageKind): String? = if (kind == StorefrontImageKind.Logo) logoThumbnailUrl else coverThumbnailUrl
}

internal data class StorefrontFields(
    val name: String,
    val area: String,
    val description: String,
    val contactEmail: String,
    val contactPhone: String,
) {
    // Keep the owner's changes while taking fields edited by someone else from the refreshed profile.
    fun rebase(original: StorefrontFields, current: StorefrontFields): StorefrontFields = StorefrontFields(
        name = if (name == original.name) current.name else name,
        area = if (area == original.area) current.area else area,
        description = if (description == original.description) current.description else description,
        contactEmail = if (contactEmail == original.contactEmail) current.contactEmail else contactEmail,
        contactPhone = if (contactPhone == original.contactPhone) current.contactPhone else contactPhone,
    )
}

@Serializable
private data class StorefrontUpdate(
    val name: String,
    val area: String?,
    val description: String?,
    val contactEmail: String?,
    val contactPhone: String?,
    val expectedRevision: String,
)

internal class MerchantStorefrontProfileClient(
    private val merchantId: String,
    private val httpClient: HttpClient,
    private val baseUrl: String = NetworkConfig.BaseUrl,
) {
    suspend fun get(): MerchantStorefrontProfile = httpClient.get(NetworkConfig.apiUrl(ProfilePath, baseUrl)) {
        parameter("merchantId", merchantId)
    }.profile()

    suspend fun save(fields: StorefrontFields, revision: String): MerchantStorefrontProfile =
        httpClient.put(NetworkConfig.apiUrl(ProfilePath, baseUrl)) {
            parameter("merchantId", merchantId)
            setBody(StorefrontUpdate(fields.name.trim(), fields.area.optional(), fields.description.optional(),
                fields.contactEmail.optional(), fields.contactPhone.optional(), revision))
        }.profile()

    suspend fun replaceImage(
        kind: StorefrontImageKind,
        revision: String,
        key: String,
        jpeg: ByteArray,
        onProgress: ((MediaUploadProgress) -> Unit)? = null,
    ): MerchantStorefrontProfile {
        require(jpeg.size in 1..MaxStorefrontPhotoBytes)
        val multipart = MultiPartFormDataContent(formData {
            append("file", jpeg, Headers.build {
                append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                append(HttpHeaders.ContentDisposition, "filename=\"storefront.jpg\"")
            })
            append("expectedRevision", revision)
            append("idempotencyKey", key)
        })
        return httpClient.post(imageMutationUrl(kind)) {
            parameter("merchantId", merchantId)
            timeout {
                requestTimeoutMillis = 120_000L
                socketTimeoutMillis = 120_000L
            }
            if (onProgress != null) onUpload { sent, total -> onProgress(MediaUploadProgress(sent, total)) }
            contentType(multipart.contentType)
            setBody(multipart)
        }.profile()
    }

    suspend fun removeImage(kind: StorefrontImageKind, revision: String, key: String): MerchantStorefrontProfile =
        httpClient.delete(imageMutationUrl(kind)) {
            parameter("merchantId", merchantId)
            parameter("expectedRevision", revision)
            parameter("idempotencyKey", key)
        }.profile()

    suspend fun image(kind: StorefrontImageKind, path: String): ByteArray? {
        if (!MerchantId.matches(merchantId)) return null
        val prefix = "/api/catalog/merchant-images/$merchantId/${kind.path}/"
        if (!path.startsWith(prefix) || !ImageId.matches(path.removePrefix(prefix).removeSuffix("?variant=thumbnail"))) return null
        return httpClient.prepareGet(baseUrl.trimEnd('/') + path) { accept(ContentType.Image.JPEG) }.execute { response ->
            response.bodyAsChannel().readRemaining(MaxStorefrontPhotoBytes.toLong() + 1).readByteArray()
                .takeIf { it.size in 1..MaxStorefrontPhotoBytes }
        }
    }

    private fun imageMutationUrl(kind: StorefrontImageKind) = NetworkConfig.apiUrl("$ProfilePath/images/${kind.path}", baseUrl)

    private suspend fun HttpResponse.profile(): MerchantStorefrontProfile = body<MerchantStorefrontProfile>().also {
        check(it.merchantId == merchantId && it.revision.isNotBlank())
    }

    private fun String.optional(): String? = trim().takeIf(String::isNotEmpty)

    private companion object {
        val MerchantId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")
        val ImageId = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,127}")
    }
}
