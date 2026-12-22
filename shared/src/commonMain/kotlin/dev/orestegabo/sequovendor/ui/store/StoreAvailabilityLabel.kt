package dev.orestegabo.sequovendor.ui.store

import androidx.compose.runtime.Composable
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.ui.moderation.ModerationSuspendedStatus
import sequovendor.shared.generated.resources.*

@Composable
internal fun storeAvailabilityLabel(status: StoreAvailabilityState): String = when {
    status.openStatus == ModerationSuspendedStatus -> appText(Res.string.vendor_moderation_shop_suspended)
    status.openStatus == "MERCHANT_INACTIVE" -> appText(Res.string.store_state_inactive)
    status.openStatus == "UNAVAILABLE" -> appText(Res.string.store_status_unavailable)
    !status.configured && status.canAcceptOrders == true -> appText(Res.string.store_open)
    !status.configured -> appText(Res.string.store_not_configured)
    status.canAcceptOrders ?: status.open -> appText(Res.string.store_open)
    else -> appText(Res.string.store_closed)
}
