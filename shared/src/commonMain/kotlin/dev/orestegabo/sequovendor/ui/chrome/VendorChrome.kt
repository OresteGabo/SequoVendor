package dev.orestegabo.sequovendor.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.AssignmentReturn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoPageHeader
import dev.orestegabo.sequo.design.sequoBrandLogoPainter
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.VendorSection
import dev.orestegabo.sequovendor.model.VendorSession
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorTopAppBar(
    section: VendorSection,
    onMenuClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    orderReference: String? = null,
    unreadCount: Int = 0,
) {
    SequoPageHeader(
        title = if (orderReference != null) appText(Res.string.order_detail_title) else section.title(),
        subtitle = orderReference ?: section.subtitle(),
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onBack ?: onMenuClick) {
                Icon(
                    imageVector = if (onBack == null) Icons.Filled.Menu else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = appText(if (onBack == null) Res.string.cd_open_menu else Res.string.cd_back),
                    modifier = Modifier.size(23.dp),
                )
            }
        },
        actions = {
            if (section != VendorSection.Notifications) {
                IconButton(onClick = onNotificationsClick) {
                    BadgedBox(badge = {
                        if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) }
                    }) {
                        Icon(Icons.Outlined.NotificationsNone, appText(Res.string.cd_notifications), modifier = Modifier.size(23.dp))
                    }
                }
            }
        },
    )
}

@Composable
internal fun VendorDrawer(
    drawerState: DrawerState,
    session: VendorSession,
    storeSelected: Boolean,
    returnsSelected: Boolean,
    onOpenStore: () -> Unit,
    onOpenReturns: () -> Unit,
    onClose: () -> Unit,
    onLogout: () -> Unit,
) {
    ModalDrawerSheet(
        drawerState = drawerState,
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.widthIn(max = 324.dp),
    ) {
        Column(Modifier.fillMaxHeight()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = SequoDesign.ScreenGutter, end = 8.dp, top = 14.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = sequoBrandLogoPainter(),
                    contentDescription = appText(Res.string.app_name),
                    modifier = Modifier.size(width = 122.dp, height = 34.dp),
                    contentScale = ContentScale.Fit,
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = appText(Res.string.cd_close_menu))
                }
            }
            HorizontalDivider()
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = SequoDesign.ScreenGutter, vertical = SequoDesign.SectionGap),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    session.displayName.ifBlank { appText(Res.string.drawer_merchant) },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    appText(if (session.localMode) Res.string.drawer_guest else Res.string.drawer_signed_in),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                NavigationDrawerItem(
                    label = { Text(appText(Res.string.nav_store), style = MaterialTheme.typography.titleSmall) },
                    selected = storeSelected,
                    onClick = onOpenStore,
                    icon = { Icon(Icons.Outlined.Storefront, contentDescription = null) },
                    shape = SequoDesign.ControlShape,
                )
                NavigationDrawerItem(
                    label = { Text(appText(Res.string.finance_returns), style = MaterialTheme.typography.titleSmall) },
                    selected = returnsSelected,
                    onClick = onOpenReturns,
                    icon = { Icon(Icons.AutoMirrored.Outlined.AssignmentReturn, contentDescription = null) },
                    shape = SequoDesign.ControlShape,
                )
                NavigationDrawerItem(
                    label = { Text(appText(Res.string.shell_sign_out), style = MaterialTheme.typography.titleSmall) },
                    selected = false,
                    onClick = onLogout,
                    icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                    shape = SequoDesign.ControlShape,
                )
            }
        }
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
}

@Composable
private fun VendorSection.subtitle(): String = when (this) {
    VendorSection.Dashboard -> appText(Res.string.nav_dashboard_subtitle)
    VendorSection.Orders -> appText(Res.string.nav_orders_subtitle)
    VendorSection.Catalog -> appText(Res.string.nav_catalog_subtitle)
    VendorSection.Store -> appText(Res.string.nav_store_subtitle)
    VendorSection.Notifications -> appText(Res.string.nav_notifications_subtitle)
    VendorSection.Account -> appText(Res.string.nav_account_subtitle)
    VendorSection.Returns -> ""
}
