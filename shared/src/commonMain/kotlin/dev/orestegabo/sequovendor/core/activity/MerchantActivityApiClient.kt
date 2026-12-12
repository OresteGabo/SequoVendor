package dev.orestegabo.sequovendor.core.activity

import dev.orestegabo.sequovendor.core.fulfillment.MerchantSubOrderDto
import dev.orestegabo.sequovendor.core.fulfillment.toDomain
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.toApiFailure
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

class MerchantActivityApiClient(
    private val baseUrl: String = NetworkConfig.BaseUrl,
    private val httpClient: HttpClient = createSequoVendorHttpClient(baseUrl),
) {
    suspend fun load(merchantId: String, includeReturns: Boolean = true): ApiResult<MerchantActivitySnapshot> {
        return try {
            val orders = httpClient.get(NetworkConfig.apiUrl("merchant/sub-orders", baseUrl)) {
                parameter("merchantId", merchantId)
                parameter("history", true)
            }.body<List<MerchantSubOrderDto>>().map { it.toDomain() }
            val returns = if (includeReturns) {
                when (val result = loadReturns(merchantId)) {
                    is ApiResult.Success -> result.value
                    is ApiResult.Failure -> return result
                }
            } else emptyList()
            val payouts = httpClient.get(NetworkConfig.apiUrl("settlements/merchant-payouts", baseUrl)) {
                parameter("merchantId", merchantId)
            }.body<List<MerchantPayoutSnapshot>>()
            if (orders.any { it.merchantId != merchantId } || payouts.any { it.merchantId != merchantId }) {
                ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
            } else ApiResult.Success(MerchantActivitySnapshot(orders, returns, payouts))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ApiResult.Failure(error.toApiFailure())
        }
    }

    suspend fun loadReturns(merchantId: String): ApiResult<List<MerchantReturnSnapshot>> = try {
        val returns = httpClient.get(NetworkConfig.apiUrl("returns/merchant", baseUrl)) {
            parameter("merchantId", merchantId)
        }.body<List<MerchantReturnSnapshot>>()
        if (returns.any { it.merchantId != null && it.merchantId != merchantId }) {
            ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
        } else ApiResult.Success(returns)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        ApiResult.Failure(error.toApiFailure())
    }

    fun close() = httpClient.close()
}

data class MerchantActivitySnapshot(
    val orders: List<MerchantSubOrder>,
    val returns: List<MerchantReturnSnapshot>,
    val payouts: List<MerchantPayoutSnapshot>,
)

@Serializable
data class MerchantReturnSnapshot(
    val id: String,
    val orderId: String,
    val status: String,
    val requestedAt: String,
    val droppedAt: String? = null,
    val collectedBySequoAt: String? = null,
    val receivedBySequoAt: String? = null,
    val inspectionDecision: String? = null,
    val refundInstructionState: String? = null,
    val refundPaymentStatus: String? = null,
    val orderPaymentStatus: String? = null,
    val lines: List<MerchantReturnLine> = emptyList(),
    val publicReference: String? = null,
    val orderReference: String? = null,
    val merchantId: String? = null,
    val updatedAt: String? = null,
    val inspectedAt: String? = null,
    val refundInstructedAt: String? = null,
    val custodyState: String? = null,
    val sellerAction: String? = null,
    val eligibility: MerchantReturnEligibility? = null,
    val payoutEffect: String? = null,
) {
    val displayReference: String get() = publicReference?.takeIf(String::isNotBlank) ?: id
    val displayOrderReference: String get() = orderReference?.takeIf(String::isNotBlank) ?: orderId
}

@Serializable
data class MerchantReturnLine(
    val productId: String,
    val productName: String,
    val quantity: Int,
    val optionLabel: String? = null,
)

@Serializable
data class MerchantReturnEligibility(
    val eligible: Boolean,
    val code: String? = null,
    val returnWindowEndsAt: String? = null,
)

@Serializable
data class MerchantPayoutSnapshot(
    val id: String,
    val merchantId: String,
    val orderId: String,
    val sourceOrderItemId: String,
    val merchantNetCfa: Int,
    val commissionCfa: Int,
    val platformMarginCfa: Int,
    val packageReceivedAt: String? = null,
    val payoutEligibleAt: String? = null,
    val payoutDueBy: String? = null,
    val status: String,
    val workflowType: String? = null,
    val activeReturnHold: Boolean = false,
    val activeDisputeHold: Boolean = false,
    val publicReference: String? = null,
    val orderReference: String? = null,
    val sourceOrderItemReference: String? = null,
    val transferStatus: String? = null,
    val adjustments: List<MerchantPayoutAdjustment>? = null,
) {
    val displayReference: String get() = publicReference?.takeIf(String::isNotBlank) ?: id
    val displayOrderReference: String get() = orderReference?.takeIf(String::isNotBlank) ?: orderId

    val recordedStage: MerchantSettlementStage
        get() = when (status) {
            "Accrued", "HeldReturnWindow", "HeldDispute", "Eligible", "Batched", "Approved" -> MerchantSettlementStage.PENDING
            "SentToProvider" -> MerchantSettlementStage.ISSUED
            "Paid" -> MerchantSettlementStage.SETTLED
            "Failed" -> MerchantSettlementStage.FAILED
            "Adjusted" -> MerchantSettlementStage.ADJUSTED
            else -> MerchantSettlementStage.UNKNOWN
        }
}

enum class MerchantSettlementStage { PENDING, ISSUED, SETTLED, FAILED, ADJUSTED, UNKNOWN }

@Serializable
data class MerchantPayoutAdjustment(
    val id: String,
    val direction: String,
    val amountCfa: Int,
    val createdAt: String,
    val publicReference: String? = null,
)
