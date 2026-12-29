package dev.orestegabo.sequovendor.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import sequovendor.shared.generated.resources.*

internal fun StoreAvailabilityState.isDashboardOnline(statusCurrent: Boolean): Boolean =
    statusCurrent && canAcceptOrders == true && when (openStatus) {
        "OPEN", "NOT_CONFIGURED" -> true
        null -> open
        else -> false
    }

@Composable
internal fun DashboardShopHeader(
    shopName: String,
    store: StoreAvailabilityState,
    statusCurrent: Boolean,
    unreadCount: Int,
    onMenuClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val notificationsLabel = if (unreadCount > 0) {
        appText(Res.string.dashboard_unread_notifications).replace("{count}", unreadCount.toString())
    } else appText(Res.string.cd_notifications)

    Surface(modifier.fillMaxWidth(), color = colors.background) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onMenuClick) {
                    Icon(Icons.Filled.Menu, contentDescription = appText(Res.string.cd_open_menu), modifier = Modifier.size(23.dp))
                }
                Surface(
                    modifier = Modifier.size(32.dp), shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceContainerHigh, contentColor = colors.onSurfaceVariant,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        shopName.ifBlank { appText(Res.string.nav_store) },
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (store.isDashboardOnline(statusCurrent)) {
                        Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                            Row(
                                Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(6.dp).background(colors.primary, CircleShape))
                                Text(appText(Res.string.account_online), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                IconButton(onClick = onNotificationsClick) {
                    BadgedBox(badge = {
                        if (unreadCount > 0) {
                            Badge(modifier = Modifier.clearAndSetSemantics {}) {
                                Text(if (unreadCount > 99) "99+" else unreadCount.toString())
                            }
                        }
                    }) {
                        Icon(Icons.Outlined.NotificationsNone, contentDescription = notificationsLabel, modifier = Modifier.size(23.dp))
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.7f))
        }
    }
}
