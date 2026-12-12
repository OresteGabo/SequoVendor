package dev.orestegabo.sequovendor.core.negotiation

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationStatus
import dev.orestegabo.sequovendor.model.VendorNegotiationThread

data class VendorNegotiationPendingReply(val action: VendorNegotiationAction, val reviewedOfferId: String?)

interface VendorNegotiationRepository {
    suspend fun listThreads(merchantId: String): ApiResult<List<VendorNegotiationThread>>
    suspend fun getThread(threadId: String): ApiResult<VendorNegotiationThread>
    fun pendingReply(threadId: String): VendorNegotiationPendingReply? = null
    fun hasPendingReply(threadId: String): Boolean = pendingReply(threadId) != null
    suspend fun retryPendingReply(threadId: String): ApiResult<VendorNegotiationThread> = getThread(threadId)
    suspend fun accept(thread: VendorNegotiationThread): ApiResult<VendorNegotiationThread>
    suspend fun reject(thread: VendorNegotiationThread, reason: String): ApiResult<VendorNegotiationThread>
    suspend fun counter(thread: VendorNegotiationThread, amountCfa: Int): ApiResult<VendorNegotiationThread>
    suspend fun message(thread: VendorNegotiationThread, message: String): ApiResult<VendorNegotiationThread>
}

class FakeVendorNegotiationRepository(
    initialThreads: List<VendorNegotiationThread>,
) : VendorNegotiationRepository {
    private var threads = initialThreads.map { it.withDemoActions() }

    override suspend fun listThreads(merchantId: String): ApiResult<List<VendorNegotiationThread>> =
        ApiResult.Success(threads.filter { it.merchantId == merchantId })

    override suspend fun getThread(threadId: String): ApiResult<VendorNegotiationThread> =
        threads.firstOrNull { it.id == threadId }?.let { ApiResult.Success(it) } ?: notFound()

    override suspend fun accept(thread: VendorNegotiationThread) =
        update(thread) {
            it.copy(
                status = VendorNegotiationStatus.ACCEPTED,
                acceptedPriceCfa = it.latestOfferCfa,
                lockExpiresAt = "2026-10-12T18:00:00Z",
            )
        }

    override suspend fun reject(thread: VendorNegotiationThread, reason: String) =
        update(thread) {
            it.copy(
                status = VendorNegotiationStatus.REJECTED,
                rejectionReason = reason.trim().take(120),
            )
        }

    override suspend fun counter(thread: VendorNegotiationThread, amountCfa: Int) =
        update(thread) {
            it.copy(
                status = VendorNegotiationStatus.MERCHANT_COUNTERED,
                sellerCounterCfa = amountCfa,
                merchantAttemptsRemaining = (it.merchantAttemptsRemaining - 1).coerceAtLeast(0),
            )
        }

    override suspend fun message(thread: VendorNegotiationThread, message: String) =
        update(thread) { it }

    private fun update(
        thread: VendorNegotiationThread,
        transform: (VendorNegotiationThread) -> VendorNegotiationThread,
    ): ApiResult<VendorNegotiationThread> {
        val current = threads.firstOrNull { it.id == thread.id && it.merchantId == thread.merchantId } ?: return notFound()
        val updated = transform(current).withDemoActions()
        threads = threads.map { if (it == current) updated else it }
        return ApiResult.Success(updated)
    }

    private fun VendorNegotiationThread.withDemoActions(): VendorNegotiationThread {
        val sellerTurn = status == VendorNegotiationStatus.CUSTOMER_OFFERED
        return copy(
            nextActor = when (status) {
                VendorNegotiationStatus.CUSTOMER_OFFERED -> "MERCHANT"
                VendorNegotiationStatus.MERCHANT_COUNTERED, VendorNegotiationStatus.REJECTED -> "CUSTOMER"
                else -> null
            },
            latestOfferCfa = sellerCounterCfa ?: customerOfferCfa,
            acceptedPriceCfa = acceptedPriceCfa ?: customerOfferCfa.takeIf { status == VendorNegotiationStatus.ACCEPTED },
            pendingOfferId = "demo-offer-$id".takeIf { sellerTurn },
            merchantActionAllowed = sellerTurn,
            allowedActions = buildSet {
                if (sellerTurn) {
                    add(VendorNegotiationAction.ACCEPT)
                    add(VendorNegotiationAction.REJECT)
                    if (merchantAttemptsRemaining > 0) add(VendorNegotiationAction.COUNTER_OFFER)
                }
                if (status in setOf(VendorNegotiationStatus.CUSTOMER_OFFERED, VendorNegotiationStatus.MERCHANT_COUNTERED, VendorNegotiationStatus.REJECTED)) {
                    add(VendorNegotiationAction.MESSAGE)
                }
            },
        )
    }

    private fun notFound() = ApiResult.Failure(ApiFailure(ApiFailureKind.NotFound, statusCode = 404))
}
