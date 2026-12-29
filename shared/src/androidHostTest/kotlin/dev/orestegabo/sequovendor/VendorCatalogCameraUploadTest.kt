package dev.orestegabo.sequovendor

import com.sun.net.httpserver.HttpServer
import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.CatalogCameraUploadTarget
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.requiresNewCatalogCapture
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.VendorWorkspaceRequestPolicy
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.ui.catalog.CatalogCameraMaxJpegBytes
import dev.orestegabo.sequovendor.ui.catalog.compactCatalogCameraJpeg
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking

class VendorCatalogCameraUploadTest {
    private val baseUrl = "https://catalog.sequoservice.test"
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val capturedAt = Instant.parse("2026-11-09T12:00:00Z")
    private val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 1)
    private val original = CatalogProduct(
        "product-a", "Mangue", merchantId = "shop-a", revision = 7,
        imageUrl = "/api/catalog/products/product-a/image", cameraVerified = true,
        capturedAtLabel = "2026-11-09T11:50:00Z",
    )
    private val confirmed = """{"id":"product-a","merchantId":"shop-a","name":"Mangue","revision":8,
        "imageUrl":"/api/catalog/products/product-a/image","cameraVerified":true,"capturedAtLabel":"$capturedAt"}"""

    @Test
    fun compressionReducesResolutionWhenQualityAloneCannotFitTheUploadBudget() {
        val attempts = mutableListOf<Pair<Int, Int>>()
        val released = mutableListOf<Int>()
        val jpeg = compactCatalogCameraJpeg(
            sourceEdge = 4032,
            render = { it },
            release = { released += it },
            encode = { edge, quality ->
                attempts += edge to quality
                if (edge == 1440 && quality == 76) CatalogCameraMaxJpegBytes else CatalogCameraMaxJpegBytes + 1
            },
            sizeInBytes = Int::toLong,
        )

        assertEquals(1024 * 1024, jpeg)
        assertEquals(listOf(1920 to 88, 1920 to 76, 1920 to 64, 1440 to 88, 1440 to 76), attempts)
        assertEquals(listOf(1920, 1440), released)
    }

    @Test
    fun compressionLeavesSmallCapturesAtTheirOriginalSizeAndRejectsOversizeResults() {
        val frames = mutableListOf<Int>()
        val jpeg = compactCatalogCameraJpeg(
            sourceEdge = 640,
            render = { frames.add(it) },
            encode = { _, _ -> CatalogCameraMaxJpegBytes + 1 },
            sizeInBytes = Int::toLong,
        )

        assertEquals(null, jpeg)
        assertEquals(listOf(640), frames)
    }

    @Test
    fun droppedUploadResponseUsesIndependentMerchantReadback(): Unit = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        val engine = MockEngine { request ->
            requests += request.method
            assertEquals("shop-a", request.url.parameters["merchantId"])
            when (request.method) {
                HttpMethod.Post -> {
                    assertEquals(capturedAt.toString(), request.url.parameters["capturedAt"])
                    assertEquals("7", request.url.parameters["expectedRevision"])
                    respond("{}", HttpStatusCode.BadGateway, jsonHeaders)
                }
                HttpMethod.Get -> respond("[$confirmed]", HttpStatusCode.OK, jsonHeaders)
                else -> error("Unexpected camera request")
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val result = repository.attachCameraPhoto("shop-a", original, jpeg, "device-a", capturedAt, 7)
            val saved = assertIs<ApiResult.Success<CatalogProduct>>(result).value
            assertEquals(listOf(HttpMethod.Post, HttpMethod.Get), requests)
            assertEquals(8L, saved.revision)
            assertEquals(capturedAt.toString(), saved.capturedAtLabel)
        }
    }

    @Test
    fun aSuccessfulPostStillRequiresTheSameConfirmedCapture(): Unit = runBlocking {
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                respond(confirmed, HttpStatusCode.OK, jsonHeaders)
            } else {
                respond("[${confirmed.replace(capturedAt.toString(), "2026-11-09T12:00:01Z")}]", HttpStatusCode.OK, jsonHeaders)
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val failure = assertIs<ApiResult.Failure>(
                repository.attachCameraPhoto("shop-a", original, jpeg, "device-a", capturedAt, 7),
            ).error
            assertEquals("camera_photo_conflict", failure.code)
            assertTrue(failure.requiresNewCatalogCapture())
        }
    }

    @Test
    fun storageFailureKeepsTheOriginalAndScopedPreviewReadsItsBytes(): Unit = runBlocking {
        val engine = MockEngine { request ->
            assertEquals("shop-a", request.url.parameters["merchantId"])
            when (request.method) {
                HttpMethod.Post -> respond("""{"code":"camera_storage_unavailable"}""", HttpStatusCode.ServiceUnavailable, jsonHeaders)
                HttpMethod.Get -> {
                    assertEquals("/api/merchant/catalog/products/product-a/image", request.url.encodedPath)
                    respond(jpeg, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/jpeg"))
                }
                else -> error("Unexpected camera request")
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val failed = assertIs<ApiResult.Failure>(
                repository.attachCameraPhoto("shop-a", original, jpeg, "device-a", capturedAt, 7),
            ).error
            assertEquals(ApiFailureKind.ServerUnavailable, failed.kind)
            assertEquals("camera_storage_unavailable", failed.code)
            assertFalse(failed.requiresNewCatalogCapture())
            val originalBytes = assertIs<ApiResult.Success<ByteArray>>(repository.confirmedPhoto("shop-a", original)).value
            assertContentEquals(jpeg, originalBytes)
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<ApiResult.Failure>(
                repository.confirmedPhoto("another-shop", original),
            ).error.kind)
        }
    }

    @Test
    fun partialUploadLeavesPreviousPhotoAndRetryKeepsCaptureIdentity(): Unit = runBlocking {
        val requests = mutableListOf<HttpMethod>()
        var uploads = 0
        val previous = confirmed.replace("\"revision\":8", "\"revision\":7")
            .replace(capturedAt.toString(), requireNotNull(original.capturedAtLabel))
        val engine = MockEngine { request ->
            requests += request.method
            assertEquals("shop-a", request.url.parameters["merchantId"])
            if (request.method == HttpMethod.Post) {
                assertEquals("7", request.url.parameters["expectedRevision"])
                assertEquals(capturedAt.toString(), request.url.parameters["capturedAt"])
                if (++uploads == 1) respond("{}", HttpStatusCode.GatewayTimeout, jsonHeaders)
                else respond(confirmed, HttpStatusCode.OK, jsonHeaders)
            } else {
                respond(if (uploads == 1) "[$previous]" else "[$confirmed]", HttpStatusCode.OK, jsonHeaders)
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val interrupted = assertIs<ApiResult.Failure>(
                repository.attachCameraPhoto("shop-a", original, jpeg, "device-a", capturedAt, 7),
            )
            assertFalse(interrupted.error.requiresNewCatalogCapture())
            val resumed = assertIs<ApiResult.Success<CatalogProduct>>(
                repository.attachCameraPhoto("shop-a", original, jpeg, "device-a", capturedAt, 7),
            )
            assertEquals(8L, resumed.value.revision)
            assertEquals(capturedAt.toString(), resumed.value.capturedAtLabel)
            assertEquals(listOf(HttpMethod.Post, HttpMethod.Get, HttpMethod.Post, HttpMethod.Get), requests)
        }
    }

    @Test
    fun supplementalCaptureConfirmsItsOwnGalleryEntryAfterDroppedResponse(): Unit = runBlocking {
        val addedAt = Instant.parse("2026-11-09T12:00:00.123456789Z")
        val cover = requireNotNull(original.imageUrl)
        val imageId = "11111111-1111-4111-8111-111111111111"
        val supplemental = "/api/catalog/products/product-a/gallery/$imageId/image"
        val gallery = """{"productId":"product-a","revision":8,"coverId":"primary","images":[
            {"id":"primary","source":"LiveCamera","moderationStatus":"Approved","publicUrl":"$cover",
             "cover":true,"cameraVerified":true,"capturedAt":"${original.capturedAtLabel}"},
            {"id":"catalog:$imageId","source":"LiveCamera","moderationStatus":"Approved","publicUrl":"$supplemental",
             "cameraVerified":true,"capturedAt":"$addedAt"}
        ]}"""
        val products = """[{"id":"product-a","merchantId":"shop-a","name":"Mangue","revision":9,
            "imageUrl":"$cover","cameraVerified":true,"capturedAtLabel":"${original.capturedAtLabel}",
            "imageUrls":["$cover","$supplemental"]}]"""
        val paths = mutableListOf<String>()
        val uploadPath = "/api/merchant/catalog/products/product-a/gallery/photos/camera"
        val galleryPath = "/api/merchant/catalog/products/product-a/gallery"
        val productsPath = "/api/merchant/catalog/products"
        val previewPath = "$galleryPath/$imageId/image"
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            paths += path
            assertEquals("shop-a", request.url.parameters["merchantId"])
            when (path) {
                uploadPath -> {
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals(addedAt.toString(), request.url.parameters["capturedAt"])
                    assertEquals("device-a", request.url.parameters["deviceId"])
                    assertEquals("7", request.url.parameters["expectedRevision"])
                    respond("{}", HttpStatusCode.BadGateway, jsonHeaders)
                }
                galleryPath -> respond(gallery, HttpStatusCode.OK, jsonHeaders)
                productsPath -> respond(products, HttpStatusCode.OK, jsonHeaders)
                previewPath -> respond(jpeg, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/jpeg"))
                else -> error("Unexpected catalog request $path")
            }
        }
        createSequoVendorHttpClient(baseUrl, engine = engine).use { http ->
            val repository = NetworkVendorCatalogRepository(CatalogApiClient(baseUrl, http))
            val saved = assertIs<ApiResult.Success<CatalogProduct>>(
                repository.attachCameraPhoto(
                    "shop-a", original, jpeg, "device-a", addedAt, 7, CatalogCameraUploadTarget.Gallery,
                ),
            ).value
            assertEquals(cover, saved.imageUrl)
            assertEquals(original.capturedAtLabel, saved.capturedAtLabel)
            assertEquals(listOf(cover, supplemental), saved.imageUrls)
            val photo = assertIs<ApiResult.Success<ByteArray>>(
                repository.confirmedPhoto("shop-a", saved, supplemental),
            ).value
            assertContentEquals(jpeg, photo)
            val unauthorized = assertIs<ApiResult.Failure>(
                repository.confirmedPhoto("another-shop", saved, supplemental),
            )
            assertEquals(ApiFailureKind.PermissionDenied, unauthorized.error.kind)
            assertEquals(listOf(uploadPath, galleryPath, productsPath, previewPath), paths)
        }
    }

    @Test
    fun nativeSizedMultipartSurvivesWorkspaceAccessRefresh(): Unit = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val uploadedLength = AtomicInteger()
        val transferred = AtomicLong()
        val reportedTotal = AtomicLong()
        val requests = AtomicInteger()
        val upload = ByteArray(384 * 1024) { (it % 256).toByte() }
        server.createContext("/api/merchant/catalog/products/product-a/photos/camera") { request ->
            request.use {
                uploadedLength.set(request.requestBody.readBytes().size)
                val refreshed = request.requestHeaders.getFirst("Authorization") == "Bearer fixture-refreshed"
                requests.incrementAndGet()
                val json = (if (refreshed) confirmed else "{}").encodeToByteArray()
                request.responseHeaders.set("Content-Type", "application/json")
                request.sendResponseHeaders(if (refreshed) 200 else 401, json.size.toLong())
                request.responseBody.write(json)
            }
        }
        server.start()
        try {
            val localUrl = "http://127.0.0.1:${server.address.port}"
            var token = "fixture-expired"
            createSequoVendorHttpClient(
                localUrl,
                accessTokenProvider = { token },
                refreshAccessToken = { token = "fixture-refreshed"; true },
                workspace = VendorWorkspaceRequestPolicy("shop-a", { true }, {}),
            ).use { http ->
                val result = CatalogApiClient(localUrl, http).uploadCameraPhoto(
                    "shop-a", original, upload, "device-a", capturedAt,
                    onProgress = { progress ->
                        transferred.set(progress.sentBytes)
                        reportedTotal.set(progress.totalBytes ?: 0)
                    },
                )
                assertEquals(8L, result.revision)
                assertEquals(2, requests.get())
                assertTrue(uploadedLength.get() > upload.size)
                assertEquals(uploadedLength.get().toLong(), transferred.get())
                assertEquals(uploadedLength.get().toLong(), reportedTotal.get())
            }
        } finally {
            server.stop(0)
        }
    }
}
