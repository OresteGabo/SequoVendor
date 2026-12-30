package dev.orestegabo.sequovendor.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequovendor.core.activity.MerchantPayoutSnapshot
import dev.orestegabo.sequovendor.core.activity.MerchantReturnSnapshot
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.readableVendorTime
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.model.VendorNegotiationThread
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.account.displayProductName
import dev.orestegabo.sequovendor.ui.account.pendingBuyerPrice
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorNotice
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.statusTone
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

internal enum class DashboardConnectionState {
    Connected,
    Demo,
    ErrorFallback,
}

private enum class DashboardSection { Today, Setup, Work, Recent, Alerts, Activity }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardContent(
    merchantId: String,
    orders: List<MerchantSubOrder>?,
    ordersCheckedAt: String?,
    ordersFailure: ApiFailure?,
    ordersLoading: Boolean,
    connectionState: DashboardConnectionState,
    onOpenOrder: (MerchantSubOrder) -> Unit,
    onOrdersClick: () -> Unit,
    store: StoreAvailabilityState,
    storeStatusCurrent: Boolean,
    storeLoading: Boolean,
    storeFailure: ApiFailure?,
    storePendingRetry: Boolean,
    timezone: String,
    onStoreClick: () -> Unit,
    onNegotiationsClick: () -> Unit,
    orderHistory: List<MerchantSubOrder>?,
    historyLoading: Boolean,
    historyFailure: ApiFailure?,
    payouts: List<MerchantPayoutSnapshot>?,
    payoutsLoading: Boolean,
    payoutsFailure: ApiFailure?,
    onRefreshActivity: () -> Unit,
    onOpenReturns: () -> Unit,
    openFinancialRecords: Boolean,
    onFinancialRecordsOpened: () -> Unit,
    returns: List<MerchantReturnSnapshot>?,
    returnsLoading: Boolean,
    returnsFailure: ApiFailure?,
    negotiations: List<VendorNegotiationThread>?,
    negotiationsLoading: Boolean,
    negotiationsFailure: ApiFailure?,
    onRefreshWork: () -> Unit,
    modifier: Modifier = Modifier,
    firstShop: (@Composable () -> Unit)? = null,
) {
    val now = remember(orders, orderHistory, negotiations, ordersCheckedAt) { Clock.System.now() }
    val ordersStale = ordersFailure != null || connectionState == DashboardConnectionState.ErrorFallback
    val currentOrders = orders.takeUnless { ordersStale || ordersLoading }
    val priorities = remember(currentOrders, merchantId) { dashboardOrderPriorities(currentOrders, merchantId) }
    val orderAccessFailure = listOfNotNull(ordersFailure, historyFailure).firstOrNull {
        it.kind == ApiFailureKind.PermissionDenied || it.kind == ApiFailureKind.SessionExpired
    }
    val canShowOrderRecords = orderAccessFailure == null
    val orderRecordsLoading = ordersLoading || historyLoading
    val metricsCurrent = canShowOrderRecords && currentOrders != null && !historyLoading && historyFailure == null
    val insights = remember(merchantId, orders, orderHistory, timezone, now, canShowOrderRecords, metricsCurrent) {
        dashboardInsights(
            merchantId, orders.takeIf { canShowOrderRecords }, orderHistory.takeIf { canShowOrderRecords }, timezone, now,
            metricsCurrent = metricsCurrent,
        )
    }
    val actionableReturns = remember(returns, returnsFailure, returnsLoading, merchantId) {
        dashboardActionableReturns(returns.takeIf { returnsFailure == null && !returnsLoading }, merchantId)
    }
    val offers = remember(negotiations, negotiationsFailure, negotiationsLoading, merchantId, now) {
        dashboardActionableNegotiations(negotiations.takeIf { negotiationsFailure == null && !negotiationsLoading }, merchantId, now)
    }
    val orderTasks = priorities?.let { it.incoming + it.preparation + it.handoff }
    val underReview = orderTasks.orEmpty().count { it.underReview }
    val overdue = orderTasks.orEmpty().count { !it.underReview && it.pastDeadlineAtSnapshot }
    val incompleteWork = orderTasks == null || actionableReturns == null || offers == null
    val taskCount = if (incompleteWork) null else orderTasks.orEmpty().size + actionableReturns.orEmpty().size + offers.orEmpty().size
    val hasWork = !orderTasks.isNullOrEmpty() || !actionableReturns.isNullOrEmpty() || !offers.isNullOrEmpty()
    val hasAlerts = storeLoading || storeFailure != null ||
        storePendingRetry || !storeStatusCurrent && store.openStatus != "UNAVAILABLE" ||
        negotiationsFailure != null

    val workLoading = ordersLoading || returnsLoading || negotiationsLoading
    val hasWorkOverview = hasWork || ordersStale || incompleteWork && (workLoading || !hasAlerts)
    val setupFirst = firstShop != null && !store.configured
    val listState = rememberLazyListState()
    var activityExpanded by rememberSaveable { mutableStateOf(false) }
    val sections = buildList {
        add(DashboardSection.Today)
        if (setupFirst) add(DashboardSection.Setup)
        if (hasWorkOverview) add(DashboardSection.Work)
        add(DashboardSection.Recent)
        if (hasAlerts) add(DashboardSection.Alerts)
        if (firstShop != null && !setupFirst) add(DashboardSection.Setup)
        if (openFinancialRecords || activityExpanded) add(DashboardSection.Activity)
    }
    val activityIndex = sections.indexOf(DashboardSection.Activity)
    LaunchedEffect(openFinancialRecords) {
        if (openFinancialRecords && activityIndex >= 0) {
            activityExpanded = true
            listState.scrollToItem(activityIndex)
            onFinancialRecordsOpened()
        }
    }

    PullToRefreshBox(
        isRefreshing = orderRecordsLoading || returnsLoading || negotiationsLoading,
        onRefresh = onRefreshWork,
        modifier = modifier,
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(horizontal = SequoDesign.ScreenGutter, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            items(sections, key = { it.name }) { section ->
                when (section) {
                    DashboardSection.Today -> {
                        val sales = insights.salesTodayCfa
                        val yesterday = insights.salesYesterdayCfa
                        val comparison = if (sales != null && yesterday != null && yesterday > 0) {
                            val change = ((sales - yesterday).toDouble() / yesterday * 100).roundToLong()
                            val sign = if (change > 0) "+" else ""
                            DashboardFigureNote(
                                appText(Res.string.dashboard_today_sales_change).replace("{change}", "$sign$change%"),
                                when {
                                    change > 0 -> VendorStatusTone.Active
                                    change < 0 -> VendorStatusTone.Attention
                                    else -> VendorStatusTone.Neutral
                                },
                            )
                        } else DashboardFigureNote(appText(
                            if (sales != null) Res.string.dashboard_today_delivered
                            else if (orderRecordsLoading) Res.string.dashboard_today_loading else Res.string.dashboard_today_unavailable,
                        ))
                        val incoming = priorities?.incoming?.size
                        DashboardTodayFigures(
                            sales = sales?.formatCfa() ?: "—",
                            salesNote = comparison,
                            orders = insights.ordersToday?.toString() ?: "—",
                            ordersNote = when {
                                insights.ordersToday != null && incoming != null && incoming > 0 -> DashboardFigureNote(
                                    appText(Res.string.dashboard_today_order_pending).replace("{count}", incoming.toString()),
                                    VendorStatusTone.Active,
                                )
                                insights.ordersToday == null -> DashboardFigureNote(appText(
                                    if (orderRecordsLoading) Res.string.dashboard_today_loading else Res.string.dashboard_today_unavailable,
                                ))
                                else -> null
                            },
                            returns = actionableReturns?.size,
                            offers = offers?.size,
                            loadingFollowUp = returnsLoading || negotiationsLoading,
                        )
                    }
                    DashboardSection.Setup -> firstShop?.invoke()
                    DashboardSection.Work -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashboardHeading(Res.string.dashboard_today_work, count = taskCount?.takeIf { it > 0 })
                        if (!orderTasks.isNullOrEmpty()) {
                            val pending = priorities.incoming.count { !it.underReview }
                            val preparing = priorities.preparation.count { !it.underReview }
                            val ready = priorities.handoff.count { !it.underReview }
                            val overview = when {
                                overdue > 0 -> dashboardCount(Res.string.dashboard_today_overdue, overdue)
                                underReview > 0 -> dashboardCount(Res.string.dashboard_today_review_orders, underReview)
                                else -> listOfNotNull(
                                    dashboardCount(Res.string.dashboard_orders_preview_pending, pending).takeIf { pending > 0 },
                                    dashboardCount(Res.string.dashboard_orders_preview_preparing, preparing).takeIf { preparing > 0 },
                                    dashboardCount(Res.string.dashboard_orders_preview_ready, ready).takeIf { ready > 0 },
                                ).joinToString(" · ")
                            }
                            DashboardTaskCard(
                                icon = Icons.AutoMirrored.Outlined.Assignment,
                                title = "${appText(Res.string.dashboard_work)} · ${orderTasks.size}",
                                detail = overview,
                                action = appText(Res.string.dashboard_view_orders),
                                onClick = onOrdersClick,
                                actionStyle = DashboardActionStyle.Primary,
                            )
                        } else if (ordersStale) {
                            DashboardTaskCard(
                                icon = Icons.AutoMirrored.Outlined.Assignment,
                                title = appText(Res.string.nav_orders),
                                detail = appText(Res.string.dashboard_today_unavailable),
                                action = appText(Res.string.dashboard_view_orders),
                                onClick = onOrdersClick,
                                actionStyle = DashboardActionStyle.Outline,
                            )
                        }
                        if (!actionableReturns.isNullOrEmpty()) {
                            DashboardTaskCard(
                                icon = Icons.AutoMirrored.Outlined.Undo,
                                title = dashboardCount(Res.string.dashboard_today_return_work, actionableReturns.size),
                                action = appText(Res.string.dashboard_today_review),
                                onClick = onOpenReturns,
                                actionStyle = DashboardActionStyle.Outline,
                            )
                        }
                        if (!offers.isNullOrEmpty()) {
                            val thread = offers.first()
                            val product = thread.displayProductName()
                            DashboardTaskCard(
                                icon = Icons.Outlined.Handshake,
                                title = dashboardCount(Res.string.dashboard_today_offer_work, offers.size),
                                detail = thread.pendingBuyerPrice()?.let { amount -> "$product · ${amount.formatCfa()}" } ?: product,
                                action = appText(Res.string.dashboard_today_view_offers),
                                onClick = onNegotiationsClick,
                                actionStyle = DashboardActionStyle.Tonal,
                            )
                        }
                        if (!hasWork && !ordersStale) {
                            if (workLoading) VendorLoadingIndicator(appText(Res.string.dashboard_today_loading))
                            else VendorNotice(
                                Icons.Outlined.Schedule, appText(Res.string.dashboard_today_tasks_unavailable), attention = false,
                            )
                        }
                    }
                    DashboardSection.Recent -> DashboardRecentOrders(
                        orders = insights.recentOrders.take(2), timezone = timezone, now = now,
                        loading = orderRecordsLoading,
                        known = insights.ordersToday != null,
                        showingLastConfirmed = connectionState != DashboardConnectionState.Demo && insights.ordersToday == null,
                        onOrdersClick = onOrdersClick, onOpenOrder = onOpenOrder,
                    )
                    DashboardSection.Alerts -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashboardHeading(Res.string.dashboard_today_alerts)
                        if (negotiationsFailure != null) {
                            VendorNotice(Icons.Outlined.WarningAmber, appText(Res.string.dashboard_offers_unavailable))
                            TextButton(onClick = onRefreshWork, enabled = !negotiationsLoading) {
                                Text(appText(Res.string.orders_retry))
                            }
                        }
                        if (storeLoading) VendorLoadingIndicator(appText(Res.string.store_sync_loading))
                        val shopNotice = when {
                            storePendingRetry -> Res.string.store_pending_confirmation
                            storeFailure != null -> storeFailure.userMessage
                            !storeStatusCurrent && store.openStatus != "UNAVAILABLE" -> Res.string.store_last_confirmed
                            else -> null
                        }
                        if (shopNotice != null) {
                            VendorNotice(Icons.Outlined.WarningAmber, appText(shopNotice), onClick = onStoreClick)
                        }
                    }
                    DashboardSection.Activity -> MerchantActivityPanel(
                        salesOrders = orderHistory.takeIf { canShowOrderRecords },
                        salesLoading = historyLoading && canShowOrderRecords,
                        salesFailure = orderAccessFailure ?: historyFailure,
                        payouts = payouts,
                        payoutsLoading = payoutsLoading,
                        payoutsFailure = payoutsFailure,
                        localMode = connectionState == DashboardConnectionState.Demo,
                        timezone = timezone,
                        onRefresh = onRefreshActivity,
                        expanded = activityExpanded,
                        onExpandedChange = { activityExpanded = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardRecentOrders(
    orders: List<MerchantSubOrder>,
    timezone: String,
    now: Instant,
    loading: Boolean,
    known: Boolean,
    showingLastConfirmed: Boolean,
    onOrdersClick: () -> Unit,
    onOpenOrder: (MerchantSubOrder) -> Unit,
) {
    if (orders.isEmpty() && known && !loading) {
        val colors = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Assignment,
                        contentDescription = null,
                        modifier = Modifier.padding(6.dp).size(16.dp),
                    )
                }
                Text(
                    text = appText(Res.string.dashboard_today_recent_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        return
    }

    val viewAll: (@Composable () -> Unit)? = if (loading && orders.isEmpty()) null else {
        {
            TextButton(onClick = onOrdersClick) {
                Text(appText(Res.string.dashboard_view_orders))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp).size(18.dp),
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DashboardHeading(Res.string.dashboard_recent_orders, action = viewAll)
        when {
            orders.isEmpty() && loading -> VendorLoadingIndicator(appText(Res.string.orders_loading))
            orders.isEmpty() -> VendorNotice(
                Icons.Outlined.WarningAmber, appText(Res.string.dashboard_today_recent_unknown), attention = false,
            )
        }
        if (showingLastConfirmed && orders.isNotEmpty()) {
            Text(
                appText(Res.string.dashboard_recent_last_confirmed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        orders.forEachIndexed { index, order ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DashboardRecentOrder(order, timezone, now) { onOpenOrder(order) }
        }
    }
}

@Composable
private fun DashboardRecentOrder(order: MerchantSubOrder, timezone: String, now: Instant, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val timestamp = order.createdAt ?: order.orderCreatedAt
    val products = order.lines.map { it.productName }.filter(String::isNotBlank).distinct()
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(order.displayReference, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (products.isNotEmpty()) {
                Text(
                    products.first() + if (products.size > 1) " · +${products.size - 1}" else "",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
            }
            if (timestamp != null) {
                Text(
                    recentOrderTime(timestamp, timezone, now), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(order.itemSubtotalCfa.formatCfa(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            val (status, tone) = when {
                order.cancellationReviewPending || order.orderUnderReview == true ->
                    appText(Res.string.incoming_order_review) to VendorStatusTone.Attention
                order.orderStatus.equals("DELIVERED", ignoreCase = true) ->
                    appText(Res.string.dashboard_today_delivered_order) to VendorStatusTone.Active
                order.orderStatus.equals("CANCELLED", ignoreCase = true) ->
                    MerchantSubOrderStatus.CANCELLED.label() to VendorStatusTone.Cancelled
                else -> order.status.label() to order.status.statusTone()
            }
            VendorStatusBadge(status, tone, showIcon = false)
        }
    }
}

@Composable
private fun recentOrderTime(timestamp: String, timezone: String, now: Instant): String {
    val then = runCatching { Instant.parse(timestamp) }.getOrNull()
    val elapsed = then?.takeIf { it <= now }?.let { now - it }
    return when {
        elapsed == null -> readableVendorTime(timestamp, timezone, now)
        elapsed.inWholeMinutes == 0L -> appText(Res.string.catalog_age_just_now)
        elapsed.inWholeHours == 0L -> appText(Res.string.catalog_age_minutes).replace("{value}", elapsed.inWholeMinutes.toString())
        elapsed.inWholeDays == 0L -> appText(Res.string.catalog_age_hours).replace("{value}", elapsed.inWholeHours.toString())
        else -> readableVendorTime(timestamp, timezone, now)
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
