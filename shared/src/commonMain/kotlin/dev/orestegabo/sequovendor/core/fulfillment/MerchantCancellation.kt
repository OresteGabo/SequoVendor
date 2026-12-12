package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.core.network.ApiFailure
import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Serializable
enum class MerchantCancellationAction { CANCEL, REQUEST_REVIEW, NONE }

@Serializable
enum class MerchantCancellationOutcome { CANCELLED, REVIEW_REQUESTED }

@Serializable
data class MerchantCancellationEligibility(val action: MerchantCancellationAction, val reasonCode: String? = null)

@Serializable
data class MerchantCancellationOperation(
    val id: String,
    val orderId: String,
    val subOrderId: String,
    val merchantId: String,
    val action: MerchantCancellationAction,
    val outcome: MerchantCancellationOutcome,
    val actorUserId: String,
    val reason: String,
    val idempotencyKey: String,
    val createdAt: String,
    val paymentStatus: String,
    val refundExecuted: Boolean,
) {
    internal fun matches(attempt: MerchantCancellationAttempt): Boolean =
        subOrderId == attempt.subOrderId && merchantId == attempt.merchantId && actorUserId == attempt.actorUserId &&
            idempotencyKey == attempt.idempotencyKey && action == attempt.action && reason == attempt.normalizedReason

    internal fun hasConsistentOutcome(): Boolean = when (action) {
        MerchantCancellationAction.CANCEL -> outcome == MerchantCancellationOutcome.CANCELLED
        MerchantCancellationAction.REQUEST_REVIEW -> outcome == MerchantCancellationOutcome.REVIEW_REQUESTED
        MerchantCancellationAction.NONE -> false
    }
}

@OptIn(ExperimentalUuidApi::class)
@Serializable
data class MerchantCancellationAttempt(
    val subOrderId: String,
    val merchantId: String,
    val actorUserId: String,
    val action: MerchantCancellationAction,
    val reason: String,
    @Required
    val idempotencyKey: String = Uuid.random().toString(),
) {
    internal val normalizedReason: String get() = reason.trim()
}

sealed interface MerchantCancellationUpdate {
    data class Recorded(val operation: MerchantCancellationOperation) : MerchantCancellationUpdate

    data class Changed(
        val eligibility: MerchantCancellationEligibility?,
        val existingOperation: MerchantCancellationOperation? = null,
    ) : MerchantCancellationUpdate

    data class Unconfirmed(val error: ApiFailure? = null, val canRetry: Boolean = false) : MerchantCancellationUpdate
    data class Failed(val error: ApiFailure, val submissionRejected: Boolean = false) : MerchantCancellationUpdate
}

const val MerchantCancellationReasonMaxLength = 255

fun isValidMerchantCancellationReason(reason: String): Boolean {
    val normalized = reason.trim()
    return normalized.length in 1..MerchantCancellationReasonMaxLength && normalized.none { it.isISOControl() }
}

@Serializable
internal data class MerchantCancellationRequest(
    val merchantId: String,
    val action: MerchantCancellationAction,
    val reason: String,
    val idempotencyKey: String,
)
