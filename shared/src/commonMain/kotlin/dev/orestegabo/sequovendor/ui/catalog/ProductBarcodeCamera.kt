package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal sealed interface ProductBarcodeCaptureResult {
    data class Code(val value: String) : ProductBarcodeCaptureResult
    data object Unsupported : ProductBarcodeCaptureResult
    data object PermissionDenied : ProductBarcodeCaptureResult
    data object Unavailable : ProductBarcodeCaptureResult
}

@Composable
internal expect fun ProductBarcodeCamera(
    modifier: Modifier,
    onResult: (ProductBarcodeCaptureResult) -> Unit,
)
