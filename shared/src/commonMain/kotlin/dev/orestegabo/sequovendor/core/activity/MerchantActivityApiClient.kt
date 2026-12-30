package dev.orestegabo.sequovendor.core.activity

import dev.orestegabo.sequovendor.core.fulfillment.MerchantSubOrderDto
import dev.orestegabo.sequovendor.core.fulfillment.toDomain
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.bindMerchant
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.toApiFailure
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.appendPathSegments
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

class MerchantActivityApiClient(
    private val baseUrl: String = NetworkConfig.BaseUrl,
    private val httpClient: HttpClient = createSequoVendorHttpClient(baseUrl),
) {
    suspend fun load(merchantId: String, includeReturns: Boolean = true): ApiResult<MerchantActivitySnapshot> {
        val orders = when (val result = loadOrderHistory(merchantId)) {
            is ApiResult.Success -> result.value
            is ApiResult.Failure -> return result
        }
        val returns = if (includeReturns) {
            when (val result = loadReturns(merchantId)) {
                is ApiResult.Success -> result.value
                is ApiResult.Failure -> return result
            }
        } else emptyList()
        return when (val result = loadPayouts(merchantId)) {
            is ApiResult.Success -> ApiResult.Success(MerchantActivitySnapshot(orders, returns, result.value))
            is ApiResult.Failure -> result
        }
    }

    internal suspend fun loadOrderHistory(merchantId: String): ApiResult<List<MerchantSubOrder>> = try {
        val orders = httpClient.get(NetworkConfig.apiUrl("merchant/sub-orders", baseUrl)) {
            parameter("merchantId", merchantId)
            parameter("history", true)
        }.body<List<MerchantSubOrderDto>>().map { it.toDomain() }
        if (orders.any { it.merchantId != merchantId }) {
            ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
        } else ApiResult.Success(orders)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        ApiResult.Failure(error.toApiFailure())
    }

    internal suspend fun loadPayouts(merchantId: String): ApiResult<List<MerchantPayoutSnapshot>> = try {
        val payouts = httpClient.get(NetworkConfig.apiUrl("settlements/merchant-payouts", baseUrl)) {
            parameter("merchantId", merchantId)
        }.body<List<MerchantPayoutSnapshot>>()
        when {
            payouts.any { it.merchantId != merchantId } -> ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
            !payouts.haveConsistentTransfers() -> ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected))
            else -> ApiResult.Success(payouts)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        ApiResult.Failure(error.toApiFailure())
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

    suspend fun reportReturnIssue(
        merchantId: String,
        returnId: String,
        note: String,
        idempotencyKey: String,
    ): ApiResult<MerchantReturnIssue> = try {
        val report = httpClient.post(NetworkConfig.apiUrl("returns/merchant", baseUrl)) {
            url { appendPathSegments(returnId, "issues", encodeSlash = true) }
            bindMerchant(merchantId)
            setBody(MerchantReturnIssueRequest(merchantId, note, idempotencyKey))
        }.body<MerchantReturnIssue>()
        ApiResult.Success(report)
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
    val refundCompletedAt: String? = null,
    val issueReport: MerchantReturnIssue? = null,
    val custodyState: String? = null,
    val sellerAction: String? = null,
    val eligibility: MerchantReturnEligibility? = null,
    val payoutEffect: String? = null,
) {
    val displayReference: String get() = publicReference?.takeIf(String::isNotBlank) ?: id
    val displayOrderReference: String get() = orderReference?.takeIf(String::isNotBlank) ?: orderId
}

@Serializable
private data class MerchantReturnIssueRequest(val merchantId: String, val note: String, val idempotencyKey: String)

@Serializable
data class MerchantReturnIssue(val id: String, val createdAt: String)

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
    val grossSalesCfa: Long? = null,
    val ledgerNetCfa: Long? = null,
    val ledgerCommissionCfa: Long? = null,
    val payoutTransfer: MerchantPayoutTransfer? = null,
    val transferContributionCfa: Long? = null,
    val payoutTransferAttempts: List<MerchantPayoutTransferAttempt> = emptyList(),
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
data class MerchantPayoutTransfer(
    val id: String,
    val publicReference: String? = null,
    val status: String,
    val amountCfa: Long,
    val initiatedAt: String? = null,
    val confirmedAt: String? = null,
    val failedAt: String? = null,
) {
    val displayReference: String get() = publicReference?.takeIf(String::isNotBlank) ?: id
}

@Serializable
data class MerchantPayoutAdjustment(
    val id: String,
    val direction: String,
    val amountCfa: Int,
    val createdAt: String,
    val publicReference: String? = null,
)

@Serializable
data class MerchantPayoutTransferAttempt(val transfer: MerchantPayoutTransfer, val contributionCfa: Long)

internal fun MerchantPayoutSnapshot.transferContributions(): List<MerchantPayoutSnapshot> {
    if (payoutTransferAttempts.isEmpty()) return listOf(this).takeIf { payoutTransfer != null }.orEmpty()
    return payoutTransferAttempts.map { attempt ->
        copy(payoutTransfer = attempt.transfer, transferContributionCfa = attempt.contributionCfa)
    }
}

private fun List<MerchantPayoutSnapshot>.haveConsistentTransfers(): Boolean {
    val transfers = flatMap { row -> row.payoutTransferAttempts.map { it.transfer } + listOfNotNull(row.payoutTransfer) }
    return transfers.none { it.id.isBlank() || it.amountCfa <= 0L } &&
        transfers.groupBy { it.id }.values.all { it.distinct().size == 1 } &&
        all { row -> row.payoutTransferAttempts.map { it.transfer.id }.distinct().size == row.payoutTransferAttempts.size }
}
