package dev.orestegabo.sequovendor.core.moderation

import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.Serializable

internal class VendorModerationClient(
    private val merchantId: String,
    private val httpClient: HttpClient,
) {
    suspend fun load() = safeApiCall {
        httpClient.get(NetworkConfig.apiUrl("merchant/moderation")) {
            parameter("merchantId", merchantId)
        }.body<VendorModerationSnapshot>()
    }

    suspend fun reply(caseId: String, request: VendorModerationReply) = safeApiCall {
        val path = "merchant/moderation/${caseId.encodeURLPathPart()}/reply"
        httpClient.post(NetworkConfig.apiUrl(path)) {
            parameter("merchantId", merchantId)
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body<VendorModerationCase>()
    }
}

@Serializable
internal data class VendorModerationSnapshot(
    val suspension: VendorShopSuspension? = null,
    val cases: List<VendorModerationCase>,
)

@Serializable
internal data class VendorShopSuspension(
    val caseId: String,
    val reason: String,
    val endsAt: String,
)

@Serializable
internal data class VendorModerationCase(
    val id: String,
    val status: String,
    val version: Long,
    val canReply: Boolean,
    val entries: List<VendorModerationEntry>,
)

@Serializable
internal data class VendorModerationEntry(
    val kind: String,
    val message: String,
    val createdAt: String,
    val endsAt: String? = null,
)

@Serializable
internal data class VendorModerationReply(
    val message: String,
    val expectedVersion: Long,
    val requestId: String,
)
