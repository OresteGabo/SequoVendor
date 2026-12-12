package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.core.network.safeApiCall
import dev.orestegabo.sequovendor.core.network.toApiFailure
import dev.orestegabo.sequovendor.model.MerchantSlaInfo
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.CANCELLED
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.HANDED_TO_COURIER
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus.REJECTED
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

internal fun MerchantSubOrder.hasClosedCustomerOrder(): Boolean = !deliveredAt.isNullOrBlank() ||
    orderStatus in setOf("DELIVERED", "CANCELLED", "RETURN_REQUESTED", "RETURNED", "REFUNDED")

internal fun MerchantSubOrder.isMerchantHistory(): Boolean = hasClosedCustomerOrder() ||
    status in setOf(HANDED_TO_COURIER, REJECTED, CANCELLED)

interface MerchantFulfillmentRepository {
    suspend fun listSubOrders(
        merchantId: String,
        status: MerchantSubOrderStatus? = null,
        history: Boolean = false,
    ): ApiResult<List<MerchantSubOrder>>

    suspend fun getSubOrder(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder>

    suspend fun getSla(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSlaInfo>

    suspend fun accept(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder>

    suspend fun startPreparation(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder>

    suspend fun markPacked(
        subOrderId: String,
        merchantId: String,
        packageCount: Int,
    ): ApiResult<MerchantSubOrder>

    suspend fun handoff(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder>

    suspend fun getHandoff(subOrderId: String, merchantId: String): ApiResult<MerchantHandoffSnapshot>

    suspend fun reject(
        subOrderId: String,
        merchantId: String,
        reason: String,
    ): ApiResult<MerchantSubOrder>

    suspend fun getCancellationEligibility(subOrderId: String, merchantId: String): ApiResult<MerchantCancellationEligibility>

    suspend fun getCancellationHistory(
        subOrderId: String,
        merchantId: String,
        idempotencyKey: String? = null,
    ): ApiResult<List<MerchantCancellationOperation>>

    suspend fun submitCancellation(attempt: MerchantCancellationAttempt): MerchantCancellationUpdate

    suspend fun checkCancellation(attempt: MerchantCancellationAttempt): MerchantCancellationUpdate
}

class NetworkMerchantFulfillmentRepository(
    private val apiClient: MerchantFulfillmentApiClient,
    private val actorUserId: String? = null,
) : MerchantFulfillmentRepository {
    override suspend fun listSubOrders(
        merchantId: String,
        status: MerchantSubOrderStatus?,
        history: Boolean,
    ): ApiResult<List<MerchantSubOrder>> =
        safeApiCall { apiClient.listSubOrders(merchantId, status, history) }

    override suspend fun getSubOrder(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder> =
        safeApiCall { apiClient.getSubOrder(subOrderId, merchantId) }

    override suspend fun getSla(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSlaInfo> =
        safeApiCall { apiClient.getSla(subOrderId, merchantId) }

    override suspend fun accept(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder> =
        merchantFulfillmentCall { apiClient.accept(subOrderId, merchantId) }

    override suspend fun startPreparation(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder> =
        merchantFulfillmentCall { apiClient.startPreparation(subOrderId, merchantId) }

    override suspend fun markPacked(
        subOrderId: String,
        merchantId: String,
        packageCount: Int,
    ): ApiResult<MerchantSubOrder> =
        merchantFulfillmentCall { apiClient.markPacked(subOrderId, merchantId, packageCount) }

    override suspend fun handoff(
        subOrderId: String,
        merchantId: String,
    ): ApiResult<MerchantSubOrder> =
        merchantFulfillmentCall { apiClient.handoff(subOrderId, merchantId) }

    override suspend fun getHandoff(subOrderId: String, merchantId: String): ApiResult<MerchantHandoffSnapshot> =
        merchantFulfillmentCall { apiClient.getHandoff(subOrderId, merchantId) }

    override suspend fun reject(
        subOrderId: String,
        merchantId: String,
        reason: String,
    ): ApiResult<MerchantSubOrder> =
        merchantFulfillmentCall { apiClient.reject(subOrderId, merchantId, reason) }

    override suspend fun getCancellationEligibility(subOrderId: String, merchantId: String): ApiResult<MerchantCancellationEligibility> =
        merchantFulfillmentCall { apiClient.getCancellationEligibility(subOrderId, merchantId) }

    override suspend fun getCancellationHistory(
        subOrderId: String,
        merchantId: String,
        idempotencyKey: String?,
    ): ApiResult<List<MerchantCancellationOperation>> =
        merchantFulfillmentCall { apiClient.getCancellationHistory(subOrderId, merchantId, idempotencyKey) }

    override suspend fun submitCancellation(attempt: MerchantCancellationAttempt): MerchantCancellationUpdate {
        rejectedAttempt(attempt)?.let { return it }
        return when (val result = merchantFulfillmentCall { apiClient.submitCancellation(attempt) }) {
            is ApiResult.Success -> MerchantCancellationUpdate.Recorded(result.value)
            is ApiResult.Failure -> {
                val error = result.error
                if (error.statusCode == 409 || error.mayNeedCancellationReadback()) reconcileCancellation(attempt, error)
                else MerchantCancellationUpdate.Failed(error, submissionRejected = true)
            }
        }
    }

    override suspend fun checkCancellation(attempt: MerchantCancellationAttempt): MerchantCancellationUpdate =
        rejectedAttempt(attempt) ?: reconcileCancellation(attempt)

    private suspend fun reconcileCancellation(
        attempt: MerchantCancellationAttempt,
        submissionError: ApiFailure? = null,
    ): MerchantCancellationUpdate {
        val exact = when (val history = getCancellationHistory(attempt.subOrderId, attempt.merchantId, attempt.idempotencyKey)) {
            is ApiResult.Success -> history.value.singleOrNull()
            is ApiResult.Failure -> return cancellationReadFailed(history.error)
        }
        if (exact != null) {
            return if (exact.matches(attempt)) MerchantCancellationUpdate.Recorded(exact)
            else MerchantCancellationUpdate.Changed(eligibility = null, existingOperation = exact)
        }

        val eligibility = when (val result = getCancellationEligibility(attempt.subOrderId, attempt.merchantId)) {
            is ApiResult.Success -> result.value
            is ApiResult.Failure -> return cancellationReadFailed(result.error)
        }
        if (eligibility.action == attempt.action) {
            return if (submissionError?.statusCode == 409) MerchantCancellationUpdate.Changed(eligibility)
            else MerchantCancellationUpdate.Unconfirmed(submissionError, canRetry = submissionError?.kind != ApiFailureKind.RateLimited)
        }

        // A commit can become visible between the first history read and the eligibility response.
        return when (val history = getCancellationHistory(attempt.subOrderId, attempt.merchantId)) {
            is ApiResult.Success -> {
                val existing = history.value.singleOrNull()
                if (existing != null && existing.matches(attempt)) MerchantCancellationUpdate.Recorded(existing)
                else MerchantCancellationUpdate.Changed(eligibility, existing)
            }
            is ApiResult.Failure -> cancellationReadFailed(history.error)
        }
    }

    private fun rejectedAttempt(attempt: MerchantCancellationAttempt): MerchantCancellationUpdate.Failed? = when {
        attempt.actorUserId.isBlank() || (actorUserId != null && attempt.actorUserId != actorUserId) ->
            MerchantCancellationUpdate.Failed(ApiFailure(ApiFailureKind.PermissionDenied, statusCode = 403))
        attempt.action == MerchantCancellationAction.NONE || !isValidMerchantCancellationReason(attempt.reason) ->
            MerchantCancellationUpdate.Failed(ApiFailure(ApiFailureKind.Unexpected, statusCode = 400), submissionRejected = true)
        else -> null
    }
}

private fun cancellationReadFailed(error: ApiFailure): MerchantCancellationUpdate =
    if (error.mayNeedCancellationReadback()) MerchantCancellationUpdate.Unconfirmed(error)
    else MerchantCancellationUpdate.Failed(error)

private fun ApiFailure.mayNeedCancellationReadback(): Boolean =
    kind == ApiFailureKind.NetworkUnavailable || kind == ApiFailureKind.ServerUnavailable || kind == ApiFailureKind.RateLimited ||
        statusCode == 408 || (kind == ApiFailureKind.Unexpected && statusCode == null)

private suspend fun <T> merchantFulfillmentCall(call: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(call())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        val code = (failure as? SequoVendorApiException)?.responseBody?.let { body ->
            runCatching { defaultNetworkJson.decodeFromString<MerchantActionError>(body).code }.getOrNull()
        }
        ApiResult.Failure(failure.toApiFailure().copy(code = code))
    }

@Serializable
private data class MerchantActionError(val code: String)
