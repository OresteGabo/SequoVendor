package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailability
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailabilityChange
import dev.orestegabo.sequovendor.core.catalog.CatalogPauseReason
import dev.orestegabo.sequovendor.core.catalog.catalogAvailability
import dev.orestegabo.sequovendor.core.catalog.CatalogDraftState
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftResult
import dev.orestegabo.sequovendor.core.catalog.visibleCatalogProducts
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VendorCatalogAvailabilityTest {
    private val origin = "https://catalog.example"
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val offer = CatalogProduct("shoes", "Chaussures", merchantId = "shop-a", revision = 7)

    @Test
    fun stockAndPublicationConfirmIndependentlyAndSendScopedRevisions(): Unit = runBlocking {
        val requests = mutableListOf<String>()
        val engine = MockEngine { request ->
            assertEquals("shop-a", request.url.parameters["merchantId"])
            requests += request.url.encodedPath
            when (request.url.encodedPath) {
                "/api/merchant/catalog/products/shoes" -> {
                    assertEquals(HttpMethod.Patch, request.method)
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    assertEquals(setOf("outOfStock", "expectedRevision"), body.keys)
                    assertTrue(body.getValue("outOfStock").jsonPrimitive.boolean)
                    assertEquals(7L, body.getValue("expectedRevision").jsonPrimitive.long)
                    respond(record("ACTIVE", 8, true), HttpStatusCode.OK, headers)
                }
                "/api/merchant/catalog/products/shoes/deactivate" -> {
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("8", request.url.parameters["expectedRevision"])
                    respond(record("INACTIVE", 9, true), HttpStatusCode.OK, headers)
                }
                "/api/merchant/catalog/products/shoes/activate" -> {
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("9", request.url.parameters["expectedRevision"])
                    respond(record("ACTIVE", 10, true), HttpStatusCode.OK, headers)
                }
                else -> error("Unexpected catalog route")
            }
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            val forbidden = assertIs<ApiResult.Failure>(repository.setProductAvailability("shop-b", offer, true))
            assertEquals(ApiFailureKind.PermissionDenied, forbidden.error.kind)
            assertTrue(requests.isEmpty())

            val soldOut = assertIs<ApiResult.Success<CatalogProduct>>(repository.setProductAvailability("shop-a", offer, true)).value
            assertEquals(CatalogProductStatus.ACTIVE, soldOut.status)
            assertTrue(soldOut.outOfStock)
            val hidden = assertIs<ApiResult.Success<CatalogProduct>>(repository.setProductActive("shop-a", soldOut, false)).value
            assertEquals(CatalogProductStatus.INACTIVE, hidden.status)
            assertTrue(hidden.outOfStock)
            val visible = assertIs<ApiResult.Success<CatalogProduct>>(repository.setProductActive("shop-a", hidden, true)).value
            assertEquals(CatalogProductStatus.ACTIVE, visible.status)
            assertTrue(visible.outOfStock)
            assertEquals(3, requests.size)
        }
    }

    @Test
    fun olderReadDefaultsToInStockAndStaleOrUnconfirmedWritesFail(): Unit = runBlocking {
        val engine = MockEngine { request ->
            when {
                request.method == HttpMethod.Get -> respond("[${record("ACTIVE", 7)}]", HttpStatusCode.OK, headers)
                request.url.encodedPath.endsWith("/deactivate") ->
                    respond("""{"code":"catalog_product_stale"}""", HttpStatusCode.Conflict, headers)
                else -> respond(record("ACTIVE", 8), HttpStatusCode.OK, headers)
            }
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            val products = assertIs<ApiResult.Success<List<CatalogProduct>>>(repository.listServerProducts("shop-a")).value
            val loaded = products.single()
            assertFalse(loaded.outOfStock)
            val stale = assertIs<ApiResult.Failure>(repository.setProductActive("shop-a", loaded, false))
            assertEquals(409, stale.error.statusCode)
            assertIs<ApiResult.Failure>(repository.setProductAvailability("shop-a", loaded, true))
        }
    }

    @Test
    fun removalSendsOnlyArchiveAndRevisionAndConfirmsAnInterruptedRequestByReadback(): Unit = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        val engine = MockEngine { request ->
            assertEquals("shop-a", request.url.parameters["merchantId"])
            requests += request.method
            when (request.method) {
                HttpMethod.Patch -> {
                    assertEquals("/api/merchant/catalog/products/shoes", request.url.encodedPath)
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    assertEquals(setOf("status", "expectedRevision"), body.keys)
                    assertEquals("ARCHIVED", body.getValue("status").jsonPrimitive.content)
                    assertEquals(7L, body.getValue("expectedRevision").jsonPrimitive.long)
                    respond("{}", HttpStatusCode.BadGateway, headers)
                }
                HttpMethod.Get -> respond("[${record("ARCHIVED", 8)}]", HttpStatusCode.OK, headers)
                else -> error("Unexpected catalog route")
            }
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            repository.saveDraftLocally("shop-a", offer)
            repository.saveDraftLocally("shop-a", CatalogProduct("", "Another draft"))

            val forbidden = assertIs<ApiResult.Failure>(repository.archiveProduct("shop-b", offer))
            assertEquals(ApiFailureKind.PermissionDenied, forbidden.error.kind)
            assertTrue(requests.isEmpty())

            val result = assertIs<ApiResult.Success<VendorCatalogDraftResult>>(repository.archiveProduct("shop-a", offer)).value
            assertEquals(CatalogDraftState.ARCHIVED, result.state)
            assertEquals(CatalogProductStatus.ARCHIVED, result.product.status)
            assertEquals(listOf(HttpMethod.Patch, HttpMethod.Get), requests)
            assertEquals(listOf("Another draft"), repository.localDrafts("shop-a").map { it.name })
        }
    }

    @Test
    fun staleRemovalLeavesTheOfferAndItsDraftAvailable(): Unit = runBlocking {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Patch, request.method)
            respond("""{"code":"catalog_product_stale"}""", HttpStatusCode.Conflict, headers)
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            val draft = assertIs<ApiResult.Success<VendorCatalogDraftResult>>(repository.saveDraftLocally("shop-a", offer)).value.product
            val result = assertIs<ApiResult.Failure>(repository.archiveProduct("shop-a", offer))
            assertEquals(409, result.error.statusCode)
            assertEquals(listOf(draft), repository.localDrafts("shop-a"))
            assertEquals(listOf(offer, draft), listOf(offer, draft).visibleCatalogProducts())
            assertEquals(emptyList(), listOf(offer.copy(status = CatalogProductStatus.ARCHIVED), draft).visibleCatalogProducts())
        }
    }

    @Test
    fun availabilityDetailsAreWrittenTogetherAndConfirmedFromTheScopedOffer(): Unit = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        val estimate = "2099-12-05"
        val engine = MockEngine { request ->
            assertEquals("shop-a", request.url.parameters["merchantId"])
            requests += request.method
            if (request.method == HttpMethod.Get) {
                respond(
                    "[" + record("INACTIVE", 9, false).dropLast(1) +
                        ""","availability":"PAUSED","pauseReason":"LOGISTICS"}]""",
                    HttpStatusCode.OK, headers,
                )
            } else {
                assertEquals(HttpMethod.Put, request.method)
                assertEquals("/api/merchant/catalog/products/shoes/availability", request.url.encodedPath)
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                when (body.getValue("availability").jsonPrimitive.content) {
                    "OUT_OF_STOCK" -> {
                        assertEquals(setOf("availability", "estimatedRestockDate", "expectedRevision"), body.keys)
                        assertEquals(estimate, body.getValue("estimatedRestockDate").jsonPrimitive.content)
                        assertEquals(7L, body.getValue("expectedRevision").jsonPrimitive.long)
                        respond(
                            record("ACTIVE", 8, true).dropLast(1) +
                                ""","availability":"OUT_OF_STOCK","estimatedRestockDate":"$estimate"}""",
                            HttpStatusCode.OK, headers,
                        )
                    }
                    "PAUSED" -> {
                        assertEquals(setOf("availability", "pauseReason", "expectedRevision"), body.keys)
                        assertEquals("LOGISTICS", body.getValue("pauseReason").jsonPrimitive.content)
                        assertEquals(8L, body.getValue("expectedRevision").jsonPrimitive.long)
                        respond("{}", HttpStatusCode.BadGateway, headers)
                    }
                    "ARCHIVED" -> {
                        assertEquals(setOf("availability", "expectedRevision"), body.keys)
                        assertEquals(9L, body.getValue("expectedRevision").jsonPrimitive.long)
                        respond(record("ARCHIVED", 10, false), HttpStatusCode.OK, headers)
                    }
                    else -> error("Unexpected availability")
                }
            }
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            repository.saveDraftLocally("shop-a", offer)
            val requested = CatalogAvailabilityChange(CatalogAvailability.OUT_OF_STOCK, estimate)
            assertIs<ApiResult.Failure>(repository.updateAvailability("shop-b", offer, requested))
            assertTrue(requests.isEmpty())

            val soldOut = assertIs<ApiResult.Success<VendorCatalogDraftResult>>(
                repository.updateAvailability("shop-a", offer, requested),
            ).value.product
            assertEquals(estimate, soldOut.estimatedRestockDate)
            assertTrue(soldOut.outOfStock)
            val paused = assertIs<ApiResult.Success<VendorCatalogDraftResult>>(
                repository.updateAvailability(
                    "shop-a", soldOut,
                    CatalogAvailabilityChange(CatalogAvailability.PAUSED, pauseReason = CatalogPauseReason.LOGISTICS),
                ),
            ).value.product
            assertEquals(CatalogAvailability.PAUSED, paused.catalogAvailability())
            assertEquals(CatalogPauseReason.LOGISTICS, paused.pauseReason)
            assertEquals(null, paused.estimatedRestockDate)
            val archived = assertIs<ApiResult.Success<VendorCatalogDraftResult>>(
                repository.updateAvailability("shop-a", paused, CatalogAvailabilityChange(CatalogAvailability.ARCHIVED)),
            ).value
            assertEquals(CatalogDraftState.ARCHIVED, archived.state)
            assertTrue(repository.localDrafts("shop-a").isEmpty())
            assertEquals(listOf(HttpMethod.Put, HttpMethod.Put, HttpMethod.Get, HttpMethod.Put), requests)
        }
    }

    private fun record(status: String, revision: Long, outOfStock: Boolean? = null): String {
        val stock = outOfStock?.let { ",\"outOfStock\":$it" }.orEmpty()
        return """{"id":"shoes","name":"Chaussures","merchantId":"shop-a","status":"$status","revision":$revision$stock}"""
    }
}
