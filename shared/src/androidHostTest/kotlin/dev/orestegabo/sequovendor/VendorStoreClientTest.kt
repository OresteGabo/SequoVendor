package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.network.*
import dev.orestegabo.sequovendor.core.store.*
import dev.orestegabo.sequovendor.model.*
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.*

class VendorStoreClientTest {
    private val url = "http://127.0.0.1:55840"
    private fun state(merchant: String = "merchant-a", configured: Boolean = true, open: Boolean = false, key: String? = null,
                      revision: String = "2026-11-08T10:00:00Z") = """{
      "merchantId":"$merchant","configured":$configured,"open":$open,"acceptingOrders":$open,
      "openStatus":"${if (configured) if (open) "OPEN" else "PAUSED" else "NOT_CONFIGURED"}",
      "weekdayHours":"","weekendHours":"","openingHours":[],"temporaryExceptions":[],
      "temporaryClosure":null,"closureReason":null,"timezone":${if (configured) "\"Africa/Lome\"" else "null"},
      "updatedAt":"$revision","canAcceptOrders":${!configured || open},
      "history":${if (key == null) "[]" else """[{"id":"change","actorUserId":"merchant-user","reason":"Reviewed","idempotencyKey":"$key","createdAt":"2026-11-08T10:00:00Z"}]"""}
    }"""
    private fun client(engine: MockEngine) = VendorStoreApiClient(createSequoVendorHttpClient(url, accessTokenProvider = { "merchant-fixture" }, engine = engine))

    @Test fun realFactoryUsesAuthenticatedMerchantReadWhileDemoIsExplicit() = runBlocking<Unit> {
        var calls = 0
        val repository = createVendorStoreRepository(false, DemoVendorData.store()) {
            client(MockEngine { request ->
                calls++; assertEquals("/api/merchant/store", request.url.encodedPath)
                assertEquals("merchant-a", request.url.parameters["merchantId"])
                assertEquals("Bearer merchant-fixture", request.headers[HttpHeaders.Authorization])
                respond(state(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            })
        }
        val loaded = assertIs<ApiResult.Success<StoreAvailabilityState>>(repository.getAvailability("merchant-a")).value
        assertFalse(loaded.open); assertTrue(loaded.configured); assertTrue(loaded.openingHours.isEmpty()); assertEquals(1, calls)
        repository.close()
        val demo = createVendorStoreRepository(true, DemoVendorData.store()) { error("Demo must not create a network client") }
        assertIs<ApiResult.Success<StoreAvailabilityState>>(demo.getAvailability("demo-store"))
    }

    @Test fun deniedWrongMerchantAndCancelledReadsNeverBecomeLocalSuccess() = runBlocking<Unit> {
        val denied = NetworkVendorStoreRepository(client(MockEngine { respond("{}", HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, "application/json")) }))
        assertEquals(ApiFailureKind.PermissionDenied, assertIs<ApiResult.Failure>(denied.getAvailability("merchant-a")).error.kind)
        assertIs<ApiResult.Failure>(denied.setOpen("merchant-a", true)); denied.close()
        val wrong = NetworkVendorStoreRepository(client(MockEngine { respond(state("merchant-b"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) }))
        assertIs<ApiResult.Failure>(wrong.getAvailability("merchant-a")); wrong.close()
        val cancelled = NetworkVendorStoreRepository(client(MockEngine { throw CancellationException("Fixture account switched") }))
        assertFailsWith<CancellationException> { cancelled.getAvailability("merchant-a") }; cancelled.close()
    }

    @Test fun acknowledgedSaveSurvivesProcessRestartWithAReadEvenAfterTheAuditWindowMoves() = runBlocking<Unit> {
        val scope = VendorCatalogDraftScope(url, "merchant-user", "merchant-a", purpose = "store-write")
        val storage = InMemoryVendorCatalogDraftStore()
        var writes = 0
        var committed = false
        var available = true
        fun repository() = NetworkVendorStoreRepository(client(MockEngine { request ->
            if (request.method == HttpMethod.Put) {
                writes++
                committed = true
                available = false
                val key = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    .getValue("idempotencyKey").jsonPrimitive.content
                respond(
                    """{"record":${state(key = key)},"operation":{"id":"change","actorUserId":"merchant-user","reason":"Reviewed","idempotencyKey":"$key","createdAt":"2026-11-08T10:00:00Z"}}""",
                    HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"),
                )
            } else if (available) {
                respond(state(open = !committed), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond("{}", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }), storage, scope)
        val before = repository()
        assertIs<ApiResult.Success<StoreAvailabilityState>>(before.getAvailability(scope.merchantId))
        assertIs<ApiResult.Failure>(before.setOpen(scope.merchantId, false, "Stock count"))
        assertTrue(before.hasPending(scope.merchantId))
        before.close()

        available = true
        val after = repository()
        val actual = assertIs<ApiResult.Success<StoreAvailabilityState>>(after.getAvailability(scope.merchantId)).value
        assertFalse(actual.open)
        assertFalse(after.hasPending(scope.merchantId))
        assertEquals(1, writes)
        after.close()
    }

    @Test fun unacknowledgedStoreSaveRestoresItsExactRetryAfterRateLimiting() = runBlocking<Unit> {
        val scope = VendorCatalogDraftScope(url, "merchant-user", "merchant-a", purpose = "store-write")
        val storage = InMemoryVendorCatalogDraftStore()
        val writes = mutableListOf<String>()
        val methods = mutableListOf<HttpMethod>()
        var committed = false
        fun repository() = NetworkVendorStoreRepository(client(MockEngine { request ->
            methods += request.method
            if (request.method == HttpMethod.Put) {
                val body = (request.body as TextContent).text
                writes += body
                if (writes.size == 1) {
                    respond("{}", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "3"))
                } else {
                    val key = Json.parseToJsonElement(body).jsonObject.getValue("idempotencyKey").jsonPrimitive.content
                    committed = true
                    respond(
                        """{"record":${state(key = key)},"operation":{"id":"change","actorUserId":"merchant-user","reason":"Reviewed","idempotencyKey":"$key","createdAt":"2026-11-08T10:00:00Z"}}""",
                        HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            } else respond(state(open = !committed), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }), storage, scope)

        val before = repository()
        assertIs<ApiResult.Success<StoreAvailabilityState>>(before.getAvailability(scope.merchantId))
        val limited = assertIs<ApiResult.Failure>(before.setOpen(scope.merchantId, false, "Stock count")).error
        assertEquals(ApiFailureKind.RateLimited, limited.kind)
        assertEquals(3_000L, limited.retryAfterMillis)
        before.close()

        val after = repository()
        assertIs<ApiResult.Success<StoreAvailabilityState>>(after.getAvailability(scope.merchantId))
        assertTrue(after.hasPending(scope.merchantId))
        val retried = assertIs<ApiResult.Success<StoreAvailabilityState>>(after.retryPending(scope.merchantId)).value
        assertFalse(retried.open)
        assertFalse(after.hasPending(scope.merchantId))
        assertEquals(2, writes.size)
        assertEquals(writes[0], writes[1])
        assertEquals(listOf(HttpMethod.Get, HttpMethod.Put, HttpMethod.Get, HttpMethod.Get, HttpMethod.Put, HttpMethod.Get), methods)
        after.close()
    }

    @Test fun losingWriteAccessDoesNotEraseAStoreSaveThatMayHaveAlreadyLanded() = runBlocking<Unit> {
        val scope = VendorCatalogDraftScope(url, "merchant-user", "merchant-a", purpose = "store-write")
        val storage = InMemoryVendorCatalogDraftStore()
        val writes = mutableListOf<String>()
        var committedKey: String? = null
        var showAudit = false
        fun repository() = NetworkVendorStoreRepository(client(MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            if (request.method == HttpMethod.Put) {
                val body = (request.body as TextContent).text
                writes += body
                when (writes.size) {
                    1 -> {
                        committedKey = Json.parseToJsonElement(body).jsonObject.getValue("idempotencyKey").jsonPrimitive.content
                        throw SequoVendorNetworkException("Fixture lost the PUT response")
                    }
                    2 -> respond("{}", HttpStatusCode.Forbidden, headers)
                    else -> respond("{}", HttpStatusCode.NotFound, headers)
                }
            } else {
                respond(state(open = committedKey == null, key = committedKey.takeIf { showAudit }), HttpStatusCode.OK, headers)
            }
        }), storage, scope)
        val before = repository()
        assertIs<ApiResult.Success<StoreAvailabilityState>>(before.getAvailability(scope.merchantId))
        val failure = assertIs<ApiResult.Failure>(before.setOpen(scope.merchantId, false)).error
        assertEquals(ApiFailureKind.NetworkUnavailable, failure.kind)
        before.close()

        val after = repository()
        assertIs<ApiResult.Success<StoreAvailabilityState>>(after.getAvailability(scope.merchantId))
        assertTrue(after.hasPending(scope.merchantId))
        assertEquals(ApiFailureKind.PermissionDenied, assertIs<ApiResult.Failure>(after.retryPending(scope.merchantId)).error.kind)
        assertTrue(after.hasPending(scope.merchantId))
        assertEquals(ApiFailureKind.NotFound, assertIs<ApiResult.Failure>(after.retryPending(scope.merchantId)).error.kind)
        assertTrue(after.hasPending(scope.merchantId))

        showAudit = true
        val actual = assertIs<ApiResult.Success<StoreAvailabilityState>>(after.getAvailability(scope.merchantId)).value
        assertFalse(actual.open)
        assertFalse(after.hasPending(scope.merchantId))
        assertEquals(3, writes.size)
        assertEquals(1, writes.distinct().size)
        after.close()
    }

    @Test fun unavailablePendingStoragePreventsAnUntrackedStoreMutation() = runBlocking<Unit> {
        val scope = VendorCatalogDraftScope(url, "merchant-user", "merchant-a", purpose = "store-write")
        val storage = object : VendorCatalogDraftStore {
            override suspend fun read(scope: VendorCatalogDraftScope): String? = null
            override suspend fun write(scope: VendorCatalogDraftScope, payload: String?) {
                error("Fixture storage unavailable")
            }
        }
        val repository = NetworkVendorStoreRepository(client(MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            respond(state(open = true), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }), storage, scope)
        assertIs<ApiResult.Success<StoreAvailabilityState>>(repository.getAvailability(scope.merchantId))
        val failure = assertIs<ApiResult.Failure>(repository.setOpen(scope.merchantId, false)).error
        assertEquals(ApiFailureKind.LocalStorageUnavailable, failure.kind)
        assertFalse(repository.hasPending(scope.merchantId))
        repository.close()
    }

    @Test fun unconfiguredReadKeepsLegacyOrderingWithoutInventingWeeklyHours() = runBlocking<Unit> {
        var body: String? = null; var key: String? = null
        val repository = NetworkVendorStoreRepository(client(MockEngine { request ->
            if (request.method == HttpMethod.Put) {
                body = (request.body as TextContent).text
                key = Json.parseToJsonElement(requireNotNull(body)).jsonObject.getValue("idempotencyKey").jsonPrimitive.content
                respond("""{"record":${state(open = true, key = key)},"operation":{"id":"change","actorUserId":"merchant-user","reason":"Reviewed","idempotencyKey":"$key","createdAt":"2026-11-08T10:00:00Z"}}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else respond(if (key == null) state(configured = false) else state(open = true, key = key), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }))
        val initial = assertIs<ApiResult.Success<StoreAvailabilityState>>(repository.getAvailability("merchant-a")).value
        assertFalse(initial.configured); assertFalse(initial.open); assertTrue(initial.canAcceptOrders == true); assertTrue(initial.openingHours.isEmpty())
        val settings = initial.editableStoreSettings().copy(closureReason = "Contact before pickup")
        assertIs<ApiResult.Success<StoreAvailabilityState>>(repository.saveSettings("merchant-a", settings, "Update public note", initial.updatedAt))
        val sent = Json.parseToJsonElement(requireNotNull(body)).jsonObject
        assertEquals("true", sent.getValue("open").jsonPrimitive.content)
        assertEquals("Africa/Lome", sent.getValue("timezone").jsonPrimitive.content)
        assertEquals("[]", sent.getValue("openingHours").toString())
        assertTrue(sent["temporaryClosure"] == null || sent["temporaryClosure"].toString() == "null")
        repository.close()
    }

    @Test fun reviewedWeeklyHoursEncodeOpenDaysAndPreserveIndependentFlagsAndRevision() = runBlocking<Unit> {
        var payload: String? = null
        var key: String? = null
        val next = "2026-11-08T10:01:00Z"
        val repository = NetworkVendorStoreRepository(client(MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            if (request.method == HttpMethod.Put) {
                payload = (request.body as TextContent).text
                key = Json.parseToJsonElement(requireNotNull(payload)).jsonObject.getValue("idempotencyKey").jsonPrimitive.content
                val operation = """{"id":"change","actorUserId":"merchant-user","reason":"Inventory review","idempotencyKey":"$key","createdAt":"$next"}"""
                respond("""{"record":${state(open = true, key = key, revision = next)},"operation":$operation}""", headers = headers)
            } else respond(state(open = true, key = key, revision = if (key == null) "2026-11-08T10:00:00Z" else next), headers = headers)
        }))
        try {
            val prior = assertIs<ApiResult.Success<StoreAvailabilityState>>(repository.getAvailability("merchant-a")).value
            val weekly = (1..7).map { OpeningHoursDay(it, "09:00", "17:00") }
            val edit = prior.editableStoreSettings().copy(acceptingOrders = false, openingHours = weekly)
            assertIs<ApiResult.Success<StoreAvailabilityState>>(repository.saveSettings("merchant-a", edit, "Inventory review", prior.updatedAt))
            val sent = Json.parseToJsonElement(requireNotNull(payload)).jsonObject
            assertEquals("true", sent.getValue("open").jsonPrimitive.content)
            assertEquals("false", sent.getValue("acceptingOrders").jsonPrimitive.content)
            assertEquals(prior.updatedAt, sent.getValue("expectedUpdatedAt").jsonPrimitive.content)
            assertEquals("Inventory review", sent.getValue("reason").jsonPrimitive.content)
            assertTrue(sent.getValue("openingHours").jsonArray.all { it.jsonObject.getValue("closed").jsonPrimitive.content == "false" })

            payload = null
            val stale = assertIs<ApiResult.Failure>(repository.saveSettings("merchant-a", edit, "Late edit", prior.updatedAt))
            assertEquals(409, stale.error.statusCode)
            assertNull(payload)
        } finally {
            repository.close()
        }
    }

    @Test fun timedClosureInputsUseShopZoneAndRejectSkippedLocalTimes() {
        assertEquals("2026-12-11T08:30:00Z", storeClosureInstant("2026-12-11 09:30", "Europe/Paris"))
        assertEquals("2026-12-11 09:30", storeLocalTimestamp("2026-12-11T08:30:00Z", "Europe/Paris"))
        assertEquals("2026-12-11T09:30:00Z", storeClosureInstant("2026-12-11 09:30", "Africa/Lome"))
        assertNull(storeClosureInstant("2026-03-29 02:15", "Europe/Paris"))
        assertNull(storeClosureInstant("2026-02-30 09:30", "Africa/Lome"))
        assertFalse(validStoreTimezone("No/SuchZone"))
    }
}
