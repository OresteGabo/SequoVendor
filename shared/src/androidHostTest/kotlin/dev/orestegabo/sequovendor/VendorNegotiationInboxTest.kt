package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.negotiation.NegotiationMerchantActionsDto
import dev.orestegabo.sequovendor.core.negotiation.NegotiationOfferDto
import dev.orestegabo.sequovendor.core.negotiation.NegotiationThreadDto
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.ui.account.NegotiationInboxFilter
import dev.orestegabo.sequovendor.ui.account.pendingBuyerPrice
import dev.orestegabo.sequovendor.ui.account.statusAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class VendorNegotiationInboxTest {
    private val now = Instant.parse("2026-12-22T07:05:00Z")
    private val buyerOffer = NegotiationOfferDto(
        id = "buyer-offer",
        actorType = "CUSTOMER",
        offerType = "OFFER",
        amountCfa = 3800,
        createdAt = "2026-12-22T07:00:00Z",
    )
    private val openThread = NegotiationThreadDto(
        id = "negotiation-1",
        merchantId = "shop-1",
        productId = "product-1",
        status = "OPEN",
        nextActor = "MERCHANT",
        catalogPriceCfa = 4200,
        bargainingEnabled = true,
        offers = listOf(buyerOffer),
    )

    @Test
    fun sellerTurnNeedsARealDecisionCapability() {
        val unavailable = openThread.copy(
            merchantActions = NegotiationMerchantActionsDto("buyer-offer", emptyList()),
        ).toDomain()
        val messagingOnly = openThread.copy(
            merchantActions = NegotiationMerchantActionsDto("buyer-offer", listOf("MESSAGE")),
        ).toDomain()
        val declineOrCounter = openThread.copy(
            merchantActions = NegotiationMerchantActionsDto("buyer-offer", listOf("REJECT", "COUNTER_OFFER", "MESSAGE")),
        ).toDomain()

        assertFalse(NegotiationInboxFilter.ActionNeeded.includes(unavailable, now))
        assertFalse(NegotiationInboxFilter.ActionNeeded.includes(messagingOnly, now))
        assertTrue(NegotiationInboxFilter.All.includes(unavailable, now))
        assertTrue(NegotiationInboxFilter.ActionNeeded.includes(declineOrCounter, now))
        assertFalse(VendorNegotiationAction.ACCEPT in declineOrCounter.allowedActions)
    }

    @Test
    fun actualCounterWaitsForBuyerWithoutADeadlineOrBuyerPrice() {
        val counter = NegotiationOfferDto(
            id = "seller-counter",
            actorType = "MERCHANT",
            offerType = "COUNTER_OFFER",
            amountCfa = 4000,
            createdAt = "2026-12-22T07:01:00Z",
        )
        val waiting = openThread.copy(
            nextActor = "CUSTOMER",
            offers = listOf(buyerOffer, counter),
            merchantActions = NegotiationMerchantActionsDto(counter.id, listOf("MESSAGE")),
        ).toDomain()

        assertEquals(VendorNegotiationStatus.MERCHANT_COUNTERED, waiting.statusAt(now))
        assertTrue(NegotiationInboxFilter.Waiting.includes(waiting, now))
        assertFalse(NegotiationInboxFilter.ActionNeeded.includes(waiting, now))
        assertNull(waiting.pendingBuyerPrice())
        assertNull(waiting.lockExpiresAt)
    }

    @Test
    fun customerTurnWithoutACounterIsNotLabelledAsCountered() {
        val waiting = openThread.copy(nextActor = "CUSTOMER", offers = emptyList()).toDomain()

        assertEquals(VendorNegotiationStatus.OPEN, waiting.statusAt(now))
        assertTrue(NegotiationInboxFilter.Waiting.includes(waiting, now))
        assertNull(waiting.sellerCounterCfa)
    }

    @Test
    fun acceptedPriceLeavesAcceptedFilterAtExactDeadline() {
        val accepted = openThread.copy(
            status = "ACCEPTED",
            nextActor = null,
            acceptedPriceCfa = 3800,
            expiresAt = now.toString(),
        ).toDomain()
        val beforeDeadline = Instant.parse("2026-12-22T07:04:59.999Z")

        assertEquals(VendorNegotiationStatus.ACCEPTED, accepted.statusAt(beforeDeadline))
        assertTrue(NegotiationInboxFilter.Accepted.includes(accepted, beforeDeadline))
        assertEquals(VendorNegotiationStatus.EXPIRED, accepted.statusAt(now))
        assertFalse(NegotiationInboxFilter.Accepted.includes(accepted, now))
        assertTrue(NegotiationInboxFilter.All.includes(accepted, now))
    }

    @Test
    fun replyAmountUsesTheReviewedBuyerOfferRatherThanTheLatestPriceSummary() {
        val thread = openThread.copy(
            lastOfferCfa = 3900,
            merchantActions = NegotiationMerchantActionsDto(buyerOffer.id, listOf("ACCEPT")),
        ).toDomain()

        assertEquals(3800, thread.pendingBuyerPrice())
    }
}
