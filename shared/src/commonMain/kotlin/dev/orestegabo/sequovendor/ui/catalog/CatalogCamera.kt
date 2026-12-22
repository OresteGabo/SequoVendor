package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.runtime.Composable
import kotlin.time.Instant

internal const val CatalogCameraMaxJpegBytes = 1024 * 1024
internal const val CatalogCameraMaxEdge = 1920
internal val catalogCameraCompressionEdges = listOf(CatalogCameraMaxEdge, 1440, 1080)
internal val catalogCameraJpegQualities = listOf(88, 76, 64)

// Reduce dimensions only after trying lower JPEG quality at the current resolution.
internal inline fun <Frame, Jpeg> compactCatalogCameraJpeg(
    sourceEdge: Int,
    render: (edge: Int) -> Frame,
    release: (Frame) -> Unit = {},
    encode: (Frame, quality: Int) -> Jpeg,
    sizeInBytes: (Jpeg) -> Long,
): Jpeg? {
    for (edge in catalogCameraCompressionEdges.map { minOf(it, sourceEdge) }.distinct()) {
        val frame = render(edge)
        try {
            for (quality in catalogCameraJpegQualities) {
                val jpeg = encode(frame, quality)
                if (sizeInBytes(jpeg) in 1..CatalogCameraMaxJpegBytes.toLong()) return jpeg
            }
        } finally {
            release(frame)
        }
    }
    return null
}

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
