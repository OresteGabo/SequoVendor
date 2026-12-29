package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.media.VendorPhotoSize
import dev.orestegabo.sequovendor.core.media.VendorPhotoTargetBytes
import dev.orestegabo.sequovendor.core.media.compressVendorPhoto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorPhotoCompressionTest {
    @Test
    fun keepsSmallPortraitsAtSourceSize() {
        val input = VendorPhotoSize(640, 960)
        val attempts = mutableListOf<Pair<VendorPhotoSize, Int>>()
        val jpeg = compressVendorPhoto(input, { it }) { size, quality ->
            attempts += size to quality
            122_417
        }
        assertEquals(122_417, jpeg)
        assertEquals(listOf(input to 90), attempts)
    }

    @Test
    fun triesQualityAtTheSameResolutionBeforeReducingTheEdge() {
        val attempts = mutableListOf<Pair<VendorPhotoSize, Int>>()
        val jpeg = compressVendorPhoto(VendorPhotoSize(3024, 4032), { it }) { size, quality ->
            attempts += size to quality
            if (size.height == 2048) VendorPhotoTargetBytes + 1 else VendorPhotoTargetBytes
        }
        assertEquals(VendorPhotoTargetBytes, jpeg)
        assertEquals(
            listOf(VendorPhotoSize(1536, 2048) to 90, VendorPhotoSize(1536, 2048) to 83,
                VendorPhotoSize(1536, 2048) to 75, VendorPhotoSize(1536, 2048) to 67,
                VendorPhotoSize(1248, 1664) to 90),
            attempts,
        )
    }

    @Test
    fun rejectsInvalidOrExcessiveSourceSizesBeforeEncoding() {
        for (size in listOf(VendorPhotoSize(0, 100), VendorPhotoSize(12_001, 50), VendorPhotoSize(12_000, 12_000))) {
            assertNull(compressVendorPhoto<Int>(size, { it }) { _, _ -> error("invalid size was encoded") })
        }
    }

    @Test
    fun neverReturnsAnOversizedJpeg() {
        var attempts = 0
        val jpeg = compressVendorPhoto(VendorPhotoSize(4000, 3000), { it }) { _, _ ->
            attempts++
            VendorPhotoTargetBytes + 1
        }
        assertNull(jpeg)
        assertTrue(attempts in 1..24)
    }
}
