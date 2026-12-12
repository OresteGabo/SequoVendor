package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.store.MerchantStorefrontProfileClient
import dev.orestegabo.sequovendor.core.store.StorefrontFields
import dev.orestegabo.sequovendor.core.store.StorefrontImageKind
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorStorefrontProfileTest {
    private val base = "http://127.0.0.1:55849"
    private val profile = """{"merchantId":"shop-a","name":"Fixture Shop","revision":"shop-a:0:1","canEdit":true}"""
    private val fields = StorefrontFields(" Fixture Shop ", " ", "About our shop", "", "")

    @Test fun saveSendsOnlyPublicTextFieldsAndTheConfirmedRevision() = runBlocking {
        val http = createSequoVendorHttpClient(base, engine = MockEngine { request ->
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("/api/merchant/storefront/profile", request.url.encodedPath)
            assertEquals("shop-a", request.url.parameters["merchantId"])
            val payload = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals(setOf("name", "description", "expectedRevision"), payload.keys)
            assertEquals("Fixture Shop", payload.getValue("name").jsonPrimitive.content)
            assertEquals("shop-a:0:0", payload.getValue("expectedRevision").jsonPrimitive.content)
            respond(profile, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val saved = MerchantStorefrontProfileClient("shop-a", http, base).save(fields, "shop-a:0:0")
            assertEquals("shop-a:0:1", saved.revision)
            assertNull(saved.contactEmail)
        } finally {
            http.close()
        }
    }

    @Test fun storefrontReadRejectsAnotherShopAndImagePreviewRejectsForeignPaths() = runBlocking {
        var imageFetches = 0
        val fixture = byteArrayOf(1, 2, 3)
        val http = createSequoVendorHttpClient(base, engine = MockEngine { request ->
            if (request.url.encodedPath == "/api/merchant/storefront/profile") {
                respond(profile.replace("shop-a", "shop-b"), headers = headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                assertTrue(request.url.encodedPath in setOf("/api/catalog/merchant-images/shop-a/logo/image-a", "/api/catalog/merchant-images/shop:a/logo/image-a"))
                imageFetches++
                respond(fixture)
            }
        })
        try {
            val client = MerchantStorefrontProfileClient("shop-a", http, base)
            assertFailsWith<IllegalStateException> { client.get() }
            assertNull(client.image(StorefrontImageKind.Logo, "/api/catalog/merchant-images/shop-b/logo/image-b"))
            assertNull(client.image(StorefrontImageKind.Logo, "https://example.test/api/catalog/merchant-images/shop-a/logo/image-a"))
            assertNull(client.image(StorefrontImageKind.Cover, "/api/catalog/merchant-images/shop-a/logo/image-a"))
            assertContentEquals(fixture, client.image(StorefrontImageKind.Logo, "/api/catalog/merchant-images/shop-a/logo/image-a"))
            val legacy = MerchantStorefrontProfileClient("shop:a", http, base)
            assertContentEquals(fixture, legacy.image(StorefrontImageKind.Logo, "/api/catalog/merchant-images/shop:a/logo/image-a"))
            assertEquals(2, imageFetches)
        } finally {
            http.close()
        }
    }

    @Test fun refreshPreservesOwnerEditsAndTakesTheLatestUntouchedFields() {
        val original = StorefrontFields("Original", "Area", "Original description", "", "")
        val draft = original.copy(description = "New description")
        val current = original.copy(name = "Operator name", area = "Updated area")

        assertEquals(current.copy(description = "New description"), draft.rebase(original, current))
    }
}
