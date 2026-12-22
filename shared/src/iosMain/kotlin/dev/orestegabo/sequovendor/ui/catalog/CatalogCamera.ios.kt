package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import dev.orestegabo.sequovendor.feature.settings.appText
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CancellationException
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
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSURL
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIAction
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIEvent
import platform.UIKit.UIFont
import platform.UIKit.UIFontTextStyleBody
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIGraphicsImageRendererFormatRangeStandard
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImageView
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIStackView
import platform.UIKit.UIStackViewDistributionFillEqually
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewContentMode.UIViewContentModeScaleAspectFit
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.endEditing
import platform.darwin.NSObject
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.catalog_capture_photo
import sequovendor.shared.generated.resources.catalog_camera_use_photo
import sequovendor.shared.generated.resources.catalog_editor_cancel
import sequovendor.shared.generated.resources.catalog_photo_retake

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
    val labels = CameraLabels(
        capture = appText(Res.string.catalog_capture_photo),
        cancel = appText(Res.string.catalog_editor_cancel),
        retake = appText(Res.string.catalog_photo_retake),
        usePhoto = appText(Res.string.catalog_camera_use_photo),
    )
    val capture = remember(scope, labels) { IosCatalogCamera(scope, labels) { result.value(it) } }
    DisposableEffect(capture) {
        onDispose { capture.dispose() }
    }
    return capture::start
}

private data class CameraLabels(val capture: String, val cancel: String, val retake: String, val usePhoto: String)

@OptIn(ExperimentalForeignApi::class)
private class IosCatalogCamera(
    private val scope: CoroutineScope,
    private val labels: CameraLabels,
    private val onResult: (CatalogCameraResult) -> Unit,
) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    private var busy = false
    private var disposed = false
    private var activePicker: UIImagePickerController? = null
    private var controls: CatalogCameraControls? = null
    private var captureStartedAt: Instant? = null
    private var reviewImage: UIImage? = null

    fun start() {
        if (busy || disposed) return
        busy = true
        scope.launch(Dispatchers.Main.immediate) {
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

            if (disposed) return@launch
            val presenter = catalogCameraPresenter()
            if (presenter == null) {
                finish(CatalogCameraResult.Unavailable)
                return@launch
            }
            presenter.view.endEditing(true)
            val camera = UIImagePickerController().apply {
                sourceType = source
                modalPresentationStyle = UIModalPresentationFullScreen
                delegate = this@IosCatalogCamera
                showsCameraControls = false
            }
            controls = CatalogCameraControls(
                frame = camera.view.bounds,
                labels = labels,
                onCapture = ::takePhoto,
                onCancel = { dismiss { finish(CatalogCameraResult.Cancelled) } },
                onRetake = ::retake,
                onUsePhoto = ::usePhoto,
            ).also { camera.cameraOverlayView = it }
            activePicker = camera
            presenter.presentViewController(camera, animated = true, completion = null)
        }
    }

    private fun takePhoto() {
        val picker = activePicker ?: return
        if (captureStartedAt != null) return
        // Programmatic capture waits for its delegate before another shutter press can be accepted.
        captureStartedAt = Clock.System.now()
        controls?.setCapturing()
        picker.takePicture()
    }

    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>,
    ) {
        if (picker != activePicker || captureStartedAt == null || reviewImage != null) return
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        if (image == null) {
            dismiss { finish(CatalogCameraResult.ReadFailed) }
            return
        }
        reviewImage = image
        controls?.showReview(image)
    }

    private fun retake() {
        if (reviewImage == null) return
        reviewImage = null
        captureStartedAt = null
        controls?.showCapture()
    }

    private fun usePhoto() {
        val image = reviewImage ?: return
        val capturedAt = captureStartedAt ?: return
        dismiss {
            scope.launch(Dispatchers.Main.immediate) {
                val result = try {
                    withContext(Dispatchers.Default) { encodeCatalogCapture(image, capturedAt) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    CatalogCameraResult.ReadFailed
                }
                finish(result)
            }
        }
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        if (picker == activePicker) dismiss { finish(CatalogCameraResult.Cancelled) }
    }

    fun dispose() {
        disposed = true
        dismiss()
    }

    private fun dismiss(completion: (() -> Unit)? = null) {
        val picker = activePicker ?: return
        activePicker = null
        captureStartedAt = null
        reviewImage = null
        controls = null
        picker.dismissViewControllerAnimated(true) {
            picker.delegate = null
            picker.cameraOverlayView = null
            if (!disposed) completion?.invoke()
        }
    }

    private fun finish(result: CatalogCameraResult) {
        busy = false
        if (!disposed) onResult(result)
    }
}

@OptIn(ExperimentalForeignApi::class)
private class CatalogCameraControls(
    frame: CValue<CGRect>,
    labels: CameraLabels,
    onCapture: () -> Unit,
    onCancel: () -> Unit,
    onRetake: () -> Unit,
    onUsePhoto: () -> Unit,
) : UIView(frame) {
    private val preview = UIImageView().apply {
        translatesAutoresizingMaskIntoConstraints = false
        contentMode = UIViewContentModeScaleAspectFit
        backgroundColor = UIColor.blackColor
        hidden = true
    }
    private val shutter = cameraButton(labels.capture, onCapture)
    private val captureBar = cameraBar(cameraButton(labels.cancel, onCancel), shutter)
    private val reviewBar = cameraBar(cameraButton(labels.retake, onRetake), cameraButton(labels.usePhoto, onUsePhoto))

    init {
        autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        addSubview(preview)
        addSubview(captureBar)
        addSubview(reviewBar)
        NSLayoutConstraint.activateConstraints(
            listOf(
                preview.leadingAnchor.constraintEqualToAnchor(leadingAnchor),
                preview.trailingAnchor.constraintEqualToAnchor(trailingAnchor),
                preview.topAnchor.constraintEqualToAnchor(topAnchor),
                preview.bottomAnchor.constraintEqualToAnchor(bottomAnchor),
            ) + listOf(captureBar, reviewBar).flatMap { bar ->
                listOf(
                    bar.leadingAnchor.constraintEqualToAnchor(safeAreaLayoutGuide.leadingAnchor, constant = 12.0),
                    bar.trailingAnchor.constraintEqualToAnchor(safeAreaLayoutGuide.trailingAnchor, constant = -12.0),
                    bar.bottomAnchor.constraintEqualToAnchor(safeAreaLayoutGuide.bottomAnchor, constant = -8.0),
                    bar.heightAnchor.constraintGreaterThanOrEqualToConstant(56.0),
                )
            },
        )
        showCapture()
    }

    override fun hitTest(point: CValue<CGPoint>, withEvent: UIEvent?): UIView? {
        val hit = super.hitTest(point, withEvent)
        return if (hit == this && preview.hidden) null else hit
    }

    fun setCapturing() {
        shutter.enabled = false
    }

    fun showReview(image: UIImage) {
        preview.image = image
        preview.hidden = false
        captureBar.hidden = true
        reviewBar.hidden = false
    }

    fun showCapture() {
        preview.image = null
        preview.hidden = true
        captureBar.hidden = false
        reviewBar.hidden = true
        shutter.enabled = true
    }
}

private fun cameraBar(left: UIButton, right: UIButton): UIStackView =
    UIStackView(arrangedSubviews = listOf(left, right)).apply {
        translatesAutoresizingMaskIntoConstraints = false
        distribution = UIStackViewDistributionFillEqually
        spacing = 12.0
        backgroundColor = UIColor.blackColor.colorWithAlphaComponent(0.82)
        layer.cornerRadius = 16.0
    }

private fun cameraButton(label: String, action: () -> Unit): UIButton =
    UIButton.buttonWithType(UIButtonTypeSystem).apply {
        setTitle(label, UIControlStateNormal)
        setTitleColor(UIColor.whiteColor, UIControlStateNormal)
        titleLabel?.font = UIFont.preferredFontForTextStyle(UIFontTextStyleBody)
        titleLabel?.adjustsFontForContentSizeCategory = true
        titleLabel?.numberOfLines = 0
        addAction(UIAction.actionWithHandler { action() }, forControlEvents = UIControlEventTouchUpInside)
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
    val sourceEdge = maxOf(width, height)
    val jpeg = compactCatalogCameraJpeg(
        sourceEdge = sourceEdge.roundToInt().coerceAtLeast(1),
        render = { edge ->
            val ratio = minOf(1.0, edge / sourceEdge)
            val scaledWidth = (width * ratio).roundToInt().coerceAtLeast(1).toDouble()
            val scaledHeight = (height * ratio).roundToInt().coerceAtLeast(1).toDouble()
            val format = UIGraphicsImageRendererFormat().apply {
                scale = 1.0
                opaque = true
                preferredRange = UIGraphicsImageRendererFormatRangeStandard
            }
            val renderer = UIGraphicsImageRenderer(size = CGSizeMake(scaledWidth, scaledHeight), format = format)
            // Redrawing applies orientation and removes original capture metadata before encoding.
            renderer.imageWithActions {
                image.drawInRect(CGRectMake(0.0, 0.0, scaledWidth, scaledHeight))
            }
        },
        encode = { frame, quality ->
            UIImageJPEGRepresentation(frame, quality / 100.0) ?: return CatalogCameraResult.ReadFailed
        },
        sizeInBytes = { it.length.toLong() },
    ) ?: return CatalogCameraResult.TooLarge
    val bytes = jpeg.bytes?.readBytes(jpeg.length.toInt()) ?: return CatalogCameraResult.ReadFailed
    return CatalogCameraResult.Captured(bytes, capturedAt)
}
