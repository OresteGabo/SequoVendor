package dev.orestegabo.sequovendor.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton as Button
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton as OutlinedButton
import dev.orestegabo.sequovendor.core.catalog.FirstShopReadiness
import dev.orestegabo.sequovendor.core.store.VendorStoreSettings
import dev.orestegabo.sequovendor.core.store.editableStoreSettings
import dev.orestegabo.sequovendor.core.store.isValidOpeningHours
import dev.orestegabo.sequovendor.core.store.isValidTimeRange
import dev.orestegabo.sequovendor.core.store.storeClosureInstant
import dev.orestegabo.sequovendor.core.store.storeLocalTimestamp
import dev.orestegabo.sequovendor.core.store.validStoreDate
import dev.orestegabo.sequovendor.core.store.validStoreTimezone
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.OpeningHoursDay
import dev.orestegabo.sequovendor.model.OpeningHoursException
import dev.orestegabo.sequovendor.model.StoreStatus
import dev.orestegabo.sequovendor.model.TemporaryClosure
import dev.orestegabo.sequovendor.ui.components.KeyValueRow
import dev.orestegabo.sequovendor.ui.components.VendorCard
import dev.orestegabo.sequovendor.ui.components.VendorTextField
import dev.orestegabo.sequovendor.ui.components.VendorToggleRow
import dev.orestegabo.sequovendor.ui.dashboard.ShopReadinessSummary
import kotlinx.datetime.TimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StoreContent(
    status: StoreStatus,
    onSave: (VendorStoreSettings, String, String?) -> Unit,
    changesEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    setupShopName: String? = null,
    setupShopArea: String? = null,
    onPublicProfile: (() -> Unit)? = null,
    isStatusCurrent: Boolean = true,
    onPublicPreview: (() -> Unit)? = null,
    readiness: FirstShopReadiness? = null,
    canManageStore: Boolean = true,
    canEditProfile: Boolean = false,
) {
    val settings = status.editableStoreSettings()
    val revision = status.updatedAt
    var review by remember(status.merchantId) { mutableStateOf<StoreChangeReview?>(null) }
    val requestReview: (StringResource, VendorStoreSettings) -> Unit = { label, next ->
        if (changesEnabled) review = StoreChangeReview(label, next, revision)
    }

    LazyColumn(
        modifier.imePadding().padding(horizontal = SequoDesign.ScreenGutter),
        contentPadding = PaddingValues(bottom = SequoDesign.SectionGap),
        verticalArrangement = Arrangement.spacedBy(SequoDesign.SectionGap),
    ) {
        if (setupShopName != null) item(key = "shop-setup") {
            StoreCard {
                StoreCardTitle(appText(Res.string.onboarding_setup_title))
                Text(setupShopName, style = MaterialTheme.typography.bodyLarge)
                setupShopArea?.let { KeyValueRow(appText(Res.string.onboarding_setup_area), it) }
            }
        }
        if (readiness != null || onPublicProfile != null || onPublicPreview != null) item(key = "public-profile") {
            StoreCard {
                StoreCardTitle(appText(Res.string.storefront_title))
                readiness?.let { ShopReadinessSummary(it) }
                if (!canEditProfile) {
                    Text(appText(Res.string.first_shop_profile_owner), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onPublicProfile != null) OutlinedButton(onClick = onPublicProfile) {
                        Text(appText(if (canEditProfile) Res.string.storefront_edit else Res.string.shop_view_profile))
                    }
                    if (onPublicPreview != null) TextButton(onClick = onPublicPreview) {
                        Text(appText(Res.string.first_shop_preview))
                    }
                }
            }
        }
        item(key = "availability") {
            AvailabilityCard(status, settings, isStatusCurrent, changesEnabled, canManageStore, requestReview)
        }
        item(key = "weekly-hours") { WeeklyScheduleCard(settings, revision, status.configured, changesEnabled, requestReview) }
        item(key = "dated-exceptions") { DatedExceptionsCard(settings, revision, changesEnabled, requestReview) }
        item(key = "timed-closure") { TemporaryClosureCard(settings, revision, changesEnabled, requestReview) }
        item(key = "fulfillment-guide") { ShopFulfillmentGuide() }
        item(key = "timezone") { StoreTimezoneCard(settings, revision, changesEnabled, requestReview) }
        item(key = "closure-note") { ClosureNoteCard(settings, revision, changesEnabled, requestReview) }
    }

    review?.let { current ->
        key(current) {
            StoreAuditDialog(
                review = current,
                changesEnabled = changesEnabled,
                currentRevision = revision,
                onClose = { review = null },
                onConfirm = { reason ->
                    review = null
                    onSave(current.settings, reason, current.revision)
                },
            )
        }
    }
}

@Composable
private fun AvailabilityCard(
    status: StoreStatus,
    settings: VendorStoreSettings,
    isStatusCurrent: Boolean,
    enabled: Boolean,
    canManageStore: Boolean,
    review: (StringResource, VendorStoreSettings) -> Unit,
) = StoreCard {
    StoreStatusSummary(status, appText(Res.string.store_operational_state), isStatusCurrent)
    HorizontalDivider()
    StoreFlagRow(appText(Res.string.store_open_control), settings.open, enabled) { open ->
        review(if (open) Res.string.store_mark_open else Res.string.store_mark_closed, settings.copy(open = open))
    }
    Text(appText(Res.string.shop_open_control_note), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    StoreFlagRow(appText(Res.string.store_accepting_orders_control), settings.acceptingOrders, enabled) { accepting ->
        review(
            if (accepting) Res.string.store_resume_orders else Res.string.store_pause_orders,
            settings.copy(acceptingOrders = accepting),
        )
    }
    Text(appText(Res.string.shop_pause_control_note), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (!canManageStore) {
        Text(appText(Res.string.shop_store_read_only), style = MaterialTheme.typography.bodySmall)
    }
    if (!status.configured && status.canAcceptOrders == true) {
        Text(appText(Res.string.store_legacy_accepts_orders), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val lastUpdated = storeLocalTimestamp(status.updatedAt, settings.timezone)
    if (lastUpdated != null) KeyValueRow(appText(Res.string.store_last_updated), "$lastUpdated · ${settings.timezone}")
}

@Composable
private fun StoreFlagRow(label: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    VendorToggleRow(label = label, checked = checked, onCheckedChange = change, enabled = enabled)
}

@Composable
private fun StoreTimezoneCard(
    settings: VendorStoreSettings,
    revision: String?,
    enabled: Boolean,
    review: (StringResource, VendorStoreSettings) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draftRevision by rememberSaveable { mutableStateOf<String?>(null) }
    var zone by rememberSaveable { mutableStateOf("") }
    val valid = validStoreTimezone(zone.trim())
    val stale = editing && draftRevision != revision
    LaunchedEffect(stale, settings.timezone) { if (stale && zone.trim() == settings.timezone) editing = false }

    StoreCard {
        StoreCardTitle(appText(Res.string.store_timezone))
        Text(settings.timezone)
        Text(appText(Res.string.store_timezone_schedule_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (editing) {
            VendorTextField(
                value = zone,
                onValueChange = { zone = it.take(80) },
                label = { Text(appText(Res.string.store_timezone)) },
                placeholder = { Text("Africa/Lome") },
                isError = zone.isNotBlank() && !valid,
                enabled = enabled && !stale,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (zone.isNotBlank() && !valid) StoreFieldError(appText(Res.string.store_timezone_invalid))
            if (stale) StoreStaleDraft()
            Button(
                onClick = { review(Res.string.store_save_timezone, settings.copy(timezone = zone.trim())) },
                enabled = enabled && !stale && valid && zone.trim() != settings.timezone,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_save_timezone)) }
            DiscardEditor { editing = false }
        } else {
            OutlinedButton(
                onClick = {
                    draftRevision = revision
                    zone = settings.timezone
                    editing = true
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_edit_timezone)) }
        }
    }
}

@Composable
private fun WeeklyScheduleCard(
    settings: VendorStoreSettings,
    revision: String?,
    configured: Boolean,
    enabled: Boolean,
    review: (StringResource, VendorStoreSettings) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draftRevision by rememberSaveable { mutableStateOf<String?>(null) }
    var hours by rememberSaveable { mutableStateOf(emptyList<OpeningHoursDay>()) }
    val stale = editing && draftRevision != revision
    LaunchedEffect(stale, settings.openingHours) { if (stale && hours == settings.openingHours) editing = false }

    StoreCard {
        StoreCardTitle(appText(Res.string.store_weekly_hours))
        Text(settings.timezone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (editing) {
            if (stale) StoreStaleDraft()
            OutlinedButton(
                onClick = { hours = copyMondayToWeekdays(hours) },
                enabled = enabled && !stale && hours.firstOrNull { it.dayOfWeek == 1 }?.isValidOpeningHours() == true,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_copy_monday_weekdays)) }
            hours.forEach { day ->
                key(day.dayOfWeek) {
                    OpeningHoursRow(day, enabled && !stale) { edited ->
                        hours = hours.map { if (it.dayOfWeek == edited.dayOfWeek) edited else it }
                    }
                }
            }
            Button(
                onClick = { review(Res.string.store_save_hours, settings.copy(openingHours = hours)) },
                enabled = enabled && !stale && hours.size == 7 && hours.all { it.isValidOpeningHours() } && hours != settings.openingHours,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_save_hours)) }
            DiscardEditor { editing = false }
        } else {
            if (settings.openingHours.isEmpty()) {
                Text(appText(Res.string.store_manual_hours), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                settings.openingHours.sortedBy { it.dayOfWeek }.forEach { day ->
                    KeyValueRow(day.label(), if (day.closed) appText(Res.string.store_closed_toggle) else "${day.opensAt}–${day.closesAt}")
                }
            }
            OutlinedButton(
                onClick = {
                    draftRevision = revision
                    hours = settings.openingHours.sortedBy { it.dayOfWeek }.ifEmpty {
                        (1..7).map { OpeningHoursDay(it, "", "", closed = true) }
                    }
                    editing = true
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_edit_hours)) }
            if (settings.openingHours.isNotEmpty()) {
                OutlinedButton(
                    onClick = { review(Res.string.store_use_manual_hours, settings.copy(openingHours = emptyList())) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(appText(Res.string.store_use_manual_hours)) }
            }
        }
    }
}

@Composable
private fun OpeningHoursRow(day: OpeningHoursDay, enabled: Boolean, change: (OpeningHoursDay) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StoreFlagRow(day.label(), !day.closed, enabled) { open ->
            change(if (open) day.copy(closed = false) else day.copy(closed = true, opensAt = "", closesAt = ""))
        }
        if (!day.closed) TimesInput(day.opensAt, day.closesAt, enabled,
            changeStart = { change(day.copy(opensAt = it)) }, changeEnd = { change(day.copy(closesAt = it)) })
    }
}

@Composable
private fun DatedExceptionsCard(
    settings: VendorStoreSettings,
    revision: String?,
    enabled: Boolean,
    review: (StringResource, VendorStoreSettings) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draftRevision by rememberSaveable { mutableStateOf<String?>(null) }
    var originalDate by rememberSaveable { mutableStateOf<String?>(null) }
    var id by rememberSaveable { mutableStateOf<String?>(null) }
    var date by rememberSaveable { mutableStateOf("") }
    var closed by rememberSaveable { mutableStateOf(true) }
    var opensAt by rememberSaveable { mutableStateOf("") }
    var closesAt by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val exceptions = settings.temporaryExceptions
    val stale = editing && draftRevision != revision
    val validDate = date.length == 10 && validStoreDate(date)
    val duplicate = exceptions.any { it.date == date && it.date != originalDate }
    val validHours = closed || isValidTimeRange(opensAt, closesAt)
    val draft = OpeningHoursException(id, date, closed, opensAt.takeUnless { closed }, closesAt.takeUnless { closed }, note.trim().ifBlank { null })
    LaunchedEffect(stale, exceptions) {
        if (stale && exceptions.any { it.copy(id = draft.id) == draft }) editing = false
    }

    fun edit(exception: OpeningHoursException?) {
        draftRevision = revision
        originalDate = exception?.date
        id = exception?.id
        date = exception?.date.orEmpty()
        closed = exception?.closed ?: true
        opensAt = exception?.opensAt.orEmpty()
        closesAt = exception?.closesAt.orEmpty()
        note = exception?.reason.orEmpty()
        editing = true
    }

    StoreCard {
        StoreCardTitle(appText(Res.string.store_temporary_exceptions))
        Text(appText(Res.string.store_exception_override), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(settings.timezone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (exceptions.isEmpty()) Text(appText(Res.string.store_no_exceptions), color = MaterialTheme.colorScheme.onSurfaceVariant)
        exceptions.sortedBy { it.date }.forEach { exception ->
            key(exception.date) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(exception.date, fontWeight = FontWeight.SemiBold)
                        Text(if (exception.closed) appText(Res.string.store_exception_closed) else "${exception.opensAt.orEmpty()}–${exception.closesAt.orEmpty()}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        exception.reason?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    IconButton(onClick = { edit(exception) }, enabled = enabled && !editing) {
                        Icon(Icons.Outlined.Edit, contentDescription = appText(Res.string.store_edit_exception))
                    }
                    IconButton(
                        onClick = { review(Res.string.store_remove_exception, settings.copy(temporaryExceptions = exceptions.filterNot { it.date == exception.date })) },
                        enabled = enabled && !editing,
                    ) { Icon(Icons.Outlined.DeleteOutline, contentDescription = appText(Res.string.store_remove_exception)) }
                }
            }
        }
        if (editing) {
            if (stale) StoreStaleDraft()
            val today = Clock.System.now().toLocalDateTime(TimeZone.of(settings.timezone)).date
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { date = today.toString() }, enabled = enabled && !stale) {
                    Text(appText(Res.string.shop_special_today))
                }
                TextButton(onClick = { date = today.plus(1, DateTimeUnit.DAY).toString() }, enabled = enabled && !stale) {
                    Text(appText(Res.string.shop_special_tomorrow))
                }
            }
            VendorTextField(
                value = date,
                onValueChange = { date = it.filter { char -> char in '0'..'9' || char == '-' }.take(10) },
                label = { Text(appText(Res.string.store_exception_date)) },
                placeholder = { Text(appText(Res.string.store_exception_date_placeholder)) },
                singleLine = true,
                isError = date.isNotEmpty() && (!validDate || duplicate),
                enabled = enabled && !stale,
                modifier = Modifier.fillMaxWidth(),
            )
            if (date.isNotEmpty() && !validDate) StoreFieldError(appText(Res.string.store_date_invalid))
            if (duplicate) StoreFieldError(appText(Res.string.store_exception_duplicate))
            StoreFlagRow(appText(Res.string.store_exception_closed), closed, enabled && !stale) { closed = it }
            if (!closed) TimesInput(opensAt, closesAt, enabled && !stale, { opensAt = it }, { closesAt = it })
            NoteInput(note, Res.string.store_optional_note, enabled && !stale) { note = it }
            Button(
                onClick = {
                    val updated = exceptions.filterNot { it.date == originalDate } + draft
                    review(if (originalDate == null) Res.string.store_add_exception else Res.string.store_save_exception,
                        settings.copy(temporaryExceptions = updated.sortedBy { it.date }))
                },
                enabled = enabled && !stale && validDate && !duplicate && validHours &&
                    (originalDate != null || exceptions.size < MaxDatedExceptions),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(if (originalDate == null) Res.string.store_add_exception else Res.string.store_save_exception)) }
            DiscardEditor { editing = false }
        } else {
            OutlinedButton(onClick = { edit(null) }, enabled = enabled && exceptions.size < MaxDatedExceptions, modifier = Modifier.fillMaxWidth()) {
                Text(appText(Res.string.store_add_exception))
            }
        }
    }
}

@Composable
private fun TemporaryClosureCard(
    settings: VendorStoreSettings,
    revision: String?,
    enabled: Boolean,
    review: (StringResource, VendorStoreSettings) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draftRevision by rememberSaveable { mutableStateOf<String?>(null) }
    var start by rememberSaveable { mutableStateOf("") }
    var end by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val closure = settings.temporaryClosure
    val zone = settings.timezone
    val savedStart = storeLocalTimestamp(closure?.startsAt, zone)
    val savedEnd = storeLocalTimestamp(closure?.endsAt, zone)
    fun preparePause(minutes: Int) {
        val now = Clock.System.now()
        review(Res.string.store_save_timed_closure, settings.copy(temporaryClosure = TemporaryClosure(
            closure?.id, now.toString(), (now + minutes.minutes).toString(), reason = null,
        )))
    }
    val startInstant = if (start == savedStart) closure?.startsAt else storeClosureInstant(start, zone)
    val endInstant = if (end == savedEnd) closure?.endsAt else storeClosureInstant(end, zone)
    val valid = startInstant != null && endInstant != null &&
        runCatching { Instant.parse(startInstant) < Instant.parse(endInstant) }.getOrDefault(false)
    val stale = editing && draftRevision != revision
    LaunchedEffect(stale, closure) {
        if (stale && closure != null && start == savedStart && end == savedEnd && note.trim() == closure.reason.orEmpty()) editing = false
    }

    StoreCard {
        StoreCardTitle(appText(Res.string.store_timed_closure))
        Text(appText(Res.string.shop_timed_pause_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (closure != null) {
            savedStart?.let { KeyValueRow(appText(Res.string.store_closure_starts), "$it · $zone") }
            savedEnd?.let { KeyValueRow(appText(Res.string.store_closure_ends), "$it · $zone") }
            closure.reason?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            Text(appText(Res.string.store_no_timed_closure), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (editing) {
            if (stale) StoreStaleDraft()
            Text(appText(Res.string.store_local_datetime_hint).replace("{zone}", zone), style = MaterialTheme.typography.bodySmall)
            LocalDateTimeField(start, Res.string.store_closure_starts, enabled && !stale) { start = it }
            LocalDateTimeField(end, Res.string.store_closure_ends, enabled && !stale) { end = it }
            if (!valid) StoreFieldError(appText(Res.string.store_closure_datetime_invalid))
            NoteInput(note, Res.string.store_optional_note, enabled && !stale) { note = it }
            Button(
                onClick = { review(
                    Res.string.store_save_timed_closure,
                    settings.copy(temporaryClosure = TemporaryClosure(closure?.id, requireNotNull(startInstant), requireNotNull(endInstant), note.trim().ifBlank { null })),
                ) },
                enabled = enabled && !stale && valid,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_save_timed_closure)) }
            DiscardEditor { editing = false }
        } else {
            if (closure == null && enabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { preparePause(30) }) { Text(appText(Res.string.shop_pause_half_hour)) }
                    TextButton(onClick = { preparePause(60) }) { Text(appText(Res.string.shop_pause_one_hour)) }
                }
            }
            OutlinedButton(
                onClick = {
                    val now = Clock.System.now()
                    draftRevision = revision
                    start = savedStart ?: storeLocalTimestamp(now.toString(), zone).orEmpty()
                    end = savedEnd ?: storeLocalTimestamp((now + 1.hours).toString(), zone).orEmpty()
                    note = closure?.reason.orEmpty()
                    editing = true
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(if (closure == null) Res.string.store_schedule_timed_closure else Res.string.store_edit_timed_closure)) }
            if (closure != null) {
                OutlinedButton(
                    onClick = { review(Res.string.store_remove_timed_closure, settings.copy(temporaryClosure = null)) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(appText(Res.string.store_remove_timed_closure)) }
            }
        }
    }
}

@Composable
private fun ClosureNoteCard(
    settings: VendorStoreSettings,
    revision: String?,
    enabled: Boolean,
    review: (StringResource, VendorStoreSettings) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draftRevision by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    val stale = editing && draftRevision != revision
    LaunchedEffect(stale, settings.closureReason) { if (stale && note.trim() == settings.closureReason.orEmpty()) editing = false }
    StoreCard {
        StoreCardTitle(appText(Res.string.store_closure_note))
        if (editing) {
            if (stale) StoreStaleDraft()
            NoteInput(note, Res.string.store_closure_note, enabled && !stale) { note = it }
            Button(
                onClick = { review(Res.string.store_save_closure_note, settings.copy(closureReason = note.trim().ifBlank { null })) },
                enabled = enabled && !stale && note.trim() != settings.closureReason.orEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_save_closure_note)) }
            DiscardEditor { editing = false }
        } else {
            settings.closureReason?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            OutlinedButton(
                onClick = {
                    draftRevision = revision
                    note = settings.closureReason.orEmpty()
                    editing = true
                },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(appText(Res.string.store_edit_closure_note)) }
        }
    }
}

@Composable
private fun ShopFulfillmentGuide() = StoreCard {
    StoreCardTitle(appText(Res.string.shop_fulfillment_title))
    Text(appText(Res.string.shop_fulfillment_guide_express), style = MaterialTheme.typography.bodyMedium)
    Text(appText(Res.string.shop_fulfillment_guide_scheduled), style = MaterialTheme.typography.bodyMedium)
    Text(appText(Res.string.shop_fulfillment_guide_relay), style = MaterialTheme.typography.bodyMedium)
    Text(appText(Res.string.shop_fulfillment_pickup_unavailable), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun TimesInput(start: String, end: String, enabled: Boolean, changeStart: (String) -> Unit, changeEnd: (String) -> Unit) {
    val invalid = (start.isNotEmpty() || end.isNotEmpty()) && !isValidTimeRange(start, end)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VendorTextField(start, { changeStart(sanitizeTimeInput(it)) },
            label = { Text(appText(Res.string.store_opens_at)) }, placeholder = { Text("08:00") },
            enabled = enabled, isError = invalid, singleLine = true, modifier = Modifier.weight(1f))
        VendorTextField(end, { changeEnd(sanitizeTimeInput(it)) },
            label = { Text(appText(Res.string.store_closes_at)) }, placeholder = { Text("18:00") },
            enabled = enabled, isError = invalid, singleLine = true, modifier = Modifier.weight(1f))
    }
    if (invalid) StoreFieldError(appText(Res.string.store_hours_invalid))
}

@Composable
private fun LocalDateTimeField(value: String, label: StringResource, enabled: Boolean, change: (String) -> Unit) {
    VendorTextField(value, { change(it.filter { char -> char in '0'..'9' || char in "- :" }.take(16)) },
        label = { Text(appText(label)) }, placeholder = { Text("${appText(Res.string.store_exception_date_placeholder)} HH:mm") },
        enabled = enabled, singleLine = true, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun NoteInput(value: String, label: StringResource, enabled: Boolean, change: (String) -> Unit) {
    VendorTextField(value, { change(it.toSingleLineNote()) }, label = { Text(appText(label)) },
        enabled = enabled, minLines = 2, modifier = Modifier.fillMaxWidth())
}

private data class StoreChangeReview(val label: StringResource, val settings: VendorStoreSettings, val revision: String?)

@Composable
private fun StoreAuditDialog(
    review: StoreChangeReview,
    currentRevision: String?,
    changesEnabled: Boolean,
    onClose: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var reason by rememberSaveable { mutableStateOf("") }
    val stale = currentRevision != review.revision
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(appText(review.label)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (stale) StoreStaleDraft()
                if (review.label == Res.string.store_save_timed_closure) {
                    val zone = review.settings.timezone
                    storeLocalTimestamp(review.settings.temporaryClosure?.startsAt, zone)?.let {
                        KeyValueRow(appText(Res.string.store_closure_starts), "$it · $zone")
                    }
                    storeLocalTimestamp(review.settings.temporaryClosure?.endsAt, zone)?.let {
                        KeyValueRow(appText(Res.string.store_closure_ends), "$it · $zone")
                    }
                }
                Text(appText(Res.string.store_audit_hint))
                NoteInput(reason, Res.string.store_audit_reason, changesEnabled && !stale) { reason = it }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(reason.trim()) }, enabled = changesEnabled && !stale && reason.isNotBlank()) {
                Text(appText(Res.string.store_confirm_change))
            }
        },
        dismissButton = { OutlinedButton(onClick = onClose) { Text(appText(Res.string.store_discard_edit)) } },
    )
}

@Composable
private fun StoreCard(content: @Composable () -> Unit) {
    VendorCard {
        Column(Modifier.fillMaxWidth().padding(SequoDesign.CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
private fun StoreCardTitle(title: String) = Text(
    title,
    modifier = Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
)

@Composable
private fun StoreFieldError(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

@Composable
private fun StoreStaleDraft() = StoreFieldError(appText(Res.string.store_draft_stale))

@Composable
private fun DiscardEditor(onClick: () -> Unit) = OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
    Text(appText(Res.string.store_discard_edit))
}

@Composable
private fun OpeningHoursDay.label(): String = when (dayOfWeek) {
    1 -> appText(Res.string.store_day_monday)
    2 -> appText(Res.string.store_day_tuesday)
    3 -> appText(Res.string.store_day_wednesday)
    4 -> appText(Res.string.store_day_thursday)
    5 -> appText(Res.string.store_day_friday)
    6 -> appText(Res.string.store_day_saturday)
    else -> appText(Res.string.store_day_sunday)
}

private fun copyMondayToWeekdays(hours: List<OpeningHoursDay>): List<OpeningHoursDay> {
    val monday = hours.firstOrNull { it.dayOfWeek == 1 } ?: return hours
    return hours.map { if (it.dayOfWeek in 1..5) monday.copy(dayOfWeek = it.dayOfWeek) else it }
}

private fun sanitizeTimeInput(input: String): String = input.filter { it in '0'..'9' || it == ':' }.take(5)

private fun String.toSingleLineNote(): String = map { if (it.isWhitespace()) ' ' else it }.filterNot { it.isISOControl() }
    .joinToString("").take(MaxReasonLength)

private const val MaxDatedExceptions = 100
private const val MaxReasonLength = 1000
