package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.orders.VendorOfflineOrderScope
import dev.orestegabo.sequovendor.core.orders.VendorOfflineOrderStorage
import dev.orestegabo.sequovendor.core.orders.VendorOfflineOrderStore
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.VendorOrderHandoffMethod
import dev.orestegabo.sequovendor.model.VendorOrderLine
import dev.orestegabo.sequovendor.model.VendorPaidOrderOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class VendorOfflineOrderStoreTest {
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val scope = VendorOfflineOrderScope("https://api.example.invalid", "seller-a", "shop-a")

    @Test
    fun restoresOnlyTheSameOriginAccountAndShopAfterRestart() = runBlocking<Unit> {
        val storage = MemoryStorage()
        val writer = store(storage)
        writer.saveActive(scope, listOf(order()), now.toString())
        writer.saveHistory(scope, listOf(order("completed").copy(status = MerchantSubOrderStatus.HANDED_TO_COURIER)), now.toString())

        val restarted = store(storage)
        assertEquals("parcel-a", restarted.read(scope).active?.orders?.single()?.id)
        assertEquals("completed", restarted.read(scope).history?.orders?.single()?.id)
        val otherScopes = listOf(
            scope.copy(apiOrigin = "https://staging.example.invalid"),
            scope.copy(accountId = "seller-b"),
            scope.copy(merchantId = "shop-b"),
        )
        otherScopes.forEach {
            assertNull(restarted.read(it).active)
            assertNull(restarted.read(it).history)
        }
        restarted.clear(scope)
        assertNull(store(storage).read(scope).active)
        assertNull(store(storage).read(scope).history)
    }

    @Test
    fun keepsPackingContextAndExcludesFreeformHandoffAndAuthorityData() = runBlocking<Unit> {
        val storage = MemoryStorage()
        val order = order().copy(
            handoffNote = "sensitive-handoff-note",
            rejectionReason = "sensitive-rejection-note",
            alertUntilAt = now.toString(),
            serverNow = now.toString(),
            version = 41,
        )
        val feed = assertNotNull(store(storage).saveActive(scope, listOf(order), now.toString()))
        assertEquals(feed, store(storage).read(scope).active)
        val saved = feed.orders.single()
        assertEquals(order.lines.single().copy(productId = null), saved.lines.single())
        assertEquals(VendorOrderHandoffMethod.SEQUO_RIDER, saved.handoffMethod)
        assertEquals(2, saved.packageCount)
        assertEquals("SEQ-A", saved.displayOrderReference)
        assertNull(saved.handoffNote)
        assertNull(saved.rejectionReason)
        assertNull(saved.alertUntilAt)
        assertNull(saved.serverNow)
        assertEquals(0L, saved.version)
        assertFalse(storage.raw.orEmpty().contains("sensitive-"))
    }

    @Test
    fun expiresFeedsIndependentlyAndDistinguishesConfirmedEmptyFromUnavailable() = runBlocking<Unit> {
        val storage = MemoryStorage()
        var time = now
        val cache = VendorOfflineOrderStore(storage) { time }
        cache.saveActive(scope, listOf(order()), time.toString())
        time += 1.days
        cache.saveHistory(scope, emptyList(), time.toString())
        time += 6.days

        val snapshot = cache.read(scope)
        assertNull(snapshot.active)
        assertTrue(assertNotNull(snapshot.history).orders.isEmpty())
        time += 1.days
        assertNull(cache.read(scope).history)
        assertNull(storage.raw)
    }

    @Test
    fun isolatesConcurrentQueueAndHistoryAndRejectsLateOrMixedScopeData() = runBlocking<Unit> {
        val cache = store(MemoryStorage())
        val active = async { cache.saveActive(scope, listOf(order()), now.toString()) }
        val history = async { cache.saveHistory(scope, listOf(order("old")), now.toString()) }
        active.await()
        history.await()
        assertNull(cache.saveActive(scope, listOf(order().copy(merchantId = "another-shop")), now.toString()))
        cache.saveActive(scope, emptyList(), (now - 1.minutes).toString())
        assertEquals("parcel-a", cache.read(scope).active?.orders?.single()?.id)
        assertEquals("old", cache.read(scope).history?.orders?.single()?.id)
    }

    @Test
    fun capsStoredOrdersWithoutTruncatingPackingListsAndAvoidsRepeatedWrites() = runBlocking<Unit> {
        val storage = MemoryStorage()
        var time = now
        val cache = VendorOfflineOrderStore(storage) { time }
        val orders = (1..110).map { order("part-$it") }
        val active = assertNotNull(cache.saveActive(scope, orders, time.toString()))
        val history = assertNotNull(cache.saveHistory(scope, orders, time.toString()))
        assertEquals(100, active.orders.size)
        assertEquals(40, history.orders.size)
        time += 5.seconds
        val refreshed = assertNotNull(cache.saveActive(scope, orders, time.toString()))
        assertEquals(time.toString(), refreshed.syncedAt)
        assertEquals(2, storage.writes)
        val largeOrder = order("large").copy(lines = List(270) { order().lines.single().copy(preparationNote = "é".repeat(500)) })
        cache.saveActive(scope, listOf(largeOrder, order()), time.toString())
        assertEquals("parcel-a", cache.read(scope).active?.orders?.single()?.id)
        cache.clearAll()
        assertNull(storage.raw)
    }

    @Test
    fun storageFailureReturnsReadOnlyInMemoryOfferAndCorruptedCacheIsUnavailable() = runBlocking<Unit> {
        val storage = MemoryStorage(raw = "[invalid]")
        val cache = store(storage)
        assertNull(cache.read(scope).active)
        storage.failIO = true
        assertEquals("parcel-a", cache.saveActive(scope, listOf(order()), now.toString())?.orders?.single()?.id)
        assertNull(cache.read(scope).active)
        cache.clearAll()
        storage.cancelIO = true
        assertFailsWith<CancellationException> { cache.read(scope) }
    }

    private fun store(storage: MemoryStorage) = VendorOfflineOrderStore(storage) { now }

    private fun order(id: String = "parcel-a") = MerchantSubOrder(
        id = id,
        subOrderCode = "PART-A",
        merchantId = "shop-a",
        orderReference = "SEQ-A",
        status = MerchantSubOrderStatus.PREPARING,
        packageCount = 2,
        handoffMethod = VendorOrderHandoffMethod.SEQUO_RIDER,
        lines = listOf(VendorOrderLine(
            id = "line-a",
            productId = "product-a",
            productName = "Rice Bowl",
            quantity = 2,
            unitPriceCfa = 1500,
            optionLabel = "Spicy",
            preparationNote = "Keep the sauce separate",
            productReference = "SKU-A",
            measurementAmount = "300",
            measurementUnit = "g",
            selectedOptions = listOf(VendorPaidOrderOption("FOOD", "Sauce", "Spicy")),
        )),
    )

    private class MemoryStorage(var raw: String? = null) : VendorOfflineOrderStorage {
        var failIO = false
        var cancelIO = false
        var writes = 0

        override suspend fun read(): String? {
            yield()
            if (cancelIO) throw CancellationException("Test cancelled")
            check(!failIO)
            return raw
        }

        override suspend fun write(payload: String?) {
            yield()
            check(!failIO)
            writes++
            raw = payload
        }
    }
}
