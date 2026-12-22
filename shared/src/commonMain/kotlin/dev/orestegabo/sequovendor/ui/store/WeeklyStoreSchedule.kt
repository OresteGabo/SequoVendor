package dev.orestegabo.sequovendor.ui.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.model.OpeningHoursDay
import sequovendor.shared.generated.resources.*

private val Weekdays = 1..5
private val Weekend = 6..7

internal data class WeeklyScheduleRow(val days: IntRange, val schedule: OpeningHoursDay)

internal fun groupWeeklySchedule(hours: List<OpeningHoursDay>): List<WeeklyScheduleRow> =
    listOf(Weekdays, Weekend).flatMap { days ->
        val entries = hours.filter { it.dayOfWeek in days }.sortedBy(OpeningHoursDay::dayOfWeek)
        val first = entries.firstOrNull() ?: return@flatMap emptyList()
        val coversGroup = entries.map(OpeningHoursDay::dayOfWeek) == days.toList()
        val sameHours = entries.all { day ->
            day.closed == first.closed &&
                (day.closed || (day.opensAt == first.opensAt && day.closesAt == first.closesAt))
        }
        if (coversGroup && sameHours) listOf(WeeklyScheduleRow(days, first))
        else entries.map { WeeklyScheduleRow(it.dayOfWeek..it.dayOfWeek, it) }
    }

@Composable
internal fun WeeklyScheduleSummary(hours: List<OpeningHoursDay>) {
    val colors = MaterialTheme.colorScheme
    val rows = groupWeeklySchedule(hours)
    if (rows.isEmpty()) {
        Text(appText(Res.string.store_manual_hours), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        return
    }

    Column(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { index, (days, schedule) ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = .55f))
            val title = when (days) {
                Weekdays -> appText(Res.string.store_weekday)
                Weekend -> appText(Res.string.store_weekend)
                else -> schedule.label()
            }
            val detail = when (days) {
                Weekdays -> appText(Res.string.vendor_store_hours_weekdays)
                Weekend -> appText(Res.string.vendor_store_hours_weekend)
                else -> null
            }
            val time = if (schedule.closed) appText(Res.string.store_closed_toggle)
                else "${schedule.opensAt} – ${schedule.closesAt}"
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                }
                Text(time, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
            }
        }
    }
}
