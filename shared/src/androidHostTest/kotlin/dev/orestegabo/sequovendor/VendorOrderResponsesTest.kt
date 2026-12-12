package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.fulfillment.MerchantFulfillmentApiClient
import dev.orestegabo.sequovendor.core.fulfillment.NetworkMerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderAction
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseAttempt
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseFeedback
import dev.orestegabo.sequovendor.core.fulfillment.readOrderResponse
import dev.orestegabo.sequovendor.core.fulfillment.submitOrderResponse
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VendorOrderResponsesTest {
    private val base = "https://merchant-response.sequo.test"
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val accept = VendorOrderResponseAttempt("part-a", "shop-a", "PART-A", VendorOrderAction.Accept, null)
    private val refuse = VendorOrderResponseAttempt("part-a", "shop-a", "PART-A", VendorOrderAction.Reject, "Quantité indisponible")

    @Test
    fun lateCommitAfterTransportFailureIsConfirmedByReadbackWithoutAnotherPost() = runBlocking {
        var posted = 0
        var reads = 0
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertEquals("/api/merchant/sub-orders/part-a/accept", request.url.encodedPath)
                posted++
                throw IOException("Fixture lost the response")
            }
            assertEquals("shop-a", request.url.parameters["merchantId"])
            respond(snapshot(if (++reads == 1) "MERCHANT_PENDING" else "ACCEPTED"), HttpStatusCode.OK, headers)
        }) { repo ->
            val first = repo.submitOrderResponse(accept)
            assertEquals(VendorOrderResponseFeedback.Unconfirmed, first.notice.feedback)
            assertTrue(first.notice.canCheckStatus)
            assertTrue(first.notice.canRetry)
            val verified = repo.readOrderResponse(accept, assertNotNull(first.submissionFailure))
            assertEquals(VendorOrderResponseFeedback.Confirmed, verified.notice.feedback)
            assertEquals(MerchantSubOrderStatus.ACCEPTED, verified.order?.status)
            assertFalse(verified.notice.canRetry)
            assertEquals(1, posted)
            assertEquals(2, reads)
        }
    }

    @Test
    fun refusalKeepsExactReasonAndConfirmsServerDispositionAfterUncertainWrite() = runBlocking {
        var requests = 0
        withRepository(MockEngine { request ->
            requests++
            if (request.method == HttpMethod.Post) {
                assertEquals("/api/merchant/sub-orders/part-a/reject", request.url.encodedPath)
                val payload = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                assertEquals("Quantité indisponible", payload.getValue("reason").jsonPrimitive.content)
                respond("{}", HttpStatusCode.GatewayTimeout, headers)
            } else respond(
                snapshot("REJECTED", """ "rejectionReason":"Quantité indisponible","responseDisposition":"OPERATIONS_REVIEW_REQUIRED" """),
                HttpStatusCode.OK, headers,
            )
        }) { repo ->
            val result = repo.submitOrderResponse(refuse)
            assertEquals(VendorOrderResponseFeedback.Refused, result.notice.feedback)
            assertEquals("OPERATIONS_REVIEW_REQUIRED", result.order?.responseDisposition)
            assertFalse(result.notice.canCheckStatus)
            assertEquals(2, requests)
        }
    }

    @Test
    fun expiredAndCancelledReadbacksRemainDistinctAfterStateConflicts() = runBlocking {
        for (expired in listOf(true, false)) {
            val conflict = if (expired) "merchant_response_deadline_expired" else "merchant_response_conflict"
            val details = if (expired) """ "responseState":"EXPIRED","responseExpiredAt":"2026-12-11T12:15:00Z" """
            else """ "responseState":"CANCELLED" """
            withRepository(MockEngine { request ->
                if (request.method == HttpMethod.Post) {
                    respond("""{"code":"$conflict","message":"Internal simulated message"}""",
                        if (expired) HttpStatusCode.BadRequest else HttpStatusCode.Conflict, headers)
                } else respond(snapshot("CANCELLED", details), HttpStatusCode.OK, headers)
            }) { repo ->
                val result = repo.submitOrderResponse(accept)
                assertEquals(conflict, result.submissionFailure?.code)
                assertEquals(
                    if (expired) VendorOrderResponseFeedback.Expired else VendorOrderResponseFeedback.Changed,
                    result.notice.feedback,
                )
                assertEquals(MerchantSubOrderStatus.CANCELLED, result.order?.status)
                assertFalse(result.notice.canRetry)
            }
        }
    }

    private suspend fun withRepository(
        engine: MockEngine,
        block: suspend (NetworkMerchantFulfillmentRepository) -> Unit,
    ) {
        val client = MerchantFulfillmentApiClient(base, createSequoVendorHttpClient(base, engine = engine))
        try {
            block(NetworkMerchantFulfillmentRepository(client))
        } finally {
            client.close()
        }
    }

    private fun snapshot(status: String, extra: String = "") = """
        {"id":"part-a","subOrderCode":"part-a","publicReference":"PART-A","orderId":"parent-a","merchantId":"shop-a",
         "status":"$status","orderPaymentStatus":"Validated","itemSubtotalCfa":1200,"commissionRateBps":1500,
         "commissionCfa":180,"merchantNetCfa":1020,"packageCount":0,"updatedAt":"2026-12-11T12:14:00Z"${if (extra.isNotBlank()) ",$extra" else ""}}
    """.trimIndent()
}
