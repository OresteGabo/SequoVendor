package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.ui.support.SellerSupportPage
import dev.orestegabo.sequovendor.ui.support.sellerShopSupportReference
import dev.orestegabo.sequovendor.ui.support.sellerSupportReference
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SellerSupportTest {
    @Test
    fun supportUrlsUsePublishedLocaleRoutes() {
        val pages = SellerSupportPage.entries
        val origin = "https://www.sequoservice.com"
        assertEquals(
            listOf("/aide", "/contact", "/confidentialite", "/conditions", "/contact").map { origin + it },
            pages.map { it.url(AppLanguage.French) },
        )
        assertEquals(
            listOf("/en/help", "/en/contact", "/en/privacy", "/en/terms", "/en/contact").map { origin + it },
            pages.map { it.url(AppLanguage.English) },
        )
    }

    @Test
    fun referencesAcceptOnlyIdentifiersAndPreserveTheirExactValue() {
        listOf("SQ-M-002", "vendor_store.1:42", "R".repeat(128)).forEach { value ->
            assertEquals(value, sellerSupportReference(value))
        }
        listOf(null, "", " ", " SQ-M-002", "SQ-M-002\n", "SQ-M-002?body=private", "R".repeat(129)).forEach {
            assertNull(sellerSupportReference(it))
        }
    }

    @Test
    fun shopReferenceComesFromTheMembershipAndNeverFallsBackToItsId() {
        val membership = Json.decodeFromString<VendorShopMembership>(
            """{"merchantId":"merchant-de9e7939-4be2-4cce-bd54-d3b5919c3aa9","name":"Tokoin","supportReference":"TOKOIN-4827"}""",
        )
        val legacyMembership = Json.decodeFromString<VendorShopMembership>(
            """{"merchantId":"merchant-de9e7939-4be2-4cce-bd54-d3b5919c3aa9","name":"Tokoin"}""",
        )
        assertEquals("TOKOIN-4827", sellerShopSupportReference(membership.supportReference))
        assertNull(sellerShopSupportReference(legacyMembership.supportReference))
        listOf(membership.merchantId, "VK5-M5H-AB7", "TOKOIN-4827\n", "TOKOIN-48270").forEach {
            assertNull(sellerShopSupportReference(it))
        }
    }
}
