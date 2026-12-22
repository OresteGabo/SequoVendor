package dev.orestegabo.sequovendor.core.auth

import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import kotlinx.serialization.Serializable

/** A local routing hint. A stored decision never grants access to an account or a shop. */
@Serializable
internal data class VendorApplicationFollowUp(
    val userId: String,
    val applicationId: String? = null,
    val status: VendorApplicationState? = null,
    val approvedMerchantId: String? = null,
    val nextStepsOpened: Boolean = false,
) {
    val approvalConfirmed get() = status == VendorApplicationState.APPROVED

    fun pendingSetupShop(user: CurrentUser): String? {
        if (userId != user.id || !approvalConfirmed || nextStepsOpened) return null
        return user.authorizedShops().firstOrNull { shop ->
            shop.merchantId == approvedMerchantId &&
                (shop.isOwner || (user.merchantMemberships == null && "MERCHANT_OWNER" in user.roles))
        }?.merchantId
    }
}

internal fun VendorApplicationFollowUp?.withStatus(
    userId: String,
    status: VendorApplicationStatus,
): VendorApplicationFollowUp? {
    if (status.state == VendorApplicationState.NEW || status.state == VendorApplicationState.ALREADY_PROVISIONED) {
        return null
    }
    val previous = this?.takeIf { it.userId == userId && it.applicationId == status.applicationId }
    return VendorApplicationFollowUp(
        userId = userId,
        applicationId = status.applicationId,
        status = status.state,
        approvedMerchantId = status.approvedMerchantId,
        nextStepsOpened = previous?.let {
            it.nextStepsOpened && it.approvalConfirmed && status.state == VendorApplicationState.APPROVED &&
                it.approvedMerchantId == status.approvedMerchantId
        } == true,
    )
}

internal class VendorApplicationFollowUpStore(
    private val encryptedStore: VendorCatalogDraftStore,
    baseUrl: String = NetworkConfig.BaseUrl,
    environment: String = NetworkConfig.Environment,
) {
    private val scope = VendorCatalogDraftScope(
        environment = "$environment@${baseUrl.trimEnd('/')}",
        accountId = "last-applicant",
        merchantId = "first-shop",
        purpose = "vendor-application-follow-up",
    )

    suspend fun load(): VendorApplicationFollowUp? = encryptedStore.read(scope)?.let { stored ->
        defaultNetworkJson.decodeFromString(VendorApplicationFollowUp.serializer(), stored)
    }

    suspend fun save(followUp: VendorApplicationFollowUp?) {
        encryptedStore.write(scope, followUp?.let {
            defaultNetworkJson.encodeToString(VendorApplicationFollowUp.serializer(), it)
        })
    }
}
