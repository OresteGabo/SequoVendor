package dev.orestegabo.sequovendor.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.activity.MerchantActivitySnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.statusTone
import dev.orestegabo.sequovendor.ui.orders.orderTimeLabel
import dev.orestegabo.sequovendor.ui.store.StoreStatusSummary
import org.jetbrains.compose.resources.StringResource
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
        modifier,
        state = listState,
        contentPadding = PaddingValues(horizontal = SequoDesign.ScreenGutter, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        item(key = "work") {
            DashboardWork(
                priorities, ordersCheckedAt, ordersFailure, ordersLoading,
                connectionState == DashboardConnectionState.ErrorFallback, timezone,
                onRefreshOrders, onOpenOrder, onOrdersClick,
            )
        }
        firstShop?.let { checklist -> item(key = "first-shop") { checklist() } }
        item(key = "shop") {
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (storeLoading) {
                        VendorLoadingIndicator(appText(Res.string.store_sync_loading))
                    } else {
                        StoreStatusSummary(store, appText(Res.string.dashboard_store_status), isCurrent = storeStatusCurrent)
                        if (storeFailure != null) VendorInlineError(appText(storeFailure.userMessage))
                        if (storePendingRetry) Text(appText(Res.string.store_pending_confirmation))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .65f))
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DashboardShortcut(Icons.Outlined.Schedule, appText(Res.string.dashboard_hours), onStoreClick, Modifier.weight(1f))
                        DashboardShortcut(Icons.Outlined.Inventory2, appText(Res.string.catalog_stock), onStockClick, Modifier.weight(1f))
                        DashboardShortcut(Icons.Outlined.Handshake, appText(Res.string.dashboard_negotiations), onNegotiationsClick, Modifier.weight(1f))
                    }
                }
            }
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
private fun DashboardShortcut(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.widthIn(min = 88.dp),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = colors.primary)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun DashboardWork(
    priorities: DashboardOrderPriorities?,
    checkedAt: String?,
    failure: ApiFailure?,
    loading: Boolean,
    stale: Boolean,
    timezone: String,
    onRefresh: () -> Unit,
    onOpenOrder: (MerchantSubOrder) -> Unit,
    onAllOrders: () -> Unit,
) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(appText(Res.string.dashboard_work), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onAllOrders) {
                    Text(appText(Res.string.nav_orders))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.padding(start = 5.dp).size(18.dp))
                }
            }
            when {
                stale -> {
                    VendorInlineError(appText(failure?.userMessage ?: Res.string.error_generic_detail))
                    if (priorities != null && checkedAt != null) {
                        Text(
                            appText(Res.string.dashboard_work_stale).replace("{time}", orderTimeLabel(checkedAt, timezone)),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(onClick = onRefresh, enabled = !loading) { Text(appText(Res.string.orders_retry)) }
                }
                priorities == null && loading -> VendorLoadingIndicator(appText(Res.string.orders_loading))
                priorities == null -> {
                    VendorInlineError(appText(Res.string.error_generic_detail))
                    TextButton(onClick = onRefresh) { Text(appText(Res.string.orders_retry)) }
                }
                priorities.incoming.isEmpty() && priorities.preparation.isEmpty() && priorities.handoff.isEmpty() -> {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary)
                            Text(appText(Res.string.dashboard_work_clear), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (priorities != null) {
                DashboardTaskGroup(Res.string.dashboard_incoming, priorities.incoming, Res.string.dashboard_response_due, timezone, stale, onOpenOrder)
                if (priorities.incoming.isNotEmpty() && priorities.preparation.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                DashboardTaskGroup(Res.string.dashboard_preparation, priorities.preparation, Res.string.dashboard_packing_due, timezone, stale, onOpenOrder)
                if (priorities.handoff.isNotEmpty() && (priorities.incoming.isNotEmpty() || priorities.preparation.isNotEmpty())) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                DashboardTaskGroup(
                    Res.string.dashboard_handoff, priorities.handoff, null, timezone, stale, onOpenOrder, showPackages = true,
                )
            }
        }
    }
}

@Composable
private fun DashboardTaskGroup(
    title: StringResource,
    tasks: List<DashboardOrderTask>,
    deadlineLabel: StringResource?,
    timezone: String,
    stale: Boolean,
    onOpenOrder: (MerchantSubOrder) -> Unit,
    showPackages: Boolean = false,
) {
    if (tasks.isEmpty()) return
    val label = appText(title)
    Text(
        if (stale) label else "$label · ${tasks.size}",
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
    tasks.take(2).forEach { task ->
        val order = task.order
        Surface(
            onClick = { onOpenOrder(order) },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .65f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(order.displayReference, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    VendorStatusBadge(
                        if (task.underReview) appText(Res.string.incoming_order_review) else order.status.label(),
                        if (task.underReview) VendorStatusTone.Attention else order.status.statusTone(),
                    )
                    if (deadlineLabel != null && task.deadlineAt != null) {
                        Text(
                            "${appText(deadlineLabel)} · ${orderTimeLabel(task.deadlineAt, timezone)}",
                            color = if (!stale && task.pastDeadlineAtSnapshot) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (!stale && task.pastDeadlineAtSnapshot) {
                            Text(appText(Res.string.order_sla_overdue), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (showPackages && order.packageCount > 0) {
                        Text("${appText(Res.string.order_packages)} · ${order.packageCount}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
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
