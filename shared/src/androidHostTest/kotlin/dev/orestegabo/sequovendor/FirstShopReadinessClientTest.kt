package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.FirstShopReadiness
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadinessClient
import dev.orestegabo.sequovendor.ui.dashboard.FirstShopNextStep
import dev.orestegabo.sequovendor.ui.dashboard.ShopOrderingStatus
import dev.orestegabo.sequovendor.ui.dashboard.dashboardNextStep
import dev.orestegabo.sequovendor.ui.dashboard.shopOrderingStatus
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FirstShopReadinessClientTest {
    private val origin = "https://catalog.example"

    @Test
    fun keepsUnpublishedOffersSeparateFromTheVerifiedPublicPreview(): Unit = runBlocking {
        val responses = ArrayDeque(listOf(
            """{"merchantId":"shop-1","publicReference":"SHP-123","approvalStatus":"APPROVED",
                "storefrontProfileConfigured":true,"storeConfigured":true,"storeStatus":"OPEN","canAcceptOrders":true,
                "requirements":["FIRST_PRODUCT_NOT_PUBLISHED"],"storefront":null,"products":[
                    {"productId":"offer-1","publicReference":"P-123","name":"Sac","status":"INACTIVE",
                     "photoRequired":true,"requirements":["CAMERA_PHOTO_REQUIRED","NOT_PUBLISHED"]}]}""",
            """{"merchantId":"shop-1","publicReference":"SHP-123","approvalStatus":"APPROVED",
                "storefrontProfileConfigured":true,"storeConfigured":true,
                "storefrontVisible":true,"storeStatus":"PAUSED","canAcceptOrders":false,
                "storefront":{"id":"shop-1","name":"Atelier","publicReference":"SHP-123","products":[
                    {"id":"offer-1","merchantId":"shop-1","publicReference":"P-123","name":"Sac","priceCfa":3750,
                     "imageUrl":"/api/catalog/products/offer-1/image","cameraVerified":true,"canAcceptOrders":false}]},
                "products":[{"productId":"offer-1","publicReference":"P-123","name":"Sac","status":"ACTIVE",
                    "photoReady":true,"published":true,"orderable":false}]}""",
        ))
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/merchant/catalog/readiness", request.url.encodedPath)
            assertEquals("shop-1", request.url.parameters["merchantId"])
            respond(responses.removeFirst(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val client = FirstShopReadinessClient("shop-1", http, origin)
            val unpublished = client.get()
            assertNull(unpublished.storefront)
            assertFalse(unpublished.products.single().published)
            assertFalse(unpublished.products.single().canActivate)
            assertTrue("CAMERA_PHOTO_REQUIRED" in unpublished.products.single().requirements)
            assertEquals(FirstShopNextStep.FinishProduct(unpublished.products.single()), unpublished.dashboardNextStep(null))

            val paused = client.get()
            val storefront = assertNotNull(paused.storefront)
            assertEquals(unpublished.publicReference, storefront.publicReference)
            val offer = storefront.products.single()
            assertEquals(unpublished.products.single().publicReference, offer.publicReference)
            assertEquals(3750, offer.priceCfa)
            assertEquals("/api/catalog/products/offer-1/image", offer.imageUrl)
            assertTrue(paused.products.single().published)
            assertFalse(paused.products.single().orderable)
            assertEquals(FirstShopNextStep.PreviewStorefront, paused.dashboardNextStep(null))

            val soldOut = paused.products.single().copy(requirements = listOf("OUT_OF_STOCK"))
            val acceptingOrders = paused.copy(storeStatus = "OPEN", canAcceptOrders = true, products = listOf(soldOut))
            assertEquals(FirstShopNextStep.FinishProduct(soldOut), acceptingOrders.dashboardNextStep(null))
            val inStock = soldOut.copy(orderable = true, requirements = emptyList())
            assertEquals(FirstShopNextStep.PreviewStorefront, acceptingOrders.copy(products = listOf(inStock)).dashboardNextStep(null))
            val unconfiguredHours = acceptingOrders.copy(
                storeConfigured = false, storeStatus = "NOT_CONFIGURED", products = listOf(inStock),
            )
            assertEquals(FirstShopNextStep.PreviewStorefront, unconfiguredHours.dashboardNextStep(null))
        }
    }

    @Test
    fun showsOneNextStepForAnApprovedShopWithNoOffers() {
        val shop = FirstShopReadiness(merchantId = "shop-1", approvalStatus = "APPROVED", canEditStorefrontProfile = true,
            storeStatus = "NOT_CONFIGURED")
        val profileSaved = shop.copy(storefrontProfileConfigured = true)
        val acceptingOrders = profileSaved.copy(canAcceptOrders = true)

        assertEquals(FirstShopNextStep.AwaitApproval, shop.copy(approvalStatus = "NOT_APPROVED").dashboardNextStep(null))
        assertEquals(FirstShopNextStep.SetPublicProfile(true), shop.dashboardNextStep(null))
        assertEquals(FirstShopNextStep.SetPublicProfile(false), shop.copy(canEditStorefrontProfile = false).dashboardNextStep(null))
        assertEquals(FirstShopNextStep.ReviewHours("NOT_CONFIGURED"), profileSaved.dashboardNextStep(null))
        assertEquals(FirstShopNextStep.StartProduct(null), acceptingOrders.dashboardNextStep(null))
        assertEquals(FirstShopNextStep.StartProduct("draft-1"), acceptingOrders.dashboardNextStep("draft-1"))
        assertEquals(FirstShopNextStep.ReviewVisibility,
            acceptingOrders.copy(requirements = listOf("STOREFRONT_HIDDEN")).dashboardNextStep("draft-1"))
    }

    @Test
    fun distinguishesShopVisibilityAndScheduledOrderingWithScopedCapabilities(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                """{"merchantId":"shop-1","approvalStatus":"APPROVED","storefrontVisible":true,
                    "storefrontProfileConfigured":true,"canEditStorefrontProfile":false,"canManageStore":true,"storeConfigured":true,
                    "storeStatus":"OUTSIDE_HOURS","canAcceptOrders":true,"orderingStatus":"SCHEDULED_ONLY",
                    "storefront":{"id":"shop-1","name":"Atelier","canAcceptOrders":true,"products":[
                        {"id":"offer-1","name":"Sac","merchantId":"shop-1","canAcceptOrders":true}]},
                    "products":[{"productId":"offer-1","name":"Sac","status":"ACTIVE","published":true,"orderable":true,
                      "fulfillmentOptions":[{"mode":"EXPRESS","reason":"SHOP_CLOSED"},{"mode":"SCHEDULED"},
                       {"mode":"SHOP_PICKUP","reason":"SHOP_PICKUP_NOT_SUPPORTED"},{"mode":"RELAY_POINT"}]}]}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            val readiness = FirstShopReadinessClient("shop-1", http, origin).get()
            assertEquals(ShopOrderingStatus.ScheduledOnly, readiness.shopOrderingStatus())
            assertEquals(ShopOrderingStatus.Accepting, readiness.copy(orderingStatus = "ACCEPTING_ORDERS").shopOrderingStatus())
            assertEquals(ShopOrderingStatus.Hidden, readiness.copy(storefrontVisible = false).shopOrderingStatus())
            assertEquals(ShopOrderingStatus.NotAccepting, readiness.copy(orderingStatus = "NOT_ACCEPTING").shopOrderingStatus())
            assertEquals(FirstShopNextStep.PreviewStorefront, readiness.dashboardNextStep(null))
            assertTrue(readiness.canManageStore == true)
            assertFalse(readiness.canEditStorefrontProfile)
            val options = readiness.products.single().fulfillmentOptions.associate { it.mode to it.reason }
            assertEquals(mapOf("EXPRESS" to "SHOP_CLOSED", "SCHEDULED" to null,
                "SHOP_PICKUP" to "SHOP_PICKUP_NOT_SUPPORTED", "RELAY_POINT" to null), options)
        }
    }

    @Test
    fun rejectsAPreviewContainingAnotherMerchantsOffer(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                """{"merchantId":"shop-1","approvalStatus":"APPROVED","storefront":{"id":"shop-1","name":"Atelier",
                "products":[{"id":"foreign","name":"Another offer","merchantId":"shop-2"}]}}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        createSequoVendorHttpClient(origin, engine = engine).use { http ->
            assertFailsWith<IllegalStateException> { FirstShopReadinessClient("shop-1", http, origin).get() }
        }
    }
}
