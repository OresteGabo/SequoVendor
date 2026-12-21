package dev.orestegabo.sequovendor.core.media

import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.UIKit.UIColor
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIRectFill
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIGraphicsImageRendererFormatRangeStandard

/** Downsampled Photos picker images and camera captures use the same upload budget. */
@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
fun compressVendorPhotoImage(image: UIImage): NSData? {
    val (width, height) = image.size.useContents { width * image.scale to height * image.scale }
    if (!width.isFinite() || !height.isFinite()) return null
    val sourceSize = VendorPhotoSize(width.roundToInt(), height.roundToInt())
    var currentSize: VendorPhotoSize? = null
    var upright: UIImage? = null
    return compressVendorPhoto<NSData>(sourceSize, { it.length.toInt() }) { size, quality ->
        autoreleasepool {
            if (size != currentSize) {
                val width = size.width.toDouble()
                val height = size.height.toDouble()
                val format = UIGraphicsImageRendererFormat().apply {
                    scale = 1.0
                    opaque = true
                    preferredRange = UIGraphicsImageRendererFormatRangeStandard
                }
                upright = UIGraphicsImageRenderer(size = CGSizeMake(width, height), format = format).imageWithActions {
                    val bounds = CGRectMake(0.0, 0.0, width, height)
                    UIColor.whiteColor.setFill()
                    UIRectFill(bounds)
                    // Drawing applies the photo's orientation and discards the original metadata.
                    image.drawInRect(bounds)
                }
                currentSize = size
            }
            upright?.let { UIImageJPEGRepresentation(it, quality / 100.0) }
        }
    }
}
