package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.fulfillment.MerchantFulfillmentApiClient
import dev.orestegabo.sequovendor.core.fulfillment.NetworkMerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderAction
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingAttempt
import dev.orestegabo.sequovendor.core.fulfillment.VendorPackingFeedback
import dev.orestegabo.sequovendor.core.fulfillment.parsePackingPackageCount
import dev.orestegabo.sequovendor.core.fulfillment.readPackingAction
import dev.orestegabo.sequovendor.core.fulfillment.submitPackingAction
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorPackingActionsTest {
    private val base = "https://packing.sequo.test"
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val detailPath = "/api/merchant/sub-orders/part-a"
    private val prepare = VendorPackingAttempt("part-a", "shop-a", "PART-A", VendorOrderAction.StartPreparation)
    private val pack = VendorPackingAttempt("part-a", "shop-a", "PART-A", VendorOrderAction.MarkPacked, 3)

    @Test
    fun missingOrInvalidPackageCountNeverTriggersANetworkRequest() = runBlocking {
        listOf(null, "", "  ", "0", "-1", "1.5", "1,5", "trois", "2147483648").forEach {
            assertNull(parsePackingPackageCount(it))
        }
        assertEquals(1, parsePackingPackageCount(" 1 "))
        assertEquals(3, parsePackingPackageCount("3"))
        assertEquals(Int.MAX_VALUE, parsePackingPackageCount("2147483647"))
        withRepository(MockEngine { error("An invalid count must never reach the network") }) { repo ->
            for (count in listOf(null, 0, -1)) {
                val invalid = pack.copy(packageCount = count)
                assertEquals(VendorPackingFeedback.InvalidPackageCount, repo.submitPackingAction(invalid).notice.feedback)
                assertEquals(VendorPackingFeedback.InvalidPackageCount, repo.readPackingAction(invalid).notice.feedback)
            }
        }
    }

    @Test
    fun foodOrderUsesConfirmedPreparationAndReadyTimesWithOnePackage() = runBlocking {
        val writes = mutableListOf<String>()
        withRepository(MockEngine { request ->
            assertEquals("Bearer packing-fixture", request.headers[HttpHeaders.Authorization])
            writes += request.url.encodedPath
            when (request.url.encodedPath) {
                "$detailPath/start-preparation" -> {
                    assertPost(request, "start-preparation")
                    respond(snapshot("PREPARING"), headers = headers)
                }
                "$detailPath/mark-packed" -> {
                    assertPost(request, "mark-packed", 1)
                    respond(snapshot("PACKED_READY", 1), headers = headers)
                }
                else -> error("A complete receipt needs no additional read")
            }
        }) { repo ->
            val preparing = repo.submitPackingAction(prepare)
            assertEquals(VendorPackingFeedback.PreparationStarted, preparing.notice.feedback)
            assertEquals("2026-12-11T12:15:00Z", preparing.order?.preparingAt)
            assertNull(preparing.order?.packedReadyAt)
            val ready = repo.submitPackingAction(pack.copy(packageCount = 1))
            assertEquals(VendorPackingFeedback.Ready, ready.notice.feedback)
            assertEquals(1, ready.order?.packageCount)
            assertEquals("2026-12-11T12:19:00Z", ready.order?.packedReadyAt)
            assertEquals("Sans oignons", ready.order?.lines?.single()?.preparationNote)
            assertEquals(listOf("$detailPath/start-preparation", "$detailPath/mark-packed"), writes)
        }
    }

    @Test
    fun lostPreparationAcknowledgmentIsRecoveredAfterPackingAdvances() = runBlocking {
        var writes = 0
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertPost(request, "start-preparation")
                writes++
                throw IOException("Synthetic preparation response lost")
            }
            assertRead(request)
            respond(snapshot("PACKED_READY", 2), headers = headers)
        }) { repo ->
            val recovery = repo.submitPackingAction(prepare)
            assertEquals(VendorPackingFeedback.PreparationStarted, recovery.notice.feedback)
            assertEquals(MerchantSubOrderStatus.PACKED_READY, recovery.order?.status)
            assertFalse(recovery.notice.canRetry)
            assertEquals(1, writes)
        }
    }

    @Test
    fun lostPackingAcknowledgmentIsRecoveredFromTheExactCountAfterHandoff() = runBlocking {
        var writes = 0
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertPost(request, "mark-packed", 3)
                writes++
                respond("{}", HttpStatusCode.GatewayTimeout, headers)
            } else {
                assertRead(request)
                respond(snapshot("HANDED_TO_COURIER", 3, parentStatus = "DELIVERED"), headers = headers)
            }
        }) { repo ->
            val recovery = repo.submitPackingAction(pack)
            assertEquals(VendorPackingFeedback.Ready, recovery.notice.feedback)
            assertEquals(MerchantSubOrderStatus.HANDED_TO_COURIER, recovery.order?.status)
            assertEquals(3, recovery.order?.packageCount)
            assertFalse(recovery.notice.canRetry)
            assertEquals(1, writes)
        }
    }

    @Test
    fun uncertainPackingNeedsAReadableExpectedStateBeforeItCanRetryTheSameCount() = runBlocking {
        var writes = 0
        var reads = 0
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertPost(request, "mark-packed", 3)
                if (++writes == 1) throw IOException("Synthetic packing response lost")
                respond(snapshot("PACKED_READY", 3), headers = headers)
            } else {
                assertRead(request)
                if (++reads == 1) throw IOException("Synthetic detail read unavailable")
                respond(snapshot("PREPARING"), headers = headers)
            }
        }) { repo ->
            val unresolved = repo.submitPackingAction(pack)
            assertEquals(VendorPackingFeedback.Unconfirmed, unresolved.notice.feedback)
            assertTrue(unresolved.notice.canCheckStatus)
            assertFalse(unresolved.notice.canRetry)
            val read = repo.readPackingAction(pack, assertNotNull(unresolved.submissionFailure))
            assertEquals(VendorPackingFeedback.Unconfirmed, read.notice.feedback)
            assertTrue(read.notice.canRetry)
            assertEquals(1, writes)
            assertEquals(VendorPackingFeedback.Ready, repo.submitPackingAction(pack).notice.feedback)
            assertEquals(2, writes)
        }
    }

    @Test
    fun anotherWorkersDifferentCountRefreshesTheOrderWithoutConfirmingOrOverwriting() = runBlocking {
        var writes = 0
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertPost(request, "mark-packed", 3)
                writes++
                respond(errorBody("invalid_merchant_fulfillment_transition"), HttpStatusCode.BadRequest, headers)
            } else {
                assertRead(request)
                respond(snapshot("PACKED_READY", 4), headers = headers)
            }
        }) { repo ->
            val changed = repo.submitPackingAction(pack)
            assertEquals(VendorPackingFeedback.Changed, changed.notice.feedback)
            assertEquals(4, changed.order?.packageCount)
            assertEquals("invalid_merchant_fulfillment_transition", changed.notice.error?.code)
            assertFalse(changed.notice.canRetry)
            assertEquals(1, writes)
        }
    }

    @Test
    fun reviewHoldRemainsVisibleEvenWhenTheOrderStillLooksReadyToPack() = runBlocking {
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertPost(request, "mark-packed", 3)
                respond(errorBody("merchant_cancellation_review_pending"), HttpStatusCode.BadRequest, headers)
            } else {
                assertRead(request)
                respond(snapshot("PREPARING"), headers = headers)
            }
        }) { repo ->
            val changed = repo.submitPackingAction(pack)
            assertEquals(VendorPackingFeedback.Changed, changed.notice.feedback)
            assertEquals("merchant_cancellation_review_pending", changed.notice.error?.code)
            assertEquals(MerchantSubOrderStatus.PREPARING, changed.order?.status)
            assertFalse(changed.notice.canRetry)
        }
    }

    @Test
    fun aLegacyPackedRecordWithoutATimestampCannotConfirmEitherAttempt() = runBlocking {
        val legacy = snapshot("PACKED_READY", 3, hasTimes = false)
        withRepository(MockEngine { request ->
            assertRead(request)
            respond(legacy, headers = headers)
        }) { repo ->
            assertEquals(VendorPackingFeedback.Changed, repo.readPackingAction(prepare).notice.feedback)
            assertEquals(VendorPackingFeedback.Changed, repo.readPackingAction(pack).notice.feedback)
        }
    }

    @Test
    fun invalidCountAndRevokedScopeAreDefiniteServerRejections() = runBlocking {
        var requestNumber = 0
        withRepository(MockEngine { request ->
            assertPost(request, "mark-packed", 3)
            if (++requestNumber == 1) respond(errorBody("invalid_merchant_package_count"), HttpStatusCode.BadRequest, headers)
            else respond("{}", HttpStatusCode.Forbidden, headers)
        }) { repo ->
            val invalid = repo.submitPackingAction(pack)
            assertEquals(VendorPackingFeedback.InvalidPackageCount, invalid.notice.feedback)
            assertEquals("invalid_merchant_package_count", invalid.notice.error?.code)
            val denied = repo.submitPackingAction(pack)
            assertEquals(VendorPackingFeedback.Failed, denied.notice.feedback)
            assertEquals(ApiFailureKind.PermissionDenied, denied.notice.error?.kind)
            assertEquals(2, requestNumber)
        }
    }

    private suspend fun withRepository(
        engine: MockEngine,
        block: suspend (NetworkMerchantFulfillmentRepository) -> Unit,
    ) {
        val client = MerchantFulfillmentApiClient(base, createSequoVendorHttpClient(base, accessTokenProvider = { "packing-fixture" }, engine = engine))
        try {
            block(NetworkMerchantFulfillmentRepository(client))
        } finally {
            client.close()
        }
    }

    private fun assertPost(request: HttpRequestData, action: String, packageCount: Int? = null) {
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("$detailPath/$action", request.url.encodedPath)
        val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
        assertEquals("shop-a", body.getValue("merchantId").jsonPrimitive.content)
        assertEquals(packageCount, body["packageCount"]?.jsonPrimitive?.int)
    }

    private fun assertRead(request: HttpRequestData) {
        assertEquals(HttpMethod.Get, request.method)
        assertEquals(detailPath, request.url.encodedPath)
        assertEquals("shop-a", request.url.parameters["merchantId"])
    }

    private fun errorBody(code: String) = """{"code":"$code","message":"Synthetic server message"}"""

    private fun snapshot(status: String, packageCount: Int = 0, hasTimes: Boolean = true, parentStatus: String = "ACCEPTED_FOR_FULFILLMENT"): String {
        val times = if (!hasTimes) "" else if (packageCount > 0) {
            """"preparingAt":"2026-12-11T12:15:00Z","packedReadyAt":"2026-12-11T12:19:00Z","""
        } else """"preparingAt":"2026-12-11T12:15:00Z","""
        return """
            {"id":"part-a","subOrderCode":"SQ-A","orderId":"parent-a","merchantId":"shop-a","status":"$status",
             "orderStatus":"$parentStatus","orderPaymentStatus":"Validated","itemSubtotalCfa":1200,"commissionRateBps":1500,
             "commissionCfa":180,"merchantNetCfa":1020,"packageCount":$packageCount,$times"updatedAt":"2026-12-11T12:19:00Z",
             "lines":[{"id":"line-a","productId":"rice","productName":"Plat de riz","quantity":1,"unitPriceCfa":1200,
                        "lineTotalCfa":1200,"preparationNote":"Sans oignons"}]}
        """.trimIndent()
    }
}
