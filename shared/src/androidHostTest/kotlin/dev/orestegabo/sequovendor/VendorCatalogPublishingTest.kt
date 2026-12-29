package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogDraftState
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.toManageCatalogProductRequest
import dev.orestegabo.sequovendor.core.catalog.toPatchCatalogProductRequest
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.safeApiCall
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductKind
import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.CatalogProductSyncState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class VendorCatalogPublishingTest {
    private val baseUrl = "https://catalog.sequoservice.test"
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val active = """{"id":"server-product","merchantId":"merchant-1","name":"Mango","priceCfa":750,"detail":"Fresh mango"}"""

    @Test
    fun sharedTaxonomyProvidesLocalizedChoicesAndProductPolicies() = runBlocking {
        val engine = MockEngine { request ->
            assertEquals("/api/catalog/taxonomy", request.url.encodedPath)
            respond("""{"version":1,"categories":[{"key":"food","title":"Food","titleFr":"Restauration",
                "allowedKinds":["SellerSpecific"],"allowsFoodOptions":true,"allowsMeasurement":false,"allowsPacks":false,
                "subcategories":[{"key":"hot-meals","title":"Hot meals","titleFr":"Plats chauds"}]}]}""",
                HttpStatusCode.OK, jsonHeaders)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val food = CatalogApiClient(baseUrl, http).taxonomyCategories().single()
            assertEquals("Restauration", food.displayTitle(french = true))
            assertEquals("Plats chauds", food.subcategories.single().displayTitle(french = true))
            assertEquals(listOf(CatalogProductKind.SellerSpecific), food.allowedKinds)
            assertTrue(food.allowsFoodOptions)
            assertFalse(food.allowsMeasurement)
            assertFalse(food.allowsPacks)
        }
    }

    @Test
    fun explicitClassificationAndPackDoNotRewriteLegacyDrafts() {
        val legacy = Json.decodeFromString<CatalogProduct>(
            """{"id":"legacy","name":"Old sandals","category":"Fashion","subcategory":"Shoes","revision":4}""",
        )
        val unchanged = legacy.toPatchCatalogProductRequest()
        assertEquals("Fashion", unchanged.category)
        assertEquals("Shoes", unchanged.subcategory)
        assertNull(unchanged.taxonomyVersion)
        assertTrue("packQuantity" !in unchanged.clearFields)

        val reviewed = legacy.copy(category = "footwear", subcategory = "sandals", taxonomyReviewed = true, packQuantity = 6)
        assertEquals(1, reviewed.toManageCatalogProductRequest("shop").taxonomyVersion)
        val changed = reviewed.toPatchCatalogProductRequest()
        assertEquals("sandals", changed.subcategory)
        assertEquals(1, changed.taxonomyVersion)
        assertEquals(6, changed.packQuantity)
        assertTrue("packQuantity" in reviewed.copy(packQuantity = null, packQuantityCleared = true)
            .toPatchCatalogProductRequest().clearFields)
    }

    @Test
    fun publishErrorsRetainOnlyKnownCatalogCodesAndReasons() = runBlocking {
        val engine = MockEngine {
            respond("""{"code":"catalog_publication_blocked","message":"internal diagnostic",
                "details":{"reason":"OPTIONS","record":"private-id"}}""", HttpStatusCode.BadRequest, jsonHeaders)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val failure = assertIs<ApiResult.Failure>(safeApiCall { CatalogApiClient(baseUrl, http).categories() }).error
            assertEquals("catalog_publication_blocked", failure.code)
            assertEquals("OPTIONS", failure.reason)
            assertFalse(failure.toString().contains("internal diagnostic"))
            assertFalse(failure.toString().contains("private-id"))
        }
    }

    @Test
    fun merchantPolicyPreservesTheFloorOnToggleAndClearsItOnlyOnRequest(): Unit = runBlocking {
        val savedWithFloor = active.dropLast(1) + ""","revision":4,"bargainingEnabled":true,"bargainFloorCfa":500}"""
        val writes = mutableListOf<JsonObject>()
        val engine = MockEngine { request ->
            when (request.method) {
                HttpMethod.Post -> {
                    assertEquals("/api/merchant/catalog/products", request.url.encodedPath)
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    assertEquals("merchant-1", body.getValue("merchantId").jsonPrimitive.content)
                    assertTrue(body.getValue("bargainingEnabled").jsonPrimitive.boolean)
                    assertEquals(500, body.getValue("bargainFloorCfa").jsonPrimitive.int)
                    respond(savedWithFloor, HttpStatusCode.OK, jsonHeaders)
                }
                HttpMethod.Patch -> {
                    assertEquals("/api/merchant/catalog/products/server-product", request.url.encodedPath)
                    assertEquals("merchant-1", request.url.parameters["merchantId"])
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    writes += body
                    val floor = body["bargainFloorCfa"]?.jsonPrimitive?.int
                    val revision = body.getValue("expectedRevision").jsonPrimitive.int + 1
                    val policy = body["bargainingEnabled"]?.jsonPrimitive?.boolean ?: false
                    val fields = ""","revision":$revision,"bargainingEnabled":$policy""" +
                        if (floor != null) ""","bargainFloorCfa":$floor""" else ""
                    respond(active.dropLast(1) + fields + "}", HttpStatusCode.OK, jsonHeaders)
                }
                else -> error("Unexpected catalog method")
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val api = CatalogApiClient(baseUrl, http)
            val saved = api.createMerchantProduct("merchant-1", CatalogProduct(
                "local-product-policy", "Mango", priceCfa = 750, bargainingEnabled = true, bargainFloorCfa = 500,
            ))
            assertEquals(500, saved.bargainFloorCfa)

            val disabled = api.updateMerchantProduct(saved.copy(bargainingEnabled = false))
            assertFalse(disabled.bargainingEnabled)
            assertEquals(500, disabled.bargainFloorCfa)
            assertEquals(4, writes[0].getValue("expectedRevision").jsonPrimitive.int)
            assertFalse(writes[0].getValue("bargainingEnabled").jsonPrimitive.boolean)
            assertTrue(writes[0].getValue("clearFields").jsonArray.none { it.jsonPrimitive.content == "bargainFloorCfa" })

            val cleared = api.updateMerchantProduct(disabled.copy(bargainFloorCfa = null, bargainFloorCleared = true))
            assertNull(cleared.bargainFloorCfa)
            assertFalse(cleared.bargainFloorCleared)
            assertEquals(5, writes[1].getValue("expectedRevision").jsonPrimitive.int)
            assertNull(writes[1]["bargainFloorCfa"])
            assertTrue(writes[1].getValue("clearFields").jsonArray.any { it.jsonPrimitive.content == "bargainFloorCfa" })

            val olderDraft = Json.decodeFromString<CatalogProduct>(
                """{"id":"server-product","merchantId":"merchant-1","name":"Mango","revision":6}""",
            )
            api.updateMerchantProduct(olderDraft)
            assertNull(writes[2]["bargainFloorCfa"])
            assertTrue(writes[2].getValue("clearFields").jsonArray.none { it.jsonPrimitive.content == "bargainFloorCfa" })
        }
    }

    @Test
    fun essentialsUseTheSharedCatalogWithoutCreatingSellerOffers() = runBlocking {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/catalog/product-references/essentials", request.url.encodedPath)
            respond("""[{"id":"ref-milk","name":"Lait","category":"grocery","aliases":["milk"],"essential":true}]""", HttpStatusCode.OK, jsonHeaders)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val reference = CatalogApiClient(baseUrl, http).essentialProducts().single()
            assertEquals("ref-milk", reference.id)
            assertEquals("Lait", reference.name)
        }
    }

    @Test
    fun sharedSuggestionsAndExplicitLinksSurviveCreateEditAndUnlink() = runBlocking {
        val reference = dev.orestegabo.sequovendor.core.catalog.CatalogProductReference("ref-milk", "Lait", "grocery", listOf("milk"))
        val response = active.dropLast(1) + """, "productReference":{"id":"ref-milk","name":"Lait","category":"grocery","aliases":["milk"]}}"""
        val sent = mutableListOf<String>()
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Get) {
                assertEquals("/api/catalog/product-references", request.url.encodedPath)
                assertEquals("lai", request.url.parameters["q"])
                assertEquals("6", request.url.parameters["limit"])
                respond("""[{"id":"ref-milk","name":"Lait","category":"grocery","aliases":["milk"]}]""", HttpStatusCode.OK, jsonHeaders)
            } else {
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                sent += body.getValue("productReferenceId").jsonPrimitive.content
                respond(response, HttpStatusCode.OK, jsonHeaders)
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val api = CatalogApiClient(baseUrl, http)
            assertEquals(reference, api.productSuggestions("lai").single())
            val product = CatalogProduct("local-product-ref", "Brand A 1 L", priceCfa = 1200, productReference = reference)
            assertEquals(reference, api.createMerchantProduct("merchant-1", product).productReference)
            api.updateMerchantProduct(product.copy(id = "server-product", merchantId = "merchant-1"))
            api.updateMerchantProduct(product.copy(id = "server-product", merchantId = "merchant-1", productReference = null, sharedReferenceCleared = true))
            assertEquals(listOf("ref-milk", "ref-milk", ""), sent)
        }
    }

    @Test
    fun catalogDeliveryDetailsRoundTripThroughCreateAndPatch() = runBlocking {
        val engine = MockEngine { request ->
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            val weightGrams = body.getValue("unitDeliveryWeightGrams").jsonPrimitive.int
            val bulky = body.getValue("bulky").jsonPrimitive.boolean
            when (request.method) {
                HttpMethod.Post -> {
                    assertEquals("/api/merchant/catalog/products", request.url.encodedPath)
                    assertEquals(26_000, weightGrams)
                    assertTrue(bulky)
                }
                HttpMethod.Patch -> {
                    assertEquals("/api/merchant/catalog/products/server-product", request.url.encodedPath)
                    assertEquals("merchant-1", request.url.parameters["merchantId"])
                    assertEquals(24_000, weightGrams)
                    assertEquals(false, bulky)
                }
                else -> error("Unexpected catalog request ${request.method}")
            }
            respond(
                active.dropLast(1) + ""","unitDeliveryWeightGrams":$weightGrams,"bulky":$bulky}""",
                HttpStatusCode.OK, jsonHeaders,
            )
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val api = CatalogApiClient(baseUrl, http)
            val draft = CatalogProduct("local-product-weight", "Mango", unitDeliveryWeightGrams = 26_000, bulky = true)
            val created = api.createMerchantProduct("merchant-1", draft)
            assertEquals(26_000, created.unitDeliveryWeightGrams)
            assertTrue(created.bulky)
            val updated = api.updateMerchantProduct(created.copy(unitDeliveryWeightGrams = 24_000, bulky = false))
            assertEquals(24_000, updated.unitDeliveryWeightGrams)
            assertEquals(false, updated.bulky)
        }
    }

    @Test
    fun optionSaveCarriesStableIdsReviewedRevisionAndExplicitGroupType() = runBlocking {
        val json = """{"expectedRevision":9,"groups":[{"id":"side","name":"Side","type":"PREPARATION","minChoices":1,"options":[{"id":"plantain","name":"Plantain","priceDeltaCfa":500,"active":false}]}]}"""
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("/api/merchant/catalog/products/server-product/customizations", request.url.encodedPath)
            assertEquals("merchant-1", request.url.parameters["merchantId"])
            assertEquals(Json.parseToJsonElement(json), Json.parseToJsonElement((request.body as TextContent).text))
            respond(
                Json.parseToJsonElement(json).jsonObject.getValue("groups").toString(), HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType to listOf("application/json"), "X-Catalog-Revision" to listOf("10")),
            )
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val groups = listOf(CatalogFoodOptionGroup("side", "Side", required = true,
                options = listOf(CatalogFoodOption("plantain", "Plantain", 500, false))))
            val saved = CatalogApiClient(baseUrl, http).saveOptions("merchant-1", "server-product", 9, groups)
            assertEquals(groups, saved.groups)
            assertEquals(10L, saved.revision)
        }
    }

    @Test
    fun cameraUploadUsesMerchantScopedMultipartAndReadsSavedImage() = runBlocking {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/merchant/catalog/products/server-product/photos/camera", request.url.encodedPath)
            assertEquals("merchant-1", request.url.parameters["merchantId"])
            assertEquals("fixture-device", request.url.parameters["deviceId"])
            assertEquals("2026-11-09T12:00:00Z", request.url.parameters["capturedAt"])
            assertEquals("4", request.url.parameters["expectedRevision"])
            assertEquals("Bearer vendor-fixture", request.headers[HttpHeaders.Authorization])
            val multipart = assertIs<MultiPartFormDataContent>(request.body)
            assertTrue(multipart.contentType.toString().startsWith("multipart/form-data;"))
            request.headers[HttpHeaders.ContentType]?.let {
                assertEquals(multipart.contentType.toString(), it)
            }
            respond(
                active.dropLast(1) + ""","imageUrl":"/api/catalog/products/server-product/image","cameraVerified":true}""",
                HttpStatusCode.OK, jsonHeaders,
            )
        }
        createSequoVendorHttpClient(baseUrl, accessTokenProvider = { "vendor-fixture" }, engine = engine).use { http ->
            val product = CatalogApiClient(baseUrl, http).uploadCameraPhoto(
                "merchant-1", CatalogProduct("server-product", "Mango", revision = 4), byteArrayOf(1, 2), "fixture-device",
                Instant.parse("2026-11-09T12:00:00Z"),
            )
            assertEquals("/api/catalog/products/server-product/image", product.imageUrl)
            assertTrue(product.cameraVerified)
        }
    }

    @Test
    fun failedCreateRemainsUnconfirmedAndRetryReusesKey() = runBlocking {
        val keys = mutableListOf<String>()
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Get) {
                respond("[]", HttpStatusCode.OK, jsonHeaders)
            } else {
                assertEquals(HttpMethod.Post, request.method)
                assertEquals("/api/merchant/catalog/products", request.url.encodedPath)
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                keys += body.getValue("idempotencyKey").jsonPrimitive.content
                if (keys.size == 1) respond("{}", HttpStatusCode.ServiceUnavailable, jsonHeaders)
                else respond(active, HttpStatusCode.OK, jsonHeaders)
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val draft = CatalogProduct(
                id = "local-product-stable-retry",
                name = "Mango",
                priceCfa = 750,
                detail = "Fresh mango",
                syncState = CatalogProductSyncState.LOCAL_DRAFT,
            )
            val failed = assertIs<ApiResult.Failure>(repository.saveProduct("merchant-1", draft))
            assertEquals(ApiFailureKind.ServerUnavailable, failed.error.kind)
            val pending = assertIs<ApiResult.Success<List<CatalogProduct>>>(repository.listProducts("merchant-1")).value.single()
            assertEquals(draft.name, pending.name)
            assertTrue(pending.pendingCreate)

            val retried = repository.saveProduct("merchant-1", draft)
            assertIs<ApiResult.Success<dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftResult>>(retried)
            assertEquals(CatalogDraftState.SERVER_SYNCED, retried.value.state)
            assertEquals("server-product", retried.value.product.id)
            assertEquals(listOf(draft.id, draft.id), keys)
        }
    }

    @Test
    fun editsSendAvailabilityAndBargainingInOneScopedPatch() = runBlocking {
        val statuses = mutableListOf<String>()
        val bargainingSettings = mutableListOf<Boolean>()
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Patch, request.method)
            assertEquals("/api/merchant/catalog/products/server-product", request.url.encodedPath)
            assertEquals("merchant-1", request.url.parameters["merchantId"])
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals(7, body.getValue("expectedRevision").jsonPrimitive.int)
            val status = body.getValue("status").jsonPrimitive.content
            statuses += status
            val bargainingEnabled = body.getValue("bargainingEnabled").jsonPrimitive.boolean
            bargainingSettings += bargainingEnabled
            assertEquals("Updated description", body.getValue("detail").jsonPrimitive.content)
            respond(active.dropLast(1) + ""","status":"$status","bargainingEnabled":$bargainingEnabled}""", HttpStatusCode.OK, jsonHeaders)
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val edit = CatalogProduct("server-product", "Mango", detail = "Updated description", revision = 7)
            assertIs<ApiResult.Success<*>>(repository.saveProduct("merchant-1", edit.copy(status = CatalogProductStatus.PAUSED)))
            val enabled = assertIs<ApiResult.Success<dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftResult>>(
                repository.saveProduct("merchant-1", edit.copy(bargainingEnabled = true))
            )
            assertTrue(enabled.value.product.bargainingEnabled)
            assertEquals(listOf("INACTIVE", "ACTIVE"), statuses)
            assertEquals(listOf(false, true), bargainingSettings)
        }
    }
}
