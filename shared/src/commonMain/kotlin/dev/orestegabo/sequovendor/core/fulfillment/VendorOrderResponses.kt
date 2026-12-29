package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlinx.serialization.Serializable
import kotlin.time.Instant

internal enum class VendorOrderResponseFeedback { Confirmed, Refused, Expired, Changed, Unconfirmed, Failed }

internal data class VendorOrderResponseNotice(
    val feedback: VendorOrderResponseFeedback,
    val error: ApiFailure? = null,
    val canCheckStatus: Boolean = false,
    val canRetry: Boolean = false,
    val orderReference: String? = null,
)

@Serializable
internal data class VendorOrderResponseAttempt(
    val partId: String,
    val merchantId: String,
    val reference: String,
    val action: VendorOrderAction,
    val reason: String?,
) {
    init {
        require(action == VendorOrderAction.Accept || action == VendorOrderAction.Reject)
        require(action != VendorOrderAction.Reject || !reason.isNullOrBlank())
    }

    fun readback(order: MerchantSubOrder, failure: ApiFailure?): VendorOrderResponseNotice {
        val feedback = when {
            order.hasExpiredMerchantResponse() -> VendorOrderResponseFeedback.Expired
            action == VendorOrderAction.Accept && order.status in confirmedStatuses -> VendorOrderResponseFeedback.Confirmed
            action == VendorOrderAction.Reject && order.status == MerchantSubOrderStatus.REJECTED &&
                order.rejectionReason?.trim() == reason -> VendorOrderResponseFeedback.Refused
            !order.canRespondToMerchantOrder() || failure.isResponseConflict() -> VendorOrderResponseFeedback.Changed
            failure.mayHaveRecordedOrderAction() -> VendorOrderResponseFeedback.Unconfirmed
            else -> VendorOrderResponseFeedback.Failed
        }
        val uncertain = feedback == VendorOrderResponseFeedback.Unconfirmed
        return VendorOrderResponseNotice(
            feedback = feedback,
            error = failure.takeIf { feedback == VendorOrderResponseFeedback.Failed || uncertain },
            canCheckStatus = uncertain,
            canRetry = uncertain,
            orderReference = order.displayReference,
        )
    }

    fun withoutReadback(failure: ApiFailure): VendorOrderResponseNotice {
        val feedback = when {
            failure.code == "merchant_response_deadline_expired" -> VendorOrderResponseFeedback.Expired
            failure.isResponseConflict() -> VendorOrderResponseFeedback.Changed
            failure.mayHaveRecordedOrderAction() -> VendorOrderResponseFeedback.Unconfirmed
            else -> VendorOrderResponseFeedback.Failed
        }
        return VendorOrderResponseNotice(
            feedback = feedback,
            error = failure.takeIf { feedback == VendorOrderResponseFeedback.Failed || feedback == VendorOrderResponseFeedback.Unconfirmed },
            canCheckStatus = feedback != VendorOrderResponseFeedback.Failed,
            orderReference = reference,
        )
    }

    private companion object {
        val confirmedStatuses = setOf(
            MerchantSubOrderStatus.ACCEPTED, MerchantSubOrderStatus.PREPARING,
            MerchantSubOrderStatus.PACKED_READY, MerchantSubOrderStatus.HANDED_TO_COURIER,
        )
    }
}

internal data class VendorOrderResponseUpdate(
    val order: MerchantSubOrder?,
    val notice: VendorOrderResponseNotice,
    val submissionFailure: ApiFailure? = null,
)

internal suspend fun MerchantFulfillmentRepository.submitOrderResponse(attempt: VendorOrderResponseAttempt): VendorOrderResponseUpdate {
    val result = if (attempt.action == VendorOrderAction.Accept) accept(attempt.partId, attempt.merchantId)
    else reject(attempt.partId, attempt.merchantId, requireNotNull(attempt.reason))
    return when (result) {
        is ApiResult.Success -> VendorOrderResponseUpdate(result.value, attempt.readback(result.value, null))
        is ApiResult.Failure -> readOrderResponse(attempt, result.error)
    }
}

internal suspend fun MerchantFulfillmentRepository.readOrderResponse(
    attempt: VendorOrderResponseAttempt,
    submissionFailure: ApiFailure,
): VendorOrderResponseUpdate = when (val current = getSubOrder(attempt.partId, attempt.merchantId)) {
    is ApiResult.Success -> VendorOrderResponseUpdate(current.value, attempt.readback(current.value, submissionFailure), submissionFailure)
    is ApiResult.Failure -> {
        val notice = when (current.error.kind) {
            ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired ->
                VendorOrderResponseNotice(VendorOrderResponseFeedback.Failed, current.error, orderReference = attempt.reference)
            ApiFailureKind.NotFound -> attempt.withoutReadback(submissionFailure).copy(
                feedback = if (submissionFailure.code == "merchant_response_deadline_expired") {
                    VendorOrderResponseFeedback.Expired
                } else VendorOrderResponseFeedback.Changed,
                canCheckStatus = false,
                error = null,
            )
            else -> attempt.withoutReadback(submissionFailure)
        }
        VendorOrderResponseUpdate(null, notice, submissionFailure)
    }
}

internal fun MerchantSubOrder.canRespondToMerchantOrder(): Boolean =
    status == MerchantSubOrderStatus.MERCHANT_PENDING && !cancellationReviewPending &&
        orderPaymentStatus?.equals("Validated", ignoreCase = true) != false &&
        (orderStatus == null || orderStatus in setOf("ACCEPTED_FOR_FULFILLMENT", "AcceptedForFulfillment")) &&
        deliveredAt == null && !hasExpiredMerchantResponse()

internal fun MerchantSubOrder.hasExpiredMerchantResponse(): Boolean {
    if (responseExpiredAt != null || responseState == "EXPIRED") return true
    if (status != MerchantSubOrderStatus.MERCHANT_PENDING) return false
    val deadline = responseDeadlineAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return false
    val latestServerTime = serverNow?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return false
    return latestServerTime >= deadline
}

private fun ApiFailure?.isResponseConflict(): Boolean = this != null && (
    statusCode == 409 || code in setOf(
        "merchant_response_conflict", "invalid_merchant_fulfillment_transition", "order_not_paid_or_active",
    )
)

internal fun ApiFailure?.mayHaveRecordedOrderAction(): Boolean = this != null && (
    kind == ApiFailureKind.NetworkUnavailable || kind == ApiFailureKind.ServerUnavailable ||
        statusCode == 408 || (kind == ApiFailureKind.Unexpected && statusCode == null && code == null)
)
