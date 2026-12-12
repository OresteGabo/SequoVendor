package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAction
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAttempt
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationEligibility
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationOperation
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationOutcome
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationReasonMaxLength
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationUpdate
import dev.orestegabo.sequovendor.core.fulfillment.MerchantFulfillmentApiClient
import dev.orestegabo.sequovendor.core.fulfillment.NetworkMerchantFulfillmentRepository
import dev.orestegabo.sequovendor.core.fulfillment.PendingVendorOrderMutation
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderMutationJournal
import dev.orestegabo.sequovendor.core.fulfillment.isValidMerchantCancellationReason
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorCancellationClientTest {
    private val base = "https://cancellation.sequo.test"
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val cancellationPath = "/api/merchant/sub-orders/part-a/cancellation"
    private val historyPath = "$cancellationPath/history"
    private val attempt = MerchantCancellationAttempt("part-a", "shop-a", "staff-a", MerchantCancellationAction.CANCEL, "  Four éteint  ")
    private val receipt = MerchantCancellationOperation(
        id = "operation-a", orderId = "parent-a", subOrderId = "part-a", merchantId = "shop-a",
        action = MerchantCancellationAction.CANCEL, outcome = MerchantCancellationOutcome.CANCELLED,
        actorUserId = "staff-a", reason = "Four éteint", idempotencyKey = attempt.idempotencyKey,
        createdAt = "2026-12-11T12:15:00Z", paymentStatus = "Validated", refundExecuted = false,
    )

    @Test
    fun authenticatedDirectCancellationPreservesTheSyntheticVerifiedPaymentAndReceipt() = runBlocking {
        withRepository(MockEngine { request ->
            assertEquals("Bearer cancellation-fixture", request.headers[HttpHeaders.Authorization])
            assertEquals(cancellationPath, request.url.encodedPath)
            if (request.method == HttpMethod.Get) {
                assertEquals("shop-a", request.url.parameters["merchantId"])
                respond("""{"action":"CANCEL"}""", headers = jsonHeaders)
            } else {
                assertCancellationPost(request, attempt)
                respond(Json.encodeToString(receipt), headers = jsonHeaders)
            }
        }) { repo ->
            val eligibility = assertIs<ApiResult.Success<MerchantCancellationEligibility>>(repo.getCancellationEligibility("part-a", "shop-a"))
            assertEquals(MerchantCancellationAction.CANCEL, eligibility.value.action)
            val recorded = assertIs<MerchantCancellationUpdate.Recorded>(repo.submitCancellation(attempt)).operation
            assertEquals(receipt, recorded)
            assertEquals("Validated", recorded.paymentStatus)
            assertFalse(recorded.refundExecuted)
        }
    }

    @Test
    fun lostReplyIsReconciledByKeyWithoutSendingAnotherWrite() = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        withRepository(MockEngine { request ->
            requests += request.method
            if (request.method == HttpMethod.Post) {
                assertCancellationPost(request, attempt)
                throw IOException("Synthetic reply lost after commit")
            }
            assertRead(request, historyPath, attempt.idempotencyKey)
            respond(Json.encodeToString(listOf(receipt)), headers = jsonHeaders)
        }) { repo ->
            assertEquals(receipt, assertIs<MerchantCancellationUpdate.Recorded>(repo.submitCancellation(attempt)).operation)
            assertEquals(listOf(HttpMethod.Post, HttpMethod.Get), requests)
        }
    }

    @Test
    fun relaunchReadsTheOriginalCancellationReceiptWithoutSubmittingAgain() = runBlocking {
        val disk = InMemoryVendorCatalogDraftStore()
        val scope = VendorCatalogDraftScope(base, attempt.actorUserId, attempt.merchantId, purpose = "order-mutations")
        val original = PendingVendorOrderMutation.Cancellation(attempt)
        val beforeRelaunch = VendorOrderMutationJournal(disk, scope)
        assertEquals(ApiResult.Success(Unit), beforeRelaunch.record(original))
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertCancellationPost(request, attempt)
                throw IOException("Synthetic reply lost after commit")
            }
            assertRead(request, historyPath, attempt.idempotencyKey)
            respond("{}", HttpStatusCode.ServiceUnavailable, jsonHeaders)
        }) { repo ->
            assertFalse(assertIs<MerchantCancellationUpdate.Unconfirmed>(repo.submitCancellation(attempt)).canRetry)
        }

        val afterRelaunch = VendorOrderMutationJournal(disk, scope)
        val pending = assertIs<ApiResult.Success<List<PendingVendorOrderMutation>>>(afterRelaunch.load()).value.single()
        val recovered = assertIs<PendingVendorOrderMutation.Cancellation>(pending)
        withRepository(MockEngine { request ->
            assertRead(request, historyPath, recovered.attempt.idempotencyKey)
            respond(Json.encodeToString(listOf(receipt)), headers = jsonHeaders)
        }) { repo ->
            assertEquals(receipt, assertIs<MerchantCancellationUpdate.Recorded>(repo.checkCancellation(recovered.attempt)).operation)
            assertEquals(ApiResult.Success(Unit), afterRelaunch.clear(recovered))
        }
        assertNull(disk.read(scope))
    }

    @Test
    fun unresolvedTimeoutAllowsReadOnlyCheckThenExactRetry() = runBlocking {
        var posts = 0
        var filteredReads = 0
        withRepository(MockEngine { request ->
            when {
                request.method == HttpMethod.Post -> {
                    assertCancellationPost(request, attempt)
                    if (++posts == 1) respond("{}", HttpStatusCode.GatewayTimeout, jsonHeaders)
                    else respond(Json.encodeToString(receipt), headers = jsonHeaders)
                }
                request.url.encodedPath == historyPath -> {
                    assertRead(request, historyPath, attempt.idempotencyKey)
                    filteredReads++
                    respond("[]", headers = jsonHeaders)
                }
                else -> {
                    assertRead(request, cancellationPath)
                    respond("""{"action":"CANCEL"}""", headers = jsonHeaders)
                }
            }
        }) { repo ->
            assertIs<MerchantCancellationUpdate.Unconfirmed>(repo.submitCancellation(attempt))
            assertTrue(assertIs<MerchantCancellationUpdate.Unconfirmed>(repo.checkCancellation(attempt)).canRetry)
            assertEquals(1, posts)
            assertEquals(2, filteredReads)
            assertEquals(receipt, assertIs<MerchantCancellationUpdate.Recorded>(repo.submitCancellation(attempt)).operation)
            assertEquals(2, posts)
        }
    }

    @Test
    fun conflictWithoutReadbackLeavesTheOriginalCancellationUnconfirmed() = runBlocking {
        var posts = 0
        var historyReads = 0
        withRepository(MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertCancellationPost(request, attempt)
                posts++
                respond("{}", HttpStatusCode.Conflict, jsonHeaders)
            } else {
                assertRead(request, historyPath, attempt.idempotencyKey)
                if (++historyReads == 1) respond("{}", HttpStatusCode.ServiceUnavailable, jsonHeaders)
                else respond(Json.encodeToString(listOf(receipt)), headers = jsonHeaders)
            }
        }) { repo ->
            val unconfirmed = assertIs<MerchantCancellationUpdate.Unconfirmed>(repo.submitCancellation(attempt))
            assertFalse(unconfirmed.canRetry)
            assertEquals(ApiFailureKind.ServerUnavailable, unconfirmed.error?.kind)
            assertEquals(receipt, assertIs<MerchantCancellationUpdate.Recorded>(repo.checkCancellation(attempt)).operation)
            assertEquals(1, posts)
        }
    }

    @Test
    fun rateLimitedCancellationKeepsTheOriginalRequestUntilAReadConfirmsItCanBeResent() = runBlocking {
        var posts = 0
        withRepository(MockEngine { request ->
            when {
                request.method == HttpMethod.Post -> {
                    assertCancellationPost(request, attempt)
                    posts++
                    respond("{}", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "8"))
                }
                request.url.encodedPath == historyPath -> {
                    assertRead(request, historyPath, attempt.idempotencyKey)
                    respond("[]", headers = jsonHeaders)
                }
                else -> {
                    assertRead(request, cancellationPath)
                    respond("""{"action":"CANCEL"}""", headers = jsonHeaders)
                }
            }
        }) { repo ->
            val limited = assertIs<MerchantCancellationUpdate.Unconfirmed>(repo.submitCancellation(attempt))
            assertEquals(ApiFailureKind.RateLimited, limited.error?.kind)
            assertEquals(8_000L, limited.error?.retryAfterMillis)
            assertFalse(limited.canRetry)
            assertTrue(assertIs<MerchantCancellationUpdate.Unconfirmed>(repo.checkCancellation(attempt)).canRetry)
            assertEquals(1, posts)
        }
    }

    @Test
    fun lateCommitBetweenHistoryAndEligibilityStillReconcilesTheSameOperation() = runBlocking {
        withRepository(MockEngine { request ->
            when (request.url.encodedPath) {
                historyPath -> {
                    val key = request.url.parameters["idempotencyKey"]
                    assertRead(request, historyPath, key)
                    if (key == attempt.idempotencyKey) respond("[]", headers = jsonHeaders)
                    else respond(Json.encodeToString(listOf(receipt)), headers = jsonHeaders)
                }
                else -> {
                    assertRead(request, cancellationPath)
                    respond("""{"action":"NONE","reasonCode":"CANCELLATION_ALREADY_RECORDED"}""", headers = jsonHeaders)
                }
            }
        }) { repo ->
            assertEquals(receipt, assertIs<MerchantCancellationUpdate.Recorded>(repo.checkCancellation(attempt)).operation)
        }
    }

    @Test
    fun staleCancellationRequiresNewConfirmationToRequestReview() = runBlocking {
        val review = MerchantCancellationAttempt("part-a", "shop-a", "staff-a", MerchantCancellationAction.REQUEST_REVIEW, "Four éteint")
        val reviewReceipt = receipt.copy(
            action = MerchantCancellationAction.REQUEST_REVIEW, outcome = MerchantCancellationOutcome.REVIEW_REQUESTED,
            idempotencyKey = review.idempotencyKey,
        )
        assertNotEquals(attempt.idempotencyKey, review.idempotencyKey)
        var posts = 0
        withRepository(MockEngine { request ->
            when {
                request.method == HttpMethod.Post -> {
                    if (++posts == 1) {
                        assertCancellationPost(request, attempt)
                        respond("""{"code":"merchant_cancellation_review_required"}""", HttpStatusCode.Conflict, jsonHeaders)
                    } else {
                        assertCancellationPost(request, review)
                        respond(Json.encodeToString(reviewReceipt), headers = jsonHeaders)
                    }
                }
                request.url.encodedPath == historyPath -> respond("[]", headers = jsonHeaders)
                else -> respond("""{"action":"REQUEST_REVIEW","reasonCode":"DISPATCH_EXISTS"}""", headers = jsonHeaders)
            }
        }) { repo ->
            val changed = assertIs<MerchantCancellationUpdate.Changed>(repo.submitCancellation(attempt))
            assertEquals(MerchantCancellationAction.REQUEST_REVIEW, changed.eligibility?.action)
            assertEquals("DISPATCH_EXISTS", changed.eligibility?.reasonCode)
            assertEquals(1, posts)
            assertEquals(reviewReceipt, assertIs<MerchantCancellationUpdate.Recorded>(repo.submitCancellation(review)).operation)
            assertEquals(2, posts)
        }
    }

    @Test
    fun aDifferentStaffMembersOperationNeverConfirmsTheCurrentAttempt() = runBlocking {
        val otherKey = "fixture-cancellation-other"
        val otherOperation = receipt.copy(actorUserId = "staff-b", idempotencyKey = otherKey)
        withRepository(MockEngine { request ->
            when {
                request.method == HttpMethod.Post -> {
                    assertCancellationPost(request, attempt)
                    respond("""{"code":"merchant_cancellation_conflict"}""", HttpStatusCode.Conflict, jsonHeaders)
                }
                request.url.encodedPath == historyPath -> {
                    val key = request.url.parameters["idempotencyKey"]
                    assertRead(request, historyPath, key)
                    if (key == null) respond(Json.encodeToString(listOf(otherOperation)), headers = jsonHeaders)
                    else respond("[]", headers = jsonHeaders)
                }
                else -> respond("""{"action":"NONE","reasonCode":"CANCELLATION_ALREADY_RECORDED"}""", headers = jsonHeaders)
            }
        }) { repo ->
            val changed = assertIs<MerchantCancellationUpdate.Changed>(repo.submitCancellation(attempt))
            assertEquals(MerchantCancellationAction.NONE, changed.eligibility?.action)
            assertEquals(otherOperation, changed.existingOperation)
        }
    }

    @Test
    fun staleAccountAttemptsAndCrossShopHistoryFailClosed() = runBlocking {
        var requests = 0
        withRepository(MockEngine { request ->
            requests++
            assertRead(request, historyPath, attempt.idempotencyKey)
            respond(Json.encodeToString(listOf(receipt.copy(merchantId = "shop-b"))), headers = jsonHeaders)
        }) { repo ->
            val stale = attempt.copy(actorUserId = "staff-b")
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<MerchantCancellationUpdate.Failed>(repo.submitCancellation(stale)).error.kind)
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<MerchantCancellationUpdate.Failed>(repo.checkCancellation(stale)).error.kind)
            assertEquals(0, requests)
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<MerchantCancellationUpdate.Failed>(repo.checkCancellation(attempt)).error.kind)
            assertEquals(1, requests)
        }
    }

    @Test
    fun missingCapabilityLeavesLegacyFulfillmentReadable() = runBlocking {
        var requests = 0
        withRepository(MockEngine { request ->
            requests++
            if (request.url.encodedPath.endsWith("/cancellation")) {
                assertRead(request, cancellationPath)
                respond("{}", status = HttpStatusCode.NotFound, headers = jsonHeaders)
            } else {
                assertRead(request, "/api/merchant/sub-orders/part-a")
                respond(
                    """{"id":"part-a","subOrderCode":"SQ-A","orderId":"parent-a","merchantId":"shop-a","status":"ACCEPTED",
                        "itemSubtotalCfa":1200,"commissionRateBps":1500,"commissionCfa":180,"merchantNetCfa":1020,
                        "packageCount":0,"updatedAt":"2026-12-11T12:15:00Z"}""",
                    headers = jsonHeaders,
                )
            }
        }) { repo ->
            val unavailable = assertIs<ApiResult.Failure>(repo.getCancellationEligibility("part-a", "shop-a"))
            assertEquals(ApiFailureKind.NotFound, unavailable.error.kind)
            assertIs<ApiResult.Success<*>>(repo.getSubOrder("part-a", "shop-a"))
            assertEquals(2, requests)
        }
    }

    @Test
    fun fulfillmentWritesRetainReviewHoldAndInactiveOrderCodes() = runBlocking {
        withRepository(MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            val code = when (request.url.encodedPath.substringAfterLast('/')) {
                "start-preparation", "mark-packed" -> "merchant_cancellation_review_pending"
                "handoff" -> "order_not_paid_or_active"
                else -> error("Unexpected fulfillment route")
            }
            respond("""{"code":"$code","message":"Synthetic server message"}""", HttpStatusCode.BadRequest, jsonHeaders)
        }) { repo ->
            val prepare = assertIs<ApiResult.Failure>(repo.startPreparation("part-a", "shop-a"))
            val pack = assertIs<ApiResult.Failure>(repo.markPacked("part-a", "shop-a", 1))
            val handoff = assertIs<ApiResult.Failure>(repo.handoff("part-a", "shop-a"))
            assertEquals("merchant_cancellation_review_pending", prepare.error.code)
            assertEquals("merchant_cancellation_review_pending", pack.error.code)
            assertEquals("order_not_paid_or_active", handoff.error.code)
        }
    }

    @Test
    fun reasonUsesTheServersTrimmedTextLimitAndRejectsInternalControls() = runBlocking {
        assertTrue(isValidMerchantCancellationReason("  Four éteint  "))
        assertTrue(isValidMerchantCancellationReason("é".repeat(MerchantCancellationReasonMaxLength)))
        assertFalse(isValidMerchantCancellationReason("é".repeat(MerchantCancellationReasonMaxLength + 1)))
        assertFalse(isValidMerchantCancellationReason("  "))
        assertFalse(isValidMerchantCancellationReason("Four\néteint"))
        withRepository(MockEngine { error("An invalid reason must never reach the network.") }) { repo ->
            assertEquals(400, assertIs<MerchantCancellationUpdate.Failed>(repo.submitCancellation(attempt.copy(reason = "\u0000"))).error.statusCode)
        }
    }

    private suspend fun withRepository(
        engine: MockEngine,
        block: suspend (NetworkMerchantFulfillmentRepository) -> Unit,
    ) {
        val client = MerchantFulfillmentApiClient(base, createSequoVendorHttpClient(base, accessTokenProvider = { "cancellation-fixture" }, engine = engine))
        try {
            block(NetworkMerchantFulfillmentRepository(client, actorUserId = "staff-a"))
        } finally {
            client.close()
        }
    }

    private fun assertRead(request: HttpRequestData, path: String, key: String? = null) {
        assertEquals(HttpMethod.Get, request.method)
        assertEquals(path, request.url.encodedPath)
        assertEquals("shop-a", request.url.parameters["merchantId"])
        assertEquals(key, request.url.parameters["idempotencyKey"])
    }

    private fun assertCancellationPost(request: HttpRequestData, expected: MerchantCancellationAttempt) {
        assertEquals(HttpMethod.Post, request.method)
        assertEquals(cancellationPath, request.url.encodedPath)
        assertNull(request.url.parameters["merchantId"])
        val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
        assertEquals(setOf("merchantId", "action", "reason", "idempotencyKey"), body.keys)
        assertEquals(expected.merchantId, body.getValue("merchantId").jsonPrimitive.content)
        assertEquals(expected.action.name, body.getValue("action").jsonPrimitive.content)
        assertEquals(expected.reason.trim(), body.getValue("reason").jsonPrimitive.content)
        assertEquals(expected.idempotencyKey, body.getValue("idempotencyKey").jsonPrimitive.content)
    }
}
