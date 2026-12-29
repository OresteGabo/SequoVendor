package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.MediaUploadProgress
import dev.orestegabo.sequovendor.core.catalog.PendingPhotoDraft
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorPhotoDrafts
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class VendorPhotoDraftsTest {
    private val workspace = VendorCatalogDraftScope("fixture", "owner", "shop", purpose = "photo-drafts")

    @Test
    fun aReopenedEditorRestoresTheCompressedPhotoAndItsReviewedRevisionWithinItsShop() = runBlocking {
        val store = InMemoryVendorCatalogDraftStore()
        val jpeg = ByteArray(407_500) { it.toByte() }
        val original = VendorPhotoDrafts(store, workspace)
        original.write("product-1", PendingPhotoDraft(jpeg, "21", "2026-12-01T10:00:00Z"))

        val reopened = VendorPhotoDrafts(store, workspace)
        val restored = checkNotNull(reopened.read("product-1"))
        assertContentEquals(jpeg, restored.jpeg)
        assertEquals("21", restored.revision)
        assertEquals("2026-12-01T10:00:00Z", restored.intent)
        assertNull(reopened.read("different-product"))
        assertNull(VendorPhotoDrafts(store, workspace.copy(merchantId = "other-shop")).read("product-1"))
        assertNull(VendorPhotoDrafts(store, workspace.copy(accountId = "other-owner")).read("product-1"))

        reopened.write("product-1", null)
        assertNull(original.read("product-1"))
    }

    @Test
    fun aFailureStagingTheReplacementLeavesThePreviousDraftAvailable() = runBlocking {
        val store = InMemoryVendorCatalogDraftStore()
        var failWrites = false
        val intermittentStore = object : VendorCatalogDraftStore by store {
            override suspend fun write(scope: VendorCatalogDraftScope, payload: String?) {
                if (failWrites && scope.purpose == "photo-data" && payload != null) error("Disk unavailable")
                store.write(scope, payload)
            }
        }
        val drafts = VendorPhotoDrafts(intermittentStore, workspace)
        val older = ByteArray(63_000) { 7 }
        drafts.write("product-1", PendingPhotoDraft(older, "1", "first"))
        failWrites = true
        assertFailsWith<IllegalStateException> {
            drafts.write("product-1", PendingPhotoDraft(ByteArray(285_000), "2", "second"))
        }

        val restored = checkNotNull(VendorPhotoDrafts(store, workspace).read("product-1"))
        assertContentEquals(older, restored.jpeg)
        assertEquals("1", restored.revision)
    }

    @Test
    fun removalDraftRetainsTheOriginalRevisionAndIdempotencyKey() = runBlocking {
        val store = InMemoryVendorCatalogDraftStore()
        VendorPhotoDrafts(store, workspace).write("storefront", PendingPhotoDraft(null, "old-version", "Cover:key"))
        val restored = checkNotNull(VendorPhotoDrafts(store, workspace).read("storefront"))
        assertNull(restored.jpeg)
        assertEquals("old-version", restored.revision)
        assertEquals("Cover:key", restored.intent)
    }

    @Test
    fun requestProgressIsDeterminateOnlyWhenTheTransportProvidesItsTotalSize() {
        assertNull(MediaUploadProgress(100, null).fraction)
        assertNull(MediaUploadProgress(100, 0).fraction)
        assertEquals(.25f, MediaUploadProgress(75, 300).fraction)
        assertEquals(1f, MediaUploadProgress(350, 300).fraction)
    }
}
