package dev.orestegabo.sequovendor.core.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Produces an upright, opaque JPEG without retaining any source metadata. Run on a worker thread. */
fun compressVendorPhotoFile(file: File): ByteArray? {
    if (file.length() !in 1..VendorPhotoMaxSourceBytes) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val sourceSize = VendorPhotoSize(bounds.outWidth, bounds.outHeight)
    if (!sourceSize.fitsSourceLimit()) return null
    val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decodeVendorPhoto(file)
        else decodeLegacyVendorPhoto(file, bounds, sourceSize)
    source ?: return null

    var currentSize: VendorPhotoSize? = null
    var raster: Bitmap? = null
    return try {
        ByteArrayOutputStream().use { output ->
            compressVendorPhoto(VendorPhotoSize(source.width, source.height), ByteArrayOutputStream::size) { size, quality ->
                if (size != currentSize) {
                    raster?.recycle()
                    raster = null
                    raster = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also { target ->
                        Canvas(target).apply {
                            drawColor(Color.WHITE)
                            drawBitmap(source, null, Rect(0, 0, size.width, size.height), Paint(Paint.FILTER_BITMAP_FLAG))
                        }
                    }
                    currentSize = size
                }
                output.reset()
                output.takeIf { raster?.compress(Bitmap.CompressFormat.JPEG, quality, output) == true }
            }?.toByteArray()
        }
    } finally {
        raster?.recycle()
        source.recycle()
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeVendorPhoto(file: File): Bitmap? = try {
    // ImageDecoder normalizes all EXIF orientations, including mirrored captures.
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val size = VendorPhotoSize(info.size.width, info.size.height).fitWithin(2048)
        decoder.setTargetSize(size.width, size.height)
    }
} catch (_: IOException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

private fun decodeLegacyVendorPhoto(file: File, options: BitmapFactory.Options, size: VendorPhotoSize): Bitmap? {
    options.inSampleSize = 1
    while (size.longestEdge / options.inSampleSize > 3072) options.inSampleSize *= 2
    options.inJustDecodeBounds = false
    val orientation = try {
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }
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
