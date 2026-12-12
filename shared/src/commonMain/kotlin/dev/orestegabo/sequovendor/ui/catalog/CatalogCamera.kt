package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.runtime.Composable
import kotlin.time.Instant

internal const val CatalogCameraMaxJpegBytes = 8 * 1024 * 1024
internal const val CatalogCameraMaxEdge = 3000

internal sealed interface CatalogCameraResult {
    data class Captured(val jpeg: ByteArray, val capturedAt: Instant) : CatalogCameraResult
    data object Cancelled : CatalogCameraResult
    data object PermissionDenied : CatalogCameraResult
    data object Unavailable : CatalogCameraResult
    data object ReadFailed : CatalogCameraResult
    data object TooLarge : CatalogCameraResult
}

@Composable
internal expect fun rememberCatalogCamera(onResult: (CatalogCameraResult) -> Unit): () -> Unit

@Composable
internal expect fun rememberOpenCatalogCameraSettings(onUnavailable: () -> Unit): () -> Unit
