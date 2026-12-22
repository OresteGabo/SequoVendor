package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.feature.auth.VendorPickupAddress
import dev.orestegabo.sequovendor.feature.auth.VendorPickupPin
import dev.orestegabo.sequovendor.feature.auth.withPickupEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VendorPickupAddressTest {
    private val pin = VendorPickupPin(latitude = 6.175, longitude = 1.219)
    private val estimate = VendorPickupAddress(" Lomé ", "Agbalépédogan", "Rue de test")

    @Test
    fun draftStoresAddressAndOriginalCoordinatesTogether() {
        val blank = VendorApplicationDraft()
        val resolved = blank.withPickupEstimate(pin, estimate, blank, fillArea = true)

        assertEquals("Lomé", resolved.city)
        assertEquals("Agbalépédogan", resolved.neighborhood)
        assertEquals("Rue de test", resolved.landmark)
        assertEquals(pin.latitude, resolved.latitude)
        assertEquals(pin.longitude, resolved.longitude)
        val encoded = defaultNetworkJson.encodeToString(VendorApplicationDraft.serializer(), resolved)
        assertEquals(resolved, defaultNetworkJson.decodeFromString(VendorApplicationDraft.serializer(), encoded))
    }

    @Test
    fun partialOrUnavailableLookupKeepsThePinWithoutInventingAddressParts() {
        val draft = VendorApplicationDraft(neighborhood = "Seller’s district")
        val partial = draft.withPickupEstimate(pin, VendorPickupAddress(city = "Lomé"), draft, fillArea = true)
        val unavailable = draft.withPickupEstimate(pin, null, draft, fillArea = true)

        assertEquals("Lomé", partial.city)
        assertEquals("Seller’s district", partial.neighborhood)
        assertNull(partial.landmark)
        assertEquals(draft.copy(latitude = pin.latitude, longitude = pin.longitude), unavailable)
    }

    @Test
    fun lookupPreservesManualInputAndRespectsPickupOnlyEdits() {
        val before = VendorApplicationDraft(city = "Previous city", neighborhood = "Previous district")
        val current = before.copy(city = "City typed while waiting", landmark = "Entrance behind the shop")
        val area = current.withPickupEstimate(pin, estimate, before, fillArea = true)
        val pickup = current.withPickupEstimate(pin, estimate, before, fillArea = false)

        assertEquals(current.city, area.city)
        assertEquals("Agbalépédogan", area.neighborhood)
        assertEquals(current.landmark, area.landmark)
        assertEquals(current.copy(latitude = pin.latitude, longitude = pin.longitude), pickup)
    }

    @Test
    fun invalidOrSupersededCoordinatesDoNotChangeTheDraft() {
        val blank = VendorApplicationDraft()
        val invalid = VendorPickupPin(latitude = Double.NaN, longitude = pin.longitude)
        assertEquals(blank, blank.withPickupEstimate(invalid, estimate, blank, fillArea = true))

        val current = blank.copy(latitude = 2.0, longitude = 1.0)
        assertEquals(current, current.withPickupEstimate(pin, estimate, blank, fillArea = true))
    }
}
