package dev.orestegabo.sequovendor.core.notifications

import dev.orestegabo.sequovendor.core.auth.VendorWorkspaceKey
import dev.orestegabo.sequovendor.model.VendorNotification
import dev.orestegabo.sequovendor.model.VendorNotificationEventType

private val MerchantSubOrderLink = Regex("sequo://merchant/sub-orders/([A-Za-z0-9][A-Za-z0-9._:-]{0,127})")
private val MerchantNegotiationLink = Regex("sequo://merchant/bargaining/threads/([A-Za-z0-9][A-Za-z0-9._:-]{0,127})")

internal fun VendorNotification.belongsTo(workspace: VendorWorkspaceKey): Boolean =
    !workspace.localMode && appFamily == SequoMerchantAppFamily &&
        recipientUserId == workspace.userId && merchantId == workspace.merchantId

internal fun VendorNotification.orderLinkFor(workspace: VendorWorkspaceKey): String? {
    if (!belongsTo(workspace)) return null
    val link = actionUrl ?: return null
    return MerchantSubOrderLink.matchEntire(link)?.groupValues?.get(1)
}

internal fun VendorNotification.negotiationLinkFor(workspace: VendorWorkspaceKey): String? {
    if (!belongsTo(workspace) || eventType !in setOf(
            VendorNotificationEventType.BARGAINING_PROPOSAL_CREATED,
            VendorNotificationEventType.BARGAINING_COUNTERED,
            VendorNotificationEventType.BARGAINING_ACCEPTED,
        )
    ) return null
    return merchantNegotiationThreadFromUrl(actionUrl)
}

internal fun merchantNegotiationThreadFromUrl(url: String?): String? =
    url?.let { MerchantNegotiationLink.matchEntire(it)?.groupValues?.get(1) }
