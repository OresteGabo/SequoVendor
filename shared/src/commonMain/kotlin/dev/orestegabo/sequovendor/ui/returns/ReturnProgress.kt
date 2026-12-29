package dev.orestegabo.sequovendor.ui.returns

import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

internal enum class ReturnStepState(val label: StringResource) {
    Recorded(Res.string.returns_step_recorded),
    InProgress(Res.string.returns_step_in_progress),
    Upcoming(Res.string.returns_step_upcoming),
    Closed(Res.string.returns_step_closed),
}

internal data class ReturnStep(
    val title: StringResource,
    val state: ReturnStepState,
    val recordedAt: String? = null,
)

internal val MerchantReturnSnapshot.refundComplete: Boolean
    get() = refundPaymentStatus == "CONFIRMED" || refundPaymentStatus == "PROVIDER_CONFIRMED"

private val MerchantReturnSnapshot.returnRejected: Boolean
    get() = status == "Rejected" || inspectionDecision == "REJECTED"

internal val MerchantReturnSnapshot.hasDisputeHold: Boolean
    get() = payoutEffect == "DISPUTE_HOLD" || payoutEffect == "BOTH_HOLDS"

private val MerchantReturnSnapshot.receiptRecorded: Boolean
    get() = receivedBySequoAt != null || custodyState == "RECEIVED_BY_SEQUO" || status == "ReceivedBySequo"

private val MerchantReturnSnapshot.collectionRecorded: Boolean
    get() = collectedBySequoAt != null || custodyState == "COLLECTED_BY_SEQUO" || status == "CollectedBySequo"

internal fun MerchantReturnSnapshot.sellerNextStep(): StringResource = when {
    refundComplete -> Res.string.returns_next_refunded
    returnRejected -> Res.string.returns_next_rejected
    refundInstructionState == "LEGACY_REVIEW_REQUIRED" || refundPaymentStatus == "REVIEW_REQUIRED" ->
        Res.string.returns_next_payment_review
    refundPaymentStatus == "NOT_SUBMITTED" && refundInstructionState == "REQUESTED" ->
        Res.string.returns_next_payment_submission
    refundInstructionState == "REQUESTED" || status == "RefundPending" -> Res.string.returns_next_payment
    inspectionDecision == "ACCEPTED" -> Res.string.returns_next_inspection_accepted
    receiptRecorded -> Res.string.returns_next_inspection
    collectionRecorded -> Res.string.returns_next_receipt
    custodyState == "WITH_RELAY" || droppedAt != null || status == "DroppedAtRelay" -> Res.string.returns_next_collection
    sellerAction == "COORDINATE_CUSTOMER_MANAGED_RETURN" -> Res.string.returns_seller_coordination
    custodyState == "AWAITING_DROPOFF" || status == "AwaitingRelayDropoff" -> Res.string.returns_next_dropoff
    status == "Requested" -> Res.string.returns_next_requested
    else -> Res.string.returns_next_check_support
}

internal fun MerchantReturnSnapshot.returnTimeline(): List<ReturnStep> {
    fun pending(current: Boolean) = when {
        returnRejected || refundComplete -> ReturnStepState.Closed
        current -> ReturnStepState.InProgress
        else -> ReturnStepState.Upcoming
    }
    val dropoffRecorded = droppedAt != null || custodyState == "WITH_RELAY" || status == "DroppedAtRelay"
    val awaitingDropoff = status == "AwaitingRelayDropoff" || custodyState == "AWAITING_DROPOFF"
    val inspectionRecorded = inspectionDecision == "ACCEPTED" || inspectionDecision == "REJECTED"
    val refundInstructed = refundInstructionState == "REQUESTED" ||
        refundInstructionState == "LEGACY_REVIEW_REQUIRED" || status == "RefundPending"
    val awaitingInspection = !inspectionRecorded && !refundInstructed
    return buildList {
        add(ReturnStep(Res.string.finance_return_requested, ReturnStepState.Recorded, requestedAt))
        if (!dropoffRecorded && !awaitingDropoff && !collectionRecorded && !receiptRecorded && awaitingInspection) {
            val guidance = when {
                sellerAction == "COORDINATE_CUSTOMER_MANAGED_RETURN" -> Res.string.returns_awaiting_coordination
                status == "Requested" || custodyState == "AWAITING_SEQUO_INSTRUCTIONS" -> Res.string.returns_awaiting_instructions
                else -> null
            }
            guidance?.let { add(ReturnStep(it, pending(true))) }
        }
        if (dropoffRecorded || awaitingDropoff) {
            add(ReturnStep(
                if (dropoffRecorded) Res.string.finance_return_dropped else Res.string.finance_return_awaiting_dropoff,
                if (dropoffRecorded) ReturnStepState.Recorded
                else pending(!collectionRecorded && !receiptRecorded && awaitingInspection),
                droppedAt,
            ))
        }
        add(ReturnStep(
            if (collectionRecorded) Res.string.finance_return_collected else Res.string.returns_step_collection,
            if (collectionRecorded) ReturnStepState.Recorded
            else pending(dropoffRecorded && !receiptRecorded && awaitingInspection),
            collectedBySequoAt,
        ))
        add(ReturnStep(
            if (receiptRecorded) Res.string.finance_return_received else Res.string.returns_step_receipt,
            if (receiptRecorded) ReturnStepState.Recorded else pending(collectionRecorded && awaitingInspection),
            receivedBySequoAt,
        ))
        add(ReturnStep(
            when (inspectionDecision) {
                "ACCEPTED" -> Res.string.returns_step_inspection_accepted
                "REJECTED" -> Res.string.returns_step_inspection_rejected
                else -> Res.string.finance_inspection
            },
            if (inspectionRecorded) ReturnStepState.Recorded else pending(receiptRecorded && awaitingInspection),
            inspectedAt.takeIf { inspectionRecorded },
        ))
        add(ReturnStep(
            when {
                refundComplete -> Res.string.returns_refund_complete
                returnRejected -> Res.string.returns_refund_not_due
                refundInstructionState == "LEGACY_REVIEW_REQUIRED" || refundPaymentStatus == "REVIEW_REQUIRED" ->
                    Res.string.returns_refund_under_review
                refundPaymentStatus == "NOT_SUBMITTED" && refundInstructed -> Res.string.finance_refund_requested
                refundInstructed -> Res.string.finance_return_refund_pending
                else -> Res.string.finance_refund_payment
            },
            if (refundComplete) ReturnStepState.Recorded else pending(refundInstructed || inspectionDecision == "ACCEPTED"),
            if (refundComplete) refundCompletedAt else null,
        ))
    }
}
