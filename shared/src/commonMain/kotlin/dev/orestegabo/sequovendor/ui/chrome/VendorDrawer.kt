package dev.orestegabo.sequovendor.ui.chrome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.DrawerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.sequoBrandLogoPainter
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.model.VendorSection
import dev.orestegabo.sequovendor.model.VendorSession
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.store.storeStatusText
import dev.orestegabo.sequovendor.ui.store.storeStatusTone
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@Composable
internal fun VendorDrawer(
    drawerState: DrawerState,
    session: VendorSession,
    shop: VendorShopMembership?,
    availability: StoreAvailabilityState,
    availabilityCurrent: Boolean,
    section: VendorSection,
    onOpenSection: (VendorSection) -> Unit,
    onOpenNegotiations: () -> Unit,
    onOpenPayouts: () -> Unit,
    onClose: () -> Unit,
    onLogout: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val drawerWidth = if (windowWidth > 0.dp) (windowWidth * .83f).coerceAtMost(360.dp) else 324.dp
    ModalDrawerSheet(
        drawerState = drawerState,
        drawerContainerColor = colors.background,
        drawerContentColor = colors.onBackground,
        drawerShape = RectangleShape,
        modifier = Modifier.widthIn(max = drawerWidth),
    ) {
        Column(Modifier.fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth().padding(start = SequoDesign.ScreenGutter, end = 8.dp, top = 14.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = sequoBrandLogoPainter(),
                    contentDescription = appText(Res.string.app_name),
                    modifier = Modifier.weight(1f, fill = false).size(width = 116.dp, height = 28.dp),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                )
                IconButton(onClick = onClose) {
                    Box(
                        Modifier.size(34.dp).background(colors.surfaceContainerHigh, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, appText(Res.string.cd_close_menu), Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    }
                }
            }
            DrawerDivider()
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = SequoDesign.ScreenGutter),
            ) {
                DrawerShopSummary(session, shop, availability, availabilityCurrent)
                HorizontalDivider(color = colors.outlineVariant)
                DrawerGroupTitle(Res.string.vendor_drawer_daily_work)
                DrawerRow(Icons.Outlined.Home, Res.string.nav_dashboard, section == VendorSection.Dashboard) {
                    onOpenSection(VendorSection.Dashboard)
                }
                DrawerRow(Icons.AutoMirrored.Outlined.ReceiptLong, Res.string.nav_orders, section == VendorSection.Orders) {
                    onOpenSection(VendorSection.Orders)
                }
                DrawerRow(Icons.AutoMirrored.Outlined.Undo, Res.string.finance_returns, section == VendorSection.Returns) {
                    onOpenSection(VendorSection.Returns)
                }
                DrawerRow(Icons.Outlined.Forum, Res.string.account_negotiations, section == VendorSection.Negotiations) {
                    onOpenNegotiations()
                }
                DrawerRow(Icons.Outlined.CreditCard, Res.string.vendor_drawer_sales_payouts, onClick = onOpenPayouts)
                HorizontalDivider(Modifier.padding(top = 12.dp), color = colors.outlineVariant)
                DrawerGroupTitle(Res.string.vendor_drawer_shortcuts)
                DrawerRow(
                    icon = Icons.Outlined.Storefront,
                    label = Res.string.vendor_drawer_store_controls,
                    selected = section == VendorSection.Store,
                    hint = Res.string.vendor_drawer_open_close,
                    onClick = { onOpenSection(VendorSection.Store) },
                )
                DrawerRow(Icons.Outlined.Settings, Res.string.nav_account, section == VendorSection.Account) {
                    onOpenSection(VendorSection.Account)
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            DrawerFooter(session.localMode, onLogout)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrawerShopSummary(
    session: VendorSession,
    shop: VendorShopMembership?,
    availability: StoreAvailabilityState,
    availabilityCurrent: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val seller = session.displayName.ifBlank { appText(Res.string.drawer_merchant) }
    val shopName = shop?.name?.takeIf(String::isNotBlank)
    val role = when {
        shop?.isOwner == true -> appText(Res.string.workspace_role_owner)
        shop?.roles?.contains("MERCHANT_STAFF") == true -> appText(Res.string.workspace_role_staff)
        else -> null
    }
    val detail = if (session.localMode) appText(Res.string.drawer_guest)
        else listOfNotNull(seller.takeIf { shopName != null }, role).joinToString(" · ")
    val initials = seller.split(Regex("\\s+")).mapNotNull { it.firstOrNull(Char::isLetter) }
    val canAcceptOrders = availability.canAcceptOrders ?: (availability.open && availability.acceptingOrders)
    val status = availability.copy(
        canAcceptOrders = canAcceptOrders,
        openStatus = if (availability.openStatus == "OPEN" && !canAcceptOrders) "NOT_ACCEPTING_ORDERS" else availability.openStatus,
    )
    val statusLabel = if (availabilityCurrent) storeStatusText(status, LocalAppLanguage.current)
        else appText(Res.string.store_state_unavailable)
    val statusTone = if (availabilityCurrent) storeStatusTone(status, isCurrent = true) else VendorStatusTone.Neutral
    Row(
        Modifier.fillMaxWidth().padding(vertical = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).background(colors.primaryContainer, CircleShape).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            if (initials.isEmpty()) {
                Icon(Icons.Outlined.PersonOutline, null, Modifier.size(23.dp), tint = colors.onPrimaryContainer)
            } else {
                val letters = if (initials.size == 1) initials.first().toString() else "${initials.first()}${initials.last()}"
                Text(letters.uppercase(), style = MaterialTheme.typography.titleMedium, color = colors.onPrimaryContainer)
            }
        }
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(shopName ?: seller, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            VendorStatusBadge(statusLabel, statusTone, Modifier.widthIn(max = 128.dp), showActiveDot = true)
        }
    }
}

@Composable
private fun DrawerGroupTitle(label: StringResource) {
    Text(
        appText(label).uppercase(),
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrawerRow(
    icon: ImageVector,
    label: StringResource,
    selected: Boolean = false,
    hint: StringResource? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight).clip(RoundedCornerShape(8.dp))
            .selectable(selected, role = Role.Button, onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = colors.primary)
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                appText(label),
                Modifier.padding(end = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            )
            hint?.let {
                Text(
                    appText(it),
                    Modifier.background(colors.surfaceContainerLow, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun DrawerDivider() {
    HorizontalDivider(Modifier.padding(horizontal = SequoDesign.ScreenGutter), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun DrawerFooter(localMode: Boolean, onLogout: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val version = rememberVendorAppVersion()?.substringBefore('-')?.takeIf(String::isNotBlank)
    val appName = appText(Res.string.app_name)
    val versionLabel = if (version == null) appName else "$appName v$version"
    val accountLabel = appText(if (localMode) Res.string.drawer_guest else Res.string.drawer_signed_in)
    Column(Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight)
                .clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onLogout),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(21.dp), tint = colors.onSurfaceVariant)
            Text(appText(Res.string.shell_sign_out), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
        }
        Text("$versionLabel · $accountLabel", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
internal expect fun rememberVendorAppVersion(): String?
