package dev.orestegabo.sequovendor.ui.catalog

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val captureDirectoryName = "catalog-camera"
private const val captureFilePrefix = "capture-"
private val cameraUriFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
private const val maxRawCaptureBytes = 64L * 1024L * 1024L
private const val abandonedCaptureAgeMillis = 60L * 60L * 1000L

internal class CatalogCameraFileProvider : FileProvider()

@Composable
internal actual fun rememberOpenCatalogCameraSettings(onUnavailable: () -> Unit): () -> Unit {
    val context = LocalContext.current.applicationContext
    val unavailable = rememberUpdatedState(onUnavailable)
    return remember(context) {
        {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isFailure) unavailable.value()
        }
    }
}

private class TakeCatalogPicture : ActivityResultContracts.TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        addFlags(cameraUriFlags)
        clipData = ClipData.newRawUri("Catalog camera", input)
    }
}

@Composable
internal actual fun rememberCatalogCamera(onResult: (CatalogCameraResult) -> Unit): () -> Unit {
    val context = LocalContext.current.applicationContext
    val result = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    val directory = remember(context) { File(context.cacheDir, captureDirectoryName) }
    val takePicture = remember { TakeCatalogPicture() }
    var pendingFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var captureStartedAt by rememberSaveable { mutableStateOf<String?>(null) }
    var requestingPermission by rememberSaveable { mutableStateOf(false) }
    var encoding by remember { mutableStateOf(false) }

    LaunchedEffect(directory) {
        val activeCapture = pendingFileName
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - abandonedCaptureAgeMillis
            directory.listFiles()?.filter {
                it.name != activeCapture && it.name.startsWith(captureFilePrefix) && it.lastModified() < cutoff
            }?.forEach { it.delete() }
        }
    }

    val camera = rememberLauncherForActivityResult(takePicture) { saved ->
        val file = pendingFileName?.let { File(directory, it) }
        val capturedAt = captureStartedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        pendingFileName = null
        captureStartedAt = null
        file?.let { context.revokeCatalogCameraUri(it) }
        when {
            !saved -> {
                file?.delete()
                result.value(CatalogCameraResult.Cancelled)
            }
            file == null || capturedAt == null -> {
                file?.delete()
                result.value(CatalogCameraResult.ReadFailed)
            }
            else -> {
                encoding = true
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        result.value(withContext(Dispatchers.IO) { encodeCatalogCapture(file, capturedAt) })
                    } finally {
                        file.delete()
                        encoding = false
                    }
                }
            }
        }
    }

    fun launchCapture() {
        var file: File? = null
        val launchFailure = try {
            if (!directory.exists() && !directory.mkdirs()) throw IOException("Cannot create camera cache")
            file = File.createTempFile(captureFilePrefix, ".jpg", directory)
            val uri = context.catalogCameraUri(file)
            pendingFileName = file.name
            captureStartedAt = Clock.System.now().toString()
            camera.launch(uri)
            null
        } catch (_: ActivityNotFoundException) {
            CatalogCameraResult.Unavailable
        } catch (_: SecurityException) {
            CatalogCameraResult.PermissionDenied
        } catch (_: IOException) {
            CatalogCameraResult.ReadFailed
        } catch (_: IllegalArgumentException) {
            CatalogCameraResult.Unavailable
        } catch (_: IllegalStateException) {
            CatalogCameraResult.Unavailable
        }
        if (launchFailure != null) {
            pendingFileName = null
            captureStartedAt = null
            file?.let {
                context.revokeCatalogCameraUri(it)
                it.delete()
            }
            result.value(launchFailure)
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requestingPermission = false
        if (granted) launchCapture() else result.value(CatalogCameraResult.PermissionDenied)
    }
    return {
        if (!encoding && !requestingPermission && pendingFileName == null) {
            when {
                !context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ->
                    result.value(CatalogCameraResult.Unavailable)
                context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED ->
                    launchCapture()
                else -> {
                    requestingPermission = true
                    permissions.launch(Manifest.permission.CAMERA)
                }
            }
        }
    }
}

private fun Context.catalogCameraUri(file: File): Uri =
    FileProvider.getUriForFile(this, "$packageName.catalog-camera", file)

private fun Context.revokeCatalogCameraUri(file: File) {
    runCatching { revokeUriPermission(catalogCameraUri(file), cameraUriFlags) }
}

private fun encodeCatalogCapture(file: File, capturedAt: Instant): CatalogCameraResult {
    if (file.length() > maxRawCaptureBytes) return CatalogCameraResult.TooLarge
    return try {
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder applies the source EXIF transform as it decodes.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val size = info.size
                val ratio = CatalogCameraMaxEdge.toDouble() / maxOf(size.width, size.height)
                if (ratio < 1) {
                    decoder.setTargetSize(
                        (size.width * ratio).roundToInt().coerceAtLeast(1),
                        (size.height * ratio).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            decodeLegacyCapture(file) ?: return CatalogCameraResult.ReadFailed
        }
        try {
            val sourceEdge = maxOf(bitmap.width, bitmap.height)
            ByteArrayOutputStream().use { output ->
                val jpeg = compactCatalogCameraJpeg(
                    sourceEdge = sourceEdge,
                    render = { edge ->
                        if (edge == sourceEdge) bitmap else {
                            val ratio = edge.toDouble() / sourceEdge
                            Bitmap.createScaledBitmap(
                                bitmap,
                                (bitmap.width * ratio).roundToInt().coerceAtLeast(1),
                                (bitmap.height * ratio).roundToInt().coerceAtLeast(1),
                                true,
                            )
                        }
                    },
                    release = { frame -> if (frame !== bitmap) frame.recycle() },
                    encode = { frame, quality ->
                        output.reset()
                        if (!frame.compress(Bitmap.CompressFormat.JPEG, quality, output)) return CatalogCameraResult.ReadFailed
                        output
                    },
                    sizeInBytes = { it.size().toLong() },
                ) ?: return CatalogCameraResult.TooLarge
                CatalogCameraResult.Captured(jpeg.toByteArray(), capturedAt)
            }
        } finally {
            bitmap.recycle()
        }
    } catch (_: IOException) {
        CatalogCameraResult.ReadFailed
    } catch (_: IllegalArgumentException) {
        CatalogCameraResult.ReadFailed
    }
}

private fun decodeLegacyCapture(file: File): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    if (options.outWidth < 1 || options.outHeight < 1) return null
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > CatalogCameraMaxEdge) {
        options.inSampleSize *= 2
    }
    options.inJustDecodeBounds = false
    val orientation = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
    val transform = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }
    if (transform.isIdentity) return bitmap
    return try {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
    } finally {
        bitmap.recycle()
    }
}
