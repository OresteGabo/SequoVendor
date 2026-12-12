package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class VendorCatalogDraftStoreTest {
    @Test
    fun draftNamespaceSeparatesEnvironmentAccountAndShop() = runBlocking {
        val scope = VendorCatalogDraftScope("fixture", "account-1", "shop-1")
        val anotherShop = scope.copy(merchantId = "shop-2")
        val anotherAccount = scope.copy(accountId = "account-2")
        val anotherEnvironment = scope.copy(environment = "other-fixture")
        val pendingCreate = """{"name":"Thé fumé","idempotencyKey":"fixture-create"}"""
        val store = InMemoryVendorCatalogDraftStore()
        store.write(scope, pendingCreate)
        store.write(anotherShop, """{"name":"Orange"}""")

        assertEquals(pendingCreate, store.read(scope.copy()))
        assertNull(store.read(anotherAccount))
        assertNull(store.read(anotherEnvironment))
        store.write(scope, null)
        assertNull(store.read(scope))
        assertEquals("""{"name":"Orange"}""", store.read(anotherShop))
    }

    @Test
    fun namespaceKeepsFieldBoundariesAndRequiresRealIdentifiers() {
        val one = VendorCatalogDraftScope("fixture:other", "person", "shop")
        val two = VendorCatalogDraftScope("fixture", "other:person", "shop")
        assertNotEquals(one.storageKey, two.storageKey)
        assertFailsWith<IllegalArgumentException> { one.copy(merchantId = "") }
    }
}
