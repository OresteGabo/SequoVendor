package dev.orestegabo.sequovendor.ui.notifications

import sequovendor.shared.generated.resources.notifications_empty_detail
import sequovendor.shared.generated.resources.notifications_empty_title
import dev.orestegabo.sequovendor.ui.components.VendorLoadingIndicator
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import dev.orestegabo.sequovendor.ui.components.EmptyStateVisual
import dev.orestegabo.sequovendor.ui.components.SequoEmptyState
import androidx.compose.runtime.saveable.rememberSaveable
import dev.orestegabo.sequo.design.SequoDesign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import dev.orestegabo.sequo.design.SequoActionButton as Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import dev.orestegabo.sequo.design.SequoOutlineButton as OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.core.auth.VendorWorkspaceKey
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.notifications.VendorPushPermission
import dev.orestegabo.sequovendor.core.notifications.negotiationLinkFor
import dev.orestegabo.sequovendor.core.notifications.orderLinkFor
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.readableVendorTime
import dev.orestegabo.sequovendor.model.VendorNotification
import dev.orestegabo.sequovendor.model.VendorNotificationEventType
import dev.orestegabo.sequovendor.model.VendorNotificationPreference
import dev.orestegabo.sequovendor.model.VendorNotificationPreferenceEventType
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorConfirmedMessage
import dev.orestegabo.sequovendor.ui.components.VendorOfflinePanel
import dev.orestegabo.sequovendor.ui.components.VendorToggleRow
import dev.orestegabo.sequovendor.ui.components.VendorStatusBadge
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.orders.VendorInboxIconButton
import dev.orestegabo.sequovendor.ui.orders.VendorInboxItemIcon
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.account_negotiation_open_thread
import sequovendor.shared.generated.resources.account_negotiations
import sequovendor.shared.generated.resources.notifications_action_failed
import sequovendor.shared.generated.resources.notifications_archive
import sequovendor.shared.generated.resources.notifications_catalog_updates
import sequovendor.shared.generated.resources.notifications_delivery_problems
import sequovendor.shared.generated.resources.notifications_in_app
import sequovendor.shared.generated.resources.notifications_loading
import sequovendor.shared.generated.resources.notifications_mark_read
import sequovendor.shared.generated.resources.notifications_new_orders
import sequovendor.shared.generated.resources.notifications_negotiation_proposal
import sequovendor.shared.generated.resources.notifications_negotiation_update
import sequovendor.shared.generated.resources.notifications_negotiation_detail
import sequovendor.shared.generated.resources.notifications_order_preferences
import sequovendor.shared.generated.resources.notifications_preferences
import sequovendor.shared.generated.resources.notifications_preferences_loading
import sequovendor.shared.generated.resources.notifications_preferences_saving
import sequovendor.shared.generated.resources.notifications_preference_saved
import sequovendor.shared.generated.resources.notifications_push
import sequovendor.shared.generated.resources.notifications_push_connected
import sequovendor.shared.generated.resources.notifications_push_denied
import sequovendor.shared.generated.resources.notifications_push_enable
import sequovendor.shared.generated.resources.notifications_push_pending
import sequovendor.shared.generated.resources.notifications_push_settings
import sequovendor.shared.generated.resources.notifications_push_sync_failed
import sequovendor.shared.generated.resources.notifications_push_unconfigured
import sequovendor.shared.generated.resources.notifications_tap_unavailable
import sequovendor.shared.generated.resources.notifications_refresh
import sequovendor.shared.generated.resources.notifications_save_preferences
import sequovendor.shared.generated.resources.notifications_show_archived
import sequovendor.shared.generated.resources.notifications_status_unread
import sequovendor.shared.generated.resources.notifications_status_read
import sequovendor.shared.generated.resources.notifications_status_archived
import sequovendor.shared.generated.resources.notifications_sla_warnings
import sequovendor.shared.generated.resources.notifications_sms
import sequovendor.shared.generated.resources.notifications_unarchive
import sequovendor.shared.generated.resources.order_view_detail

@Composable
internal fun NotificationSettingsContent(
    preference: VendorNotificationPreference?,
    preferenceSaved: Boolean,
    preferenceLoading: Boolean,
    preferenceSaving: Boolean,
    preferenceFailure: ApiFailure?,
    onPreferenceChange: (VendorNotificationPreference) -> Unit,
    pushPermission: VendorPushPermission?,
    pushConnected: Boolean,
    pushSyncFailed: Boolean,
    onRequestPushPermission: (() -> Unit)?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShowsReadRetry = preference == null && preferenceFailure != null
    val deviceNeedsRefresh = pushPermission == VendorPushPermission.GRANTED && !pushConnected
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = SequoDesign.ScreenGutter),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        if (preferenceSaved) item {
            VendorConfirmedMessage(appText(Res.string.notifications_preference_saved))
        }
        item {
            NotificationPreferenceCard(
                preference = preference,
                loading = preferenceLoading,
                saving = preferenceSaving,
                failure = preferenceFailure,
                onRefresh = onRefresh,
                onPreferenceChange = onPreferenceChange,
            ) {
                if (pushPermission != null) {
                    DevicePushPermission(
                        permission = pushPermission,
                        connected = pushConnected,
                        syncFailed = pushSyncFailed,
                        onRequestPermission = onRequestPushPermission,
                    )
                }
                if (!cardShowsReadRetry && (preferenceFailure != null || deviceNeedsRefresh)) {
                    OutlinedButton(onClick = onRefresh, enabled = !preferenceLoading && !preferenceSaving) {
                        Text(appText(Res.string.notifications_refresh))
                    }
                }
            }
        }
    }
}

@Composable
internal fun NotificationsContent(
    notifications: List<VendorNotification>,
    workspace: VendorWorkspaceKey,
    preference: VendorNotificationPreference?,
    isLoading: Boolean,
    isOffline: Boolean,
    actionFailed: Boolean,
    preferenceSaved: Boolean,
    includeArchived: Boolean,
    onIncludeArchivedChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onMarkRead: (VendorNotification) -> Unit,
    onArchive: (VendorNotification) -> Unit,
    onUnarchive: (VendorNotification) -> Unit,
    onOpenOrder: (VendorNotification) -> Unit,
    onPreferenceChange: (VendorNotificationPreference) -> Unit,
    modifier: Modifier = Modifier,
    onOpenNegotiation: ((VendorNotification) -> Unit)? = null,
    pushPermission: VendorPushPermission? = null,
    pushConnected: Boolean = false,
    pushSyncFailed: Boolean = false,
    pushTapOffline: Boolean = false,
    pushTapUnavailable: Boolean = false,
    onRequestPushPermission: (() -> Unit)? = null,
    preferenceLoading: Boolean = false,
    preferenceSaving: Boolean = false,
    preferenceFailure: ApiFailure? = null,
    timezone: String = "UTC",
) {
    val visible = notifications.filter { includeArchived || !it.archived }
    val newOrders = visible.filter { it.eventType in NewOrderEvents }
    val slaWarnings = visible.filter { it.eventType == VendorNotificationEventType.MERCHANT_SLA_WARNING }
    val deliveryProblems = visible.filter { it.eventType in DeliveryProblemEvents }
    val catalogUpdates = visible.filter { it.eventType == VendorNotificationEventType.MERCHANT_PRODUCT_RECLASSIFIED }
    val negotiations = visible.filter { it.negotiationLinkFor(workspace) != null }
    val newOrdersTitle = appText(Res.string.notifications_new_orders)
    val slaWarningsTitle = appText(Res.string.notifications_sla_warnings)
    val deliveryProblemsTitle = appText(Res.string.notifications_delivery_problems)
    val negotiationsTitle = appText(Res.string.account_negotiations)
    val catalogUpdatesTitle = appText(Res.string.notifications_catalog_updates)

    LazyColumn(
        modifier.padding(horizontal = SequoDesign.ScreenGutter),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        if (actionFailed) item { VendorInlineError(appText(Res.string.notifications_action_failed)) }
        if (pushTapUnavailable) item { VendorInlineError(appText(Res.string.notifications_tap_unavailable)) }
        if (preferenceSaved) item {
            VendorConfirmedMessage(appText(Res.string.notifications_preference_saved))
        }

        if (isOffline || pushTapOffline) {
            item { VendorOfflinePanel(onRetry = onRefresh) }
        }

        item {
            VendorCard {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            VendorToggleRow(appText(Res.string.notifications_show_archived), includeArchived, onIncludeArchivedChange)
                        }
                        VendorInboxIconButton(Icons.Filled.Refresh, appText(Res.string.notifications_refresh),
                            onRefresh, enabled = !isLoading)
                    }
                    if (isLoading) VendorLoadingIndicator(appText(Res.string.notifications_loading))
                }
            }
        }

        item {
            NotificationPreferenceCard(
                preference = preference,
                loading = preferenceLoading,
                saving = preferenceSaving,
                failure = preferenceFailure,
                onRefresh = onRefresh,
                onPreferenceChange = onPreferenceChange,
            ) {
                if (pushPermission != null) {
                    DevicePushPermission(
                        permission = pushPermission,
                        connected = pushConnected,
                        syncFailed = pushSyncFailed,
                        onRequestPermission = onRequestPushPermission,
                    )
                }
            }
        }

        if (!isLoading && !isOffline && !actionFailed && visible.isEmpty()) {
            item {
                SequoEmptyState(
                    visual = EmptyStateVisual.Notifications,
                    title = appText(Res.string.notifications_empty_title),
                    detail = appText(Res.string.notifications_empty_detail),
                )
            }
        }

        notificationSection(
            title = newOrdersTitle,
            notifications = newOrders,
            workspace = workspace,
            timezone = timezone,
            onOpenOrder = onOpenOrder,
            onMarkRead = onMarkRead,
            onArchive = onArchive,
            onUnarchive = onUnarchive,
        )
        notificationSection(
            title = slaWarningsTitle,
            notifications = slaWarnings,
            workspace = workspace,
            timezone = timezone,
            onOpenOrder = onOpenOrder,
            onMarkRead = onMarkRead,
            onArchive = onArchive,
            onUnarchive = onUnarchive,
        )
        notificationSection(
            title = deliveryProblemsTitle,
            notifications = deliveryProblems,
            workspace = workspace,
            timezone = timezone,
            onOpenOrder = onOpenOrder,
            onMarkRead = onMarkRead,
            onArchive = onArchive,
            onUnarchive = onUnarchive,
        )
        notificationSection(
            title = negotiationsTitle,
            notifications = negotiations,
            workspace = workspace,
            timezone = timezone,
            onOpenOrder = onOpenOrder,
            onMarkRead = onMarkRead,
            onArchive = onArchive,
            onUnarchive = onUnarchive,
            onOpenNegotiation = onOpenNegotiation,
        )
        notificationSection(
            title = catalogUpdatesTitle,
            notifications = catalogUpdates,
            workspace = workspace,
            timezone = timezone,
            onOpenOrder = onOpenOrder,
            onMarkRead = onMarkRead,
            onArchive = onArchive,
            onUnarchive = onUnarchive,
        )
    }
}

private fun LazyListScope.notificationSection(
    title: String,
    notifications: List<VendorNotification>,
    workspace: VendorWorkspaceKey,
    timezone: String,
    onOpenOrder: (VendorNotification) -> Unit,
    onMarkRead: (VendorNotification) -> Unit,
    onArchive: (VendorNotification) -> Unit,
    onUnarchive: (VendorNotification) -> Unit,
    onOpenNegotiation: ((VendorNotification) -> Unit)? = null,
) {
    if (notifications.isEmpty()) return
    item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                Text(notifications.size.toString(), Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    items(notifications, key = { it.id }) { notification ->
        NotificationCard(
            notification = notification,
            timezone = timezone,
            showOrderLink = notification.orderLinkFor(workspace) != null,
            showNegotiation = notification.negotiationLinkFor(workspace) != null,
            onOpenOrder = onOpenOrder,
            onOpenNegotiation = onOpenNegotiation,
            onMarkRead = onMarkRead,
            onArchive = onArchive,
            onUnarchive = onUnarchive,
        )
    }
}

@Composable
private fun NotificationPreferenceCard(
    preference: VendorNotificationPreference?,
    loading: Boolean,
    saving: Boolean,
    failure: ApiFailure?,
    onRefresh: () -> Unit,
    onPreferenceChange: (VendorNotificationPreference) -> Unit,
    devicePermission: @Composable () -> Unit,
) {
    val title = if (preference?.eventType == VendorNotificationPreferenceEventType.ORDER_CREATED) {
        Res.string.notifications_order_preferences
    } else {
        Res.string.notifications_preferences
    }
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(appText(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (saving || loading) {
                val status = if (saving) Res.string.notifications_preferences_saving else Res.string.notifications_preferences_loading
                VendorLoadingIndicator(appText(status))
            }
            if (failure != null) VendorInlineError(appText(failure.userMessage))
            if (preference != null) {
                key(preference) {
                    NotificationPreferenceEditor(preference, enabled = !loading && !saving, onPreferenceChange = onPreferenceChange)
                }
            } else if (failure != null) {
                OutlinedButton(onClick = onRefresh, enabled = !loading && !saving) {
                    Text(appText(Res.string.notifications_refresh))
                }
            }
            devicePermission()
        }
    }
}

@Composable
private fun NotificationPreferenceEditor(
    preference: VendorNotificationPreference,
    enabled: Boolean,
    onPreferenceChange: (VendorNotificationPreference) -> Unit,
) {
    var pushEnabled by rememberSaveable { mutableStateOf(preference.pushEnabled) }
    var inAppEnabled by rememberSaveable { mutableStateOf(preference.inAppEnabled) }
    var smsEnabled by rememberSaveable { mutableStateOf(preference.smsEnabled) }
    VendorToggleRow(appText(Res.string.notifications_push), pushEnabled, { pushEnabled = it }, enabled = enabled)
    VendorToggleRow(appText(Res.string.notifications_in_app), inAppEnabled, { inAppEnabled = it }, enabled = enabled)
    VendorToggleRow(appText(Res.string.notifications_sms), smsEnabled, { smsEnabled = it }, enabled = enabled)
    val draft = preference.copy(pushEnabled = pushEnabled, inAppEnabled = inAppEnabled, smsEnabled = smsEnabled)
    Button(
        onClick = { onPreferenceChange(draft) },
        enabled = enabled && draft != preference,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(appText(Res.string.notifications_save_preferences))
    }
}

internal data class VendorDevicePermissionPresentation(
    val detail: StringResource? = null,
    val action: StringResource? = null,
)

internal fun devicePermissionPresentation(
    permission: VendorPushPermission,
    connected: Boolean,
    syncFailed: Boolean,
): VendorDevicePermissionPresentation = when (permission) {
    VendorPushPermission.NOT_DETERMINED -> VendorDevicePermissionPresentation(action = Res.string.notifications_push_enable)
    VendorPushPermission.DENIED -> VendorDevicePermissionPresentation(
        detail = Res.string.notifications_push_denied,
        action = Res.string.notifications_push_settings,
    )
    VendorPushPermission.UNCONFIGURED -> VendorDevicePermissionPresentation(detail = Res.string.notifications_push_unconfigured)
    VendorPushPermission.GRANTED -> VendorDevicePermissionPresentation(detail = when {
        connected -> Res.string.notifications_push_connected
        syncFailed -> Res.string.notifications_push_sync_failed
        else -> Res.string.notifications_push_pending
    })
}

@Composable
private fun DevicePushPermission(
    permission: VendorPushPermission,
    connected: Boolean,
    syncFailed: Boolean,
    onRequestPermission: (() -> Unit)?,
) {
    val presentation = devicePermissionPresentation(permission, connected, syncFailed)
    presentation.detail?.let {
        Text(appText(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val action = presentation.action
    if (onRequestPermission != null && action != null) {
        OutlinedButton(onClick = onRequestPermission) {
            Text(appText(action))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationCard(
    notification: VendorNotification,
    timezone: String,
    showOrderLink: Boolean,
    showNegotiation: Boolean,
    onOpenOrder: (VendorNotification) -> Unit,
    onOpenNegotiation: ((VendorNotification) -> Unit)?,
    onMarkRead: (VendorNotification) -> Unit,
    onArchive: (VendorNotification) -> Unit,
    onUnarchive: (VendorNotification) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val title = if (showNegotiation) {
        appText(if (notification.eventType == VendorNotificationEventType.BARGAINING_PROPOSAL_CREATED)
            Res.string.notifications_negotiation_proposal else Res.string.notifications_negotiation_update)
    } else notification.title
    val body = if (showNegotiation) appText(Res.string.notifications_negotiation_detail) else notification.body
    val stateLabel = when {
        notification.archived -> Res.string.notifications_status_archived
        notification.unread -> Res.string.notifications_status_unread
        else -> Res.string.notifications_status_read
    }
    val iconTone = when {
        notification.eventType == VendorNotificationEventType.MERCHANT_SLA_WARNING -> VendorStatusTone.Attention
        notification.eventType in DeliveryProblemEvents -> VendorStatusTone.Critical
        notification.unread && !notification.archived -> VendorStatusTone.Active
        else -> VendorStatusTone.Neutral
    }

    VendorCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top) {
                VendorInboxItemIcon(notification.icon(), iconTone)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (notification.unread) FontWeight.Bold else FontWeight.SemiBold)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically) {
                        VendorStatusBadge(appText(stateLabel), if (notification.unread && !notification.archived)
                            VendorStatusTone.Active else VendorStatusTone.Neutral)
                        Text(readableVendorTime(notification.createdAt, timezone),
                            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showOrderLink) {
                    Button(onClick = { onOpenOrder(notification) }) { Text(appText(Res.string.order_view_detail)) }
                }
                if (showNegotiation && onOpenNegotiation != null) {
                    Button(onClick = { onOpenNegotiation(notification) }) {
                        Text(appText(Res.string.account_negotiation_open_thread))
                    }
                }
                OutlinedButton(onClick = { onMarkRead(notification) }, enabled = notification.unread) {
                    Text(appText(Res.string.notifications_mark_read))
                }
                OutlinedButton(onClick = { if (notification.archived) onUnarchive(notification) else onArchive(notification) }) {
                    Text(appText(if (notification.archived) Res.string.notifications_unarchive else Res.string.notifications_archive))
                }
            }
        }
    }
}

private fun VendorNotification.icon(): ImageVector =
    when (eventType) {
        VendorNotificationEventType.ORDER_CREATED -> Icons.Filled.Schedule
        VendorNotificationEventType.MERCHANT_SLA_WARNING -> Icons.Filled.Warning
        VendorNotificationEventType.MERCHANT_PRODUCT_RECLASSIFIED -> Icons.Filled.Inventory2
        VendorNotificationEventType.ORDER_READY_FOR_PICKUP -> Icons.Filled.CheckCircle
        VendorNotificationEventType.DELIVERY_PROBLEM_REPORTED,
        VendorNotificationEventType.MISSING_DEPOT_BLOCKED_TOUR,
        -> Icons.Filled.LocalShipping
        else -> Icons.Filled.NotificationsActive
    }

private val NewOrderEvents = setOf(
    VendorNotificationEventType.ORDER_CREATED,
    VendorNotificationEventType.PAYMENT_CONFIRMED,
)

private val DeliveryProblemEvents = setOf(
    VendorNotificationEventType.DELIVERY_PROBLEM_REPORTED,
    VendorNotificationEventType.MISSING_DEPOT_BLOCKED_TOUR,
    VendorNotificationEventType.RELAY_PARCEL_DELAYED,
)
