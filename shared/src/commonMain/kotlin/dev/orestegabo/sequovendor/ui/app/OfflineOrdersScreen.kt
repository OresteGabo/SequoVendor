package dev.orestegabo.sequovendor.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.auth.CurrentUser
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.orders.VendorOfflineOrdersSnapshot
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.navigation.VendorBackHandler
import dev.orestegabo.sequovendor.ui.orders.OrdersContent
import kotlinx.datetime.TimeZone
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.cd_back
import sequovendor.shared.generated.resources.nav_orders
import sequovendor.shared.generated.resources.order_detail_title
import sequovendor.shared.generated.resources.shell_sign_out
import sequovendor.shared.generated.resources.workspace_switch_shop

internal data class OfflineOrdersAccess(
    val user: CurrentUser,
    val snapshots: Map<String, VendorOfflineOrdersSnapshot>,
    val selectedShopId: String?,
)

internal fun ApiFailure.isTemporaryOrderFailure(): Boolean =
    kind == ApiFailureKind.NetworkUnavailable || kind == ApiFailureKind.ServerUnavailable

internal fun ApiFailure.isOrderAccessDenial(): Boolean =
    kind == ApiFailureKind.SessionExpired || kind == ApiFailureKind.PermissionDenied

@Composable
internal fun OfflineOrdersScreen(
    snapshot: VendorOfflineOrdersSnapshot,
    shopName: String?,
    canChangeShop: Boolean,
    checkingConnection: Boolean,
    onChangeShop: () -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
) {
    var selectedOrderId by rememberSaveable { mutableStateOf<String?>(null) }
    val active = snapshot.active?.orders.orEmpty()
    val history = snapshot.history?.orders.orEmpty().filterNot { order -> active.any { it.id == order.id } }
    val detail = (active + history).firstOrNull { it.id == selectedOrderId }
    val back = when {
        detail != null -> ({ selectedOrderId = null })
        canChangeShop -> onChangeShop
        else -> null
    }
    VendorBackHandler(enabled = back != null, onBack = { back?.invoke() })
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeContentPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (detail != null) {
                    IconButton(onClick = { selectedOrderId = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(Res.string.cd_back))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        appText(if (detail == null) Res.string.nav_orders else Res.string.order_detail_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    val subtitle = detail?.displayReference ?: shopName
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (detail == null) TextButton(onClick = onSignOut) { Text(appText(Res.string.shell_sign_out)) }
            }
            if (canChangeShop && detail == null) {
                TextButton(onClick = onChangeShop, modifier = Modifier.padding(horizontal = SequoDesign.ScreenGutter)) {
                    Text(appText(Res.string.workspace_switch_shop))
                }
            }
            OrdersContent(
                orders = active,
                isLoading = checkingConnection,
                isOffline = true,
                actionInProgressOrderId = null,
                actionFailed = false,
                detailOrder = detail,
                detailSla = null,
                detailLoading = false,
                detailOffline = true,
                onOpenDetail = { selectedOrderId = it.id },
                onRefresh = onRefresh,
                onRetryDetailConnection = onRefresh,
                onOrderAction = { _, _, _ -> },
                modifier = Modifier.weight(1f),
                historyOrders = history,
                timezone = TimeZone.currentSystemDefault().id,
                lastSyncedAt = snapshot.active?.syncedAt ?: snapshot.history?.syncedAt,
            )
        }
    }
}
