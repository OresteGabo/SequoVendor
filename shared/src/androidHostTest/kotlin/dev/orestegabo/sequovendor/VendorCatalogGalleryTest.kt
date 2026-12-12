package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogGalleryPreviewClient
import dev.orestegabo.sequovendor.core.catalog.CatalogProductGallery
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductKind
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class VendorCatalogGalleryTest {
    private val origin = "https://catalog.example"
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val product = CatalogProduct("bottle", "Gourde", merchantId = "shop-a", kind = CatalogProductKind.GenericSealedItem)
    private val gallery = """{"productId":"bottle","revision":4,"coverId":"b","images":[
        {"id":"b","publicUrl":"https://media.example/b.jpg","source":"GenericCatalogReference","moderationStatus":"Approved","catalogImageId":"approved-reference","cover":true,"coverEligible":true},
        {"id":"a","publicUrl":null,"source":"SequoManaged","moderationStatus":"NeedsReview"}
    ]}"""

    @Test
    fun gallerySendsReviewedOrderAndScopedRevisionAndReportsStaleWrites(): Unit = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        val engine = MockEngine { request ->
            requests += request.method
            assertEquals("/api/merchant/catalog/products/bottle/gallery", request.url.encodedPath)
            assertEquals("shop-a", request.url.parameters["merchantId"])
            if (request.method == HttpMethod.Get) {
                respond(gallery, HttpStatusCode.OK, jsonHeaders)
            } else {
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                assertEquals(4, body.getValue("expectedRevision").jsonPrimitive.int)
                assertEquals(listOf("a", "b"), body.getValue("imageIds").jsonArray.map { it.jsonPrimitive.content })
                assertEquals("a", body.getValue("coverId").jsonPrimitive.content)
                respond("""{"code":"catalog_gallery_stale"}""", HttpStatusCode.Conflict, jsonHeaders)
            }
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            val unauthorised = assertIs<ApiResult.Failure>(repository.gallery("shop-b", product))
            assertEquals(ApiFailureKind.PermissionDenied, unauthorised.error.kind)
            val saved = assertIs<ApiResult.Success<CatalogProductGallery>>(repository.gallery("shop-a", product)).value
            assertEquals(listOf("b", "a"), saved.images.map { it.id })
            assertNull(saved.images.last().publicUrl)
            val stale = assertIs<ApiResult.Failure>(repository.updateGallery("shop-a", product, saved.revision, listOf("a", "b"), "a"))
            assertEquals("catalog_gallery_stale", stale.error.code)
            assertEquals(409, stale.error.statusCode)
            assertEquals(listOf(HttpMethod.Get, HttpMethod.Put), requests)
        }
    }

    @Test
    fun genericReferenceIsSubmittedByApprovedIdAndReadBackFromTheGallery(): Unit = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        val engine = MockEngine { request ->
            requests += request.method
            if (request.method == HttpMethod.Post) {
                assertEquals("/api/merchant/catalog/products/bottle/photos", request.url.encodedPath)
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                assertEquals("shop-a", body.getValue("merchantId").jsonPrimitive.content)
                assertEquals("approved-reference", body.getValue("catalogImageId").jsonPrimitive.content)
                assertEquals("GenericCatalogReference", body.getValue("source").jsonPrimitive.content)
                assertEquals(3, body.getValue("expectedRevision").jsonPrimitive.int)
                assertNull(body["sourceUrl"])
                respond("{}", HttpStatusCode.OK, jsonHeaders)
            } else {
                assertEquals("/api/merchant/catalog/products/bottle/gallery", request.url.encodedPath)
                assertEquals("shop-a", request.url.parameters["merchantId"])
                respond(gallery, HttpStatusCode.OK, jsonHeaders)
            }
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            val confirmed = assertIs<ApiResult.Success<CatalogProductGallery>>(
                repository.selectGalleryReference("shop-a", product, 3, "approved-reference"),
            ).value
            assertEquals("b", confirmed.coverId)
            assertEquals(4L, confirmed.revision)
            assertEquals(listOf(HttpMethod.Post, HttpMethod.Get), requests)
        }
    }

    @Test
    fun droppedGalleryWritesReadTheScopedCoverBeforeReportingSuccess(): Unit = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        val engine = MockEngine { request ->
            requests += request.method
            if (request.method == HttpMethod.Get) {
                assertEquals("/api/merchant/catalog/products/bottle/gallery", request.url.encodedPath)
                assertEquals("shop-a", request.url.parameters["merchantId"])
                respond(gallery, HttpStatusCode.OK, jsonHeaders)
            } else {
                respond("{}", HttpStatusCode.GatewayTimeout, jsonHeaders)
            }
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(origin, http))
            val reordered = assertIs<ApiResult.Success<CatalogProductGallery>>(
                repository.updateGallery("shop-a", product, 3, listOf("b", "a"), "b"),
            ).value
            assertEquals(4L, reordered.revision)
            assertIs<ApiResult.Success<CatalogProductGallery>>(
                repository.selectGalleryReference("shop-a", product, 3, "approved-reference"),
            )
            val stale = assertIs<ApiResult.Failure>(
                repository.updateGallery("shop-a", product, 3, listOf("a", "b"), "a"),
            ).error
            assertEquals("catalog_gallery_stale", stale.code)
            assertEquals(listOf(HttpMethod.Put, HttpMethod.Get, HttpMethod.Post, HttpMethod.Get, HttpMethod.Put, HttpMethod.Get), requests)
        }
    }

    @Test
    fun approvedPublicPreviewsUseAnUnauthenticatedBoundedImageRead(): Unit = runBlocking {
        val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 1)
        val paths = mutableListOf<String>()
        val engine = MockEngine { request ->
            assertNull(request.headers[HttpHeaders.Authorization])
            assertNull(request.headers[HttpHeaders.Cookie])
            paths += request.url.encodedPath
            when (request.url.encodedPath) {
                "/redirect" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://other.example/image"))
                "/invalid" -> respond("<svg/>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/svg+xml"))
                else -> respond(jpeg, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/jpeg"))
            }
        }
        val client = CatalogGalleryPreviewClient(engine)
        try {
            assertNull(client.load("http://media.example/catalog.jpg"))
            assertNull(client.load("https://user@media.example/catalog.jpg"))
            assertContentEquals(jpeg, client.load("https://media.example/catalog.jpg"))
            assertNull(client.load("https://media.example/invalid"))
            assertFails { client.load("https://media.example/redirect") }
            assertEquals(listOf("/catalog.jpg", "/invalid", "/redirect"), paths)
        } finally {
            client.close()
        }
    }

    @Test
    fun storefrontPreviewReadsOnlyCanonicalRelativeImagePathsWithoutCredentials(): Unit = runBlocking {
        val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte())
        val productImage = "/api/catalog/products/product-1/image"
        val shopLogo = "/api/catalog/merchant-images/shop-1/logo/asset-1"
        val paths = mutableListOf<String>()
        val engine = MockEngine { request ->
            assertEquals("catalog.example", request.url.host)
            assertNull(request.headers[HttpHeaders.Authorization])
            paths += request.url.encodedPath
            respond(jpeg, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/jpeg"))
        }
        val client = CatalogGalleryPreviewClient(engine, catalogOrigin = origin)
        try {
            assertContentEquals(jpeg, client.load(productImage))
            assertContentEquals(jpeg, client.load(shopLogo))
            assertNull(client.load("/api/catalog/products/../image"))
            assertNull(client.load("/api/merchant/catalog/products/product-1/image"))
            assertNull(client.load("//catalog.example$shopLogo"))
            assertEquals(listOf(productImage, shopLogo), paths)
        } finally {
            client.close()
        }
    }
}
