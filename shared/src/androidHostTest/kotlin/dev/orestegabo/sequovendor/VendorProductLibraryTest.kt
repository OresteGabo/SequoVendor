package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryItem
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryItemUnavailable
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryOfferAlreadyLinked
import dev.orestegabo.sequovendor.core.catalog.ProductLibraryRequestInput
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftResult
import dev.orestegabo.sequovendor.core.catalog.isProductLibraryBarcode
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.model.CatalogDraftStep
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import dev.orestegabo.sequovendor.ui.catalog.displayOfferTitle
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
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorProductLibraryTest {
    private val baseUrl = "https://catalog.sequoservice.test"
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val item = """{"id":"water-six","name":"Water 6-pack","nameFr":"Eau lot de 6","category":"grocery","familyId":"ref-water","brand":"Example","packSummary":"500 mL × 6","barcode":"036000291452","status":"PUBLISHED"}"""

    @Test
    fun linkedDraftCreatesAnExactOfferAndLockedDetailsAreNotPatched(): Unit = runBlocking {
        fun response(revision: Int) = """{"id":"offer-1","merchantId":"shop-1","name":"Water 6-pack","productLibraryItemId":"water-six","productLibraryItem":$item,"revision":$revision,"kind":"GenericSealedItem","priceCfa":1300}"""
        var creates = 0
        val engine = MockEngine { request ->
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            when (request.method) {
                HttpMethod.Post -> {
                    assertEquals("/api/merchant/catalog/products", request.url.encodedPath)
                    assertEquals("water-six", body.getValue("productLibraryItemId").jsonPrimitive.content)
                    assertEquals(1300, body.getValue("basePriceCfa").jsonPrimitive.int)
                    assertTrue(body.getValue("outOfStock").jsonPrimitive.boolean)
                    assertNull(body["productReferenceId"])
                    assertNull(body["packageVolumeMl"])
                    val json = if (++creates == 1) response(5).replace("\"productLibraryItemId\":\"water-six\"", "\"productLibraryItemId\":\"water-single\"")
                    else response(5)
                    respond(json, HttpStatusCode.OK, headers)
                }
                HttpMethod.Patch -> {
                    assertEquals("/api/merchant/catalog/products/offer-1", request.url.encodedPath)
                    assertEquals("shop-1", request.url.parameters["merchantId"])
                    assertEquals(5, body.getValue("expectedRevision").jsonPrimitive.int)
                    assertEquals(1300, body.getValue("basePriceCfa").jsonPrimitive.int)
                    assertEquals("Please hand over the unopened pack.", body.getValue("optionHint").jsonPrimitive.content)
                    for (field in listOf("productLibraryItemId", "productReferenceId", "name", "category", "subcategory", "detail", "packageVolumeMl")) {
                        assertFalse(field in body)
                    }
                    respond(response(6), HttpStatusCode.OK, headers)
                }
                else -> error("Unexpected catalog method")
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { client ->
            val repo = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, client))
            val local = CatalogProduct("local-product-linked", "Water 6-pack", priceCfa = 1300,
                kind = CatalogProductKind.GenericSealedItem, syncState = CatalogProductSyncState.LOCAL_DRAFT,
                productLibraryItemId = "water-six", category = "grocery", packageVolumeMl = 500, outOfStock = true)
            val draft = assertIs<ApiResult.Success<*>>(repo.saveDraftLocally("shop-1", local))
            assertNotNull(draft.value)
            val savedDraft = repo.localDrafts("shop-1").single()
            assertEquals("water-six", savedDraft.productLibraryItemId)
            assertIs<ApiResult.Failure>(repo.saveProduct("shop-1", savedDraft.copy(status = local.status)))
            assertTrue(repo.localDrafts("shop-1").single().pendingCreate)
            val offer = assertIs<ApiResult.Success<VendorCatalogDraftResult>>(
                repo.retryCreate("shop-1", savedDraft.id),
            ).value.product
            assertEquals("offer-1", offer.id)
            assertEquals("water-six", offer.productLibraryItemId)
            assertEquals("Eau lot de 6", offer.productLibraryItem?.nameFr)
            assertFalse(offer.photoRequired)
            assertIs<ApiResult.Success<*>>(repo.saveProduct("shop-1", offer.copy(optionHint = "Please hand over the unopened pack.")))
        }
    }

    @Test
    fun librarySearchAndMissingRequestsUseExactPathsAndPreserveBarcode(): Unit = runBlocking {
        assertTrue("036000291452".isProductLibraryBarcode())
        assertFalse("036000291453".isProductLibraryBarcode())
        val requested = """{"id":"request-1","merchantId":"shop-1","name":"A different pack","status":"PENDING"}"""
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/catalog/packaged-items" -> {
                    assertEquals("036000291452", request.url.parameters["q"])
                    assertEquals("grocery", request.url.parameters["category"])
                    assertEquals("0", request.url.parameters["page"])
                    respond("""{"items":[$item],"page":0,"limit":20,"hasMore":true}""", HttpStatusCode.OK, headers)
                }
                "/api/merchant/catalog/packaged-item-requests" -> {
                    assertEquals("shop-1", request.url.parameters["merchantId"])
                    if (request.method == HttpMethod.Post) {
                        val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                        assertEquals("036000291452", body.getValue("barcode").jsonPrimitive.content)
                        assertEquals("request-local-1", body.getValue("idempotencyKey").jsonPrimitive.content)
                        respond(requested, HttpStatusCode.Created, headers)
                    } else respond("[$requested]", HttpStatusCode.OK, headers)
                }
                else -> error("Unexpected library endpoint")
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { client ->
            val api = CatalogApiClient(baseUrl, client)
            val results = api.packagedItems("036000291452", "grocery", 0)
            assertTrue(results.hasMore)
            assertEquals("water-six", results.items.single().id)
            assertEquals("ref-water", results.items.single().familyId)
            val request = api.requestPackagedItem("shop-1", ProductLibraryRequestInput(
                name = "A different pack", idempotencyKey = "request-local-1", barcode = "036000291452"))
            assertEquals("PENDING", request.status)
            assertEquals(request, api.packagedItemRequests("shop-1").single())
        }
    }

    @Test
    fun duplicatePackConflictReopensTheDraftWhileUnknownConflictsRemainPending(): Unit = runBlocking {
        var duplicate = true
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            val code = if (duplicate) ProductLibraryOfferAlreadyLinked else "catalog_create_conflict"
            respond("""{"code":"$code"}""", HttpStatusCode.Conflict, headers)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { client ->
            val repo = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, client))
            val local = CatalogProduct("local-product-linked", "Water 6-pack", priceCfa = 1300,
                kind = CatalogProductKind.GenericSealedItem, syncState = CatalogProductSyncState.LOCAL_DRAFT,
                productLibraryItemId = "water-six")
            val rejection = assertIs<ApiResult.Failure>(repo.saveProduct("shop-1", local))
            assertEquals(ProductLibraryOfferAlreadyLinked, rejection.error.code)
            assertFalse(repo.localDrafts("shop-1").single().pendingCreate)
            assertEquals("water-six", repo.localDrafts("shop-1").single().productLibraryItemId)

            duplicate = false
            assertIs<ApiResult.Failure>(repo.saveProduct("shop-1", local))
            assertTrue(repo.localDrafts("shop-1").single().pendingCreate)
        }
    }

    @Test
    fun unavailablePackRecoveryKeepsOfferDetailsAndAllowsAReplacement(): Unit = runBlocking {
        val initialPack = Json.decodeFromString<ProductLibraryItem>(item)
        val replacement = initialPack.copy(id = "water-twelve", packSummary = "500 mL × 12")
        var submissions = 0
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals(1300, body.getValue("basePriceCfa").jsonPrimitive.int)
            assertTrue(body.getValue("outOfStock").jsonPrimitive.boolean)
            assertEquals("Pickup at the counter", body.getValue("optionHint").jsonPrimitive.content)
            if (++submissions == 1) {
                assertEquals("water-six", body.getValue("productLibraryItemId").jsonPrimitive.content)
                respond("""{"code":"$ProductLibraryItemUnavailable"}""", HttpStatusCode.Conflict, headers)
            } else {
                assertEquals("water-twelve", body.getValue("productLibraryItemId").jsonPrimitive.content)
                respond("""{"id":"offer-1","merchantId":"shop-1","name":"Water","productLibraryItemId":"water-twelve","revision":1}""",
                    HttpStatusCode.OK, headers)
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { client ->
            val repo = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, client))
            val local = CatalogProduct("local-product-linked", "Water", priceCfa = 1300,
                kind = CatalogProductKind.GenericSealedItem, syncState = CatalogProductSyncState.LOCAL_DRAFT,
                productLibraryItemId = initialPack.id, productLibraryItem = initialPack,
                draftEditorStep = CatalogDraftStep.DELIVERY, optionHint = "Pickup at the counter", outOfStock = true)
            val rejection = assertIs<ApiResult.Failure>(repo.saveProduct("shop-1", local))
            assertEquals(ProductLibraryItemUnavailable, rejection.error.code)
            val draft = repo.localDrafts("shop-1").single()
            assertFalse(draft.pendingCreate)
            assertEquals(CatalogDraftStep.BASICS, draft.draftEditorStep)
            assertEquals(initialPack.id, draft.productLibraryItemId)
            assertNull(draft.productLibraryItem)
            assertEquals(1300, draft.priceCfa)
            assertTrue(draft.outOfStock)
            val saved = assertIs<ApiResult.Success<VendorCatalogDraftResult>>(repo.saveProduct("shop-1", draft.copy(
                status = CatalogProductStatus.ACTIVE, productLibraryItemId = replacement.id, productLibraryItem = replacement,
            )))
            assertEquals(replacement.id, saved.value.product.productLibraryItemId)
        }
    }

    @Test
    fun offerTitleDistinguishesPacksWithTheSameLocalizedName(): Unit {
        val one = ProductLibraryItem("water-single", "Water", nameFr = "Eau", brand = "Example", variant = "Nature",
            netQuantity = 1.5, netUnit = "L")
        val six = one.copy(id = "water-six", packCount = 6)
        assertEquals("Water · Example · Nature · 1.5 L", one.displayOfferTitle(AppLanguage.English))
        assertEquals("Eau · Example · Nature · 1,5 L × 6", six.displayOfferTitle(AppLanguage.French))
    }
}
