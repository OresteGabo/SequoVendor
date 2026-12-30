package dev.orestegabo.sequovendor.ui.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequo.design.SequoActionButton
import dev.orestegabo.sequo.design.SequoDesign
import dev.orestegabo.sequo.design.SequoOutlineButton
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailability
import dev.orestegabo.sequovendor.core.catalog.CatalogAvailabilityChange
import dev.orestegabo.sequovendor.core.catalog.CatalogPauseReason
import dev.orestegabo.sequovendor.core.catalog.catalogAvailability
import dev.orestegabo.sequovendor.feature.settings.LocalAppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.feature.settings.catalogCategoryLabel
import dev.orestegabo.sequovendor.feature.settings.formatVendorDate
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.*
import kotlin.time.Clock

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogAvailabilitySheet(
    product: CatalogProduct,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (CatalogAvailabilityChange) -> Unit,
    onReload: (() -> Unit)? = null,
) {
    val current = product.catalogAvailability()
    var selected by rememberSaveable(product.id) { mutableStateOf(current) }
    var restockDate by rememberSaveable(product.id) { mutableStateOf(product.estimatedRestockDate) }
    var pauseReason by rememberSaveable(product.id) { mutableStateOf(product.pauseReason) }
    var openDate by rememberSaveable(product.id) { mutableStateOf(false) }
    var confirmArchive by rememberSaveable(product.id) { mutableStateOf(false) }
    val language = LocalAppLanguage.current
    val colors = MaterialTheme.colorScheme
    val name = (product.productLibraryItem?.displayOfferTitle(language) ?: product.name)
        .ifBlank { appText(Res.string.catalog_wizard_untitled) }
    val reference = product.merchantReference?.takeIf(String::isNotBlank)
        ?: product.publicReference?.takeIf(String::isNotBlank)
    val referenceLabel = appText(Res.string.catalog_product_reference)
    val subtitle = listOfNotNull(
        name,
        product.category?.takeIf(String::isNotBlank)?.let { catalogCategoryLabel(it, language) },
        reference?.let { referenceLabel.replace("{reference}", it) },
    ).joinToString(" · ")

    val previous = current?.let {
        CatalogAvailabilityChange(
            it, product.estimatedRestockDate.takeIf { current == CatalogAvailability.OUT_OF_STOCK },
            product.pauseReason.takeIf { current == CatalogAvailability.PAUSED },
        )
    }
    val change = selected?.let { state ->
        CatalogAvailabilityChange(
            state, restockDate.takeIf { state == CatalogAvailability.OUT_OF_STOCK },
            pauseReason.takeIf { state == CatalogAvailability.PAUSED },
        )
    }
    val needsReload = product.revision == null || onReload != null
    val canEdit = !saving && !needsReload
    val canSave = canEdit && change != null && previous != change

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !saving || it != SheetValue.Hidden },
        ),
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = SequoDesign.ScreenGutter).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        appText(Res.string.catalog_availability_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = !saving,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceContainerLow),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = appText(Res.string.catalog_availability_close))
                }
            }

            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    appText(Res.string.catalog_availability_select).uppercase(),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                )
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogAvailability.entries.forEach { state ->
                        AvailabilityChoice(
                            state = state, selected = selected == state, enabled = canEdit,
                            onSelect = { selected = state },
                        ) {
                            when (state) {
                                CatalogAvailability.OUT_OF_STOCK -> RestockDateField(
                                    date = restockDate, enabled = canEdit,
                                    onOpen = { openDate = true }, onClear = { restockDate = null },
                                )
                                CatalogAvailability.PAUSED -> PauseReasonMenu(
                                    reason = pauseReason, enabled = canEdit, onSelect = { pauseReason = it },
                                )
                                else -> Unit
                            }
                        }
                    }
                }
                selected?.let { AvailabilityImpact(it) }
            }

            val visibleError = error ?: if (needsReload) appText(Res.string.catalog_availability_stale) else null
            if (visibleError != null) {
                VendorInlineError(visibleError, Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            }
            if (onReload != null) {
                TextButton(onClick = onReload, enabled = !saving) { Text(appText(Res.string.catalog_refresh)) }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.4f) 1 else 2,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                SequoOutlineButton(
                    onClick = onDismiss, modifier = Modifier.weight(1f), enabled = !saving,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(appText(Res.string.catalog_editor_cancel), textAlign = TextAlign.Center)
                }
                SequoActionButton(
                    onClick = {
                        if (change != null) {
                            if (change.availability == CatalogAvailability.ARCHIVED) confirmArchive = true
                            else onSave(change)
                        }
                    },
                    modifier = Modifier.weight(1f), enabled = canSave,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 6.dp).size(16.dp),
                            color = LocalContentColor.current, strokeWidth = 2.dp,
                        )
                    }
                    Text(
                        appText(if (saving) Res.string.catalog_availability_saving else Res.string.catalog_availability_update),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (openDate && canEdit) {
        RestockDatePicker(
            initialDate = restockDate,
            onDismiss = { openDate = false },
            onSelect = { date -> restockDate = date; openDate = false },
        )
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text(appText(Res.string.catalog_listing_archive)) },
            text = { Text(appText(Res.string.catalog_remove_offer_detail).replace("{name}", name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmArchive = false
                        if (change?.availability == CatalogAvailability.ARCHIVED) onSave(change)
                    },
                    enabled = canSave,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                ) { Text(appText(Res.string.catalog_listing_archive)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmArchive = false }) { Text(appText(Res.string.catalog_editor_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AvailabilityChoice(
    state: CatalogAvailability,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    details: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val copy = state.copy()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer.copy(alpha = 0.32f) else colors.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = SequoDesign.ControlHeight)
                    .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                RadioButton(selected = selected, onClick = null, enabled = enabled)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(appText(copy.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        AvailabilityPill(state, appText(copy.badge))
                    }
                    Text(appText(copy.detail), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            if (selected && (state == CatalogAvailability.OUT_OF_STOCK || state == CatalogAvailability.PAUSED)) {
                Column(Modifier.fillMaxWidth().padding(start = 42.dp, end = 12.dp, bottom = 10.dp)) { details() }
            }
        }
    }
}

@Composable
private fun AvailabilityPill(state: CatalogAvailability, label: String) {
    val colors = MaterialTheme.colorScheme
    val (container, content, dot) = when (state) {
        CatalogAvailability.IN_STOCK -> Triple(colors.primaryContainer, colors.onPrimaryContainer, colors.primary)
        CatalogAvailability.OUT_OF_STOCK -> Triple(colors.tertiaryContainer, colors.onTertiaryContainer, colors.tertiary)
        CatalogAvailability.PAUSED, CatalogAvailability.ARCHIVED ->
            Triple(colors.surfaceContainerHigh, colors.onSurfaceVariant, colors.onSurfaceVariant)
    }
    Surface(shape = CircleShape, color = container, contentColor = content) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).background(dot, CircleShape))
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun AvailabilityImpact(state: CatalogAvailability) {
    val colors = MaterialTheme.colorScheme
    val caution = state != CatalogAvailability.IN_STOCK
    val foreground = if (caution) colors.onTertiaryContainer else colors.onPrimaryContainer
    val tint = if (caution) colors.tertiary else colors.primary
    val background = if (caution) colors.tertiaryContainer else colors.primaryContainer
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = lerp(colors.surface, background, 0.48f),
        contentColor = foreground,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.42f)),
    ) {
        Row(
            Modifier.padding(11.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(appText(Res.string.catalog_availability_impact), style = MaterialTheme.typography.labelLarge)
                Text(appText(state.copy().impact), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RestockDateField(date: String?, enabled: Boolean, onOpen: () -> Unit, onClear: () -> Unit) {
    val language = LocalAppLanguage.current
    val readableDate = date?.let(::parseRestockDate)?.let { formatVendorDate(it, language) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(appText(Res.string.catalog_availability_restock_optional), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SequoOutlineButton(
                onClick = onOpen, enabled = enabled, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    readableDate ?: appText(Res.string.catalog_availability_select_date),
                    Modifier.padding(start = 8.dp).weight(1f),
                )
            }
            if (date != null) {
                IconButton(onClick = onClear, enabled = enabled) {
                    Icon(Icons.Filled.Close, contentDescription = appText(Res.string.catalog_availability_clear_date))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RestockDatePicker(initialDate: String?, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.UTC).date }
    val todayMillis = today.toEpochDays() * MillisPerDay
    val initial = initialDate?.let(::parseRestockDate)?.takeIf { it >= today }
    val initialMillis = initial?.toEpochDays()?.times(MillisPerDay)
    val selectableDates = remember(todayMillis) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayMillis
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        initialDisplayedMonthMillis = initialMillis ?: todayMillis,
        yearRange = today.year..maxOf(DatePickerDefaults.YearRange.last, today.year, initial?.year ?: today.year),
        selectableDates = selectableDates,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let { onSelect(LocalDate.fromEpochDays(it / MillisPerDay).toString()) }
                },
            ) { Text(appText(Res.string.catalog_availability_confirm_date)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appText(Res.string.catalog_editor_cancel)) }
        },
    ) {
        DatePicker(
            state = state,
            showModeToggle = false,
            title = {
                Text(
                    appText(Res.string.catalog_availability_select_date),
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 16.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            },
        )
    }
}

@Composable
private fun PauseReasonMenu(reason: CatalogPauseReason?, enabled: Boolean, onSelect: (CatalogPauseReason?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(appText(Res.string.catalog_availability_pause_reason), style = MaterialTheme.typography.labelLarge)
        Box(Modifier.fillMaxWidth()) {
            SequoOutlineButton(
                onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    appText(reason?.label() ?: Res.string.catalog_availability_no_pause_reason),
                    Modifier.weight(1f),
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(appText(Res.string.catalog_availability_no_pause_reason)) },
                    onClick = { expanded = false; onSelect(null) },
                )
                CatalogPauseReason.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(appText(option.label())) },
                        onClick = { expanded = false; onSelect(option) },
                    )
                }
            }
        }
    }
}

private data class AvailabilityCopy(
    val title: StringResource,
    val badge: StringResource,
    val detail: StringResource,
    val impact: StringResource,
)

private fun CatalogAvailability.copy(): AvailabilityCopy = when (this) {
    CatalogAvailability.IN_STOCK -> AvailabilityCopy(
        Res.string.catalog_availability_in_stock, Res.string.catalog_in_stock,
        Res.string.catalog_availability_in_stock_detail, Res.string.catalog_availability_in_stock_impact,
    )
    CatalogAvailability.OUT_OF_STOCK -> AvailabilityCopy(
        Res.string.catalog_availability_out_of_stock, Res.string.catalog_out_of_stock,
        Res.string.catalog_availability_out_of_stock_detail, Res.string.catalog_availability_out_of_stock_impact,
    )
    CatalogAvailability.PAUSED -> AvailabilityCopy(
        Res.string.catalog_availability_paused, Res.string.catalog_availability_paused_badge,
        Res.string.catalog_availability_paused_detail, Res.string.catalog_availability_paused_impact,
    )
    CatalogAvailability.ARCHIVED -> AvailabilityCopy(
        Res.string.catalog_availability_archived, Res.string.catalog_availability_archived_badge,
        Res.string.catalog_availability_archived_detail, Res.string.catalog_availability_archived_impact,
    )
}

private fun CatalogPauseReason.label(): StringResource = when (this) {
    CatalogPauseReason.SHOP_PAUSE -> Res.string.catalog_availability_reason_shop_pause
    CatalogPauseReason.LOGISTICS -> Res.string.catalog_availability_reason_logistics
    CatalogPauseReason.SUPPLIER_DELAY -> Res.string.catalog_availability_reason_supplier_delay
    CatalogPauseReason.SEASONAL -> Res.string.catalog_availability_reason_seasonal
    CatalogPauseReason.OTHER -> Res.string.catalog_availability_reason_other
}

private fun parseRestockDate(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()

private const val MillisPerDay = 86_400_000L
