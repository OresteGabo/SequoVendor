package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogDraftState
import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDrafts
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class VendorCatalogDraftRecoveryTest {
    private val baseUrl = "https://catalog.sequoservice.test"
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val scope = VendorCatalogDraftScope("fixture", "owner-a", "shop-a")
    private val active = """{"id":"offer-a","merchantId":"shop-a","name":"Café d’Agbalépédogan","priceCfa":1500,"status":"ACTIVE","revision":4}"""

    @Test
    fun incompleteEditSurvivesRepositoryRecreationAndLeavesPublishedOfferAvailable(): Unit = runBlocking {
        val storage = InMemoryVendorCatalogDraftStore()
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/merchant/catalog/products", request.url.encodedPath)
            val catalog = if (request.url.parameters["merchantId"] == scope.merchantId) "[$active]" else "[]"
            respond(catalog, HttpStatusCode.OK, headers)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val client = CatalogApiClient(baseUrl, http)
            fun repository(current: VendorCatalogDraftScope) =
                NetworkVendorCatalogRepository(client, VendorCatalogDrafts(storage, current))
            val initial = repository(scope)
            val live = assertIs<ApiResult.Success<List<CatalogProduct>>>(initial.listProducts(scope.merchantId)).value.single()
            val pendingFields = live.copy(name = "Café de quartier", detail = "Torréfié à Lomé.")
            val savedDraft = assertIs<ApiResult.Success<*>>(initial.saveDraftLocally(scope.merchantId, pendingFields))
            assertTrue(savedDraft.value != null)

            val restored = repository(scope)
            val listings = assertIs<ApiResult.Success<List<CatalogProduct>>>(restored.listProducts(scope.merchantId)).value
            assertEquals(live, listings.first())
            val local = listings.last()
            assertEquals(CatalogProductStatus.ACTIVE, live.status)
            assertEquals(live.id, local.draftTargetId)
            assertEquals(live.revision, local.revision)
            assertEquals("Café de quartier", local.name)
            assertEquals("Torréfié à Lomé.", local.detail)
            assertFalse(local.pendingCreate)

            assertEquals(1, assertIs<ApiResult.Success<List<CatalogProduct>>>(
                repository(scope.copy(accountId = "owner-b")).listProducts(scope.merchantId),
            ).value.size)
            assertEquals(1, assertIs<ApiResult.Success<List<CatalogProduct>>>(
                repository(scope.copy(environment = "other-fixture")).listProducts(scope.merchantId),
            ).value.size)
            assertTrue(assertIs<ApiResult.Success<List<CatalogProduct>>>(
                repository(scope.copy(merchantId = "shop-b")).listProducts("shop-b"),
            ).value.isEmpty())
            assertIs<ApiResult.Success<Unit>>(restored.discardDraft(scope.merchantId, local.id))
            assertEquals(listOf(live), assertIs<ApiResult.Success<List<CatalogProduct>>>(
                repository(scope).listProducts(scope.merchantId),
            ).value)
        }
    }

    @Test
    fun interruptedCreateRetriesItsFrozenSubmissionAfterRelaunch(): Unit = runBlocking {
        val requests = mutableListOf<String>()
        val storage = InMemoryVendorCatalogDraftStore()
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                requests += (request.body as TextContent).text
                if (requests.size == 1) respond("{}", HttpStatusCode.ServiceUnavailable, headers)
                else respond(active, HttpStatusCode.OK, headers)
            } else {
                // The remote offer was created before the first response was lost.
                respond("[$active]", HttpStatusCode.OK, headers)
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val client = CatalogApiClient(baseUrl, http)
            fun repository() = NetworkVendorCatalogRepository(client, VendorCatalogDrafts(storage, scope))
            val draft = CatalogProduct(
                id = "local-product-frozen", name = "Café d’Agbalépédogan", priceCfa = 1500,
                detail = "Torréfié à Lomé.", category = "grocery", unitDeliveryWeightGrams = 350,
            )
            assertIs<ApiResult.Failure>(repository().saveProduct(scope.merchantId, draft))

            val restored = repository()
            val listings = assertIs<ApiResult.Success<List<CatalogProduct>>>(restored.listProducts(scope.merchantId)).value
            val pending = listings.single { it.pendingCreate }
            assertEquals(draft.name, pending.name)
            assertEquals(draft.detail, pending.detail)
            assertIs<ApiResult.Failure>(restored.discardDraft(scope.merchantId, pending.id))
            assertEquals(409, assertIs<ApiResult.Failure>(
                restored.saveProduct(scope.merchantId, draft.copy(priceCfa = 1600)),
            ).error.statusCode)
            assertEquals(1, requests.size)

            val synced = restored.retryCreate(scope.merchantId, pending.id)
            assertIs<ApiResult.Success<dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftResult>>(synced)
            assertEquals(CatalogDraftState.SERVER_SYNCED, synced.value.state)
            assertEquals("offer-a", synced.value.product.id)
            assertEquals(2, requests.size)
            assertEquals(requests.first(), requests.last())
            assertIs<ApiResult.Success<Unit>>(repository().loadDrafts(scope.merchantId))
            val after = assertIs<ApiResult.Success<List<CatalogProduct>>>(repository().listProducts(scope.merchantId)).value
            assertEquals(listOf("offer-a"), after.map { it.id })
        }
    }

    @Test
    fun unknownLocalCommitStopsWritesAndStalePatchCarriesReviewedRevision(): Unit = runBlocking {
        var requests = 0
        val failingStorage = object : VendorCatalogDraftStore {
            override suspend fun read(scope: VendorCatalogDraftScope): String? = null
            override suspend fun write(scope: VendorCatalogDraftScope, payload: String?) {
                error("fixture storage unavailable")
            }
        }
        val engine = MockEngine { request ->
            requests++
            assertEquals(HttpMethod.Patch, request.method)
            assertEquals("/api/merchant/catalog/products/offer-a", request.url.encodedPath)
            assertEquals("shop-a", request.url.parameters["merchantId"])
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals(4, body.getValue("expectedRevision").jsonPrimitive.int)
            assertEquals(listOf("originalPriceCfa", "unitDeliveryWeightGrams"),
                body.getValue("clearFields").jsonArray.map { it.jsonPrimitive.content })
            assertEquals("", body.getValue("optionHint").jsonPrimitive.content)
            respond("""{"code":"catalog_product_stale"}""", HttpStatusCode.Conflict, headers)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http), VendorCatalogDrafts(failingStorage, scope))
            val newProduct = CatalogProduct("local-product-needs-storage", "Nouveau produit", priceCfa = 500)
            val blocked = assertIs<ApiResult.Failure>(repository.saveProduct(scope.merchantId, newProduct))
            assertEquals(ApiFailureKind.LocalStorageUnavailable, blocked.error.kind)
            assertEquals(0, requests)

            val reviewed = CatalogProduct("offer-a", "Café", merchantId = "shop-a", revision = 4)
            assertEquals(ApiFailureKind.LocalStorageUnavailable,
                assertIs<ApiResult.Failure>(repository.saveProduct(scope.merchantId, reviewed)).error.kind)
            assertEquals(0, requests)
            val stored = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http), VendorCatalogDrafts(InMemoryVendorCatalogDraftStore(), scope))
            assertEquals(409, assertIs<ApiResult.Failure>(stored.saveProduct(scope.merchantId, reviewed)).error.statusCode)
            assertEquals(1, requests)
            assertEquals(409, assertIs<ApiResult.Failure>(stored.saveProduct(scope.merchantId, reviewed.copy(revision = null))).error.statusCode)
            assertEquals(1, requests)
        }
    }

    @Test
    fun committedEditWithLostReplyIsReconciledOnRelaunchWithoutAnotherPatch(): Unit = runBlocking {
        val storage = InMemoryVendorCatalogDraftStore()
        val requests = mutableListOf<HttpMethod>()
        var online = false
        val name = "Café préparé"
        val saved = active.replace("Café d’Agbalépédogan", name).replace("\"revision\":4", "\"revision\":5")
        val engine = MockEngine { request ->
            requests += request.method
            assertEquals(scope.merchantId, request.url.parameters["merchantId"])
            if (request.method == HttpMethod.Patch) {
                assertTrue(storage.read(scope)?.contains("\"expectedRevision\":4") == true)
                respond("{}", HttpStatusCode.BadGateway, headers)
            } else if (online) {
                respond("[$saved]", HttpStatusCode.OK, headers)
            } else {
                respond("{}", HttpStatusCode.ServiceUnavailable, headers)
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            fun repository(current: VendorCatalogDraftScope = scope) =
                NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http), VendorCatalogDrafts(storage, current))
            val edit = CatalogProduct("offer-a", name, priceCfa = 1500, merchantId = scope.merchantId, revision = 4)
            assertIs<ApiResult.Failure>(repository().saveProduct(scope.merchantId, edit))
            assertEquals(listOf(HttpMethod.Patch, HttpMethod.Get), requests)

            val restored = repository()
            assertIs<ApiResult.Success<Unit>>(restored.loadDrafts(scope.merchantId))
            assertEquals(name, restored.localDrafts(scope.merchantId).single().name)
            val anotherAccount = repository(scope.copy(accountId = "owner-b"))
            assertIs<ApiResult.Success<Unit>>(anotherAccount.loadDrafts(scope.merchantId))
            assertTrue(anotherAccount.localDrafts(scope.merchantId).isEmpty())

            online = true
            val current = assertIs<ApiResult.Success<List<CatalogProduct>>>(restored.listProducts(scope.merchantId)).value
            assertEquals(listOf("offer-a"), current.map { it.id })
            assertEquals(name, current.single().name)
            assertEquals(5L, current.single().revision)
            assertTrue(restored.localDrafts(scope.merchantId).isEmpty())
            assertEquals(listOf(HttpMethod.Patch, HttpMethod.Get, HttpMethod.Get), requests)
        }
    }

    @Test
    fun retryReadsConcurrentPriceBeforeItCanReplayTheReviewedEdit(): Unit = runBlocking {
        val storage = InMemoryVendorCatalogDraftStore()
        val requests = mutableListOf<HttpMethod>()
        val concurrent = active.replace("1500", "2800").replace("\"revision\":4", "\"revision\":5")
        val engine = MockEngine { request ->
            requests += request.method
            if (request.method == HttpMethod.Patch) respond("{}", HttpStatusCode.ServiceUnavailable, headers)
            else respond("[$concurrent]", HttpStatusCode.OK, headers)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            fun repository() = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http), VendorCatalogDrafts(storage, scope))
            val reviewed = CatalogProduct("offer-a", "Café local", priceCfa = 1510, merchantId = scope.merchantId, revision = 4)
            assertIs<ApiResult.Failure>(repository().saveProduct(scope.merchantId, reviewed))
            val restored = repository()
            val failed = assertIs<ApiResult.Failure>(restored.saveProduct(scope.merchantId, reviewed))
            assertEquals("catalog_product_stale", failed.error.code)
            assertEquals(1510, restored.localDrafts(scope.merchantId).single().priceCfa)
            assertEquals(listOf(HttpMethod.Patch, HttpMethod.Get, HttpMethod.Get), requests)
        }
    }
}
