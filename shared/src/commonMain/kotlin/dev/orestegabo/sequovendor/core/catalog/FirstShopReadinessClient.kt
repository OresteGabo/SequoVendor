package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.NetworkConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable

@Serializable
internal data class FirstShopReadiness(
    val merchantId: String,
    val approvalStatus: String,
    val publicReference: String? = null,
    val storefrontProfileConfigured: Boolean = false,
    val canEditStorefrontProfile: Boolean = false,
    val storefrontVisible: Boolean = false,
    val storeConfigured: Boolean = false,
    val storeStatus: String? = null,
    val canAcceptOrders: Boolean = false,
    val orderingStatus: String? = null,
    val canManageStore: Boolean? = null,
    val requirements: List<String> = emptyList(),
    val storefront: FirstShopPublicStorefront? = null,
    val products: List<FirstShopReadinessProduct> = emptyList(),
)

@Serializable
internal data class FirstShopReadinessProduct(
    val productId: String,
    val name: String,
    val status: String,
    val publicReference: String? = null,
    val revision: Long? = null,
    val photoRequired: Boolean = false,
    val photoReady: Boolean = false,
    val canActivate: Boolean = false,
    val published: Boolean = false,
    val orderable: Boolean = false,
    val fulfillmentOptions: List<FirstShopFulfillmentOption> = emptyList(),
    val requirements: List<String> = emptyList(),
)

@Serializable
internal data class FirstShopFulfillmentOption(val mode: String, val reason: String? = null)

@Serializable
internal data class FirstShopPublicStorefront(
    val id: String,
    val name: String,
    val publicReference: String? = null,
    val area: String? = null,
    val kind: String? = null,
    val description: String? = null,
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    val logoUrl: String? = null,
    val coverUrl: String? = null,
    val openStatus: String? = null,
    val photoStatus: String? = null,
    val canAcceptOrders: Boolean? = null,
    val products: List<CatalogProductDto> = emptyList(),
)

internal class FirstShopReadinessClient(
    private val merchantId: String,
    private val httpClient: HttpClient,
    private val baseUrl: String = NetworkConfig.BaseUrl,
) {
    suspend fun get(): FirstShopReadiness = httpClient.get(NetworkConfig.apiUrl("merchant/catalog/readiness", baseUrl)) {
        parameter("merchantId", merchantId)
    }.body<FirstShopReadiness>().also { readiness ->
        check(readiness.merchantId == merchantId) { "Readiness response is outside the active workspace." }
        readiness.storefront?.let { storefront ->
            check(storefront.id == merchantId && storefront.products.all { it.merchantId == merchantId }) {
                "Storefront preview is outside the active workspace."
            }
        }
    }
}
