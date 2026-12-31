package dev.orestegabo.sequovendor.ui.orders

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.formatVendorDate
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import dev.orestegabo.sequovendor.ui.support.OrderSupportActions
import dev.orestegabo.sequovendor.ui.components.SequoEmptyState
import dev.orestegabo.sequovendor.ui.components.EmptyStateVisual
import dev.orestegabo.sequovendor.ui.components.VendorConfirmedMessage
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.components.statusTone
import androidx.compose.runtime.saveable.rememberSaveable
import dev.orestegabo.sequo.design.SequoDesign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import dev.orestegabo.sequo.design.SequoActionButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import dev.orestegabo.sequo.design.SequoOutlineButton as OutlinedButton
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlin.time.Instant
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.readableVendorTime
import dev.orestegabo.sequovendor.feature.settings.spokenCfa
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderAction
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationAction
import dev.orestegabo.sequovendor.core.fulfillment.MerchantCancellationOutcome
import dev.orestegabo.sequovendor.core.fulfillment.MerchantHandoffSnapshot
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseFeedback
import dev.orestegabo.sequovendor.core.fulfillment.VendorOrderResponseNotice
import dev.orestegabo.sequovendor.core.fulfillment.canRespondToMerchantOrder
import dev.orestegabo.sequovendor.core.fulfillment.hasClosedCustomerOrder
import dev.orestegabo.sequovendor.core.fulfillment.hasExpiredMerchantResponse
import dev.orestegabo.sequovendor.core.fulfillment.parsePackingPackageCount
import dev.orestegabo.sequovendor.core.fulfillment.primaryVendorAction
import dev.orestegabo.sequovendor.core.fulfillment.showsHandoff
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.model.MerchantSlaInfo
import dev.orestegabo.sequovendor.model.MerchantSubOrder
import dev.orestegabo.sequovendor.model.MerchantSubOrderStatus
import dev.orestegabo.sequovendor.model.VendorOrderHandoffMethod
import dev.orestegabo.sequovendor.model.VendorOrderLine
import dev.orestegabo.sequovendor.model.formatCfa
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorNotice
import dev.orestegabo.sequovendor.ui.dashboard.customerPaymentState
import dev.orestegabo.sequovendor.ui.dashboard.dashboardOrderPriorities
import dev.orestegabo.sequovendor.ui.dashboard.merchantOrderStateResource
import dev.orestegabo.sequovendor.ui.components.VendorCard
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrdersContent(
    orders: List<MerchantSubOrder>,
    isLoading: Boolean,
    isOffline: Boolean,
    actionInProgressOrderId: String?,
    actionFailed: Boolean,
    waitingOrderCount: Int = 0,
    detailOrder: MerchantSubOrder?,
    detailSla: MerchantSlaInfo?,
    detailLoading: Boolean,
    detailOffline: Boolean,
    onOpenDetail: (MerchantSubOrder) -> Unit,
    onRefresh: () -> Unit,
    onOrderAction: (MerchantSubOrder, VendorOrderAction, String?) -> Unit,
    modifier: Modifier = Modifier,
    historyOrders: List<MerchantSubOrder> = emptyList(),
    historyLoading: Boolean = false,
    historyFailure: ApiFailure? = null,
    onRefreshHistory: () -> Unit = {},
    timezone: String = "UTC",
    responseDrafts: OrderResponseDrafts? = null,
    responseNotices: Map<String, VendorOrderResponseNotice> = emptyMap(),
    latestResponseOrderId: String? = null,
    onCheckResponse: (MerchantSubOrder) -> Unit = {},
    onRetryResponse: (MerchantSubOrder) -> Unit = {},
    cancellationPanels: Map<String, OrderCancellationPanelState> = emptyMap(),
    onSubmitCancellation: (MerchantSubOrder, MerchantCancellationAction, String) -> Unit = { _, _, _ -> },
    onCheckCancellation: (MerchantSubOrder) -> Unit = {},
    onRetryCancellation: (MerchantSubOrder) -> Unit = {},
    packingStates: Map<String, OrderPackingState> = emptyMap(),
    onPackingCountChange: (MerchantSubOrder, String) -> Unit = { _, _ -> },
    onCheckPacking: (MerchantSubOrder) -> Unit = {},
    onRetryPacking: (MerchantSubOrder) -> Unit = {},
    detailHandoff: ApiResult<MerchantHandoffSnapshot>? = null,
    orderSupportReference: String? = null,
    orderRecoveryReady: Boolean = true,
    orderRecoveryUnavailable: Boolean = false,
    onRetryOrderRecovery: () -> Unit = {},
    lastSyncedAt: String? = null,
    historySyncedAt: String? = null,
    readFailure: ApiFailure? = null,
    onRetryDetailConnection: (() -> Unit)? = null,
    requestedTab: VendorOrdersTab? = null,
    onRequestedTabConsumed: () -> Unit = {},
    merchantId: String? = null,
    returnsCount: Int? = null,
    onOpenWorkspaceTab: ((VendorOrdersTab) -> Unit)? = null,
    returnsContent: (@Composable (Modifier) -> Unit)? = null,
) {
    val drafts = responseDrafts ?: remember { OrderResponseDrafts() }
    var selectedTab by rememberSaveable { mutableStateOf(VendorOrdersTab.All) }
    var query by rememberSaveable { mutableStateOf("") }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val ordersListState = rememberLazyListState()
    LaunchedEffect(requestedTab) {
        if (requestedTab != null && requestedTab != VendorOrdersTab.Returns) {
            selectedTab = requestedTab
            query = ""
            filtersOpen = false
            ordersListState.requestScrollToItem(0)
            onRequestedTabConsumed()
        }
    }
    val returnsSelected = returnsContent != null
    val tabs = if (onOpenWorkspaceTab != null) VendorOrdersTab.entries else VendorOrdersTab.orderFilters
    val accessFailure = listOfNotNull(readFailure, historyFailure).firstOrNull {
        it.kind == ApiFailureKind.PermissionDenied || it.kind == ApiFailureKind.SessionExpired
    }
    val reconnecting = isOffline && accessFailure == null
    val readOnly = reconnecting || readFailure != null
    val allOrders = remember(orders, historyOrders, accessFailure) {
        if (accessFailure == null) (orders + historyOrders).distinctBy(MerchantSubOrder::id) else emptyList()
    }
    val matchedOrders = remember(allOrders, query) { allOrders.filterByReference(query) }
    val byStage = remember(matchedOrders) { matchedOrders.groupBy(MerchantSubOrder::queueStage) }
    val sections = if (selectedTab == VendorOrdersTab.All) VendorOrdersTab.orderFilters.drop(1) else listOf(selectedTab)
    val hasMatchingOrder = sections.any { byStage[it].orEmpty().isNotEmpty() }
    val showActive = selectedTab !in setOf(VendorOrdersTab.HandedOff, VendorOrdersTab.Closed)
    val showHistory = selectedTab in setOf(VendorOrdersTab.All, VendorOrdersTab.HandedOff, VendorOrdersTab.Closed)
    val savedHistoryVisible = showHistory && !reconnecting && accessFailure == null &&
        (historySyncedAt != null || historyOrders.isNotEmpty()) &&
        historyFailure?.kind in setOf(ApiFailureKind.NetworkUnavailable, ApiFailureKind.ServerUnavailable, ApiFailureKind.RateLimited)
    val relevantLoading = (showActive && isLoading) || (showHistory && historyLoading)
    val relevantError = accessFailure != null || (showActive && readFailure != null) ||
        (showHistory && historyFailure != null)
    val showEmpty = !hasMatchingOrder && if (reconnecting) allOrders.isNotEmpty()
        else !relevantError && !actionFailed
    val visibleOrderIds = sections.flatMap { byStage[it].orEmpty() }.mapTo(mutableSetOf(), MerchantSubOrder::id)
    val priorities = remember(orders, merchantId, readOnly, isLoading, accessFailure) {
        merchantId?.takeIf { !readOnly && !isLoading && accessFailure == null }
            ?.let { dashboardOrderPriorities(orders, it) }
    }
    val attention = priorities?.let { it.incoming + it.preparation + it.handoff }.orEmpty()
        .filter { it.order.id in visibleOrderIds }
    val underReview = attention.filter { it.underReview }
    val overdue = attention.filter { !it.underReview && it.pastDeadlineAtSnapshot }
    val hiddenResponseOrderId = latestResponseOrderId?.takeUnless { it in visibleOrderIds }
    val hiddenResponse = hiddenResponseOrderId?.let(responseNotices::get)
    val focusManager = LocalFocusManager.current
    val refreshVisible: () -> Unit = {
        if (reconnecting || showActive) onRefresh()
        else if (showHistory) onRefreshHistory()
    }

    if (!returnsSelected && accessFailure == null && detailLoading && detailOrder == null) {
        VendorLoadingIndicator(appText(Res.string.orders_loading), modifier.padding(SequoDesign.ScreenGutter))
        return
    }

    detailOrder?.takeIf { !returnsSelected && accessFailure == null }?.let { order ->
        val viewingOffline = detailOffline || reconnecting
        OrderDetailContent(
            order = order,
            sla = detailSla,
            isLoading = detailLoading,
            isOffline = viewingOffline,
            lastSyncedAt = lastSyncedAt,
            actionInProgress = actionInProgressOrderId != null || detailLoading || readOnly || isLoading || !orderRecoveryReady,
            responseInProgress = actionInProgressOrderId == order.id,
            actionFailed = actionFailed,
            orderRecoveryUnavailable = orderRecoveryUnavailable,
            onRetryOrderRecovery = onRetryOrderRecovery,
            responseDrafts = drafts,
            responseNotice = responseNotices[order.id],
            onCheckResponse = { onCheckResponse(order) },
            onRetryResponse = { onRetryResponse(order) },
            cancellation = cancellationPanels[order.id],
            onSubmitCancellation = { action, reason -> onSubmitCancellation(order, action, reason) },
            onCheckCancellation = { onCheckCancellation(order) },
            onRetryCancellation = { onRetryCancellation(order) },
            packing = packingStates[order.id] ?: OrderPackingState(),
            packingRecoveryEnabled = actionInProgressOrderId == null && !isLoading && !detailLoading && !readOnly &&
                !viewingOffline && orderRecoveryReady,
            onPackingCountChange = { onPackingCountChange(order, it) },
            onCheckPacking = { onCheckPacking(order) },
            onRetryPacking = { onRetryPacking(order) },
            handoff = detailHandoff,
            timezone = timezone,
            supportReference = orderSupportReference,
            onRefresh = onRetryDetailConnection?.takeIf { viewingOffline } ?: { onOpenDetail(order) },
            onOrderAction = onOrderAction,
            modifier = modifier,
        )
        return
    }

    val tabLabels = tabs.associateWith { appText(it.label()) }
    val orderCountsAvailable = !returnsSelected || historySyncedAt != null && historyFailure == null && !readOnly
    val showCounts = orderCountsAvailable && accessFailure == null &&
        (!reconnecting || lastSyncedAt != null || allOrders.isNotEmpty())
    val tabCounts = buildMap {
        if (showCounts) {
            VendorOrdersTab.orderFilters.forEach { tab ->
                put(tab, if (tab == VendorOrdersTab.All) matchedOrders.size else byStage[tab].orEmpty().size)
            }
        }
        if (returnsCount != null && VendorOrdersTab.Returns in tabs) put(VendorOrdersTab.Returns, returnsCount)
    }
    val clearFilters = {
        query = ""
        selectedTab = VendorOrdersTab.All
    }
    val filterLabel = appText(Res.string.orders_inbox_filters)

    Column(
        modifier.imePadding().padding(horizontal = SequoDesign.ScreenGutter),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OrderStageTabs(
            tabs, tabLabels, tabCounts, if (returnsSelected) VendorOrdersTab.Returns else selectedTab,
        ) { tab ->
            if (returnsSelected || tab == VendorOrdersTab.Returns) {
                focusManager.clearFocus()
                onOpenWorkspaceTab?.invoke(tab)
            } else {
                selectedTab = tab
            }
        }
        if (returnsContent != null) {
            returnsContent(Modifier.fillMaxWidth().weight(1f))
            return@Column
        }
        VendorInboxSearch(
            query = query,
            onQueryChange = { value ->
                if (query.isBlank() && value.isNotBlank()) selectedTab = VendorOrdersTab.All
                query = value.take(128)
            },
            searchLabel = appText(Res.string.orders_search_reference),
        ) {
            VendorInboxIconButton(Icons.Outlined.Tune, filterLabel, onClick = {
                focusManager.clearFocus()
                filtersOpen = true
            }, selected = selectedTab != VendorOrdersTab.All)
            if (!reconnecting && accessFailure == null) {
                VendorInboxIconButton(
                    Icons.Filled.Refresh, appText(Res.string.orders_refresh), refreshVisible, enabled = !relevantLoading,
                )
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            state = ordersListState,
            contentPadding = PaddingValues(bottom = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (overdue.isNotEmpty() || underReview.isNotEmpty()) item(key = "queue-attention") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (overdue.isNotEmpty()) {
                        val task = overdue.first()
                        VendorNotice(
                            Icons.Outlined.WarningAmber,
                            appText(Res.string.dashboard_today_overdue).replace("{count}", overdue.size.toString()),
                            detail = "${task.order.displayReference} · ${orderTimeLabel(task.deadlineAt, timezone)}",
                            onClick = { onOpenDetail(task.order) },
                        )
                    }
                    if (underReview.isNotEmpty()) {
                        val task = underReview.first()
                        VendorNotice(
                            Icons.Outlined.WarningAmber,
                            appText(Res.string.dashboard_today_review_orders).replace("{count}", underReview.size.toString()),
                            detail = task.order.displayReference,
                            onClick = { onOpenDetail(task.order) },
                        )
                    }
                }
            }
            if (!readOnly && orderRecoveryUnavailable && accessFailure == null) item(key = "queue-recovery-unavailable") {
                OrderRecoveryUnavailable(onRetryOrderRecovery)
            }
            if (showActive && waitingOrderCount > 0 && !readOnly && accessFailure == null && query.isBlank()) item(key = "incoming-notice") {
                Text(appText(Res.string.incoming_order_waiting_notice), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (reconnecting) item(key = "queue-offline") {
                OrderConnectionNotice(
                    hasOrders = allOrders.isNotEmpty(),
                    lastSyncedAt = lastSyncedAt,
                    timezone = timezone,
                    checking = isLoading || historyLoading,
                    onRetry = onRefresh,
                )
            }
            if (accessFailure != null) item(key = "order-access-failed") {
                VendorInlineError(appText(accessFailure.userMessage))
            } else if (showActive && !reconnecting && readFailure != null) item(key = "queue-failed") {
                VendorInlineError(appText(readFailure.userMessage))
            }
            if (savedHistoryVisible) item(key = "saved-order-history") {
                OrderConnectionNotice(
                    hasOrders = true,
                    lastSyncedAt = historySyncedAt,
                    timezone = timezone,
                    checking = historyLoading,
                    onRetry = onRefreshHistory,
                    historyOnly = true,
                )
            }
            if (showHistory && !reconnecting && !savedHistoryVisible && accessFailure == null && historyFailure != null) item(key = "history-failed") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(appText(Res.string.orders_history_unavailable), style = MaterialTheme.typography.titleSmall)
                    VendorInlineError(appText(historyFailure.userMessage))
                    OutlinedButton(onClick = onRefreshHistory, enabled = !historyLoading) {
                        Text(appText(Res.string.orders_refresh))
                    }
                }
            }
            if (!readOnly && accessFailure == null && actionFailed) {
                item(key = "order-action-failed") { VendorInlineError(appText(Res.string.orders_action_failed)) }
            }
            if (!readOnly && accessFailure == null && hiddenResponse != null) {
                val order = allOrders.find { it.id == hiddenResponseOrderId }
                val reference = order?.displayReference ?: hiddenResponse.orderReference
                if (reference != null) item(key = "order-response-summary") {
                    VendorCard {
                        Column(
                            Modifier.fillMaxWidth().padding(SequoDesign.CardPadding),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(reference, style = MaterialTheme.typography.titleSmall)
                            OrderResponseFeedbackContent(
                                notice = hiddenResponse,
                                enabled = order != null && actionInProgressOrderId == null && !isLoading && orderRecoveryReady,
                                onCheckStatus = { order?.let(onCheckResponse) },
                                onRetryResponse = { order?.let(onRetryResponse) },
                            )
                            if (order != null) OutlinedButton(onClick = { onOpenDetail(order) }) {
                                OrderActionLabel(appText(Res.string.order_view_detail), order.displayReference)
                            }
                        }
                    }
                }
            }
            if (!reconnecting && accessFailure == null && relevantLoading) {
                item {
                    VendorCard {
                        VendorLoadingIndicator(
                            appText(if (showActive && isLoading) Res.string.orders_loading else Res.string.orders_history_loading),
                            Modifier.padding(SequoDesign.CardPadding),
                        )
                    }
                }
            } else if (showEmpty) {
                item(key = "no-orders") {
                    val emptyQueue = allOrders.isEmpty() && query.isBlank()
                    SequoEmptyState(
                        visual = if (query.isBlank()) EmptyStateVisual.Orders else EmptyStateVisual.Search,
                        title = appText(when {
                            reconnecting -> Res.string.orders_offline_no_match
                            emptyQueue -> Res.string.orders_empty_title
                            query.isNotBlank() -> Res.string.orders_inbox_search_empty_title
                            else -> Res.string.orders_filtered_empty_title
                        }),
                        detail = appText(when {
                            reconnecting -> Res.string.orders_offline_choose_filter
                            emptyQueue -> Res.string.orders_empty_detail
                            query.isNotBlank() -> Res.string.orders_search_reference
                            else -> Res.string.orders_filtered_empty_detail
                        }),
                        actionLabel = appText(Res.string.orders_clear_filters).takeUnless { emptyQueue },
                        onAction = clearFilters,
                    )
                }
            }
            sections.forEach { stage ->
                val rows = byStage[stage].orEmpty()
                if (selectedTab == VendorOrdersTab.All && rows.isNotEmpty()) item(key = "order-stage-${stage.name}") {
                    Text(appText(stage.label()), modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                items(rows, key = { "order-${it.id}" }) { order ->
                    OrderCard(
                        order = order,
                        actionInProgress = actionInProgressOrderId != null || isLoading || !orderRecoveryReady,
                        readOnly = readOnly,
                        responseInProgress = actionInProgressOrderId == order.id,
                        responseDrafts = drafts,
                        responseNotice = responseNotices[order.id],
                        onCheckResponse = { onCheckResponse(order) },
                        onRetryResponse = { onRetryResponse(order) },
                        cancellation = cancellationPanels[order.id],
                        packingPending = packingStates[order.id]?.holdsFulfillment == true,
                        timezone = timezone,
                        onOpenDetail = onOpenDetail,
                        onOrderAction = onOrderAction,
                    )
                }
            }
        }
    }
    if (filtersOpen && !returnsSelected) {
        OrderQueueFilterSheet(
            title = filterLabel,
            labels = tabLabels,
            counts = tabCounts,
            selected = selectedTab,
            canReset = selectedTab != VendorOrdersTab.All || query.isNotBlank(),
            onSelect = {
                selectedTab = it
                filtersOpen = false
            },
            onReset = {
                clearFilters()
                filtersOpen = false
            },
            onDismiss = { filtersOpen = false },
        )
    }
}

@Composable
private fun OrderStageTabs(
    tabs: List<VendorOrdersTab>,
    labels: Map<VendorOrdersTab, String>,
    counts: Map<VendorOrdersTab, Int>,
    selected: VendorOrdersTab,
    onSelect: (VendorOrdersTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val state = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fixedReturns = VendorOrdersTab.Returns.takeIf {
            it in tabs && maxWidth.value / LocalDensity.current.fontScale >= 315f
        }
        val flowingTabs = tabs.filterNot { it == fixedReturns }
        LaunchedEffect(selected, flowingTabs) {
            val index = flowingTabs.indexOf(selected)
            if (index < 0) return@LaunchedEffect
            val layout = snapshotFlow { state.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
            val selectedItem = layout.visibleItemsInfo.firstOrNull { it.index == index }
            if (selectedItem == null) {
                state.animateScrollToItem(index)
            } else {
                val scrollOffset = when {
                    selectedItem.offset < layout.viewportStartOffset -> selectedItem.offset - layout.viewportStartOffset
                    selectedItem.offset + selectedItem.size > layout.viewportEndOffset ->
                        selectedItem.offset + selectedItem.size - layout.viewportEndOffset
                    else -> 0
                }
                if (scrollOffset != 0) state.animateScrollBy(scrollOffset.toFloat())
            }
        }
        Surface(
            shape = CircleShape,
            color = colors.surfaceContainerLow,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp).selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    state = state,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(flowingTabs, key = { it.name }) { tab ->
                        OrderStageTab(labels.getValue(tab), counts[tab], tab == selected) { onSelect(tab) }
                    }
                }
                if (fixedReturns != null) {
                    VerticalDivider(Modifier.height(18.dp), color = colors.outlineVariant)
                    OrderStageTab(labels.getValue(fixedReturns), counts[fixedReturns], fixedReturns == selected) {
                        onSelect(fixedReturns)
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderStageTab(label: String, count: Int?, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.heightIn(min = 44.dp).selectable(selected, role = Role.Tab, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = if (selected) colors.primary else Color.Transparent,
            contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        ) {
            Row(
                Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                if (count != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (selected) colors.onPrimary.copy(alpha = 0.18f) else colors.surfaceContainerHigh,
                        contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    ) {
                        Text(
                            count.toString(),
                            Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderQueueFilterSheet(
    title: String,
    labels: Map<VendorOrdersTab, String>,
    counts: Map<VendorOrdersTab, Int>,
    selected: VendorOrdersTab,
    canReset: Boolean,
    onSelect: (VendorOrdersTab) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter).selectableGroup()) {
            item {
                Text(title, Modifier.padding(bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
            }
            items(VendorOrdersTab.orderFilters, key = { it.name }) { tab ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected = tab == selected, role = Role.RadioButton, onClick = { onSelect(tab) })
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = tab == selected, onClick = null)
                    val label = labels.getValue(tab)
                    Text(counts[tab]?.let { "$label ($it)" } ?: label, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (canReset) item {
                TextButton(onClick = onReset) { Text(appText(Res.string.orders_clear_filters)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderCard(
    order: MerchantSubOrder,
    actionInProgress: Boolean,
    readOnly: Boolean,
    responseInProgress: Boolean,
    responseDrafts: OrderResponseDrafts,
    responseNotice: VendorOrderResponseNotice?,
    onCheckResponse: () -> Unit,
    onRetryResponse: () -> Unit,
    cancellation: OrderCancellationPanelState?,
    packingPending: Boolean,
    timezone: String,
    onOpenDetail: (MerchantSubOrder) -> Unit,
    onOrderAction: (MerchantSubOrder, VendorOrderAction, String?) -> Unit,
) {
    val action = order.currentVendorAction().takeUnless { readOnly || cancellation?.holdsFulfillment == true || packingPending }
    val responseLocked = responseNotice.locksPendingResponse()

    val reference = order.displayReference
    val firstProduct = order.lines.firstNotNullOfOrNull { it.productName.trim().takeIf(String::isNotBlank) }
    val extra = (order.lines.sumOf { it.quantity.toLong() } - 1).coerceAtLeast(0)
    val title = if (firstProduct == null) reference else firstProduct + if (extra > 0) " +$extra" else ""
    val language = LocalAppLanguage.current
    val date = remember(order.orderCreatedAt, order.createdAt, timezone, language) {
        val zone = runCatching { TimeZone.of(timezone) }.getOrDefault(TimeZone.UTC)
        listOfNotNull(order.orderCreatedAt, order.createdAt).firstNotNullOfOrNull { raw ->
            runCatching { formatVendorDate(Instant.parse(raw).toLocalDateTime(zone).date, language) }.getOrNull()
        }
    }
    val amountLabel = appText(Res.string.order_item_subtotal)
    val spokenAmount = spokenCfa(order.itemSubtotalCfa.toLong())
    VendorCard {
        Column(Modifier.fillMaxWidth()) {
            VendorInboxTile(
                title = title,
                metadata = listOfNotNull(reference.takeIf { firstProduct != null }, date).joinToString(" · "),
                status = order.responseStatusLabel(),
                tone = order.responseStatusTone(),
                icon = Icons.Outlined.Inventory2,
                actionLabel = appText(Res.string.order_view_detail),
                onClick = { onOpenDetail(order) },
            ) { amountModifier ->
                Column(amountModifier.clearAndSetSemantics { text = AnnotatedString("$amountLabel, $spokenAmount") },
                    horizontalAlignment = Alignment.End) {
                    Text(order.itemSubtotalCfa.formatCfa(), textAlign = TextAlign.End,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(amountLabel, textAlign = TextAlign.End, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cancellation?.operation?.let { Text(appText(it.outcomeLabel()), style = MaterialTheme.typography.labelLarge) }
                val facts = listOfNotNull(
                    order.displayOrderReference?.let { appText(Res.string.order_id) to it },
                    order.fulfillmentLabel()?.let { appText(Res.string.order_fulfillment_mode) to appText(it) },
                    order.packageCount.takeIf { it > 0 }?.let { appText(Res.string.order_packages) to it.toString() },
                )
                if (facts.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    facts.forEach { (label, value) ->
                        Text("$label · $value", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (!readOnly) {
                    OrderCurrentDeadline(order, sla = null, timezone = timezone)
                    OrderResponseDisposition(order)
                    OrderResponseFeedbackContent(
                        notice = responseNotice,
                        enabled = !actionInProgress,
                        pendingResponse = responseInProgress && action == VendorOrderAction.Accept,
                        onCheckStatus = onCheckResponse,
                        onRetryResponse = onRetryResponse,
                    )
                }

                if (action == VendorOrderAction.MarkPacked) {
                    Button(onClick = { onOpenDetail(order) }, modifier = Modifier.fillMaxWidth()) {
                        OrderActionLabel(appText(Res.string.order_open_packing), order.displayReference)
                    }
                } else if (action != null) {
                    Button(
                        onClick = { onOrderAction(order, action, null) },
                        enabled = !actionInProgress && (action != VendorOrderAction.Accept || !responseLocked),
                        modifier = Modifier.fillMaxWidth(),
                    ) { OrderActionLabel(action.label(), order.displayReference) }
                }

                if (action == VendorOrderAction.Accept) {
                    RejectReasonBlock(
                        orderId = order.id,
                        orderReference = order.displayReference,
                        drafts = responseDrafts,
                        enabled = !actionInProgress && !responseLocked,
                        onSubmit = { onOrderAction(order, VendorOrderAction.Reject, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderDetailContent(
    order: MerchantSubOrder,
    sla: MerchantSlaInfo?,
    isLoading: Boolean,
    isOffline: Boolean,
    lastSyncedAt: String?,
    actionInProgress: Boolean,
    responseInProgress: Boolean,
    actionFailed: Boolean,
    orderRecoveryUnavailable: Boolean,
    onRetryOrderRecovery: () -> Unit,
    responseDrafts: OrderResponseDrafts,
    responseNotice: VendorOrderResponseNotice?,
    onCheckResponse: () -> Unit,
    onRetryResponse: () -> Unit,
    cancellation: OrderCancellationPanelState?,
    onSubmitCancellation: (MerchantCancellationAction, String) -> Unit,
    onCheckCancellation: () -> Unit,
    onRetryCancellation: () -> Unit,
    packing: OrderPackingState,
    packingRecoveryEnabled: Boolean,
    onPackingCountChange: (String) -> Unit,
    onCheckPacking: () -> Unit,
    onRetryPacking: () -> Unit,
    handoff: ApiResult<MerchantHandoffSnapshot>?,
    timezone: String,
    supportReference: String?,
    onRefresh: () -> Unit,
    onOrderAction: (MerchantSubOrder, VendorOrderAction, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var cancellationAction by remember(order.id) { mutableStateOf<MerchantCancellationAction?>(null) }
    var cancellationReason by remember(order.id) { mutableStateOf("") }
    LaunchedEffect(isOffline) {
        if (isOffline) cancellationAction = null
    }
    val action = order.currentVendorAction().takeUnless { isOffline || cancellation?.holdsFulfillment == true || packing.holdsFulfillment }
    val actionsEnabled = !actionInProgress && !isOffline && !isLoading
    val cancellationEnabled = actionsEnabled && !packing.holdsFulfillment
    val needsCancellationAttention = cancellation?.let { it.holdsFulfillment || it.statusChanged || it.failure != null } == true
    val nextStep = when {
        isOffline -> null
        orderRecoveryUnavailable -> Res.string.order_recovery_storage_failed
        isLoading || responseInProgress || cancellation?.busy == true || packing.running ->
            Res.string.vendor_order_help_wait_update
        cancellation?.operation?.outcome == MerchantCancellationOutcome.REVIEW_REQUESTED ->
            Res.string.order_cancel_review_pending_detail
        cancellation?.operation?.outcome == MerchantCancellationOutcome.CANCELLED ->
            Res.string.order_cancel_recorded_detail
        cancellation?.holdsFulfillment == true -> Res.string.order_cancel_unconfirmed
        packing.holdsFulfillment -> Res.string.order_packing_unconfirmed
        action == VendorOrderAction.Accept && responseNotice?.feedback == VendorOrderResponseFeedback.Expired ->
            Res.string.vendor_order_help_expired
        action == VendorOrderAction.Accept && responseNotice.locksPendingResponse() -> Res.string.vendor_order_help_refresh
        actionInProgress -> Res.string.vendor_order_help_wait_update
        else -> order.fulfillmentNextStep().let { if (it == Res.string.vendor_order_help_pack) Res.string.order_detail_packing_hint else it }
    }
    val cancellationPanel: @Composable () -> Unit = {
        if (cancellation != null) {
            OrderCancellationPanel(
                state = cancellation,
                enabled = cancellationEnabled,
                canCheck = actionsEnabled && !responseInProgress,
                timezone = timezone,
                onConfirm = { cancellationAction = it },
                onCheck = onCheckCancellation,
                onRetry = onRetryCancellation,
            )
        }
    }

    cancellationAction?.takeUnless { isOffline }?.let { requested ->
        val eligibility = cancellation?.eligibility
        OrderCancellationConfirmation(
            action = requested,
            reason = cancellationReason,
            enabled = cancellationEnabled && cancellation != null && eligibility?.action == requested && !cancellation.busy &&
                cancellation.failure == null && !cancellation.holdsFulfillment,
            statusChanged = cancellation?.operation != null || (eligibility != null && eligibility.action != requested),
            onReasonChange = { cancellationReason = it },
            onDismiss = { cancellationAction = null },
            onSubmit = {
                cancellationAction = null
                onSubmitCancellation(requested, cancellationReason.trim())
            },
        )
    }

    val preparing = action == VendorOrderAction.MarkPacked
    val packed = order.status == MerchantSubOrderStatus.PACKED_READY || order.status == MerchantSubOrderStatus.HANDED_TO_COURIER
    val packageCount = parsePackingPackageCount(packing.countText)
    Column(modifier.imePadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = SequoDesign.ScreenGutter, vertical = SequoDesign.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
        ) {
            if (isLoading && !isOffline) item(key = "detail-loading") {
                VendorLoadingIndicator(appText(Res.string.orders_loading))
            }
            if (orderRecoveryUnavailable && !isOffline) item(key = "detail-recovery-unavailable") {
                OrderRecoveryUnavailable(onRetryOrderRecovery)
            }
            if (isOffline) item(key = "detail-offline") {
                OrderConnectionNotice(
                    hasOrders = true,
                    lastSyncedAt = lastSyncedAt,
                    timezone = timezone,
                    checking = isLoading,
                    onRetry = onRefresh,
                )
            }
            if (actionFailed && !isOffline) item(key = "detail-action-error") {
                VendorInlineError(appText(Res.string.orders_action_failed))
            }

            item(key = "detail-summary") {
                val customerState = order.customerOrderStateResource()
                OrderDetailSummary(
                    order = order,
                    sla = sla,
                    customerState = customerState,
                    showRecordedPackages = order.packageCount > 0 && (isOffline || !order.showsHandoff()),
                    showDeadline = !isOffline,
                    timezone = timezone,
                ) {
                    if (!isOffline) {
                        if (customerState != Res.string.incoming_order_review) OrderResponseDisposition(order)
                        OrderResponseFeedbackContent(
                            notice = responseNotice,
                            enabled = actionsEnabled,
                            pendingResponse = responseInProgress && action == VendorOrderAction.Accept,
                            onCheckStatus = onCheckResponse,
                            onRetryResponse = onRetryResponse,
                        )
                    }
                    if (order.status == MerchantSubOrderStatus.REJECTED && !order.rejectionReason.isNullOrBlank()) {
                        Text(appText(Res.string.order_rejection_reason), style = MaterialTheme.typography.labelMedium)
                        Text(order.rejectionReason)
                    }
                }
            }
            nextStep?.let { message ->
                item(key = "detail-next-step") { OrderDetailHint(message) }
            }

            if (!isOffline && needsCancellationAttention) item(key = "detail-cancellation") {
                cancellationPanel()
            }

            if (!isOffline && order.showsHandoff()) item(key = "detail-handoff") {
                OrderHandoffPanel(
                    order, handoff, isOffline, !responseInProgress && !isLoading, timezone,
                    showNextStep = nextStep == null,
                    onRefresh = onRefresh,
                )
            }

            if (action != null && action != VendorOrderAction.MarkPacked) item(key = "detail-actions") {
                VendorCard {
                    Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OrderDetailActions(
                            order = order,
                            action = action,
                            actionInProgress = actionInProgress || isOffline || isLoading ||
                                (action == VendorOrderAction.Accept && responseNotice.locksPendingResponse()),
                            responseDrafts = responseDrafts,
                            onOrderAction = onOrderAction,
                        )
                    }
                }
            }

            item(key = "packing-heading") {
                val heading = if (preparing) appText(Res.string.order_detail_packing_heading) else appText(Res.string.order_packing_list)
                val title = if (order.lines.isEmpty()) heading else "$heading (${order.lines.size})"
                Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            if (order.lines.isEmpty()) item(key = "no-paid-lines") {
                Text(appText(Res.string.order_lines_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(order.lines, key = { index, line -> "paid-line-${line.id}-$index" }) { _, line ->
                var checked by rememberSaveable(order.id, line.id, line.quantity) { mutableStateOf(false) }
                OrderDetailLine(
                    line = line,
                    checked = packed || checked,
                    showProgress = preparing || packed,
                    onCheckedChange = if (preparing && actionsEnabled) ({ checked = it }) else null,
                )
            }

            if (!isOffline && (preparing || packing.running || packing.notice != null)) item(key = "detail-packing") {
                VendorCard {
                    Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OrderPackingFeedbackContent(
                            state = packing,
                            enabled = packingRecoveryEnabled,
                            onCheck = onCheckPacking,
                            onRetry = onRetryPacking,
                        )
                        if (preparing) OrderDetailPackageCount(packing.countText, onPackingCountChange, actionsEnabled)
                    }
                }
            }

            if (!isOffline && cancellation != null && !needsCancellationAttention) item(key = "detail-cancellation") {
                cancellationPanel()
            }

            item(key = "detail-finance") {
                VendorCard {
                    Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(appText(Res.string.order_financial_summary), modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        order.orderPaymentStatus?.let {
                            KeyValueRow(appText(Res.string.finance_customer_payment), customerPaymentState(it))
                        }
                        OrderAmount(Res.string.order_item_subtotal, order.itemSubtotalCfa)
                        OrderAmount(Res.string.order_commission, order.commissionCfa)
                        OrderAmount(Res.string.order_net, order.merchantNetCfa)
                    }
                }
            }
            val events = listOf(
                Res.string.order_created_at to (order.createdAt ?: order.orderCreatedAt),
                Res.string.order_status_accepted to order.acceptedAt,
                Res.string.incoming_order_timeout to order.responseExpiredAt,
                Res.string.order_status_preparing to order.preparingAt,
                Res.string.order_status_packed to order.packedReadyAt.takeUnless { !isOffline && order.showsHandoff() },
                Res.string.order_status_handed_off to order.handedToCourierAt,
                Res.string.finance_delivered to order.deliveredAt,
            ).filter { !it.second.isNullOrBlank() }
            if (events.isNotEmpty()) item(key = "detail-timeline") {
                VendorCard {
                    Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(appText(Res.string.order_status_timeline), modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        events.forEach { (event, at) -> KeyValueRow(appText(event), orderTimeLabel(at, timezone)) }
                    }
                }
            }

            if (!isOffline && (supportReference != null || !order.showsHandoff())) item(key = "detail-tools") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!isOffline && !order.showsHandoff()) {
                        TextButton(onClick = onRefresh, enabled = !actionInProgress) {
                            Text(appText(Res.string.orders_refresh))
                        }
                    }
                    OrderSupportActions(supportReference)
                }
            }
        }
        if (preparing) {
            OrderDetailPackingFooter(packageCount, actionsEnabled) { count ->
                onOrderAction(order, VendorOrderAction.MarkPacked, count.toString())
            }
        }
    }
}

@Composable
internal fun OrderNextStep(message: StringResource) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.small,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(appText(Res.string.vendor_order_help_next), style = MaterialTheme.typography.titleSmall)
            Text(appText(message), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun OrderAmount(label: StringResource, amount: Int) {
    KeyValueRow(appText(label), amount.formatCfa(), spokenValue = spokenCfa(amount.toLong()))
}

@Composable
internal fun OrderCurrentDeadline(
    order: MerchantSubOrder,
    sla: MerchantSlaInfo?,
    timezone: String,
    emphasized: Boolean = false,
) {
    val (label, deadline, overdue) = when (order.queueStage()) {
        VendorOrdersTab.New -> Triple(Res.string.order_seller_response_due,
            order.responseDeadlineAt ?: sla?.sellerResponseDueAt ?: order.sellerResponseDueAt, sla?.sellerResponseOverdue == true)
        VendorOrdersTab.InProgress -> Triple(Res.string.order_packing_due,
            sla?.packingDueAt ?: order.packingDueAt, sla?.packingOverdue == true)
        else -> return
    }
    if (!deadline.isNullOrBlank()) {
        val isOverdue = overdue || order.serverHasPassed(deadline)
        val time = readableVendorTime(deadline, timezone, shortDeadline = emphasized)
        if (emphasized) {
            VendorStatusBadge(
                "${appText(label)} $time",
                if (isOverdue) VendorStatusTone.Critical else VendorStatusTone.Attention,
            )
        } else {
            KeyValueRow(appText(label), time)
        }
        if (isOverdue) Text(appText(Res.string.order_sla_overdue), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun orderTimeLabel(raw: String?, timezone: String): String = readableVendorTime(raw, timezone)

@Composable
private fun OrderRecoveryUnavailable(onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VendorInlineError(appText(Res.string.order_recovery_storage_failed))
        OutlinedButton(onClick = onRetry) { Text(appText(Res.string.orders_retry)) }
    }
}

@Composable
private fun OrderDetailActions(
    order: MerchantSubOrder,
    action: VendorOrderAction,
    actionInProgress: Boolean,
    responseDrafts: OrderResponseDrafts,
    onOrderAction: (MerchantSubOrder, VendorOrderAction, String?) -> Unit,
) {
    Button(
        onClick = { onOrderAction(order, action, null) },
        enabled = !actionInProgress,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(action.label())
    }
    if (action == VendorOrderAction.Accept) {
        RejectReasonBlock(
            orderId = order.id,
            orderReference = order.displayReference,
            drafts = responseDrafts,
            enabled = !actionInProgress,
            onSubmit = { onOrderAction(order, VendorOrderAction.Reject, it) },
        )
    }
}

@Composable
private fun OrderDetailPackageCount(countText: String, onCountChange: (String) -> Unit, enabled: Boolean) {
    val count = parsePackingPackageCount(countText)
    val invalid = countText.isNotBlank() && count == null
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val instruction = appText(Res.string.order_package_count_invalid)
    Text(
        appText(Res.string.order_package_count_label),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Text(appText(Res.string.order_detail_package_question), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    VendorTextField(
        value = countText,
        onValueChange = onCountChange,
        label = { Text(appText(Res.string.order_package_count_label)) },
        supportingText = if (invalid) ({ Text(instruction) }) else null,
        isError = invalid,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focusManager.clearFocus() }),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().semantics { if (invalid) error(instruction) },
    )
}

@Composable
private fun OrderDetailPackingFooter(packageCount: Int?, enabled: Boolean, onMarkReady: (Int) -> Unit) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val action = appText(Res.string.order_mark_packed)
    val label = packageCount?.let { "$action · ${packingPackageLabel(it)}" } ?: action
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Button(
                    onClick = {
                        if (packageCount != null) {
                            keyboard?.hide()
                            focusManager.clearFocus()
                            onMarkReady(packageCount)
                        }
                    },
                    enabled = enabled && packageCount != null,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(label, textAlign = TextAlign.Center) }
                Text(
                    appText(if (packageCount == null) Res.string.order_package_count_required else Res.string.order_detail_ready_for_handoff),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun RejectReasonBlock(
    orderId: String,
    orderReference: String,
    drafts: OrderResponseDrafts,
    enabled: Boolean,
    openLabel: StringResource = Res.string.order_reject,
    onSubmit: (String) -> Unit,
) {
    val draft = drafts[orderId]
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var requestFocus by remember(orderId) { mutableStateOf(false) }
    var wasFocused by remember(orderId) { mutableStateOf(false) }
    var visited by remember(orderId) { mutableStateOf(false) }
    val invalid = visited && draft.reason.isBlank()
    val instruction = appText(Res.string.order_rejection_reason_required)
        .replace("%1\$s", draft.reason.length.toString())
        .replace("%2\$s", MaxRejectionReasonLength.toString())
    val hideKeyboard = {
        keyboard?.hide()
        focusManager.clearFocus()
    }
    if (!draft.open) {
        OutlinedButton(
            onClick = {
                drafts.open(orderId)
                requestFocus = true
            },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            OrderActionLabel(appText(openLabel), orderReference)
        }
        return
    }
    VendorTextField(
        value = draft.reason,
        onValueChange = { drafts.edit(orderId, it) },
        label = { Text(appText(Res.string.order_rejection_reason)) },
        placeholder = { Text(appText(Res.string.order_rejection_reason_placeholder)) },
        supportingText = { Text(instruction) },
        isError = invalid,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { hideKeyboard() }),
        minLines = 2,
        modifier = Modifier.fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged {
                if (it.isFocused) wasFocused = true else if (wasFocused) visited = true
            }
            .semantics { if (invalid) error(instruction) },
    )
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            requestFocus = false
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    Button(
        onClick = {
            hideKeyboard()
            onSubmit(draft.reason.trim())
        },
        enabled = draft.reason.isNotBlank() && enabled,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
    ) {
        OrderActionLabel(appText(Res.string.order_submit_rejection), orderReference)
    }
}

internal class OrderResponseDrafts {
    private val drafts = mutableStateMapOf<String, OrderResponseDraft>()

    operator fun get(orderId: String): OrderResponseDraft = drafts[orderId] ?: OrderResponseDraft()

    fun open(orderId: String) {
        drafts[orderId] = get(orderId).copy(open = true)
    }

    fun edit(orderId: String, reason: String) {
        drafts[orderId] = get(orderId).copy(reason = sanitizeRejectionReason(reason))
    }

    fun clear(orderId: String) {
        drafts.remove(orderId)
    }
}

internal data class OrderResponseDraft(val open: Boolean = false, val reason: String = "")

@Composable
internal fun OrderResponseFeedbackContent(
    notice: VendorOrderResponseNotice?,
    enabled: Boolean,
    onCheckStatus: () -> Unit,
    onRetryResponse: () -> Unit,
    pendingResponse: Boolean = false,
) {
    if (pendingResponse) {
        val progress = if (notice?.canCheckStatus == true) {
            Res.string.order_response_checking
        } else {
            Res.string.order_response_sending
        }
        VendorLoadingIndicator(appText(progress))
        return
    }
    notice ?: return
    val feedback = notice.feedback
    val message = when (feedback) {
        VendorOrderResponseFeedback.Confirmed -> Res.string.order_response_confirmed
        VendorOrderResponseFeedback.Refused -> Res.string.order_response_refused
        VendorOrderResponseFeedback.Expired -> Res.string.order_response_expired
        VendorOrderResponseFeedback.Changed -> Res.string.order_response_changed
        VendorOrderResponseFeedback.Unconfirmed ->
            if (notice.canRetry) Res.string.order_response_still_pending else Res.string.order_response_unconfirmed
        VendorOrderResponseFeedback.Failed -> Res.string.order_response_failed
    }
    Column(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (feedback) {
            VendorOrderResponseFeedback.Failed -> VendorInlineError(appText(notice.error?.userMessage ?: message))
            VendorOrderResponseFeedback.Confirmed -> VendorConfirmedMessage(appText(message))
            else -> Text(appText(message), style = MaterialTheme.typography.bodyMedium)
        }
        if (notice.canCheckStatus) OutlinedButton(onClick = onCheckStatus, enabled = enabled) {
            Text(appText(Res.string.order_response_check_status))
        }
        if (notice.canRetry) OutlinedButton(onClick = onRetryResponse, enabled = enabled) {
            Text(appText(Res.string.order_response_retry))
        }
    }
}

internal fun VendorOrderResponseNotice?.locksPendingResponse(): Boolean = when (this?.feedback) {
    VendorOrderResponseFeedback.Confirmed, VendorOrderResponseFeedback.Refused,
    VendorOrderResponseFeedback.Expired, VendorOrderResponseFeedback.Unconfirmed -> true
    VendorOrderResponseFeedback.Changed -> this?.canCheckStatus == true
    VendorOrderResponseFeedback.Failed, null -> false
}

@Composable
private fun VendorOrderAction.label(): String = when (this) {
    VendorOrderAction.Accept -> appText(Res.string.order_accept)
    VendorOrderAction.StartPreparation -> appText(Res.string.order_start_preparation)
    VendorOrderAction.MarkPacked -> appText(Res.string.order_mark_packed)
    VendorOrderAction.Reject -> appText(Res.string.order_reject)
}

private fun sanitizeRejectionReason(input: String): String = buildString {
    for (character in input) {
        if (length == MaxRejectionReasonLength) break
        when {
            character == '\n' || character == '\r' || character == '\t' -> append(' ')
            !character.isISOControl() -> append(character)
        }
    }
    if (lastOrNull()?.isHighSurrogate() == true) deleteAt(lastIndex)
}

private const val MaxRejectionReasonLength = 255

@Composable
private fun MerchantSubOrderStatus.label(): String = when (this) {
    MerchantSubOrderStatus.MERCHANT_PENDING -> appText(Res.string.order_status_pending)
    MerchantSubOrderStatus.ACCEPTED -> appText(Res.string.order_status_accepted)
    MerchantSubOrderStatus.PREPARING -> appText(Res.string.order_status_preparing)
    MerchantSubOrderStatus.PACKED_READY -> appText(Res.string.order_status_packed)
    MerchantSubOrderStatus.HANDED_TO_COURIER -> appText(Res.string.order_status_handed_off)
    MerchantSubOrderStatus.REJECTED -> appText(Res.string.order_status_rejected)
    MerchantSubOrderStatus.CANCELLED -> appText(Res.string.order_status_cancelled)
}

internal enum class VendorOrdersTab {
    All,
    New,
    InProgress,
    Returns,
    Ready,
    HandedOff,
    Closed;

    companion object {
        val orderFilters = entries.filterNot { it == Returns }
    }
}

private fun VendorOrdersTab.label(): StringResource = when (this) {
    VendorOrdersTab.All -> Res.string.orders_stage_all
    VendorOrdersTab.New -> Res.string.orders_stage_incoming
    VendorOrdersTab.InProgress -> Res.string.orders_stage_in_progress
    VendorOrdersTab.Returns -> Res.string.finance_returns
    VendorOrdersTab.Ready -> Res.string.orders_stage_ready
    VendorOrdersTab.HandedOff -> Res.string.orders_stage_handed_off
    VendorOrdersTab.Closed -> Res.string.orders_stage_closed
}

internal fun MerchantSubOrder.queueStage(): VendorOrdersTab {
    if (hasClosedCustomerOrder() || responseState == "EXPIRED" || !responseExpiredAt.isNullOrBlank()) {
        return VendorOrdersTab.Closed
    }
    return when (status) {
        MerchantSubOrderStatus.MERCHANT_PENDING -> VendorOrdersTab.New
        MerchantSubOrderStatus.ACCEPTED, MerchantSubOrderStatus.PREPARING -> VendorOrdersTab.InProgress
        MerchantSubOrderStatus.PACKED_READY -> VendorOrdersTab.Ready
        MerchantSubOrderStatus.HANDED_TO_COURIER -> VendorOrdersTab.HandedOff
        MerchantSubOrderStatus.REJECTED, MerchantSubOrderStatus.CANCELLED -> VendorOrdersTab.Closed
    }
}

internal fun List<MerchantSubOrder>.filterByReference(query: String): List<MerchantSubOrder> {
    if (query.isBlank()) return this
    val reference = query.referenceKey()
    if (reference.isEmpty()) return emptyList()
    return filter { order ->
        listOfNotNull(order.displayReference, order.displayOrderReference, order.subOrderCode, order.orderId)
            .any { it.referenceKey().contains(reference) }
    }
}

private fun String.referenceKey(): String = filter(Char::isLetterOrDigit).uppercase()

internal fun MerchantSubOrder.fulfillmentLabel(): StringResource? =
    when (fulfillmentMode) {
        "HOME_DELIVERY" -> Res.string.order_fulfillment_home
        "RELAY_PICKUP" -> Res.string.orders_handoff_relay
        "SEQUO_CONSOLIDATION" -> Res.string.order_fulfillment_consolidation
        "CUSTOMER_PICKUP" -> Res.string.orders_handoff_customer
        else -> when (handoffMethod) {
            VendorOrderHandoffMethod.SEQUO_RIDER -> Res.string.orders_handoff_sequo_rider
            VendorOrderHandoffMethod.INDEPENDENT_RIDER -> Res.string.orders_handoff_independent_rider
            VendorOrderHandoffMethod.CUSTOMER_PICKUP -> Res.string.orders_handoff_customer
            VendorOrderHandoffMethod.RELAY_POINT -> Res.string.orders_handoff_relay
            null -> null
        }
    }

internal fun MerchantSubOrder.currentVendorAction(): VendorOrderAction? {
    if (cancellationReviewPending) return null
    if (status == MerchantSubOrderStatus.MERCHANT_PENDING) {
        return VendorOrderAction.Accept.takeIf { canRespondToMerchantOrder() }
    }
    if (orderPaymentStatus?.equals("Validated", ignoreCase = true) == false ||
        orderStatus?.let { it !in setOf("ACCEPTED_FOR_FULFILLMENT", "AcceptedForFulfillment") } == true ||
        !deliveredAt.isNullOrBlank() ||
        responseState == "EXPIRED" || !responseExpiredAt.isNullOrBlank()
    ) return null
    return status.primaryVendorAction()
}

/** A null result delegates to the current handoff snapshot displayed below the order summary. */
internal fun MerchantSubOrder.fulfillmentNextStep(): StringResource? {
    val action = currentVendorAction()
    return when {
        orderStatus in setOf("RETURN_REQUESTED", "RETURNED") -> Res.string.vendor_order_help_returns
        hasClosedCustomerOrder() || status in setOf(MerchantSubOrderStatus.REJECTED, MerchantSubOrderStatus.CANCELLED) ->
            Res.string.vendor_order_help_closed
        hasExpiredMerchantResponse() -> Res.string.vendor_order_help_expired
        action == VendorOrderAction.Accept -> Res.string.vendor_order_help_respond
        action == VendorOrderAction.StartPreparation -> Res.string.vendor_order_help_prepare
        action == VendorOrderAction.MarkPacked -> Res.string.vendor_order_help_pack
        orderPaymentStatus?.equals("Validated", ignoreCase = true) == false -> Res.string.vendor_order_help_payment
        showsHandoff() -> null
        customerOrderUnderReview() -> Res.string.vendor_order_help_review
        else -> Res.string.vendor_order_help_refresh
    }
}

private fun MerchantSubOrder.serverHasPassed(deadline: String): Boolean {
    val observed = serverNow?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return false
    val due = runCatching { Instant.parse(deadline) }.getOrNull() ?: return false
    return observed >= due
}

@Composable
internal fun MerchantSubOrder.responseStatusLabel(): String {
    if (responseState == "EXPIRED" || !responseExpiredAt.isNullOrBlank()) {
        return appText(Res.string.incoming_order_timeout)
    }
    if (status != MerchantSubOrderStatus.REJECTED && status != MerchantSubOrderStatus.CANCELLED) {
        closedCustomerOrderStateResource()?.let { return appText(it) }
    }
    val observed = serverNow?.let { runCatching { Instant.parse(it) }.getOrNull() }
    val until = alertUntilAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
    return if (status == MerchantSubOrderStatus.MERCHANT_PENDING && responseState == "PENDING" &&
        observed != null && until != null && observed >= until) appText(Res.string.incoming_order_waiting)
    else status.label()
}

internal fun MerchantSubOrder.responseStatusTone() = when {
    responseState == "EXPIRED" || !responseExpiredAt.isNullOrBlank() -> VendorStatusTone.Critical
    status == MerchantSubOrderStatus.CANCELLED || orderStatus == "CANCELLED" -> VendorStatusTone.Cancelled
    status == MerchantSubOrderStatus.REJECTED -> VendorStatusTone.Critical
    orderStatus == "RETURN_REQUESTED" -> VendorStatusTone.ReturnRequested
    hasClosedCustomerOrder() -> VendorStatusTone.Complete
    status == MerchantSubOrderStatus.HANDED_TO_COURIER -> VendorStatusTone.InTransit
    else -> status.statusTone()
}

@Composable
private fun OrderResponseDisposition(order: MerchantSubOrder) {
    val label = when {
        order.customerOrderUnderReview() -> Res.string.incoming_order_review
        order.merchantResponseDisposition == "ORDER_CANCELLED" -> Res.string.order_response_parent_cancelled
        else -> return
    }
    Text(appText(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val MerchantSubOrder.merchantResponseDisposition: String?
    get() = responseDisposition ?: responseExpiryDisposition

private fun MerchantSubOrder.customerOrderUnderReview(): Boolean = !hasClosedCustomerOrder() &&
    (cancellationReviewPending || (orderUnderReview ?: (merchantResponseDisposition == "OPERATIONS_REVIEW_REQUIRED")))

internal fun MerchantSubOrder.customerOrderStateResource(): StringResource? =
    if (customerOrderUnderReview()) Res.string.incoming_order_review
    else closedCustomerOrderStateResource() ?: orderStatus?.let(::merchantOrderStateResource)

private fun MerchantSubOrder.closedCustomerOrderStateResource(): StringResource? {
    if (!hasClosedCustomerOrder()) return null
    return when (orderStatus) {
        "CANCELLED", "RETURN_REQUESTED", "RETURNED", "REFUNDED" -> merchantOrderStateResource(orderStatus)
        else -> Res.string.finance_order_delivered
    }
}
