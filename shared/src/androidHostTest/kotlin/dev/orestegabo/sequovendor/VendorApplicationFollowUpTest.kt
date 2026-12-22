package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.CurrentUser
import dev.orestegabo.sequovendor.core.auth.VendorApplicationFollowUp
import dev.orestegabo.sequovendor.core.auth.VendorApplicationFollowUpStore
import dev.orestegabo.sequovendor.core.auth.VendorApplicationState
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStatus
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.core.auth.withStatus
import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorApplicationFollowUpTest {
    private val pending = VendorApplicationStatus(
        state = VendorApplicationState.PENDING,
        contactAvailable = true,
        applicationId = "fixture-application",
    )
    private val approved = pending.copy(state = VendorApplicationState.APPROVED, approvedMerchantId = "shop")
    private val ownerRole = setOf("MERCHANT_OWNER")
    private val owner = CurrentUser(
        id = "seller",
        provider = "GOOGLE",
        status = "ACTIVE",
        roles = ownerRole,
        merchantScopeIds = setOf("shop"),
        merchantMemberships = listOf(VendorShopMembership("shop", "Fixture shop", ownerRole)),
    )

    @Test
    fun revokedSessionCanKeepApplicationContextWithoutAssumingApproval() = runBlocking {
        val storage = InMemoryVendorCatalogDraftStore()
        val followUp = null.withStatus(owner.id, pending)
        VendorApplicationFollowUpStore(storage, "http://localhost:1", "LOCAL_FIXTURE").save(followUp)
        val restored = VendorApplicationFollowUpStore(storage, "http://localhost:1/", "LOCAL_FIXTURE").load()
        assertEquals(followUp, restored)
        assertFalse(requireNotNull(restored).approvalConfirmed)
        assertNull(restored.pendingSetupShop(owner))
        assertNull(VendorApplicationFollowUpStore(storage, "http://localhost:2", "LOCAL_FIXTURE").load())
        VendorApplicationFollowUpStore(storage, "http://localhost:1", "LOCAL_FIXTURE").save(null)
        assertNull(VendorApplicationFollowUpStore(storage, "http://localhost:1", "LOCAL_FIXTURE").load())
    }

    @Test
    fun confirmedApprovalStillRequiresMatchingCurrentOwnerMembership() {
        val result = requireNotNull(null.withStatus(owner.id, approved))
        assertTrue(result.approvalConfirmed)
        assertEquals("shop", result.pendingSetupShop(owner))
        assertNull(result.pendingSetupShop(owner.copy(id = "another-account")))
        assertNull(result.pendingSetupShop(owner.copy(active = false)))
        assertNull(result.pendingSetupShop(owner.copy(merchantScopeIds = setOf("other-shop"))))
        assertNull(result.pendingSetupShop(owner.copy(
            roles = setOf("MERCHANT_STAFF"),
            merchantMemberships = listOf(VendorShopMembership("shop", "Fixture shop", setOf("MERCHANT_STAFF"))),
        )))
        assertNull(result.copy(approvedMerchantId = null).pendingSetupShop(owner))
    }

    @Test
    fun openingNextStepsIsRememberedForTheSameApprovalOnly() {
        val completed = requireNotNull(null.withStatus(owner.id, approved)).copy(nextStepsOpened = true)
        val refreshed = requireNotNull(completed.withStatus(owner.id, approved))
        assertTrue(refreshed.nextStepsOpened)
        assertNull(refreshed.pendingSetupShop(owner))

        val newDecision = requireNotNull(completed.withStatus(owner.id, approved.copy(applicationId = "next-application")))
        assertFalse(newDecision.nextStepsOpened)
        assertEquals("shop", newDecision.pendingSetupShop(owner))
        assertNull(completed.withStatus(owner.id, pending.copy(state = VendorApplicationState.ALREADY_PROVISIONED)))
    }
}
