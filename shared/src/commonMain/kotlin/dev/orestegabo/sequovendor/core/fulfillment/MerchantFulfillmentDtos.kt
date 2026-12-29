package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.model.VendorOrderLine
import dev.orestegabo.sequovendor.model.MerchantSlaInfo
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import kotlinx.serialization.Serializable

@Serializable
data class MerchantSubOrderDto(
    val id: String,
    val subOrderCode: String,
    val orderId: String,
    val merchantId: String,
    val status: MerchantSubOrderStatus,
    val itemSubtotalCfa: Int,
    val commissionRateBps: Int,
    val commissionCfa: Int,
    val merchantNetCfa: Int,
    val packageCount: Int,
    val acceptedAt: String? = null,
    val preparingAt: String? = null,
    val packedReadyAt: String? = null,
    val handedToCourierAt: String? = null,
    val rejectionReason: String? = null,
    val sellerResponseDueAt: String? = null,
    val packingDueAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String,
    val lines: List<VendorOrderLine> = emptyList(),
    val orderStatus: String? = null,
    val orderPaymentStatus: String? = null,
    val orderCreatedAt: String? = null,
    val deliveredAt: String? = null,
    val publicReference: String? = null,
    val orderReference: String? = null,
    val alertUntilAt: String? = null,
    val responseDeadlineAt: String? = null,
    val responseExpiredAt: String? = null,
    val responseState: String? = null,
    val responseExpiryDisposition: String? = null,
    val responseDisposition: String? = null,
    val serverNow: String? = null,
    val fulfillmentMode: String? = null,
    val orderUnderReview: Boolean? = null,
    val testOrder: Boolean? = null,
    val cancellationReviewPending: Boolean = false,
)

@Serializable
data class MerchantFulfillmentSlaDto(
    val subOrderId: String,
    val status: MerchantSubOrderStatus,
    val sellerResponseDueAt: String? = null,
    val packingDueAt: String? = null,
    val overdue: Boolean,
    val overdueReason: String? = null,
)

@Serializable
data class MerchantActionRequestDto(
    val merchantId: String,
)

@Serializable
data class MarkPackedRequestDto(
    val merchantId: String,
    val packageCount: Int,
)

@Serializable
data class RejectMerchantSubOrderRequestDto(
    val merchantId: String,
    val reason: String,
)

fun MerchantSubOrderDto.toDomain(): MerchantSubOrder =
    MerchantSubOrder(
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
        rejectionReason = rejectionReason,
        sellerResponseDueAt = sellerResponseDueAt,
        packingDueAt = packingDueAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lines = lines,
        orderStatus = orderStatus,
        orderPaymentStatus = orderPaymentStatus,
        orderCreatedAt = orderCreatedAt,
        deliveredAt = deliveredAt,
        publicReference = publicReference,
        orderReference = orderReference,
        alertUntilAt = alertUntilAt,
        responseDeadlineAt = responseDeadlineAt,
        responseExpiredAt = responseExpiredAt,
        responseState = responseState ?: "LEGACY_UNTIMED",
        responseExpiryDisposition = responseExpiryDisposition,
        responseDisposition = responseDisposition,
        serverNow = serverNow,
        fulfillmentMode = fulfillmentMode,
        orderUnderReview = orderUnderReview,
        testOrder = testOrder,
        cancellationReviewPending = cancellationReviewPending,
    )

fun MerchantFulfillmentSlaDto.toDomain(): MerchantSlaInfo =
    MerchantSlaInfo(
        sellerResponseDueAt = sellerResponseDueAt,
        packingDueAt = packingDueAt,
        sellerResponseOverdue = overdue && status == MerchantSubOrderStatus.MERCHANT_PENDING,
        packingOverdue = overdue && status in setOf(
            MerchantSubOrderStatus.ACCEPTED,
            MerchantSubOrderStatus.PREPARING,
        ),
    )
