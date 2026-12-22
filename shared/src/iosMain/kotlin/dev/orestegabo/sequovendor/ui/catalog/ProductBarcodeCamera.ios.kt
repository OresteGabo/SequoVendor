package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import dev.orestegabo.sequovendor.core.catalog.isProductLibraryBarcode
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFoundation.*
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.QuartzCore.CATransaction
import platform.UIKit.*
import platform.darwin.NSObject
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun ProductBarcodeCamera(modifier: Modifier, onResult: (ProductBarcodeCaptureResult) -> Unit) {
    val result = rememberUpdatedState(onResult)
    val camera = remember { IosProductBarcodeCamera { result.value(it) } }
    UIKitView(
        factory = { camera.preview },
        modifier = modifier,
        properties = UIKitInteropProperties(isInteractive = false, isNativeAccessibilityEnabled = false),
    )
    DisposableEffect(camera) {
        camera.attach()
        onDispose { camera.dispose() }
    }
}

private val retailBarcodeTypes = setOf(AVMetadataObjectTypeEAN8Code, AVMetadataObjectTypeEAN13Code, AVMetadataObjectTypeITF14Code)
private val otherRecognizableBarcodeTypes = setOf(
    AVMetadataObjectTypeUPCECode, AVMetadataObjectTypeQRCode, AVMetadataObjectTypeDataMatrixCode,
    AVMetadataObjectTypeCode128Code, AVMetadataObjectTypeCode39Code, AVMetadataObjectTypeCode93Code,
)

@OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
private class IosProductBarcodeCamera(private val onResult: (ProductBarcodeCaptureResult) -> Unit) {
    private val session = AVCaptureSession()
    private val output = AVCaptureMetadataOutput()
    val preview = ProductBarcodePreview(session)
    private val sessionQueue = dispatch_queue_create("dev.orestegabo.sequovendor.product-barcode-camera", null)
    private val center = NSNotificationCenter.defaultCenter
    private val observers = mutableListOf<NSObjectProtocol>()

    // Permission and delivery state stay on the main queue. Session configuration and start/stop are serial.
    private var active = false
    private var finished = false
    private var disposed = false
    private var authorized = false
    private var configured = false
    private val wantsCapture = AtomicBoolean(false)
    private val metadataDelegate = object : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
        override fun captureOutput(
            output: AVCaptureOutput,
            didOutputMetadataObjects: List<*>,
            fromConnection: AVCaptureConnection,
        ) {
            if (!active || disposed || finished) return
            val recognized = didOutputMetadataObjects.filterIsInstance<AVMetadataMachineReadableCodeObject>()
            val codes = recognized.mapNotNull { it.retailBarcode() }.distinct()
            val code = codes.singleOrNull()
            val unsupported = recognized.any { it.type in otherRecognizableBarcodeTypes || !it.stringValue.isNullOrEmpty() }
            when {
                code != null -> finish(ProductBarcodeCaptureResult.Code(code))
                codes.isEmpty() && unsupported -> finish(ProductBarcodeCaptureResult.Unsupported)
            }
        }
    }

    fun attach() {
        val device = AVCaptureDevice.defaultDeviceWithDeviceType(
            AVCaptureDeviceTypeBuiltInWideAngleCamera, AVMediaTypeVideo, AVCaptureDevicePositionBack,
        )
        if (device == null) {
            finish(ProductBarcodeCaptureResult.Unavailable)
            return
        }
        active = UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive
        observe(UIApplicationDidBecomeActiveNotification) {
            active = true
            start(device)
        }
        observe(UIApplicationWillResignActiveNotification) {
            active = false
            stop()
        }
        observe(AVCaptureSessionRuntimeErrorNotification, session) { if (active) finish(ProductBarcodeCaptureResult.Unavailable) }
        observe(AVCaptureSessionWasInterruptedNotification, session) { if (active) finish(ProductBarcodeCaptureResult.Unavailable) }

        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> {
                authorized = true
                start(device)
            }
            AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                dispatch_async(dispatch_get_main_queue()) {
                    if (disposed || finished) return@dispatch_async
                    authorized = granted
                    if (granted) start(device) else finish(ProductBarcodeCaptureResult.PermissionDenied)
                }
            }
            else -> finish(ProductBarcodeCaptureResult.PermissionDenied)
        }
    }

    private fun observe(name: String?, source: Any? = null, action: () -> Unit) {
        observers += center.addObserverForName(name, source, NSOperationQueue.mainQueue) {
            if (!disposed && !finished) action()
        }
    }

    private fun start(device: AVCaptureDevice) {
        if (!active || !authorized || disposed || finished) return
        wantsCapture.store(true)
        dispatch_async(sessionQueue) {
            if (!wantsCapture.load()) return@dispatch_async
            if (!configured) configured = configure(device)
            if (!wantsCapture.load()) return@dispatch_async
            if (configured && !session.running) session.startRunning()
            val running = configured && session.running
            dispatch_async(dispatch_get_main_queue()) notify@{
                if (!active || disposed || finished) return@notify
                if (running) preview.setNeedsLayout() else finish(ProductBarcodeCaptureResult.Unavailable)
            }
        }
    }

    private fun configure(device: AVCaptureDevice): Boolean {
        val input = AVCaptureDeviceInput.deviceInputWithDevice(device, error = null) ?: return false
        session.beginConfiguration()
        try {
            if (!session.canAddInput(input) || !session.canAddOutput(output)) return false
            session.addInput(input)
            session.addOutput(output)
            if (session.canSetSessionPreset(AVCaptureSessionPresetHigh)) session.sessionPreset = AVCaptureSessionPresetHigh
        } finally {
            session.commitConfiguration()
        }
        val supported = output.availableMetadataObjectTypes
        if (supported.none { it in retailBarcodeTypes }) return false
        output.setMetadataObjectsDelegate(metadataDelegate, dispatch_get_main_queue())
        output.metadataObjectTypes = supported.filter { it in retailBarcodeTypes || it in otherRecognizableBarcodeTypes }
        return true
    }

    private fun stop() {
        wantsCapture.store(false)
        dispatch_async(sessionQueue) {
            if (session.running) session.stopRunning()
        }
    }

    private fun finish(result: ProductBarcodeCaptureResult) {
        if (disposed || finished) return
        finished = true
        stop()
        onResult(result)
    }

    fun dispose() {
        disposed = true
        wantsCapture.store(false)
        observers.forEach { center.removeObserver(it) }
        observers.clear()
        preview.detach()
        dispatch_async(sessionQueue) {
            output.setMetadataObjectsDelegate(null, null)
            if (session.running) session.stopRunning()
        }
    }
}

private fun AVMetadataMachineReadableCodeObject.retailBarcode(): String? {
    val code = stringValue ?: return null
    val expectedLength = when (type) {
        AVMetadataObjectTypeEAN8Code -> 8
        // AVFoundation reports UPC-A as EAN-13, including the leading zero.
        AVMetadataObjectTypeEAN13Code -> 13
        AVMetadataObjectTypeITF14Code -> 14
        else -> return null
    }
    return code.takeIf { it.length == expectedLength && it.isProductLibraryBarcode() }
}

@OptIn(ExperimentalForeignApi::class)
@Suppress("DEPRECATION")
private class ProductBarcodePreview(session: AVCaptureSession) : UIView(frame = CGRectZero.readValue()) {
    private val previewLayer = AVCaptureVideoPreviewLayer(session = session).also {
        it.videoGravity = AVLayerVideoGravityResizeAspect
        backgroundColor = UIColor.blackColor
        layer.addSublayer(it)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        previewLayer.frame = bounds
        val orientation = when (window?.windowScene?.interfaceOrientation) {
            UIInterfaceOrientationLandscapeLeft -> AVCaptureVideoOrientationLandscapeLeft
            UIInterfaceOrientationLandscapeRight -> AVCaptureVideoOrientationLandscapeRight
            UIInterfaceOrientationPortraitUpsideDown -> AVCaptureVideoOrientationPortraitUpsideDown
            else -> AVCaptureVideoOrientationPortrait
        }
        previewLayer.connection?.let { connection ->
            if (connection.supportsVideoOrientation) connection.videoOrientation = orientation
        }
        CATransaction.commit()
    }

    fun detach() = previewLayer.removeFromSuperlayer()
}
