package dev.orestegabo.sequovendor.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.activity.MerchantActivitySnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.orders.orderTimeLabel
import dev.orestegabo.sequovendor.ui.store.storeStatusText
import dev.orestegabo.sequovendor.ui.store.storeStatusTone
import sequovendor.shared.generated.resources.*

internal enum class DashboardConnectionState {
    Connected,
    Demo,
    ErrorFallback,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DashboardContent(
    merchantId: String,
    orders: List<MerchantSubOrder>?,
    ordersCheckedAt: String?,
    ordersFailure: ApiFailure?,
    ordersLoading: Boolean,
    connectionState: DashboardConnectionState,
    onRefreshOrders: () -> Unit,
    onOpenOrder: (MerchantSubOrder) -> Unit,
    onOrdersClick: () -> Unit,
    store: StoreAvailabilityState,
    storeStatusCurrent: Boolean,
    storeLoading: Boolean,
    storeFailure: ApiFailure?,
    storePendingRetry: Boolean,
    timezone: String,
    onStoreClick: () -> Unit,
    onStockClick: () -> Unit,
    onNegotiationsClick: () -> Unit,
    catalogCount: Int?,
    negotiationCount: Int?,
    demoHistory: List<MerchantSubOrder>? = null,
    activity: MerchantActivitySnapshot?,
    activityLoading: Boolean,
    activityFailure: ApiFailure?,
    onRefreshActivity: () -> Unit,
    onOpenReturns: () -> Unit,
    openFinancialRecords: Boolean,
    onFinancialRecordsOpened: () -> Unit,
    modifier: Modifier = Modifier,
    firstShop: (@Composable () -> Unit)? = null,
) {
    val priorities = dashboardOrderPriorities(orders, merchantId)
    val totals = dashboardOrderTotals(orders, demoHistory ?: activity?.orders, merchantId, timezone, ordersCheckedAt)
    val listState = rememberLazyListState()
    var activityExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openFinancialRecords) {
        if (openFinancialRecords) {
            activityExpanded = true
            listState.scrollToItem(if (firstShop == null) 2 else 3)
            onFinancialRecordsOpened()
        }
    }
    LazyColumn(
        modifier.padding(horizontal = SequoDesign.ScreenGutter),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        item(key = "work") {
            DashboardWork(
                priorities, totals, ordersCheckedAt, ordersFailure, ordersLoading,
                connectionState == DashboardConnectionState.ErrorFallback, timezone,
                onRefreshOrders, onOpenOrder, onOrdersClick,
            )
        }
        firstShop?.let { checklist -> item(key = "first-shop") { checklist() } }
        item(key = "shop") {
            DashboardStore(
                store, storeStatusCurrent, storeLoading, storeFailure, storePendingRetry,
                catalogCount, negotiationCount, onStoreClick, onStockClick, onNegotiationsClick,
            )
        }
        item(key = "activity") {
            MerchantActivityPanel(
                snapshot = activity,
                loading = activityLoading,
                failure = activityFailure,
                localMode = connectionState == DashboardConnectionState.Demo,
                timezone = timezone,
                onRefresh = onRefreshActivity,
                onOpenReturns = onOpenReturns,
                expanded = activityExpanded,
                onExpandedChange = { activityExpanded = it },
            )
        }
    }
}

@Composable
private fun DashboardWork(
    priorities: DashboardOrderPriorities?,
    totals: DashboardOrderTotals,
    checkedAt: String?,
    failure: ApiFailure?,
    loading: Boolean,
    stale: Boolean,
    timezone: String,
    onRefresh: () -> Unit,
    onOpenOrder: (MerchantSubOrder) -> Unit,
    onAllOrders: () -> Unit,
) {
    DashboardCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DashboardHeading(appText(Res.string.nav_orders), Modifier.weight(1f))
            TextButton(onClick = onAllOrders) {
                Text(appText(Res.string.dashboard_view_orders), fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.padding(start = 7.dp).size(18.dp))
            }
        }
        DashboardColumns { tile ->
            OrderMetric(appText(Res.string.dashboard_today_orders), totals.receivedToday, tile, newCount = totals.newToday)
            OrderMetric(appText(Res.string.orders_stage_incoming), priorities?.incoming?.size, tile, attention = true)
            OrderMetric(appText(Res.string.orders_tab_completed), totals.completedToday, tile)
        }
        val next = priorities?.let { it.handoff.firstOrNull() ?: it.incoming.firstOrNull() ?: it.preparation.firstOrNull() }
        if (next != null || priorities != null && !stale) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            if (next == null) {
                Text(appText(Res.string.dashboard_work_clear), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val summary = appText(when {
                    next.underReview -> Res.string.incoming_order_review
                    next.order.status == MerchantSubOrderStatus.PACKED_READY -> Res.string.dashboard_next_handoff
                    next.order.status == MerchantSubOrderStatus.MERCHANT_PENDING -> Res.string.dashboard_next_response
                    else -> Res.string.dashboard_packing_due
                })
                val title = next.order.lines.firstOrNull()?.productName?.takeIf(String::isNotBlank) ?: next.order.displayReference
                val due = next.deadlineAt?.let { orderTimeLabel(it, timezone) }
                Surface(onClick = { onOpenOrder(next.order) }, shape = RoundedCornerShape(8.dp), color = Color.Transparent) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(listOfNotNull("$summary: $title", due).joinToString(" · "), Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        when {
            stale || failure != null -> {
                VendorInlineError(appText(failure?.userMessage ?: Res.string.error_generic_detail))
                if (checkedAt != null && priorities != null) {
                    Text(appText(Res.string.dashboard_work_stale).replace("{time}", orderTimeLabel(checkedAt, timezone)),
                        style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onRefresh, enabled = !loading) { Text(appText(Res.string.orders_retry)) }
            }
            loading && priorities == null -> VendorLoadingIndicator(appText(Res.string.orders_loading))
        }
    }
}

@Composable
private fun OrderMetric(label: String, count: Int?, modifier: Modifier, attention: Boolean = false, newCount: Int? = null) {
    Surface(modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(count?.toString() ?: "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    color = if (attention && count != null && count > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface)
                if (newCount != null && newCount > 0) {
                    DashboardStatusPill(appText(Res.string.dashboard_new_today_badge).replace("{count}", newCount.toString()),
                        VendorStatusTone.Active, modifier = Modifier.weight(1f, fill = false), compact = true)
                }
            }
            Text(label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DashboardStore(
    store: StoreAvailabilityState,
    current: Boolean,
    loading: Boolean,
    failure: ApiFailure?,
    pendingRetry: Boolean,
    catalogCount: Int?,
    negotiationCount: Int?,
    onStoreClick: () -> Unit,
    onStockClick: () -> Unit,
    onNegotiationsClick: () -> Unit,
) {
    DashboardCard {
        val tone = storeStatusTone(store, current)
        DashboardCardTitle(appText(Res.string.dashboard_store_status)) {
            if (!loading) DashboardStatusPill(storeStatusText(store, LocalAppLanguage.current), tone, dot = true)
        }
        if (loading) VendorLoadingIndicator(appText(Res.string.store_sync_loading))
        if (failure != null) VendorInlineError(appText(failure.userMessage))
        if (!current && store.openStatus != "UNAVAILABLE") Text(appText(Res.string.store_last_confirmed), style = MaterialTheme.typography.bodySmall)
        if (pendingRetry) Text(appText(Res.string.store_pending_confirmation), style = MaterialTheme.typography.bodySmall)
        DashboardColumns { tile ->
            StoreShortcut(appText(Res.string.dashboard_hours), Icons.Outlined.AccessTime, onStoreClick, tile)
            StoreShortcut(appText(Res.string.catalog_stock), Icons.Outlined.Inventory2, onStockClick, tile,
                detail = catalogCount?.let { count -> appText(if (count == 1) Res.string.dashboard_stock_one
                    else Res.string.dashboard_stock_count).replace("{count}", count.toString()) })
            StoreShortcut(appText(Res.string.dashboard_negotiations), Icons.Outlined.Handshake, onNegotiationsClick, tile,
                count = negotiationCount?.takeIf { it > 0 })
        }
    }
}

@Composable
private fun StoreShortcut(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier,
    detail: String? = null, count: Int? = null) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(20.dp))
                if (count != null) DashboardStatusPill(count.toString(), VendorStatusTone.Neutral)
            }
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DashboardColumns(tiles: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 280.dp && LocalDensity.current.fontScale <= 1.2f) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles(Modifier.weight(1f).fillMaxHeight().heightIn(min = 65.dp))
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun DashboardCard(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = SequoDesign.CardShape, color = colors.surface,
        contentColor = colors.onSurface, border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.58f)),
        shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DashboardCardTitle(title: String, status: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        DashboardHeading(title)
        status()
    }
}

@Composable
private fun DashboardHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun DashboardStatusPill(label: String, tone: VendorStatusTone, modifier: Modifier = Modifier,
    check: Boolean = false, dot: Boolean = false, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (tone) {
        VendorStatusTone.Active -> colors.primaryContainer.copy(alpha = 0.62f) to colors.onPrimaryContainer
        VendorStatusTone.Attention -> colors.tertiaryContainer to colors.onTertiaryContainer
        VendorStatusTone.Critical -> colors.errorContainer to colors.onErrorContainer
        VendorStatusTone.Neutral -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    Surface(modifier, shape = CircleShape, color = background, contentColor = foreground) {
        Row(Modifier.padding(horizontal = if (compact) 5.dp else 8.dp, vertical = if (compact) 3.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (check) Icon(Icons.Outlined.Check, null, Modifier.size(14.dp))
            if (dot) Surface(Modifier.size(8.dp), shape = CircleShape, color = foreground) { Box(Modifier.size(8.dp)) }
            val style = MaterialTheme.typography.labelSmall
            Text(label, style = if (compact) style.copy(fontSize = 10.sp, lineHeight = 12.sp) else style)
        }
    }
}

@Composable
internal fun MerchantSubOrderStatus.label(): String = when (this) {
    MerchantSubOrderStatus.MERCHANT_PENDING -> appText(Res.string.order_status_pending)
    MerchantSubOrderStatus.ACCEPTED -> appText(Res.string.order_status_accepted)
    MerchantSubOrderStatus.PREPARING -> appText(Res.string.order_status_preparing)
    MerchantSubOrderStatus.PACKED_READY -> appText(Res.string.order_status_packed)
    MerchantSubOrderStatus.HANDED_TO_COURIER -> appText(Res.string.order_status_handed_off)
    MerchantSubOrderStatus.REJECTED -> appText(Res.string.order_status_rejected)
    MerchantSubOrderStatus.CANCELLED -> appText(Res.string.order_status_cancelled)
}
