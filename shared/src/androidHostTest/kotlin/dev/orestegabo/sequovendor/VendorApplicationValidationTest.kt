package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.feature.auth.VendorApplicationIssue
import dev.orestegabo.sequovendor.feature.auth.firstMissingRequiredField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VendorApplicationValidationTest {
    private val complete = VendorApplicationDraft(
        displayName = "Camille Marchand",
        businessName = "Marché des Fleurs",
        city = "Lomé",
        neighborhood = "Kodjoviakopé",
        acknowledged = true,
    )

    @Test
    fun incompleteApplicationFocusesMissingFieldsInTheirVisibleOrder() {
        val draft = complete.copy(
            displayName = " ",
            businessName = "",
            city = "",
            neighborhood = "",
            acknowledged = false,
        )
        assertEquals(VendorApplicationIssue.Name, draft.firstMissingRequiredField())
        val named = draft.copy(displayName = complete.displayName)
        assertEquals(VendorApplicationIssue.Shop, named.firstMissingRequiredField())
        val withShop = named.copy(businessName = complete.businessName)
        assertEquals(VendorApplicationIssue.City, withShop.firstMissingRequiredField())
        val withCity = withShop.copy(city = complete.city)
        assertEquals(VendorApplicationIssue.Neighborhood, withCity.firstMissingRequiredField())
        assertEquals(
            VendorApplicationIssue.Confirmation,
            withCity.copy(neighborhood = complete.neighborhood).firstMissingRequiredField(),
        )
    }

    @Test
    fun validApplicationDoesNotRequireOptionalDirections() {
        assertNull(complete.firstMissingRequiredField())
        assertNull(complete.copy(landmark = " ").firstMissingRequiredField())
    }
}
