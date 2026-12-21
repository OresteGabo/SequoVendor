package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.activity.MerchantActivityApiClient
import dev.orestegabo.sequovendor.core.activity.MerchantReturnIssue
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.ui.returns.ReturnStepState
import dev.orestegabo.sequovendor.ui.returns.hasDisputeHold
import dev.orestegabo.sequovendor.ui.returns.refundComplete
import dev.orestegabo.sequovendor.ui.returns.returnTimeline
import dev.orestegabo.sequovendor.ui.returns.sellerNextStep
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import sequovendor.shared.generated.resources.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorReturnProgressTest {
    private val request = MerchantReturnSnapshot(
        id = "return-fixture",
        orderId = "order-fixture",
        status = "Requested",
        requestedAt = "2026-12-18T10:00:00Z",
    )

    @Test
    fun sellerGetsTheActionAuthorizedByCurrentCustody() {
        val coordinated = request.copy(sellerAction = "COORDINATE_CUSTOMER_MANAGED_RETURN")
        val received = request.copy(status = "ReceivedBySequo", receivedBySequoAt = "2026-12-18T12:00:00Z")

        assertEquals(Res.string.returns_seller_coordination, coordinated.sellerNextStep())
        assertEquals(Res.string.returns_next_inspection, received.sellerNextStep())
        assertEquals(ReturnStepState.InProgress,
            received.returnTimeline().single { it.title == Res.string.finance_inspection }.state)
        assertEquals(ReturnStepState.Recorded, received.returnTimeline().first().state)
    }

    @Test
    fun refundInstructionAndOrderPaymentNeverMarkReturnRefundComplete() {
        val instructed = request.copy(status = "RefundPending", inspectionDecision = "ACCEPTED",
            refundInstructionState = "REQUESTED", refundPaymentStatus = "NOT_SUBMITTED",
            orderPaymentStatus = "Refunded", refundInstructedAt = "2026-12-18T12:00:00Z")
        val confirmed = instructed.copy(refundPaymentStatus = "CONFIRMED", refundCompletedAt = "2026-12-18T13:00:00Z")

        assertFalse(instructed.refundComplete)
        assertEquals(ReturnStepState.InProgress, instructed.returnTimeline().last().state)
        assertNull(instructed.returnTimeline().last().recordedAt)
        assertTrue(confirmed.refundComplete)
        assertEquals(Res.string.returns_refund_complete, confirmed.returnTimeline().last().title)
        assertEquals(confirmed.refundCompletedAt, confirmed.returnTimeline().last().recordedAt)
        assertNull(confirmed.copy(refundCompletedAt = null).returnTimeline().last().recordedAt)
    }

    @Test
    fun currentStepFollowsTheRecordedCustodyAndRefundStage() {
        val awaitingDropoff = request.copy(status = "AwaitingRelayDropoff", custodyState = "AWAITING_DROPOFF")
        val deposited = awaitingDropoff.copy(status = "DroppedAtRelay", custodyState = "WITH_RELAY",
            droppedAt = "2026-12-18T11:00:00Z")
        val paymentPending = deposited.copy(status = "RefundPending", custodyState = "RECEIVED_BY_SEQUO",
            collectedBySequoAt = "2026-12-18T12:00:00Z", receivedBySequoAt = "2026-12-18T13:00:00Z",
            refundInstructionState = "REQUESTED", refundPaymentStatus = "NOT_SUBMITTED")

        fun current(item: MerchantReturnSnapshot) = item.returnTimeline().single { it.state == ReturnStepState.InProgress }.title

        assertEquals(Res.string.finance_return_awaiting_dropoff, current(awaitingDropoff))
        assertEquals(Res.string.returns_step_collection, current(deposited))
        assertEquals(Res.string.finance_refund_requested, current(paymentPending))
    }

    @Test
    fun disputedPayoutStaysSeparateAndRejectedInspectionClosesRefund() {
        val held = request.copy(status = "DroppedAtRelay", custodyState = "WITH_RELAY", payoutEffect = "BOTH_HOLDS")
        val rejected = held.copy(status = "Rejected", custodyState = "RECEIVED_BY_SEQUO", inspectionDecision = "REJECTED")

        assertTrue(held.hasDisputeHold)
        assertEquals(Res.string.returns_next_collection, held.sellerNextStep())
        assertEquals(Res.string.returns_step_inspection_rejected, rejected.returnTimeline().dropLast(1).last().title)
        assertEquals(ReturnStepState.Closed, rejected.returnTimeline().last().state)
        assertEquals(Res.string.returns_refund_not_due, rejected.returnTimeline().last().title)
    }

    @Test
    fun issuePostUsesShopScopeAndReplaysTheExactRequest() = runBlocking {
        val origin = "https://merchant-return.test"
        val receipt = MerchantReturnIssue("issue-fixture", "2026-12-18T12:00:00Z")
        val requests = mutableListOf<String>()
        val expectedBody = Json.parseToJsonElement(
            """{"merchantId":"shop-fixture","note":"The package reference does not match.","idempotencyKey":"retry-fixture"}""",
        )
        val client = MerchantActivityApiClient(origin, createSequoVendorHttpClient(origin,
            accessTokenProvider = { "seller-session" }, engine = MockEngine { outgoing ->
                assertEquals(HttpMethod.Post, outgoing.method)
                assertEquals("/api/returns/merchant/return-fixture/issues", outgoing.url.encodedPath)
                assertEquals("Bearer seller-session", outgoing.headers[HttpHeaders.Authorization])
                val body = (outgoing.body as TextContent).text
                requests.add(body)
                assertEquals(expectedBody, Json.parseToJsonElement(body))
                respond("""{"id":"issue-fixture","createdAt":"2026-12-18T12:00:00Z"}""",
                    headers = headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ))
        try {
            repeat(2) {
                val result = client.reportReturnIssue("shop-fixture", "return-fixture", "The package reference does not match.", "retry-fixture")
                assertEquals(receipt, assertIs<ApiResult.Success<MerchantReturnIssue>>(result).value)
            }
            assertEquals(2, requests.size)
            assertEquals(requests.first(), requests.last())
        } finally {
            client.close()
        }
    }

}
