package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlinx.serialization.Serializable

internal enum class VendorPackingFeedback { PreparationStarted, Ready, InvalidPackageCount, Changed, Unconfirmed, Failed }

internal data class VendorPackingNotice(
    val feedback: VendorPackingFeedback,
    val error: ApiFailure? = null,
    val canCheckStatus: Boolean = false,
    val canRetry: Boolean = false,
)

internal data class VendorPackingUpdate(
    val order: MerchantSubOrder?,
    val notice: VendorPackingNotice,
    val submissionFailure: ApiFailure? = null,
)

@Serializable
internal data class VendorPackingAttempt(
    val partId: String,
    val merchantId: String,
    val reference: String,
    val action: VendorOrderAction,
    val packageCount: Int? = null,
) {
    init {
        require(action == VendorOrderAction.StartPreparation || action == VendorOrderAction.MarkPacked)
    }

    internal fun requiresPackageCount(): Boolean = action == VendorOrderAction.MarkPacked && (packageCount ?: 0) <= 0

    internal fun confirmedBy(order: MerchantSubOrder): VendorPackingFeedback? = when (action) {
        VendorOrderAction.StartPreparation -> VendorPackingFeedback.PreparationStarted.takeIf {
            !order.preparingAt.isNullOrBlank() && order.status in preparingOrLater
        }
        VendorOrderAction.MarkPacked -> VendorPackingFeedback.Ready.takeIf {
            !order.packedReadyAt.isNullOrBlank() && order.status in packedOrLater && order.packageCount == packageCount
        }
        else -> error("Only preparation and packing can be reconciled here.")
    }

    internal fun stillAwaitingAction(order: MerchantSubOrder): Boolean {
        val expected = if (action == VendorOrderAction.StartPreparation) MerchantSubOrderStatus.ACCEPTED else MerchantSubOrderStatus.PREPARING
        return order.status == expected && !order.cancellationReviewPending &&
            !order.hasExpiredMerchantResponse() && order.deliveredAt == null &&
            order.orderPaymentStatus?.equals("Validated", ignoreCase = true) != false &&
            (order.orderStatus == null || order.orderStatus in activeParentStatuses)
    }

    private companion object {
        val packedOrLater = setOf(MerchantSubOrderStatus.PACKED_READY, MerchantSubOrderStatus.HANDED_TO_COURIER)
        val preparingOrLater = packedOrLater + MerchantSubOrderStatus.PREPARING
        val activeParentStatuses = setOf("ACCEPTED_FOR_FULFILLMENT", "AcceptedForFulfillment")
    }
}

internal fun parsePackingPackageCount(text: String?): Int? = text?.trim()
    ?.takeIf { it.isNotEmpty() && it.all { character -> character in '0'..'9' } }
    ?.toIntOrNull()
    ?.takeIf { it > 0 }

internal suspend fun MerchantFulfillmentRepository.submitPackingAction(attempt: VendorPackingAttempt): VendorPackingUpdate {
    if (attempt.requiresPackageCount()) return invalidPackageCount()
    val result = if (attempt.action == VendorOrderAction.StartPreparation) startPreparation(attempt.partId, attempt.merchantId)
    else markPacked(attempt.partId, attempt.merchantId, requireNotNull(attempt.packageCount))
    return when (result) {
        is ApiResult.Success -> attempt.confirmedBy(result.value)?.let { VendorPackingUpdate(result.value, VendorPackingNotice(it)) }
            ?: readPackingAction(attempt)
        is ApiResult.Failure -> when {
            result.error.code == "invalid_merchant_package_count" -> invalidPackageCount(result.error)
            result.error.isPackingConflict() || result.error.mayHaveRecordedOrderAction() -> readPackingAction(attempt, result.error)
            else -> VendorPackingUpdate(null, VendorPackingNotice(VendorPackingFeedback.Failed, result.error), result.error)
        }
    }
}

internal suspend fun MerchantFulfillmentRepository.readPackingAction(
    attempt: VendorPackingAttempt,
    submissionFailure: ApiFailure? = null,
): VendorPackingUpdate {
    if (attempt.requiresPackageCount()) return invalidPackageCount()
    return when (val current = getSubOrder(attempt.partId, attempt.merchantId)) {
        is ApiResult.Success -> {
            val order = current.value
            val confirmed = attempt.confirmedBy(order)
            val notice = when {
                confirmed != null -> VendorPackingNotice(confirmed)
                submissionFailure.isPackingConflict() || !attempt.stillAwaitingAction(order) ->
                    VendorPackingNotice(VendorPackingFeedback.Changed, submissionFailure)
                else -> VendorPackingNotice(VendorPackingFeedback.Unconfirmed, submissionFailure, canCheckStatus = true, canRetry = true)
            }
            VendorPackingUpdate(order, notice, submissionFailure)
        }
        is ApiResult.Failure -> {
            val error = current.error
            val notice = when (error.kind) {
                ApiFailureKind.PermissionDenied, ApiFailureKind.SessionExpired -> VendorPackingNotice(VendorPackingFeedback.Failed, error)
                ApiFailureKind.NotFound -> VendorPackingNotice(VendorPackingFeedback.Changed, submissionFailure ?: error)
                else -> if (submissionFailure.isPackingConflict()) {
                    VendorPackingNotice(VendorPackingFeedback.Changed, submissionFailure, canCheckStatus = true)
                } else {
                    VendorPackingNotice(VendorPackingFeedback.Unconfirmed, error, canCheckStatus = true)
                }
            }
            VendorPackingUpdate(null, notice, submissionFailure)
        }
    }
}

private fun invalidPackageCount(error: ApiFailure? = null): VendorPackingUpdate =
    VendorPackingUpdate(null, VendorPackingNotice(VendorPackingFeedback.InvalidPackageCount, error), error)

private fun ApiFailure?.isPackingConflict(): Boolean = this != null && (
    statusCode == 409 || code in setOf(
        "merchant_cancellation_review_pending", "order_not_paid_or_active", "merchant_response_deadline_expired",
        "invalid_merchant_fulfillment_transition", "merchant_sub_order_not_found",
    )
)
