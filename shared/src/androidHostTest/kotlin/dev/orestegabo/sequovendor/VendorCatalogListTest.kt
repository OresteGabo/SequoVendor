package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogListFilter
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogSnapshot
import dev.orestegabo.sequovendor.core.catalog.filterCatalogProducts
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.catalogCategoryLabel
import dev.orestegabo.sequovendor.feature.settings.catalogCategorySummary
import dev.orestegabo.sequovendor.model.CatalogFoodOption
import dev.orestegabo.sequovendor.model.CatalogFoodOptionGroup
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking

class VendorCatalogListTest {
    private val mango = CatalogProduct(
        id = "shared-name-a",
        name = "Mangue séchée",
        category = "grocery",
        imageUrl = "/fixture/cover",
        merchantReference = "SQ-MP-1234",
    )
    private val paused = mango.copy(
        id = "paused", status = CatalogProductStatus.INACTIVE, imageUrl = null, imageUrls = listOf("/fixture/gallery"),
    )
    private val draft = CatalogProduct(id = "local-product-draft", name = "Brouillon", status = CatalogProductStatus.DRAFT)

    @Test
    fun searchCombinesAccentsReferencesCategoryAndPublicationFilters() {
        val products = listOf(mango, paused, draft)
        assertEquals(listOf(mango), filterCatalogProducts(products, " MANGUE   sechée mp-1234 ", "grocery", CatalogListFilter.Active))
        assertEquals(listOf(paused), filterCatalogProducts(products, "séchée", null, CatalogListFilter.Inactive))
        assertEquals(listOf(draft), filterCatalogProducts(products, "", null, CatalogListFilter.Drafts))
        assertEquals(listOf(draft), filterCatalogProducts(products, "", null, CatalogListFilter.MissingPhoto))
        assertTrue(filterCatalogProducts(products, "mangue", "produce", CatalogListFilter.All).isEmpty())
    }

    @Test
    fun localizedCategorySearchUsesTheSavedCategoryCodeForFiltering() {
        val laptop = mango.copy(id = "laptop", name = "MacBook", category = "electronics", subcategory = "Laptop")
        val products = listOf(mango, laptop)

        listOf("electronique ordinateurs portables", "electronics laptop").forEach { query ->
            val matches = filterCatalogProducts(products, query, "electronics", CatalogListFilter.All) {
                catalogCategorySummary(it.category, it.subcategory, AppLanguage.French)
            }
            assertEquals(listOf(laptop), matches)
        }
    }

    @Test
    fun categoryLabelsFollowAppLanguageAndKeepUnrecognizedCatalogText() {
        assertEquals("Épicerie · Boissons", catalogCategorySummary("grocery", "Beverages", AppLanguage.French))
        assertEquals("Grocery · Beverages", catalogCategorySummary("grocery", "Beverages", AppLanguage.English))
        assertEquals("Mode · Vêtements", catalogCategorySummary("fashion", "Clothes", AppLanguage.French))
        assertEquals("Masques du Togo", catalogCategoryLabel("woodwork", AppLanguage.French, "Masques du Togo"))
        assertEquals("Mode · wax cousu main", catalogCategorySummary("fashion", "wax cousu main", AppLanguage.French))
        assertEquals("Mode · Laptop", catalogCategorySummary("fashion", "Laptop", AppLanguage.French))
        assertEquals("Chaussures", catalogCategorySummary("footwear", "Shoes", AppLanguage.French))
        assertEquals("Accessoires", catalogCategoryLabel("accessories", AppLanguage.French))
    }

    @Test
    fun onlyConfirmedOutOfStockOrUnavailableRequiredSelectionsMatchOutOfStock() {
        val choices = CatalogFoodOptionGroup(
            id = "size", name = "Taille", required = true, minSelections = 2,
            options = listOf(
                CatalogFoodOption("small", "Petit", available = false),
                CatalogFoodOption("medium", "Moyen"),
            ),
        )
        val unavailable = mango.copy(id = "no-valid-selection", foodOptionGroups = listOf(choices))
        val optional = mango.copy(id = "optional", foodOptionGroups = listOf(choices.copy(required = false, minSelections = 0)))
        val disabledGroup = mango.copy(id = "disabled-group", foodOptionGroups = listOf(choices.copy(active = false)))
        val soldOut = paused.copy(id = "sold-out", outOfStock = true)
        val legacyZero = mango.copy(id = "legacy-zero", stockCount = 0)
        val draftWithStock = draft.copy(id = "draft-stock", outOfStock = true)
        val products = listOf(mango, paused, draft, unavailable, optional, disabledGroup, soldOut, legacyZero, draftWithStock)

        assertEquals(listOf(unavailable, soldOut), filterCatalogProducts(products, "", null, CatalogListFilter.OutOfStock))
    }

    @Test
    fun failedRefreshKeepsConfirmedContentAndItsAgeAndAnAuthorizedLocalDraft() {
        val firstRead = Instant.parse("2026-11-09T12:00:00Z")
        val later = Instant.parse("2026-11-09T12:05:00Z")
        val confirmed = VendorCatalogSnapshot().refreshed(ApiResult.Success(listOf(mango)), emptyList(), firstRead)
        val offline = ApiFailure(ApiFailureKind.NetworkUnavailable)
        val kept = confirmed.refreshed(ApiResult.Failure(offline), listOf(draft), later)
        assertEquals(listOf(mango, draft), kept.products)
        assertEquals(firstRead, kept.lastLoadedAt)
        assertEquals(offline, kept.readFailure)

        val revoked = kept.refreshed(ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied)), listOf(draft), later)
        assertTrue(revoked.products.isEmpty())
        assertNull(revoked.lastLoadedAt)

        val emptyShop = VendorCatalogSnapshot().refreshed(ApiResult.Success(emptyList()), emptyList(), later)
        assertTrue(emptyShop.products.isEmpty())
        assertNull(emptyShop.readFailure)
        assertEquals(later, emptyShop.lastLoadedAt)
    }

    @Test
    fun authenticatedScopedReadsIncludeUnpublishedAndRejectMixedMerchantResponses(): Unit = runBlocking {
        val baseUrl = "https://catalog.sequoservice.test"
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/merchant/catalog/products", request.url.encodedPath)
            assertEquals("Bearer fixture", request.headers[HttpHeaders.Authorization])
            val merchantId = request.url.parameters["merchantId"]
            val response = when (merchantId) {
                "merchant-new" -> "[]"
                "merchant-a" -> """[{"id":"a","merchantId":"merchant-a","name":"Mangue","status":"INACTIVE","priceCfa":750,"merchantReference":"A-1"}]"""
                "merchant-b" -> """[{"id":"b","merchantId":"merchant-b","name":"Mangue","status":"ARCHIVED","priceCfa":950}]"""
                "merchant-mixed" -> """[{"id":"bad","merchantId":"merchant-b","name":"Mangue"}]"""
                else -> error("Expected an explicitly scoped request, received $merchantId")
            }
            respond(response, HttpStatusCode.OK, jsonHeaders)
        }
        createSequoVendorHttpClient(baseUrl, accessTokenProvider = { "fixture" }, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val foreignDraft = repository.saveDraftLocally("merchant-b", draft.copy(merchantId = "merchant-a"))
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<ApiResult.Failure>(foreignDraft).error.kind)
            repository.saveDraftLocally("merchant-a", draft)
            val a = assertIs<ApiResult.Success<List<CatalogProduct>>>(repository.listProducts("merchant-a")).value
            assertEquals(listOf("a", draft.id), a.map { it.id })
            assertEquals(CatalogProductStatus.INACTIVE, a.first().status)
            assertEquals("A-1", a.first().merchantReference)
            val b = assertIs<ApiResult.Success<List<CatalogProduct>>>(repository.listProducts("merchant-b")).value.single()
            assertEquals("b", b.id)
            assertEquals(950, b.priceCfa)
            assertEquals(CatalogProductStatus.ARCHIVED, b.status)
            assertTrue(assertIs<ApiResult.Success<List<CatalogProduct>>>(repository.listProducts("merchant-new")).value.isEmpty())
            assertIs<ApiResult.Failure>(repository.listProducts("merchant-mixed"))
        }
    }
}
