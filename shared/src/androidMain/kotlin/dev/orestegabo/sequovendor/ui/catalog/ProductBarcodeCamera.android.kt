package dev.orestegabo.sequovendor.ui.catalog

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.GrayscaleLuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer
import dev.orestegabo.sequovendor.core.catalog.isProductLibraryBarcode
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

@Composable
internal actual fun ProductBarcodeCamera(
    modifier: Modifier,
    onResult: (ProductBarcodeCaptureResult) -> Unit,
) {
    val context = LocalContext.current
    val result = rememberUpdatedState(onResult)
    val hasBackCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA) }
    var hasPermission by remember(context) { mutableStateOf(context.hasBarcodeCameraPermission()) }
    var finished by remember { mutableStateOf(false) }

    fun finish(value: ProductBarcodeCaptureResult) {
        if (finished) return
        finished = true
        result.value(value)
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) finish(ProductBarcodeCaptureResult.PermissionDenied)
    }
    LaunchedEffect(context, hasBackCamera) {
        when {
            !hasBackCamera -> finish(ProductBarcodeCaptureResult.Unavailable)
            !hasPermission -> {
                try {
                    requestPermission.launch(Manifest.permission.CAMERA)
                } catch (_: IllegalStateException) {
                    finish(ProductBarcodeCaptureResult.Unavailable)
                }
            }
        }
    }

    if (hasBackCamera && hasPermission && !finished) {
        BarcodePreview(modifier, ::finish)
    } else {
        Box(modifier)
    }
}

private fun Context.hasBarcodeCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun BarcodePreview(modifier: Modifier, onResult: (ProductBarcodeCaptureResult) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val result = rememberUpdatedState(onResult)
    val view = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
        }
    }
    AndroidView(factory = { view }, modifier = modifier)

    LaunchedEffect(context, owner, view) {
        val closed = AtomicBoolean(false)
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val decoder = BarcodeFrameDecoder()
        var lastFrameAt = 0L
        val preview = Preview.Builder().build()
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageRotationEnabled(true)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build(),
            )
            .build()

        fun cameraUnavailable() {
            val failure = if (context.hasBarcodeCameraPermission()) {
                ProductBarcodeCaptureResult.Unavailable
            } else {
                ProductBarcodeCaptureResult.PermissionDenied
            }
            result.value(failure)
        }

        val observer = Observer<CameraState> { state ->
            if (!closed.get() && state.error != null) cameraUnavailable()
        }
        var provider: ProcessCameraProvider? = null
        var camera: Camera? = null
        try {
            val cameraProvider = ProcessCameraProvider.awaitInstance(context.applicationContext)
            provider = cameraProvider
            analysis.setAnalyzer(worker) { frame ->
                val decoded = try {
                    val now = SystemClock.elapsedRealtime()
                    if (closed.get() || now - lastFrameAt < BarcodeFrameIntervalMillis) null
                    else {
                        lastFrameAt = now
                        frame.barcodeBitmap()?.let(decoder::decode)
                    }
                } finally {
                    frame.close()
                }
                if (decoded != null) {
                    main.execute {
                        if (!closed.get() && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            result.value(decoded)
                        }
                    }
                }
            }
            preview.setSurfaceProvider(view.surfaceProvider)
            camera = cameraProvider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            camera.cameraInfo.cameraState.observe(owner, observer)
            awaitCancellation()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            cameraUnavailable()
        } finally {
            closed.set(true)
            camera?.cameraInfo?.cameraState?.removeObserver(observer)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            // Allow any already delivered frames to reach their finally block before the worker exits.
            worker.shutdown()
        }
    }
}

private const val BarcodeFrameIntervalMillis = 130

internal class BarcodeFrameDecoder {
    private val retail = readerFor(
        BarcodeFormat.EAN_8, BarcodeFormat.EAN_13, BarcodeFormat.UPC_A, BarcodeFormat.ITF,
    )
    private val other = readerFor(
        BarcodeFormat.UPC_E, BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.CODE_39,
        BarcodeFormat.CODE_93, BarcodeFormat.CODE_128, BarcodeFormat.CODABAR, BarcodeFormat.PDF_417,
        BarcodeFormat.AZTEC, BarcodeFormat.RSS_14, BarcodeFormat.RSS_EXPANDED, BarcodeFormat.MAXICODE,
    )

    fun decode(frame: BinaryBitmap): ProductBarcodeCaptureResult? {
        val candidate = retail.decodeFrame(frame)
        if (candidate == null) return other.decodeFrame(frame)?.let { ProductBarcodeCaptureResult.Unsupported }
        val value = candidate.text
        val expectedDigits = when (candidate.barcodeFormat) {
            BarcodeFormat.EAN_8 -> 8
            BarcodeFormat.UPC_A -> 12
            BarcodeFormat.EAN_13 -> 13
            BarcodeFormat.ITF -> 14
            else -> return ProductBarcodeCaptureResult.Unsupported
        }
        return if (value.length == expectedDigits && value.isProductLibraryBarcode()) ProductBarcodeCaptureResult.Code(value)
            else ProductBarcodeCaptureResult.Unsupported
    }
}

private fun readerFor(vararg formats: BarcodeFormat) = MultiFormatReader().apply {
    setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to formats.toList(), DecodeHintType.TRY_HARDER to true))
}

private fun MultiFormatReader.decodeFrame(frame: BinaryBitmap): Result? = try {
    decodeWithState(frame)
} catch (_: ReaderException) {
    null
} finally {
    reset()
}

private fun ImageProxy.barcodeBitmap(): BinaryBitmap? {
    val luma = planes.firstOrNull() ?: return null
    val buffer = luma.buffer.duplicate()
    val start = buffer.position()
    val rowStride = luma.rowStride
    val pixelStride = luma.pixelStride
    val width = width
    val height = height
    if (width <= 0 || height <= 0 || rowStride <= 0 || pixelStride <= 0) return null
    val lastPixel = start.toLong() + (height - 1L) * rowStride + (width - 1L) * pixelStride
    if (lastPixel >= buffer.limit()) return null
    val pixels = ByteArray(width * height)
    for (row in 0 until height) {
        val offset = start + row * rowStride
        if (pixelStride == 1) {
            buffer.position(offset)
            buffer.get(pixels, row * width, width)
        } else {
            for (column in 0 until width) {
                pixels[row * width + column] = buffer.get(offset + column * pixelStride)
            }
        }
    }
    return BinaryBitmap(HybridBinarizer(GrayscaleLuminanceSource(width, height, pixels)))
}
