package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.core.network.toApiFailure
import dev.orestegabo.sequovendor.model.CatalogProduct
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlin.time.Instant

internal enum class CatalogCameraUploadTarget { Cover, Gallery }

internal suspend fun <T> catalogMediaApiCall(block: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    val code = (failure as? SequoVendorApiException)?.responseBody?.let { body ->
        runCatching { defaultNetworkJson.decodeFromString<CatalogMediaErrorResponse>(body).code }.getOrNull()
    }
    ApiResult.Failure(failure.toApiFailure().copy(code = code))
}

internal fun ApiFailure.mayHaveSavedCameraPhoto(): Boolean =
    code != "camera_storage_unavailable" && mayHaveSavedCatalogWrite()

internal fun ApiFailure.mayHaveSavedCatalogWrite(): Boolean =
    kind == ApiFailureKind.NetworkUnavailable ||
        kind == ApiFailureKind.ServerUnavailable || statusCode == 408 ||
        (kind == ApiFailureKind.Unexpected && statusCode == null)

internal fun ApiFailure.requiresNewCatalogCapture(): Boolean =
    code in setOf("camera_capture_stale", "capture_time_in_future", "camera_photo_conflict", "catalog_gallery_stale") || statusCode == 413

internal fun CatalogProduct.confirmsCameraCapture(capturedAt: Instant): Boolean =
    cameraVerified && !imageUrl.isNullOrBlank() &&
        capturedAtLabel?.let { runCatching { Instant.parse(it) }.getOrNull() } == capturedAt

private val galleryImageIdPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

internal fun String?.managedGalleryPhotoId(productId: String): String? {
    val prefix = "/api/catalog/products/$productId/gallery/"
    if (this == null || !startsWith(prefix) || !endsWith("/image")) return null
    return removePrefix(prefix).removeSuffix("/image").takeIf(galleryImageIdPattern::matches)
}

internal fun CatalogProductGallery.confirmedCameraPhotoUrl(productId: String, capturedAt: Instant): String? =
    images.singleOrNull { image ->
        image.cameraVerified && image.source == "LiveCamera" && image.moderationStatus.equals("Approved", ignoreCase = true) &&
            image.publicUrl.managedGalleryPhotoId(productId) != null &&
            image.capturedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } == capturedAt
    }?.publicUrl

@Serializable
private data class CatalogMediaErrorResponse(val code: String)
