package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusDenied
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVAuthorizationStatusRestricted
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIGraphicsImageRendererFormatRangeStandard
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject

@Composable
internal actual fun rememberOpenCatalogCameraSettings(onUnavailable: () -> Unit): () -> Unit {
    val unavailable = rememberUpdatedState(onUnavailable)
    return remember {
        {
            val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString)
            val application = UIApplication.sharedApplication
            if (url == null || !application.canOpenURL(url)) {
                unavailable.value()
            } else {
                application.openURL(url, options = emptyMap<Any?, Any>()) { opened ->
                    if (!opened) unavailable.value()
                }
            }
        }
    }
}

@Composable
internal actual fun rememberCatalogCamera(onResult: (CatalogCameraResult) -> Unit): () -> Unit {
    val result = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    val capture = remember(scope) { IosCatalogCamera(scope) { result.value(it) } }
    DisposableEffect(capture) {
        onDispose { capture.dispose() }
    }
    return capture::start
}

@OptIn(ExperimentalForeignApi::class)
private class IosCatalogCamera(
    private val scope: CoroutineScope,
    private val onResult: (CatalogCameraResult) -> Unit,
) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    private var busy = false
    private var disposed = false
    private var activePicker: UIImagePickerController? = null
    private var captureStartedAt: Instant? = null

    fun start() {
        if (busy || disposed) return
        busy = true
        scope.launch {
            val source = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
            val status = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)
            when {
                status == AVAuthorizationStatusDenied || status == AVAuthorizationStatusRestricted -> {
                    finish(CatalogCameraResult.PermissionDenied)
                    return@launch
                }
                !UIImagePickerController.isSourceTypeAvailable(source) -> {
                    finish(CatalogCameraResult.Unavailable)
                    return@launch
                }
                status != AVAuthorizationStatusAuthorized &&
                    (status != AVAuthorizationStatusNotDetermined || !requestCameraPermission()) -> {
                    finish(CatalogCameraResult.PermissionDenied)
                    return@launch
                }
            }

            val presenter = catalogCameraPresenter()
            if (presenter == null) {
                finish(CatalogCameraResult.Unavailable)
                return@launch
            }
            val camera = UIImagePickerController().apply {
                sourceType = source
                delegate = this@IosCatalogCamera
            }
            activePicker = camera
            captureStartedAt = Clock.System.now()
            presenter.presentViewController(camera, animated = true, completion = null)
        }
    }

    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>,
    ) {
        if (picker !== activePicker) return
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        val capturedAt = captureStartedAt
        dismiss(picker) {
            if (image == null || capturedAt == null) {
                finish(CatalogCameraResult.ReadFailed)
            } else {
                scope.launch {
                    finish(withContext(Dispatchers.Default) { encodeCatalogCapture(image, capturedAt) })
                }
            }
        }
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        if (picker === activePicker) dismiss(picker) { finish(CatalogCameraResult.Cancelled) }
    }

    fun dispose() {
        disposed = true
        activePicker?.let { dismiss(it, null) }
    }

    private fun dismiss(picker: UIImagePickerController, completion: (() -> Unit)?) {
        activePicker = null
        captureStartedAt = null
        picker.delegate = null
        picker.dismissViewControllerAnimated(true, completion = completion)
    }

    private fun finish(result: CatalogCameraResult) {
        busy = false
        if (!disposed) onResult(result)
    }
}

private suspend fun requestCameraPermission(): Boolean = suspendCancellableCoroutine { continuation ->
    AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
        if (continuation.isActive) continuation.resume(granted)
    }
}

private fun catalogCameraPresenter(): UIViewController? {
    val application = UIApplication.sharedApplication
    val window = application.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .filter { it.activationState == UISceneActivationStateForegroundActive }
        .flatMap { scene -> scene.windows.filterIsInstance<UIWindow>() }
        .firstOrNull { it.isKeyWindow() } ?: application.keyWindow
    var presenter = window?.rootViewController ?: return null
    while (true) {
        presenter = presenter.presentedViewController ?: return presenter.takeIf { it.viewIfLoaded?.window != null }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun encodeCatalogCapture(image: UIImage, capturedAt: Instant): CatalogCameraResult {
    val (width, height) = image.size.useContents { width * image.scale to height * image.scale }
    if (width <= 0 || height <= 0 || !width.isFinite() || !height.isFinite()) return CatalogCameraResult.ReadFailed
    val ratio = minOf(1.0, CatalogCameraMaxEdge / maxOf(width, height))
    val scaledWidth = (width * ratio).roundToInt().coerceAtLeast(1).toDouble()
    val scaledHeight = (height * ratio).roundToInt().coerceAtLeast(1).toDouble()
    val format = UIGraphicsImageRendererFormat().apply {
        scale = 1.0
        opaque = true
        preferredRange = UIGraphicsImageRendererFormatRangeStandard
    }
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(scaledWidth, scaledHeight), format = format)
    // Drawing the UIImage applies its orientation and discards the original capture metadata.
    val upright = renderer.imageWithActions {
        image.drawInRect(CGRectMake(0.0, 0.0, scaledWidth, scaledHeight))
    }
    for (quality in doubleArrayOf(0.90, 0.77, 0.62)) {
        val data = UIImageJPEGRepresentation(upright, quality) ?: return CatalogCameraResult.ReadFailed
        if (data.length in 1uL..CatalogCameraMaxJpegBytes.toULong()) {
            return data.bytes?.readBytes(data.length.toInt())?.let { CatalogCameraResult.Captured(it, capturedAt) }
                ?: CatalogCameraResult.ReadFailed
        }
    }
    return CatalogCameraResult.TooLarge
}
