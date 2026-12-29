package dev.orestegabo.sequovendor.core.orders

import androidx.compose.runtime.Composable
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.VendorOrderLine
import dev.orestegabo.sequovendor.model.VendorPaidOrderOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@Serializable
internal data class VendorOfflineOrderScope(val apiOrigin: String, val accountId: String, val merchantId: String) {
    init {
        require(apiOrigin.isNotBlank() && accountId.isNotBlank() && merchantId.isNotBlank())
    }
}

@Serializable
internal data class VendorOfflineOrderFeed(val orders: List<MerchantSubOrder>, val syncedAt: String)

@Serializable
internal data class VendorOfflineOrdersSnapshot(
    val active: VendorOfflineOrderFeed? = null,
    val history: VendorOfflineOrderFeed? = null,
)

@Composable
internal expect fun rememberVendorOfflineOrderStore(): VendorOfflineOrderStore

internal interface VendorOfflineOrderStorage {
    suspend fun read(): String?
    suspend fun write(payload: String?)
}

/** Last confirmed reads for an authenticated merchant scope. This store does not authorize actions. */
internal class VendorOfflineOrderStore(
    private val storage: VendorOfflineOrderStorage,
    private val now: () -> Instant = { Clock.System.now() },
) {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(scope: VendorOfflineOrderScope): VendorOfflineOrdersSnapshot = lock.withLock {
        val records = readRecords()
        val retained = records.mapNotNull { it.retainedAt(now()) }
        if (retained != records) writeRecords(retained)
        retained.find { it.scope == scope }?.snapshot ?: VendorOfflineOrdersSnapshot()
    }

    /** Return the sanitized feed even if the device could not save it. */
    suspend fun saveActive(
        scope: VendorOfflineOrderScope, orders: List<MerchantSubOrder>, syncedAt: String,
    ): VendorOfflineOrderFeed? = save(scope, orders, syncedAt, FeedKind.Active)

    suspend fun saveHistory(
        scope: VendorOfflineOrderScope, orders: List<MerchantSubOrder>, syncedAt: String,
    ): VendorOfflineOrderFeed? = save(scope, orders, syncedAt, FeedKind.History)

    suspend fun clear(scope: VendorOfflineOrderScope) {
        lock.withLock {
            val records = readRecords()
            val retained = records.filter { it.scope != scope }
            if (retained != records) writeRecords(retained)
        }
    }

    suspend fun clearAll() {
        lock.withLock { writeRecords(emptyList()) }
    }

    private suspend fun save(
        scope: VendorOfflineOrderScope, orders: List<MerchantSubOrder>, syncedAt: String, kind: FeedKind,
    ): VendorOfflineOrderFeed? {
        val time = now()
        val synced = freshTimestamp(syncedAt, time) ?: return null
        if (!orders.belongTo(scope)) return null
        val feed = VendorOfflineOrderFeed(boundedReadOnlyOrders(orders, kind), syncedAt)
        return lock.withLock {
            val records = readRecords()
            val retained = records.mapNotNull { it.retainedAt(time) }
            val previous = retained.find { it.scope == scope }?.snapshot ?: VendorOfflineOrdersSnapshot()
            val priorFeed = if (kind == FeedKind.Active) previous.active else previous.history
            val priorTime = priorFeed?.let { freshTimestamp(it.syncedAt, time) }
            if (priorTime != null && priorTime > synced) return@withLock priorFeed
            if (priorFeed != null && priorTime != null && priorFeed.orders == feed.orders && synced - priorTime < 1.minutes &&
                retained == records
            ) return@withLock feed
            val snapshot = if (kind == FeedKind.Active) previous.copy(active = feed) else previous.copy(history = feed)
            writeRecords((listOf(ScopedSnapshot(scope, snapshot)) + retained.filter { it.scope != scope }).take(MaxScopes))
            feed
        }
    }

    private fun boundedReadOnlyOrders(orders: List<MerchantSubOrder>, kind: FeedKind): List<MerchantSubOrder> = buildList {
        var remaining = kind.maxBytes
        for (order in orders) {
            if (size >= kind.maxOrders) break
            val readOnly = order.asOfflineOrder()
            val bytes = json.encodeToString(readOnly).encodeToByteArray().size + 1
            if (bytes > remaining) continue // Keep complete packing lists for the orders that fit.
            add(readOnly)
            remaining -= bytes
        }
    }

    private suspend fun readRecords(): List<ScopedSnapshot> = storageOrNull {
        val raw = storage.read() ?: return@storageOrNull emptyList()
        if (raw.length > MaxPayloadBytes || raw.encodeToByteArray().size > MaxPayloadBytes) return@storageOrNull emptyList()
        json.decodeFromString<List<ScopedSnapshot>>(raw).take(MaxScopes)
    }.orEmpty()

    private suspend fun writeRecords(records: List<ScopedSnapshot>) {
        storageOrNull {
            val payload = records.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) }
            if (payload == null || payload.encodeToByteArray().size <= MaxPayloadBytes) storage.write(payload)
        }
    }

    private fun ScopedSnapshot.retainedAt(time: Instant): ScopedSnapshot? {
        val active = snapshot.active?.takeIf { it.isValid(scope, time) }
        val history = snapshot.history?.takeIf { it.isValid(scope, time) }
        if (active == null && history == null) return null
        return copy(snapshot = VendorOfflineOrdersSnapshot(active, history))
    }

    private fun VendorOfflineOrderFeed.isValid(scope: VendorOfflineOrderScope, time: Instant): Boolean =
        freshTimestamp(syncedAt, time) != null && orders.belongTo(scope)

    private fun freshTimestamp(value: String, time: Instant): Instant? {
        val timestamp = try { Instant.parse(value) } catch (_: IllegalArgumentException) { return null }
        return timestamp.takeIf { it > time - 7.days && it <= time + 5.minutes }
    }

    private companion object {
        const val MaxScopes = 4
        const val MaxPayloadBytes = 1_000_000
    }

    @Serializable
    private data class ScopedSnapshot(val scope: VendorOfflineOrderScope, val snapshot: VendorOfflineOrdersSnapshot)

    private enum class FeedKind(val maxOrders: Int, val maxBytes: Int) {
        Active(100, 180_000), History(40, 64_000),
    }
}

private fun List<MerchantSubOrder>.belongTo(scope: VendorOfflineOrderScope): Boolean =
    all { it.merchantId == scope.merchantId && it.id.isNotBlank() } && distinctBy { it.id }.size == size

private fun MerchantSubOrder.asOfflineOrder(): MerchantSubOrder = MerchantSubOrder(
    id = id,
    subOrderCode = subOrderCode,
    orderId = orderId,
    merchantId = merchantId,
    status = status,
    itemSubtotalCfa = itemSubtotalCfa,
    commissionRateBps = commissionRateBps,
    commissionCfa = commissionCfa,
    merchantNetCfa = merchantNetCfa,
    packageCount = packageCount,
    acceptedAt = acceptedAt,
    preparingAt = preparingAt,
    packedReadyAt = packedReadyAt,
    handedToCourierAt = handedToCourierAt,
    sellerResponseDueAt = sellerResponseDueAt,
    packingDueAt = packingDueAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lines = lines.map {
        VendorOrderLine(
            id = it.id,
            productName = it.productName,
            quantity = it.quantity,
            unitPriceCfa = it.unitPriceCfa,
            lineTotalCfa = it.lineTotalCfa,
            optionLabel = it.optionLabel,
            preparationNote = it.preparationNote,
            productReference = it.productReference,
            measurementAmount = it.measurementAmount,
            measurementUnit = it.measurementUnit,
            selectedOptions = it.selectedOptions.map { option ->
                VendorPaidOrderOption(option.type, option.groupLabel, option.choiceLabel)
            },
        )
    },
    handoffMethod = handoffMethod,
    orderStatus = orderStatus,
    orderPaymentStatus = orderPaymentStatus,
    orderCreatedAt = orderCreatedAt,
    deliveredAt = deliveredAt,
    publicReference = publicReference,
    orderReference = orderReference,
    responseDeadlineAt = responseDeadlineAt,
    responseExpiredAt = responseExpiredAt,
    responseState = responseState,
    responseExpiryDisposition = responseExpiryDisposition,
    responseDisposition = responseDisposition,
    fulfillmentMode = fulfillmentMode,
    orderUnderReview = orderUnderReview,
    cancellationReviewPending = cancellationReviewPending,
    testOrder = testOrder,
)

private suspend fun <T> storageOrNull(block: suspend () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
