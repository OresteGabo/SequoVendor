package dev.orestegabo.sequovendor.core.negotiation

import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorPendingWrites
import dev.orestegabo.sequovendor.core.catalog.toPendingWriteFailure
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.core.network.safeApiCall
import dev.orestegabo.sequovendor.model.VendorNegotiationAction
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
internal class NetworkVendorNegotiationRepository(
    private val apiClient: VendorNegotiationApiClient,
    private val merchantId: String,
    draftStore: VendorCatalogDraftStore? = null,
    draftScope: VendorCatalogDraftScope? = null,
) : VendorNegotiationRepository {
    init {
        require(draftScope == null || draftScope.merchantId == merchantId)
    }

    private val mutations = Mutex()
    private val pending = VendorPendingWrites(draftStore, draftScope, PendingReply.serializer())

    override suspend fun listThreads(merchantId: String): ApiResult<List<VendorNegotiationThread>> {
        if (merchantId != this.merchantId) return permissionDenied()
        return safeApiCall {
            apiClient.list(merchantId).also { threads ->
                require(threads.all { it.merchantId == merchantId })
            }
        }
    }

    override suspend fun getThread(threadId: String): ApiResult<VendorNegotiationThread> =
        mutations.withLock { request { ApiResult.Success(readCurrentThread(threadId)) } }

    override fun pendingReply(threadId: String): VendorNegotiationPendingReply? = pending.cached(threadId)?.let {
        VendorNegotiationPendingReply(VendorNegotiationAction.valueOf(it.request.offerType), it.reviewedOfferId)
    }

    override suspend fun retryPendingReply(threadId: String): ApiResult<VendorNegotiationThread> =
        mutations.withLock {
            request {
                val current = readCurrentThread(threadId)
                pending.cached(threadId)?.let { submit(threadId, it) } ?: ApiResult.Success(current)
            }
        }

    override suspend fun accept(thread: VendorNegotiationThread) = act(thread, VendorNegotiationAction.ACCEPT)

    override suspend fun reject(thread: VendorNegotiationThread, reason: String) =
        act(thread, VendorNegotiationAction.REJECT, message = reason)

    override suspend fun counter(thread: VendorNegotiationThread, amountCfa: Int) =
        act(thread, VendorNegotiationAction.COUNTER_OFFER, amount = amountCfa)

    override suspend fun message(thread: VendorNegotiationThread, message: String) =
        act(thread, VendorNegotiationAction.MESSAGE, message = message)

    private suspend fun act(
        thread: VendorNegotiationThread,
        action: VendorNegotiationAction,
        amount: Int? = null,
        message: String? = null,
    ): ApiResult<VendorNegotiationThread> {
        if (thread.localDemo || thread.merchantId != merchantId) return permissionDenied()
        val expectedOfferId = thread.pendingOfferId.takeUnless { action == VendorNegotiationAction.MESSAGE }
        if (action !in thread.allowedActions || (action != VendorNegotiationAction.MESSAGE && expectedOfferId.isNullOrBlank())) {
            return ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, code = "bargaining_offer_stale"))
        }

        return mutations.withLock {
            request {
                if (pending.read(thread.id) != null) {
                    return@request ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, code = "bargaining_conflict"))
                }
                val intent = PendingReply(
                    NegotiationActionDto(action.name, amount, message?.trim(), expectedOfferId, Uuid.random().toString()),
                    reviewedOfferId = thread.pendingOfferId,
                )
                pending.write(thread.id, intent)
                submit(thread.id, intent)
            }
        }
    }

    private suspend fun submit(threadId: String, intent: PendingReply): ApiResult<VendorNegotiationThread> {
        val result = try {
            apiClient.submit(threadId, intent.request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val status = (error as? SequoVendorApiException)?.statusCode
            // Losing access on a retry does not resolve an earlier unanswered reply.
            if (status in setOf(400, 409, 422)) pending.write(threadId, null)
            return ApiResult.Failure(error.toNegotiationFailure())
        }
        check(result.merchantId == merchantId && result.id == threadId)
        pending.write(threadId, intent.copy(acknowledged = true))
        return ApiResult.Success(readCurrentThread(threadId))
    }

    private suspend fun readCurrentThread(threadId: String): VendorNegotiationThread {
        val thread = apiClient.get(threadId).also { require(it.merchantId == merchantId && it.id == threadId) }
        // An identical offer from another worker is not evidence this request was recorded.
        if (pending.read(threadId)?.acknowledged == true) pending.write(threadId, null)
        return thread
    }

    private suspend fun request(action: suspend () -> ApiResult<VendorNegotiationThread>): ApiResult<VendorNegotiationThread> =
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ApiResult.Failure(error.toNegotiationFailure())
        }

    private fun permissionDenied() = ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied, statusCode = 403))

    @Serializable
    private data class PendingReply(
        val request: NegotiationActionDto,
        val acknowledged: Boolean = false,
        val reviewedOfferId: String? = null,
    )
}

private fun Exception.toNegotiationFailure(): ApiFailure {
    val code = (this as? SequoVendorApiException)?.responseBody?.let { body ->
        runCatching { defaultNetworkJson.decodeFromString<NegotiationErrorDto>(body).code }.getOrNull()
    }
    return toPendingWriteFailure().copy(code = code)
}

@Serializable
private data class NegotiationErrorDto(val code: String)
