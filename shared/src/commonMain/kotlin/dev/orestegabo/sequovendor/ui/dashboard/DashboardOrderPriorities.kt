package dev.orestegabo.sequovendor.ui.dashboard

import dev.orestegabo.sequovendor.core.fulfillment.canRespondToMerchantOrder
import dev.orestegabo.sequovendor.core.fulfillment.hasClosedCustomerOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

internal data class DashboardOrderTask(
    val order: MerchantSubOrder,
    val deadlineAt: String?,
    val pastDeadlineAtSnapshot: Boolean,
    val underReview: Boolean,
)

internal data class DashboardOrderPriorities(
    val incoming: List<DashboardOrderTask>,
    val preparation: List<DashboardOrderTask>,
    val handoff: List<DashboardOrderTask>,
)

/** Projects the last successful scoped queue read. An absent read has no task counts. */
internal fun dashboardOrderPriorities(
    orders: List<MerchantSubOrder>?,
    merchantId: String,
): DashboardOrderPriorities? {
    if (orders == null || merchantId.isBlank() || orders.any { it.merchantId != merchantId || it.id.isBlank() }) {
        return null
    }
    val parentOrderIds = orders.mapNotNull { it.orderId?.takeIf(String::isNotBlank) }
    if (orders.distinctBy { it.id }.size != orders.size || parentOrderIds.distinct().size != parentOrderIds.size) {
        return null
    }

    val incoming = mutableListOf<DashboardOrderTask>()
    val preparation = mutableListOf<DashboardOrderTask>()
    val handoff = mutableListOf<DashboardOrderTask>()
    for (order in orders) {
        if (order.hasClosedCustomerOrder() || order.orderPaymentStatus?.equals("Validated", ignoreCase = true) == false ||
            (order.orderStatus != null && order.orderStatus !in activeParentStatuses)
        ) continue
        when (order.status) {
            MerchantSubOrderStatus.MERCHANT_PENDING -> {
                if (order.canRespondToMerchantOrder() && order.responseState in awaitingResponseStates &&
                    order.responseDisposition.isNullOrBlank() &&
                    order.responseExpiryDisposition.isNullOrBlank()
                ) {
                    val deadline = order.responseDeadlineAt.validTimestamp() ?: order.sellerResponseDueAt.validTimestamp()
                    incoming += order.dashboardTask(deadline)
                }
            }
            MerchantSubOrderStatus.ACCEPTED, MerchantSubOrderStatus.PREPARING -> {
                preparation += order.dashboardTask(order.packingDueAt.validTimestamp())
            }
            MerchantSubOrderStatus.PACKED_READY -> handoff += order.dashboardTask(deadlineAt = null)
            MerchantSubOrderStatus.HANDED_TO_COURIER, MerchantSubOrderStatus.REJECTED, MerchantSubOrderStatus.CANCELLED -> Unit
        }
    }

    return DashboardOrderPriorities(
        incoming = incoming.sortedWith(tasksByDeadline),
        preparation = preparation.sortedWith(tasksByDeadline),
        handoff = handoff.sortedWith(
            compareBy<DashboardOrderTask, Instant?>(nullsLast()) { it.order.packedReadyAt.parseTimestamp() }
                .thenBy(nullsLast()) { it.order.receivedAt() }
                .thenBy { it.order.id },
        ),
    )
}

private val activeParentStatuses = setOf("ACCEPTED_FOR_FULFILLMENT", "AcceptedForFulfillment")
private val awaitingResponseStates = setOf("PENDING", "LEGACY_UNTIMED")

private val tasksByDeadline = compareBy<DashboardOrderTask, Instant?>(nullsLast()) { it.deadlineAt.parseTimestamp() }
    .thenBy(nullsLast()) { it.order.receivedAt() }
    .thenBy { it.order.id }

private fun MerchantSubOrder.receivedAt(): Instant? = createdAt.parseTimestamp() ?: orderCreatedAt.parseTimestamp()

private fun MerchantSubOrder.dashboardTask(deadlineAt: String?): DashboardOrderTask {
    val underReview = cancellationReviewPending || orderUnderReview == true ||
        (responseDisposition ?: responseExpiryDisposition) == "OPERATIONS_REVIEW_REQUIRED"
    val applicableDeadline = deadlineAt.takeUnless { underReview && status != MerchantSubOrderStatus.MERCHANT_PENDING }
    val deadline = applicableDeadline.parseTimestamp()
    val snapshotTime = serverNow.parseTimestamp()
    return DashboardOrderTask(
        order = this,
        deadlineAt = applicableDeadline,
        pastDeadlineAtSnapshot = deadline != null && snapshotTime != null && snapshotTime > deadline,
        underReview = underReview,
    )
}

private fun String?.validTimestamp(): String? = takeIf { it.parseTimestamp() != null }

private fun String?.parseTimestamp(): Instant? = this?.let { runCatching { Instant.parse(it) }.getOrNull() }

internal data class DashboardOrderTotals(val receivedToday: Int?, val newToday: Int?, val completedToday: Int?)

internal fun dashboardOrderTotals(
    active: List<MerchantSubOrder>?,
    history: List<MerchantSubOrder>?,
    merchantId: String,
    timezone: String,
    checkedAt: String?,
): DashboardOrderTotals {
    val zone = runCatching { TimeZone.of(timezone) }.getOrDefault(TimeZone.UTC)
    val today = (checkedAt.parseTimestamp() ?: Clock.System.now()).toLocalDateTime(zone).date
    fun isToday(time: Instant?) = time?.toLocalDateTime(zone)?.date == today

    val newToday = dashboardOrderPriorities(active, merchantId)?.incoming?.count { isToday(it.order.receivedAt()) }
    if (history == null || history.any { it.merchantId != merchantId }) return DashboardOrderTotals(null, newToday, null)
    val orders = (active.orEmpty().filter { it.merchantId == merchantId } + history).distinctBy { it.id }
        .filter { it.orderPaymentStatus.equals("Validated", ignoreCase = true) }
    val completed = orders.count { order ->
        val completedAt = order.handedToCourierAt.parseTimestamp() ?: order.deliveredAt.parseTimestamp()
        order.status !in setOf(MerchantSubOrderStatus.CANCELLED, MerchantSubOrderStatus.REJECTED) && isToday(completedAt)
    }
    return DashboardOrderTotals(orders.count { isToday(it.receivedAt()) }, newToday, completed)
}
