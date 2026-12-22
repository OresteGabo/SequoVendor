package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.negotiation.NetworkVendorNegotiationRepository
import dev.orestegabo.sequovendor.core.negotiation.VendorNegotiationApiClient
import dev.orestegabo.sequovendor.core.negotiation.VendorNegotiationPendingReply
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.SequoVendorNetworkException
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.ui.account.NegotiationDrafts
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class VendorNegotiationClientTest {
    private val baseUrl = "https://bargaining.sequo.test"
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val pending = """{"id":"thread-1","merchantId":"merchant-1","productId":"product-1","productName":"Fixture bag","status":"OPEN","bargainingEnabled":true,"nextActor":"MERCHANT","customerAttemptsUsed":2,"merchantAttemptsUsed":1,"maxCustomerAttempts":3,"maxMerchantAttempts":3,"offers":[{"id":"offer-c1","actorType":"CUSTOMER","offerType":"OFFER","amountCfa":7500,"message":"Fixture offer","createdAt":"2026-11-08T12:00:00Z"}]}"""
    private val accepted get() = pending.replace("\"status\":\"OPEN\"", "\"status\":\"ACCEPTED\",\"acceptedPriceCfa\":7500,\"expiresAt\":\"2026-11-09T12:00:00Z\"")

    @Test
    fun merchantInboxUsesAuthenticatedScopeAndServerAttemptsHistoryAndEligibility() = runBlocking<Unit> {
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, accessTokenProvider = { "merchant-fixture" }, engine = MockEngine { request ->
            assertEquals("Bearer merchant-fixture", request.headers[HttpHeaders.Authorization])
            assertEquals("merchant-1", request.url.parameters["merchantId"])
            assertEquals("/api/bargaining/threads", request.url.encodedPath)
            respond("[$pending]", HttpStatusCode.OK, headers)
        })).use { client ->
            val result = NetworkVendorNegotiationRepository(client, "merchant-1").listThreads("merchant-1")
            val thread = assertIs<ApiResult.Success<List<VendorNegotiationThread>>>(result).value.single()
            assertEquals(2, thread.merchantAttemptsRemaining)
            assertEquals(1, thread.customerAttemptsRemaining)
            assertEquals("Fixture offer", thread.messages.single().message)
            assertEquals("offer-c1", thread.pendingCustomerOfferId)
            assertTrue(thread.merchantActionAllowed)
            assertFalse(thread.localDemo)
        }
    }

    @Test
    fun counterKeepsExpectedOfferAndRetryKeyThroughAuthRefreshAndReadsBack() = runBlocking<Unit> {
        val bodies = mutableListOf<String>()
        var token = "expired-fixture"
        val counter = pending.replace("\"nextActor\":\"MERCHANT\"", "\"nextActor\":\"CUSTOMER\"")
            .replace("\"merchantAttemptsUsed\":1", "\"merchantAttemptsUsed\":2")
            .removeSuffix("]}") +
            """,{"id":"offer-m1","actorType":"MERCHANT","offerType":"COUNTER_OFFER","amountCfa":8000,"createdAt":"2026-11-08T12:05:00Z"}]}"""
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, accessTokenProvider = { token }, refreshAccessToken = { token = "refreshed-fixture"; true }, engine = MockEngine { request ->
            when {
                request.method == HttpMethod.Post -> {
                    bodies += (request.body as TextContent).text
                    if (bodies.size == 1) respond("{}", HttpStatusCode.Unauthorized, headers)
                    else { assertEquals("Bearer refreshed-fixture", request.headers[HttpHeaders.Authorization]); respond(counter, HttpStatusCode.OK, headers) }
                }
                request.url.encodedPath.endsWith("thread-1") -> respond(counter, HttpStatusCode.OK, headers)
                else -> respond("[$pending]", HttpStatusCode.OK, headers)
            }
        })).use { client ->
            val repository = NetworkVendorNegotiationRepository(client, "merchant-1")
            val reviewed = assertIs<ApiResult.Success<List<VendorNegotiationThread>>>(repository.listThreads("merchant-1")).value.single()
            val saved = assertIs<ApiResult.Success<VendorNegotiationThread>>(repository.counter(reviewed, 8000)).value
            assertEquals(VendorNegotiationStatus.MERCHANT_COUNTERED, saved.status)
            assertEquals(8000, saved.sellerCounterCfa)
            assertFalse(saved.merchantActionAllowed)
            assertEquals(bodies[0], bodies[1])
            val body = Json.parseToJsonElement(bodies[0]).jsonObject
            assertEquals("COUNTER_OFFER", body.getValue("offerType").jsonPrimitive.content)
            assertEquals("offer-c1", body.getValue("expectedOfferId").jsonPrimitive.content)
            assertEquals("8000", body.getValue("amountCfa").jsonPrimitive.content)
            assertTrue(body.getValue("idempotencyKey").jsonPrimitive.content.isNotBlank())
        }
    }

    @Test
    fun acknowledgedPostWithLostReadbackIsReconciledByGetAfterRepositoryRestart() = runBlocking<Unit> {
        val storage = InMemoryVendorCatalogDraftStore()
        val scope = VendorCatalogDraftScope(baseUrl, "staff-1", "merchant-1", purpose = "bargaining-reply")
        var writes = 0
        var readbackCalls = 0
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine { request ->
            when {
                request.method == HttpMethod.Post -> {
                    writes++
                    respond(accepted, HttpStatusCode.OK, headers)
                }
                request.url.encodedPath.endsWith("thread-1") -> {
                    readbackCalls++
                    if (readbackCalls == 1) respond("{}", HttpStatusCode.ServiceUnavailable, headers)
                    else respond(accepted, HttpStatusCode.OK, headers)
                }
                else -> respond("[$pending]", HttpStatusCode.OK, headers)
            }
        })).use { client ->
            val repository = NetworkVendorNegotiationRepository(client, "merchant-1", storage, scope)
            val reviewed = assertIs<ApiResult.Success<List<VendorNegotiationThread>>>(repository.listThreads("merchant-1")).value.single()
            val failure = assertIs<ApiResult.Failure>(repository.accept(reviewed))
            assertEquals(ApiFailureKind.ServerUnavailable, failure.error.kind)
            assertTrue(repository.hasPendingReply(reviewed.id))

            val reopened = NetworkVendorNegotiationRepository(client, "merchant-1", storage, scope)
            val saved = assertIs<ApiResult.Success<VendorNegotiationThread>>(reopened.getThread(reviewed.id)).value
            assertFalse(reopened.hasPendingReply(reviewed.id))
            assertEquals(1, writes)
            assertEquals(VendorNegotiationStatus.ACCEPTED, saved.status)
            assertEquals(7500, saved.acceptedPriceCfa)
            assertEquals("2026-11-09T12:00:00Z", saved.lockExpiresAt)
            assertFalse(saved.merchantActionAllowed)
        }
    }

    @Test
    fun unacknowledgedReplyIgnoresAmbiguousReadbackAndReplaysOriginalOfferOnlyForItsAccount() = runBlocking<Unit> {
        val storage = InMemoryVendorCatalogDraftStore()
        val scope = VendorCatalogDraftScope(baseUrl, "staff-1", "merchant-1", purpose = "bargaining-reply")
        val writes = mutableListOf<String>()
        var readCount = 0
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine { request ->
            when {
                request.method == HttpMethod.Post -> {
                    writes += (request.body as TextContent).text
                    when (writes.size) {
                        1 -> throw SequoVendorNetworkException("Fixture lost the POST response")
                        2 -> respond("{}", HttpStatusCode.Forbidden, headers)
                        else -> respond(accepted, HttpStatusCode.OK, headers)
                    }
                }
                request.url.encodedPath.endsWith("thread-1") -> {
                    readCount++
                    respond(accepted, HttpStatusCode.OK, headers)
                }
                else -> respond("[$pending]", HttpStatusCode.OK, headers)
            }
        })).use { client ->
            val original = NetworkVendorNegotiationRepository(client, "merchant-1", storage, scope)
            val reviewed = assertIs<ApiResult.Success<List<VendorNegotiationThread>>>(original.listThreads("merchant-1")).value.single()
            assertEquals(ApiFailureKind.NetworkUnavailable, assertIs<ApiResult.Failure>(original.accept(reviewed)).error.kind)

            val otherStaff = NetworkVendorNegotiationRepository(client, "merchant-1", storage, scope.copy(accountId = "staff-2"))
            assertIs<ApiResult.Success<VendorNegotiationThread>>(otherStaff.getThread(reviewed.id))
            assertFalse(otherStaff.hasPendingReply(reviewed.id))
            assertIs<ApiResult.Success<VendorNegotiationThread>>(otherStaff.retryPendingReply(reviewed.id))
            assertEquals(1, writes.size)

            val reopened = NetworkVendorNegotiationRepository(client, "merchant-1", storage, scope)
            val ambiguous = assertIs<ApiResult.Success<VendorNegotiationThread>>(reopened.getThread(reviewed.id)).value
            assertEquals(VendorNegotiationStatus.ACCEPTED, ambiguous.status)
            assertTrue(reopened.hasPendingReply(reviewed.id))
            val denied = assertIs<ApiResult.Failure>(reopened.retryPendingReply(reviewed.id)).error
            assertEquals(ApiFailureKind.PermissionDenied, denied.kind)
            assertTrue(reopened.hasPendingReply(reviewed.id))
            val saved = assertIs<ApiResult.Success<VendorNegotiationThread>>(reopened.retryPendingReply(reviewed.id)).value
            assertEquals(7500, saved.acceptedPriceCfa)
            assertFalse(reopened.hasPendingReply(reviewed.id))
            assertEquals(6, readCount)
            assertEquals(3, writes.size)
            assertEquals(1, writes.distinct().size)
            val body = Json.parseToJsonElement(writes.last()).jsonObject
            assertEquals("offer-c1", body.getValue("expectedOfferId").jsonPrimitive.content)
        }
    }

    @Test
    fun recoveringASentMessageClearsTheReviewedDraftWithoutReplacingAnotherOfferDraft() = runBlocking<Unit> {
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine {
            respond(pending, HttpStatusCode.OK, headers)
        })).use { client ->
            val reviewed = assertIs<ApiResult.Success<VendorNegotiationThread>>(
                NetworkVendorNegotiationRepository(client, "merchant-1").getThread("thread-1"),
            ).value
            val drafts = NegotiationDrafts()
            val oldDraft = drafts.forOffer(reviewed)
            oldDraft.message = "Already sent"
            oldDraft.reason = "Separate unfinished response"
            val newDraft = drafts.forOffer(reviewed.copy(pendingOfferId = "offer-c2"))
            newDraft.message = "Reply for another offer"

            drafts.clearRetriedReply(reviewed.id, VendorNegotiationPendingReply(VendorNegotiationAction.MESSAGE, reviewed.pendingOfferId))

            assertEquals("", oldDraft.message)
            assertEquals("Separate unfinished response", oldDraft.reason)
            assertEquals("Reply for another offer", newDraft.message)
        }
    }

    @Test
    fun nullableLegacyProductNameAndUnknownStatusRemainReadableAndFailClosed() = runBlocking<Unit> {
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine {
            respond("[${pending.replace("\"productName\":\"Fixture bag\"", "\"productName\":null").replace("\"status\":\"OPEN\"", "\"status\":\"LEGACY_STATE\"")}]", HttpStatusCode.OK, headers)
        })).use { client ->
            val result = NetworkVendorNegotiationRepository(client, "merchant-1").listThreads("merchant-1")
            val thread = assertIs<ApiResult.Success<List<VendorNegotiationThread>>>(result).value.single()
            assertEquals("product-1", thread.productName)
            assertEquals(VendorNegotiationStatus.UNKNOWN, thread.status)
            assertFalse(thread.merchantActionAllowed)
        }
    }

    @Test
    fun deniedAndCrossMerchantReadsNeverReturnDemoOrAnotherMerchantsThread() = runBlocking<Unit> {
        var denied = true
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine {
            if (denied) respond("{}", HttpStatusCode.Forbidden, headers)
            else if (it.url.encodedPath.endsWith("thread-1")) respond(pending.replace("merchant-1", "merchant-2"), HttpStatusCode.OK, headers)
            else respond("[${pending.replace("merchant-1", "merchant-2")}]", HttpStatusCode.OK, headers)
        })).use { client ->
            val repository = NetworkVendorNegotiationRepository(client, "merchant-1")
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<ApiResult.Failure>(repository.listThreads("merchant-1")).error.kind)
            denied = false
            assertIs<ApiResult.Failure>(repository.listThreads("merchant-1"))
            assertIs<ApiResult.Failure>(repository.getThread("thread-1"))
            assertIs<ApiResult.Failure>(repository.listThreads("merchant-2"))
        }
    }

    @Test
    fun messagesAndRejectUseDifferentKeysAndAuthoritativeReadback() = runBlocking<Unit> {
        val requests = mutableListOf<kotlinx.serialization.json.JsonObject>()
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                requests += Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                respond(pending, HttpStatusCode.OK, headers)
            } else if (request.url.encodedPath.endsWith("thread-1")) respond(pending, HttpStatusCode.OK, headers)
            else respond("[$pending]", HttpStatusCode.OK, headers)
        })).use { client ->
            val repository = NetworkVendorNegotiationRepository(client, "merchant-1")
            val reviewed = assertIs<ApiResult.Success<List<VendorNegotiationThread>>>(repository.listThreads("merchant-1")).value.single()
            assertIs<ApiResult.Success<*>>(repository.message(reviewed, " Fixture reply "))
            assertIs<ApiResult.Success<*>>(repository.reject(reviewed, "Fixture rejection"))
            assertEquals("MESSAGE", requests[0].getValue("offerType").jsonPrimitive.content)
            assertEquals("Fixture reply", requests[0].getValue("message").jsonPrimitive.content)
            assertFalse(requests[0].containsKey("expectedOfferId"))
            assertEquals("REJECT", requests[1].getValue("offerType").jsonPrimitive.content)
            assertEquals("offer-c1", requests[1].getValue("expectedOfferId").jsonPrimitive.content)
            assertNotEquals(requests[0].getValue("idempotencyKey"), requests[1].getValue("idempotencyKey"))
        }
    }

    @Test
    fun freshDetailNeverReplacesTheReviewedOfferInAReplyAndConflictIsRecoverable() = runBlocking<Unit> {
        var current = pending
        val requests = mutableListOf<String>()
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                requests += Json.parseToJsonElement((request.body as TextContent).text)
                    .jsonObject.getValue("expectedOfferId").jsonPrimitive.content
                if (requests.size == 1) respond("""{"code":"bargaining_offer_stale"}""", HttpStatusCode.Conflict, headers)
                else respond(accepted, HttpStatusCode.OK, headers)
            } else respond(current, HttpStatusCode.OK, headers)
        })).use { client ->
            val repository = NetworkVendorNegotiationRepository(client, "merchant-1")
            val reviewed = assertIs<ApiResult.Success<VendorNegotiationThread>>(repository.getThread("thread-1")).value
            current = pending.replace("offer-c1", "offer-c2")
            val newer = assertIs<ApiResult.Success<VendorNegotiationThread>>(repository.getThread("thread-1")).value
            assertEquals("bargaining_offer_stale", assertIs<ApiResult.Failure>(repository.accept(reviewed)).error.code)
            current = accepted
            assertIs<ApiResult.Success<*>>(repository.accept(newer))
            assertEquals(listOf("offer-c1", "offer-c2"), requests)
        }
    }

    @Test
    fun explicitCapabilitiesOverrideLegacyInferenceAndPreventUnsupportedOrCrossShopWrites() = runBlocking<Unit> {
        val constrained = pending.replace(
            "\"offers\":[",
            "\"merchantActions\":{\"pendingOfferId\":\"offer-c1\",\"allowedActions\":[\"REJECT\",\"FUTURE_ACTION\"]},\"offers\":[",
        )
        VendorNegotiationApiClient(baseUrl, createSequoVendorHttpClient(baseUrl, engine = MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            respond(constrained, HttpStatusCode.OK, headers)
        })).use { client ->
            val repository = NetworkVendorNegotiationRepository(client, "merchant-1")
            val thread = assertIs<ApiResult.Success<VendorNegotiationThread>>(repository.getThread("thread-1")).value
            assertEquals(setOf(VendorNegotiationAction.REJECT), thread.allowedActions)
            assertEquals(7500, thread.latestOfferCfa)
            assertIs<ApiResult.Failure>(repository.accept(thread))
            assertIs<ApiResult.Failure>(repository.counter(thread, 8000))
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<ApiResult.Failure>(
                repository.reject(thread.copy(merchantId = "merchant-2"), "Fixture decline"),
            ).error.kind)
        }
    }

    private inline fun <T> VendorNegotiationApiClient.use(block: (VendorNegotiationApiClient) -> T): T = try { block(this) } finally { close() }
}
