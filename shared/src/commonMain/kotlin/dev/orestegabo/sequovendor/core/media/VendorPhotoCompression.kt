package dev.orestegabo.sequovendor.core.media

import kotlin.math.roundToInt

internal const val VendorPhotoTargetBytes = 500_000
internal const val VendorPhotoMaxSourceBytes = 64L * 1024 * 1024
private const val MaxSourceEdge = 12_000
private const val MaxSourcePixels = 64_000_000L
private val outputEdges = listOf(2048, 1664, 1344, 1088, 864, 704)
private val jpegQualities = listOf(90, 83, 75, 67)

internal data class VendorPhotoSize(val width: Int, val height: Int) {
    val longestEdge: Int get() = maxOf(width, height)

    fun fitsSourceLimit() = width in 1..MaxSourceEdge && height in 1..MaxSourceEdge &&
        width.toLong() * height <= MaxSourcePixels

    fun fitWithin(edge: Int): VendorPhotoSize {
        if (longestEdge <= edge) return this
        val scale = edge.toDouble() / longestEdge
        return VendorPhotoSize(
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
        )
    }
}

/** Try higher quality at the current resolution before reducing the resolution. */
internal fun <T> compressVendorPhoto(
    size: VendorPhotoSize,
    byteCount: (T) -> Int,
    encode: (VendorPhotoSize, Int) -> T?,
): T? {
    if (!size.fitsSourceLimit()) return null
    for (target in outputEdges.map(size::fitWithin).distinct()) {
        for (quality in jpegQualities) {
            val jpeg = encode(target, quality) ?: return null
            if (byteCount(jpeg) in 1..VendorPhotoTargetBytes) return jpeg
        }
    }
    return null
}
