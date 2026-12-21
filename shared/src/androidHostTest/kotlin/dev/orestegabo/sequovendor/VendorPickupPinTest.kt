package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.feature.auth.VendorPickupPin
import dev.orestegabo.sequovendor.feature.auth.parseVendorPickupPin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VendorPickupPinTest {
    @Test
    fun acceptsExplicitCoordinatesFromSupportedMapLinks() {
        val pin = VendorPickupPin(6.178, 1.237)
        assertEquals(pin, parseVendorPickupPin("https://maps.apple.com/?ll=6.178,1.237"))
        assertEquals(pin, parseVendorPickupPin("https://www.google.com/maps/search/?api=1&query=6.178%2C1.237"))
        assertEquals(pin, parseVendorPickupPin(pin.previewUrl()))
    }

    @Test
    fun rejectsMapViewportsNonPinsAndInvalidCoordinates() {
        val unsupported = listOf(
            "https://maps.app.goo.gl/example",
            "https://www.google.com/maps/@6.178,1.237,15z",
            "https://maps.apple.com/?q=Tokoin",
            "https://www.google.com/search?q=6.178,1.237",
            "https://www.openstreetmap.org/?mlat=6.178",
            "https://maps.apple.com/?ll=91,1.237",
            "https://maps.apple.com/?ll=6.178,Infinity",
            "http://maps.apple.com/?ll=6.178,1.237",
            "https://maps.apple.com.example.test/?ll=6.178,1.237",
        )
        unsupported.forEach { link -> assertNull(parseVendorPickupPin(link), link) }
    }
}
