package dev.orestegabo.sequovendor.core.orders

import androidx.compose.runtime.Composable
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlin.time.Instant

/** Device-local presentation receipts, never credentials or a server order transition. */
interface VendorIncomingOrderReceiptStore {
    fun consumed(scope: String): Set<String>
    /** Complete the durable write before returning; throw if it cannot be recorded. */
    fun consume(scope: String, orderId: String)
}

@Composable
expect fun rememberVendorIncomingOrderReceiptStore(): VendorIncomingOrderReceiptStore

data class IncomingOrderPresentation(
    val order: MerchantSubOrder,
    val remainingRingMillis: Long,
    val remainingResponseMillis: Long,
)

/**
 * Serial, deterministic presentation policy for one authenticated merchant workspace.
 * Call update only with a successful complete scoped queue, and invalidate on background,
 * failed/stale reads or logout. Call current on the UI clock with the current presentation
 * permission. It records a receipt before first presentation. No local wall clock creates
 * a deadline or cancels/accepts an order.
 */
class VendorIncomingOrderCoordinator(
    private val merchantId: String,
    private val scope: String,
    private val store: VendorIncomingOrderReceiptStore,
    private val monotonicNowMillis: () -> Long,
) {
    init { require(merchantId.isNotBlank() && scope.isNotBlank()) }

    private data class Window(val alertEndsAtElapsed: Long, val responseEndsAtElapsed: Long, val createdAt: Long)
    private data class TimedOrder(val order: MerchantSubOrder, val window: Window)

    private var elapsedFloor = 0L
    private var fresh = false
    private var receiptsLoaded = false
    private val consumed = mutableSetOf<String>()
    private val silenced = mutableSetOf<String>()
    private val settled = mutableSetOf<String>()
    private val windows = mutableMapOf<String, Window>()
    private var lastQueueIds = emptySet<String>()
    private var orders = emptyMap<String, TimedOrder>()
    private var activeId: String? = null
    var receiptStorageAvailable: Boolean = true
        private set

    /** Full measured request time is a conservative upper bound for server-to-device latency. */
    fun update(snapshot: List<MerchantSubOrder>, requestElapsedMillis: Long = 0L) {
        val elapsed = elapsed()
        val requestDuration = requestElapsedMillis.coerceAtLeast(0L)
        // Mixed/duplicate identities are not a trustworthy complete queue for this workspace.
        val presentIds = snapshot.mapTo(hashSetOf()) { it.id }
        if (presentIds.size != snapshot.size || snapshot.any { it.merchantId != merchantId || it.id.isBlank() }) {
            invalidate()
            return
        }
        settled += lastQueueIds - presentIds
        lastQueueIds = presentIds
        val next = buildMap {
            for (order in snapshot) {
                if (settledByServer(order)) {
                    settled += order.id
                    continue
                }
                if (order.id in settled || !hasActiveResponse(order)) continue
                val window = windowFor(order, elapsed, requestDuration) ?: continue
                val prior = windows[order.id]
                // Available time can only shrink for this part. A slow read for a different
                // part must not advance the clock used for this order.
                val bounded = if (prior == null) window else Window(
                    minOf(prior.alertEndsAtElapsed, window.alertEndsAtElapsed),
                    minOf(prior.responseEndsAtElapsed, window.responseEndsAtElapsed),
                    minOf(prior.createdAt, window.createdAt),
                )
                windows[order.id] = bounded
                put(order.id, TimedOrder(order, bounded))
            }
        }
        orders = next
        activeId?.let { if (it !in orders) activeId = null }
        fresh = true
        loadReceipts()
    }

    fun current(presentationAllowed: Boolean = true): IncomingOrderPresentation? {
        if (!presentationAllowed) {
            activeId = null
            return null
        }
        if (!fresh || !receiptStorageAvailable) return null
        val now = elapsed()
        activeId?.let { id ->
            orders[id]?.takeIf { it.window.canPresentAt(now) }
                ?.let { return presentation(it, now) }
            activeId = null
        }
        val next = orders.values.asSequence()
            .filter { it.order.id !in consumed && it.order.id !in silenced && it.window.canPresentAt(now) }
            .sortedWith(compareBy<TimedOrder> { it.window.createdAt }.thenBy { it.order.id })
            .firstOrNull() ?: return null
        if (!recordReceipt(next.order.id)) return null
        val afterReceipt = elapsed()
        if (!next.window.canPresentAt(afterReceipt)) return null
        activeId = next.order.id
        return presentation(next, afterReceipt)
    }

    /** Close this incoming presentation only; the server order stays in its pending queue. */
    fun silence(orderId: String) {
        silenced += orderId
        if (activeId == orderId) activeId = null
        recordReceipt(orderId)
    }

    /** Use only after the existing server action and its canonical readback are confirmed. */
    fun onHandled(orderId: String) {
        settled += orderId
        silence(orderId)
        orders = orders - orderId
    }

    fun invalidate() {
        fresh = false
        activeId = null
        orders = emptyMap()
    }

    /** Timed pending parts outside the current incoming presentation; legacy rows are separate. */
    fun waitingCount(): Int {
        if (!fresh) return 0
        val now = elapsed()
        val ringingId = activeId?.takeIf { orders[it]?.window?.canPresentAt(now) == true }
        return orders.values.count { it.order.id != ringingId && it.window.responseEndsAtElapsed > now }
    }

    /** Zero marks the local timer boundary only. The server still owns the outcome. */
    fun remainingResponseMillis(orderId: String): Long? =
        if (fresh) orders[orderId]?.window?.let { positiveDifference(it.responseEndsAtElapsed, elapsed()) } else null

    private fun settledByServer(order: MerchantSubOrder): Boolean =
        order.status != MerchantSubOrderStatus.MERCHANT_PENDING || order.responseExpiredAt != null ||
            order.responseExpiryDisposition != null || order.responseDisposition != null ||
            order.responseState in settledResponseStates || order.orderStatus in settledParentStatuses

    private fun hasActiveResponse(order: MerchantSubOrder): Boolean =
        order.responseState == "PENDING" && order.orderPaymentStatus in validatedPaymentStatuses &&
            order.orderStatus in activeParentStatuses

    private fun windowFor(order: MerchantSubOrder, elapsed: Long, requestDuration: Long): Window? {
        val created = parse(order.createdAt) ?: return null
        val server = parse(order.serverNow) ?: return null
        val alert = parse(order.alertUntilAt) ?: return null
        val deadline = parse(order.responseDeadlineAt) ?: return null
        if (created > server || alert <= created || deadline < alert) return null
        val serverAtReceipt = advance(server, requestDuration)
        return Window(
            advance(elapsed, positiveDifference(alert, serverAtReceipt)),
            advance(elapsed, positiveDifference(deadline, serverAtReceipt)),
            created,
        )
    }

    private fun loadReceipts() {
        if (receiptsLoaded) return
        try {
            consumed += store.consumed(scope)
            receiptsLoaded = true
            receiptStorageAvailable = true
        } catch (_: Exception) {
            receiptStorageAvailable = false
        }
    }

    private fun recordReceipt(orderId: String): Boolean {
        if (orderId in consumed) return true
        return try {
            store.consume(scope, orderId)
            consumed += orderId
            receiptStorageAvailable = true
            true
        } catch (_: Exception) {
            receiptStorageAvailable = false
            receiptsLoaded = false
            activeId = null
            false
        }
    }

    private fun Window.canPresentAt(now: Long) = alertEndsAtElapsed > now && responseEndsAtElapsed > now

    private fun presentation(order: TimedOrder, now: Long) = IncomingOrderPresentation(
        order.order, positiveDifference(order.window.alertEndsAtElapsed, now), positiveDifference(order.window.responseEndsAtElapsed, now),
    )
    private fun elapsed(): Long = maxOf(elapsedFloor, monotonicNowMillis().coerceAtLeast(0L)).also { elapsedFloor = it }
    private fun advance(timestamp: Long, duration: Long): Long =
        if (timestamp > Long.MAX_VALUE - duration) Long.MAX_VALUE else timestamp + duration
    private fun parse(value: String?): Long? = value?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
    private fun positiveDifference(end: Long, now: Long): Long =
        if (end <= now) 0L else if (now < 0 && end > Long.MAX_VALUE + now) Long.MAX_VALUE else end - now

    private companion object {
        val validatedPaymentStatuses = setOf("Validated", "VALIDATED")
        val activeParentStatuses = setOf("ACCEPTED_FOR_FULFILLMENT", "AcceptedForFulfillment")
        val settledResponseStates = setOf("ACCEPTED", "REJECTED", "EXPIRED", "CANCELLED")
        val settledParentStatuses = setOf("CANCELLED", "Cancelled", "DELIVERED", "Delivered", "RETURN_REQUESTED", "ReturnRequested", "REFUNDED", "Refunded")
    }
}
