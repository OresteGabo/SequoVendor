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
    code in setOf("camera_capture_stale", "capture_time_in_future", "camera_photo_conflict") || statusCode == 413

internal fun CatalogProduct.confirmsCameraCapture(capturedAt: Instant): Boolean =
    cameraVerified && !imageUrl.isNullOrBlank() &&
        capturedAtLabel?.let { runCatching { Instant.parse(it) }.getOrNull() } == capturedAt

@Serializable
private data class CatalogMediaErrorResponse(val code: String)
