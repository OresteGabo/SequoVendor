package dev.orestegabo.sequovendor.ui.catalog

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import dev.orestegabo.sequovendor.core.media.VendorPhotoMaxSourceBytes
import dev.orestegabo.sequovendor.core.media.compressVendorPhotoFile
import java.io.File
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val captureDirectoryName = "catalog-camera"
private const val captureFilePrefix = "capture-"
private val cameraUriFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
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
    if (file.length() > VendorPhotoMaxSourceBytes) return CatalogCameraResult.TooLarge
    return try {
        compressVendorPhotoFile(file)?.let { CatalogCameraResult.Captured(it, capturedAt) }
            ?: CatalogCameraResult.ReadFailed
    } catch (_: IOException) {
        CatalogCameraResult.ReadFailed
    } catch (_: IllegalArgumentException) {
        CatalogCameraResult.ReadFailed
    }
}
