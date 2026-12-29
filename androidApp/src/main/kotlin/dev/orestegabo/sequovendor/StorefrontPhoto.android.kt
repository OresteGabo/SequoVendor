package dev.orestegabo.sequovendor

import android.content.Context
import android.net.Uri
import dev.orestegabo.sequovendor.core.media.compressVendorPhotoFile
import java.io.File

private const val MaxStorefrontSourceBytes = 64L * 1024 * 1024

internal fun readStorefrontPhoto(context: Context, uri: Uri): ByteArray? {
    val inputFile = File.createTempFile("storefront-photo-", ".image", context.cacheDir)
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            inputFile.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                var read = input.read(buffer)
                while (read != -1) {
                    total += read
                    if (total > MaxStorefrontSourceBytes) return null
                    output.write(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
        } ?: return null
        return compressVendorPhotoFile(inputFile)
    } finally {
        inputFile.delete()
    }
}
