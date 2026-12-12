package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.bindMerchant
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.MerchantSlaInfo
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.encodeURLPathPart

class MerchantFulfillmentApiClient(
    private val baseUrl: String = NetworkConfig.BaseUrl,
    private val httpClient: HttpClient = createSequoVendorHttpClient(baseUrl),
) {
    suspend fun listSubOrders(
        merchantId: String,
        status: MerchantSubOrderStatus? = null,
        history: Boolean = false,
    ): List<MerchantSubOrder> {
        val snapshots = httpClient.get(NetworkConfig.apiUrl("merchant/sub-orders", baseUrl)) {
            parameter("merchantId", merchantId)
            status?.let { parameter("status", it.name) }
            if (history) parameter("history", true)
        }.body<List<MerchantSubOrderDto>>()
        snapshots.forEach { it.requireMerchantScope(merchantId) }
        val paid = snapshots.filter(MerchantSubOrderDto::hasPaidParentOrLegacy)
        check(paid.distinctBy { it.id }.size == paid.size && paid.distinctBy { it.orderId }.size == paid.size) {
            "Merchant fulfillment returned duplicate order parts."
        }
        return paid.map(MerchantSubOrderDto::toDomain)
            .filter { history || status != null || !it.isMerchantHistory() }
    }

    suspend fun getSubOrder(
        subOrderId: String,
        merchantId: String,
    ): MerchantSubOrder =
        httpClient.get(subOrderUrl(subOrderId)) {
            parameter("merchantId", merchantId)
        }.body<MerchantSubOrderDto>().also {
            it.requireMerchantScope(merchantId)
            check(it.id == subOrderId)
            if (!it.hasPaidParentOrLegacy()) {
                throw SequoVendorApiException(404, responseBody = null, message = "Paid merchant order is unavailable.")
            }
        }.toDomain()

    suspend fun getSla(
        subOrderId: String,
        merchantId: String,
    ): MerchantSlaInfo =
        httpClient.get(subOrderUrl(subOrderId, "sla")) {
            parameter("merchantId", merchantId)
        }.body<MerchantFulfillmentSlaDto>().also { check(it.subOrderId == subOrderId) }.toDomain()

    suspend fun accept(
        subOrderId: String,
        merchantId: String,
    ): MerchantSubOrder =
        postMerchantAction(subOrderId, "accept", merchantId, MerchantActionRequestDto(merchantId))

    suspend fun startPreparation(
        subOrderId: String,
        merchantId: String,
    ): MerchantSubOrder =
        postMerchantAction(subOrderId, "start-preparation", merchantId, MerchantActionRequestDto(merchantId))

    suspend fun markPacked(
        subOrderId: String,
        merchantId: String,
        packageCount: Int,
    ): MerchantSubOrder =
        postMerchantAction(subOrderId, "mark-packed", merchantId, MarkPackedRequestDto(merchantId, packageCount))

    suspend fun handoff(
        subOrderId: String,
        merchantId: String,
    ): MerchantSubOrder =
        postMerchantAction(subOrderId, "handoff", merchantId, MerchantActionRequestDto(merchantId))

    suspend fun getHandoff(subOrderId: String, merchantId: String): MerchantHandoffSnapshot =
        httpClient.get(subOrderUrl(subOrderId, "handoff")) {
            parameter("merchantId", merchantId)
        }.body<MerchantHandoffSnapshot>().also { snapshot ->
            if (snapshot.subOrderId != subOrderId || snapshot.merchantId != merchantId) {
                throw SequoVendorApiException(403, responseBody = null, message = "Handoff is outside the active workspace.")
            }
            check(snapshot.packageCount >= 0 && snapshot.reference.isNotBlank()) { "Invalid merchant handoff snapshot." }
        }

    suspend fun reject(
        subOrderId: String,
        merchantId: String,
        reason: String,
    ): MerchantSubOrder =
        postMerchantAction(subOrderId, "reject", merchantId, RejectMerchantSubOrderRequestDto(merchantId, reason))

    suspend fun getCancellationEligibility(subOrderId: String, merchantId: String): MerchantCancellationEligibility =
        httpClient.get(subOrderUrl(subOrderId, "cancellation")) {
            parameter("merchantId", merchantId)
        }.body()

    suspend fun getCancellationHistory(
        subOrderId: String,
        merchantId: String,
        idempotencyKey: String?,
    ): List<MerchantCancellationOperation> =
        httpClient.get(subOrderUrl(subOrderId, "cancellation/history")) {
            parameter("merchantId", merchantId)
            idempotencyKey?.let { parameter("idempotencyKey", it) }
        }.body<List<MerchantCancellationOperation>>().also { history ->
            check(history.size <= 1) { "Cancellation history contains multiple operations for the same order part." }
            history.forEach {
                it.requireCancellationScope(subOrderId, merchantId)
                check(idempotencyKey == null || it.idempotencyKey == idempotencyKey) {
                    "Cancellation history did not filter the requested operation."
                }
            }
        }

    suspend fun submitCancellation(attempt: MerchantCancellationAttempt): MerchantCancellationOperation =
        httpClient.post(subOrderUrl(attempt.subOrderId, "cancellation")) {
            bindMerchant(attempt.merchantId)
            setBody(MerchantCancellationRequest(attempt.merchantId, attempt.action, attempt.normalizedReason, attempt.idempotencyKey))
        }.body<MerchantCancellationOperation>().also {
            it.requireCancellationScope(attempt.subOrderId, attempt.merchantId)
            check(it.matches(attempt)) { "Cancellation receipt did not match the confirmed operation." }
        }

    fun close() {
        httpClient.close()
    }

    private suspend inline fun <reified TRequest : Any> postMerchantAction(
        subOrderId: String,
        action: String,
        merchantId: String,
        body: TRequest,
    ): MerchantSubOrder =
        httpClient.post(subOrderUrl(subOrderId, action)) {
            bindMerchant(merchantId)
            setBody(body)
        }.body<MerchantSubOrderDto>().also {
            it.requireMerchantScope(merchantId)
            check(it.id == subOrderId)
        }.toDomain()

    private fun subOrderUrl(subOrderId: String, operation: String? = null): String {
        val path = "merchant/sub-orders/${subOrderId.encodeURLPathPart()}"
        return NetworkConfig.apiUrl(if (operation == null) path else "$path/$operation", baseUrl)
    }

    private fun MerchantSubOrderDto.requireMerchantScope(expected: String) {
        if (merchantId != expected) {
            throw SequoVendorApiException(403, responseBody = null, message = "Merchant order is outside the active workspace.")
        }
    }

    private fun MerchantCancellationOperation.requireCancellationScope(expectedPart: String, expectedMerchant: String) {
        if (subOrderId != expectedPart || merchantId != expectedMerchant) {
            throw SequoVendorApiException(403, responseBody = null, message = "Cancellation is outside the active workspace.")
        }
        check(id.isNotBlank() && hasConsistentOutcome()) { "Invalid merchant cancellation receipt." }
    }
}

// Older snapshots can omit payment metadata. The scoped server endpoints remain authoritative.
private fun MerchantSubOrderDto.hasPaidParentOrLegacy(): Boolean =
    orderPaymentStatus == null || orderPaymentStatus.equals("Validated", ignoreCase = true)
