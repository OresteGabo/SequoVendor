package dev.orestegabo.sequovendor.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.VendorTitleStatusRow
import dev.orestegabo.sequovendor.ui.moderation.ModerationSuspendedStatus
import sequovendor.shared.generated.resources.*

private fun storeStatusResource(status: StoreAvailabilityState) = when {
    status.openStatus == ModerationSuspendedStatus -> Res.string.vendor_moderation_shop_suspended
    status.openStatus == "UNAVAILABLE" -> Res.string.store_state_unavailable
    status.openStatus == "MERCHANT_INACTIVE" -> Res.string.store_state_inactive
    !status.configured || status.openStatus == "NOT_CONFIGURED" -> Res.string.store_state_setup
    else -> when (status.openStatus) {
        "OPEN" -> Res.string.store_state_open
        "PAUSED" -> Res.string.store_state_paused
        "NOT_ACCEPTING_ORDERS" -> Res.string.store_state_orders_paused
        "TEMPORARILY_CLOSED" -> Res.string.store_state_temporary
        "CLOSED_BY_EXCEPTION" -> Res.string.store_state_exception
        "OUTSIDE_HOURS" -> Res.string.store_state_outside
        null -> if (status.canAcceptOrders ?: status.open) Res.string.store_state_open else Res.string.store_state_paused
        else -> Res.string.store_state_unavailable
    }
}

internal fun storeStatusText(status: StoreAvailabilityState, language: AppLanguage): String =
    appText(storeStatusResource(status), language)

internal fun storeStatusTone(status: StoreAvailabilityState, isCurrent: Boolean): VendorStatusTone {
    val resource = storeStatusResource(status)
    return when {
        resource == Res.string.store_state_unavailable ||
            resource == Res.string.vendor_moderation_shop_suspended -> VendorStatusTone.Critical
        !isCurrent || resource == Res.string.store_state_setup -> VendorStatusTone.Neutral
        resource == Res.string.store_state_inactive -> VendorStatusTone.Critical
        resource == Res.string.store_state_open -> VendorStatusTone.Active
        else -> VendorStatusTone.Attention
    }
}

@Composable
internal fun StoreStatusSummary(status: StoreAvailabilityState, title: String, isCurrent: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VendorTitleStatusRow(title, storeStatusText(status, LocalAppLanguage.current), storeStatusTone(status, isCurrent))
        val resource = storeStatusResource(status)
        val detail = when {
            resource == Res.string.store_state_unavailable -> null
            !isCurrent -> Res.string.store_last_confirmed
            resource == Res.string.store_state_setup && status.canAcceptOrders == true -> Res.string.store_open
            else -> null
        }
        if (detail != null) Text(appText(detail), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
