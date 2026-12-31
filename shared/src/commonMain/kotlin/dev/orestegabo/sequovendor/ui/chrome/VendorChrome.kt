package dev.orestegabo.sequovendor.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.NotificationsNone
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.sequoBrandSymbolPainter
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.orders.detailReference
import dev.orestegabo.sequovendor.ui.orders.orderDetailReferenceLabel
import dev.orestegabo.sequovendor.ui.orders.responseStatusLabel
import dev.orestegabo.sequovendor.ui.orders.responseStatusTone
import dev.orestegabo.sequovendor.model.VendorSection
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorTopAppBar(
    section: VendorSection,
    onMenuClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    unreadCount: Int = 0,
    sectionTitle: String? = null,
    sectionSubtitle: String? = null,
    backEnabled: Boolean = true,
    onRefresh: (() -> Unit)? = null,
    refreshEnabled: Boolean = true,
    notificationsEnabled: Boolean = true,
    subtitleSelectable: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val isDetail = sectionTitle != null
    val title = sectionTitle ?: if (section == VendorSection.Returns) appText(Res.string.nav_orders) else section.title()
    val subtitle = sectionSubtitle ?: if (isDetail) null else section.subtitle()

    Surface(modifier = modifier.fillMaxWidth(), color = colors.background) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (onRefresh == null) 10.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack ?: onMenuClick, enabled = onBack == null || backEnabled) {
                Icon(
                    imageVector = if (onBack == null) Icons.Filled.Menu else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = appText(if (onBack == null) Res.string.cd_open_menu else Res.string.cd_back),
                    modifier = Modifier.size(23.dp),
                    tint = when {
                        onBack != null && !backEnabled -> colors.onSurface.copy(alpha = 0.38f)
                        isDetail && onBack != null -> colors.primary
                        else -> colors.onSurface
                    },
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    title,
                    style = if (isDetail) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    val subtitleText: @Composable () -> Unit = {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (subtitleSelectable) SelectionContainer(content = subtitleText) else subtitleText()
                }
            }
            if (onRefresh != null) {
                IconButton(onClick = onRefresh, enabled = refreshEnabled) {
                    val label = when (section) {
                        VendorSection.Returns -> Res.string.returns_refresh
                        VendorSection.Negotiations -> Res.string.account_negotiation_refresh
                        else -> Res.string.store_refresh
                    }
                    Icon(Icons.Filled.Refresh, appText(label), modifier = Modifier.size(23.dp))
                }
            }
            val keepsNotifications = section == VendorSection.Returns || section == VendorSection.Negotiations
            if (section != VendorSection.Notifications && (onRefresh == null || keepsNotifications)) {
                IconButton(onClick = onNotificationsClick, enabled = notificationsEnabled) {
                    VendorNotificationIcon(unreadCount)
                }
            }
        }
    }
}

@Composable
internal fun VendorOrderDetailHeader(
    order: MerchantSubOrder,
    unreadCount: Int,
    onBack: () -> Unit,
    onNotificationsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val status = order.responseStatusLabel()
    Surface(modifier.fillMaxWidth(), color = colors.background) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(start = SequoDesign.ScreenGutter, end = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(sequoBrandSymbolPainter(), contentDescription = null, modifier = Modifier.size(24.dp))
                Text(appText(Res.string.app_name), Modifier.weight(1f), color = colors.primary,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onNotificationsClick) {
                    VendorNotificationIcon(unreadCount)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth.value / LocalDensity.current.fontScale < 340f
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = SequoDesign.ScreenGutter, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, appText(Res.string.cd_back), tint = colors.primary)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(appText(Res.string.order_detail_title), Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(orderDetailReferenceLabel(order.detailReference), style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                        if (stacked) VendorStatusBadge(status, order.responseStatusTone(), showIcon = false)
                    }
                    if (!stacked) VendorStatusBadge(status, order.responseStatusTone(), Modifier.widthIn(max = 125.dp), showIcon = false)
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

@Composable
private fun VendorNotificationIcon(unreadCount: Int) {
    BadgedBox(badge = {
        if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) }
    }) {
        Icon(Icons.Outlined.NotificationsNone, appText(Res.string.cd_notifications), modifier = Modifier.size(23.dp))
    }
}

@Composable
internal fun VendorAmbientBackground(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val baseTop = colors.background
    val baseBottom = colors.surfaceContainerLow

    Box(modifier.background(Brush.verticalGradient(colors = listOf(baseTop, baseTop, baseBottom))))
}

@Composable
internal fun VendorSection.title(): String = when (this) {
    VendorSection.Dashboard -> appText(Res.string.nav_dashboard)
    VendorSection.Orders -> appText(Res.string.nav_orders)
    VendorSection.Catalog -> appText(Res.string.nav_catalog)
    VendorSection.Store -> appText(Res.string.nav_store)
    VendorSection.Notifications -> appText(Res.string.nav_notifications)
    VendorSection.Account -> appText(Res.string.nav_account)
    VendorSection.Returns -> appText(Res.string.finance_returns)
    VendorSection.Negotiations -> appText(Res.string.account_negotiations)
    VendorSection.AccountProfile -> appText(Res.string.vendor_settings_profile)
    VendorSection.StaffAccess -> appText(Res.string.vendor_settings_staff_roles)
    VendorSection.NotificationSettings -> appText(Res.string.account_notifications_entry)
    VendorSection.SellerHelp -> appText(Res.string.vendor_settings_help)
    VendorSection.Moderation -> appText(Res.string.vendor_moderation_title)
}

@Composable
private fun VendorSection.subtitle(): String = when (this) {
    VendorSection.Dashboard -> appText(Res.string.nav_dashboard_subtitle)
    VendorSection.Orders -> appText(Res.string.nav_orders_subtitle)
    VendorSection.Catalog -> appText(Res.string.nav_catalog_subtitle)
    VendorSection.Store -> appText(Res.string.nav_store_subtitle)
    VendorSection.Notifications -> appText(Res.string.nav_notifications_subtitle)
    VendorSection.Account -> appText(Res.string.vendor_settings_subtitle)
    VendorSection.Returns -> appText(Res.string.returns_subtitle)
    VendorSection.AccountProfile, VendorSection.StaffAccess, VendorSection.NotificationSettings,
    VendorSection.SellerHelp, VendorSection.Moderation, VendorSection.Negotiations -> ""
}
