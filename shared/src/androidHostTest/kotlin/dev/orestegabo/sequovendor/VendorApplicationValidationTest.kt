package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.feature.auth.VendorApplicationIssue
import dev.orestegabo.sequovendor.feature.auth.firstMissingRequiredField
import dev.orestegabo.sequovendor.feature.auth.firstMissingInStep
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VendorApplicationValidationTest {
    private val complete = VendorApplicationDraft(
        displayName = "Camille Marchand",
        firstName = "Camille",
        lastName = "Marchand",
        businessName = "Marché des Fleurs",
        city = "Lomé",
        neighborhood = "Kodjoviakopé",
        landmark = "Entrance opposite the market",
        shopRole = "MANAGER",
        categories = listOf("FASHION", "SHOES"),
        acknowledged = true,
    )

    @Test
    fun incompleteApplicationFocusesMissingFieldsInTheirVisibleOrder() {
        val draft = complete.copy(
            displayName = " ",
            firstName = null,
            lastName = null,
            businessName = "",
            shopRole = null,
            categories = emptyList(),
            landmark = "",
            city = "",
            neighborhood = "",
            acknowledged = false,
        )
        assertEquals(VendorApplicationIssue.FirstName, draft.firstMissingRequiredField())
        val withFirstName = draft.copy(firstName = complete.firstName)
        assertEquals(VendorApplicationIssue.LastName, withFirstName.firstMissingRequiredField())
        val named = withFirstName.copy(lastName = complete.lastName)
        assertEquals(VendorApplicationIssue.Role, named.firstMissingRequiredField())
        val withRole = named.copy(shopRole = complete.shopRole)
        assertEquals(VendorApplicationIssue.Shop, withRole.firstMissingRequiredField())
        val withShop = withRole.copy(businessName = complete.businessName)
        assertEquals(VendorApplicationIssue.Categories, withShop.firstMissingRequiredField())
        val withCategories = withShop.copy(categories = complete.categories)
        assertEquals(VendorApplicationIssue.City, withCategories.firstMissingRequiredField())
        val withCity = withCategories.copy(city = complete.city)
        assertEquals(VendorApplicationIssue.Neighborhood, withCity.firstMissingRequiredField())
        val withNeighborhood = withCity.copy(neighborhood = complete.neighborhood)
        assertEquals(VendorApplicationIssue.Directions, withNeighborhood.firstMissingRequiredField())
        assertEquals(
            VendorApplicationIssue.Confirmation,
            withNeighborhood.copy(landmark = complete.landmark).firstMissingRequiredField(),
        )
    }

    @Test
    fun reviewCanOpenBeforeConfirmationAndPinRemainsOptional() {
        val unconfirmed = complete.copy(acknowledged = false, latitude = null, longitude = null)
        assertNull(complete.firstMissingRequiredField())
        assertNull(unconfirmed.firstMissingRequiredField(includeConfirmation = false))
        assertEquals(VendorApplicationIssue.Confirmation, unconfirmed.firstMissingRequiredField())
    }

    @Test
    fun unknownOrDuplicateCategoriesAreRejected() {
        assertEquals(VendorApplicationIssue.Categories, complete.copy(categories = listOf("UNKNOWN")).firstMissingRequiredField())
        assertEquals(VendorApplicationIssue.Categories, complete.copy(categories = listOf("FOOD", "FOOD")).firstMissingRequiredField())
    }

    @Test
    fun skippedStepsDoNotBlockOtherStepsButStillBlockSubmission() {
        val partial = complete.copy(shopRole = null, city = "", acknowledged = false)
        assertNull(partial.firstMissingInStep(VendorApplicationStep.SHOP))
        assertNull(partial.firstMissingInStep(VendorApplicationStep.PICKUP))
        assertEquals(VendorApplicationIssue.Role, partial.firstMissingInStep(VendorApplicationStep.ACCOUNT))
        assertEquals(VendorApplicationIssue.City, partial.firstMissingInStep(VendorApplicationStep.AREA))
        assertEquals(VendorApplicationIssue.Role, partial.firstMissingRequiredField(includeConfirmation = false))
    }

    @Test
    fun normalizesStructuredNameWithoutSplittingAnOlderApplication() {
        val legacy = complete.copy(firstName = null, lastName = null)
        assertEquals(legacy, legacy.withNormalizedName())
        assertEquals(VendorApplicationIssue.FirstName, legacy.firstMissingInStep(VendorApplicationStep.ACCOUNT, isCorrection = true))
        assertNull(legacy.firstMissingInStep(VendorApplicationStep.SHOP, isCorrection = true))

        val corrected = legacy.copy(firstName = "  Anne Marie ", lastName = "  de Sousa  ").withNormalizedName()
        assertEquals("Anne Marie", corrected.firstName)
        assertEquals("de Sousa", corrected.lastName)
        assertEquals("Anne Marie de Sousa", corrected.displayName)
        assertEquals(VendorApplicationIssue.NameLength, corrected.copy(lastName = "A".repeat(160)).firstMissingRequiredField())
    }

    @Test
    fun correctionSeparatesResponsiblePersonAndShopRole() {
        val olderDraft = complete.copy(shopRole = null, categories = emptyList())
        assertNull(olderDraft.firstMissingInStep(VendorApplicationStep.ACCOUNT, isCorrection = true))
        assertEquals(VendorApplicationIssue.Role, olderDraft.firstMissingInStep(VendorApplicationStep.SHOP, isCorrection = true))
        assertNull(olderDraft.firstMissingInStep(VendorApplicationStep.AREA, isCorrection = true))
    }
}
