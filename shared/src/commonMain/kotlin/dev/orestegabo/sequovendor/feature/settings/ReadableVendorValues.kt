package dev.orestegabo.sequovendor.feature.settings

import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.vendor_time_unavailable

private val frenchMonths = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin",
    "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)
private val englishMonths = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

internal fun formatVendorDate(date: LocalDate, language: AppLanguage): String = when (language) {
    AppLanguage.French -> "${date.day} ${frenchMonths[date.month.ordinal]} ${date.year}"
    AppLanguage.English -> "${englishMonths[date.month.ordinal]} ${date.day}, ${date.year}"
}

internal fun formatVendorTime(raw: String?, timezone: String, language: AppLanguage): String? {
    val instant = raw?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
    val zone = runCatching { TimeZone.of(timezone) }.getOrDefault(TimeZone.UTC)
    val local = runCatching { instant.toLocalDateTime(zone) }.getOrNull() ?: return null
    val date = formatVendorDate(local.date, language)
    val minutes = local.minute.toString().padStart(2, '0')
    val dateAndTime = when (language) {
        AppLanguage.French -> "$date à ${local.hour} h $minutes"
        AppLanguage.English -> {
            val hour = (local.hour + 11) % 12 + 1
            val period = if (local.hour < 12) "AM" else "PM"
            "$date at $hour:$minutes $period"
        }
    }
    val zoneLabel = if (zone == TimeZone.UTC) "UTC" else zone.id
    return "$dateAndTime · $zoneLabel"
}

@Composable
internal fun readableVendorTime(raw: String?, timezone: String): String =
    formatVendorTime(raw, timezone, LocalAppLanguage.current) ?: appText(Res.string.vendor_time_unavailable)

internal fun formatSpokenCfa(amount: Long, language: AppLanguage): String {
    val singular = amount == 1L || amount == -1L
    val magnitude = amount.toString().removePrefix("-")
    val number = if (amount >= 0L) magnitude else when (language) {
        AppLanguage.French -> "moins $magnitude"
        AppLanguage.English -> "minus $magnitude"
    }
    val currency = when (language) {
        AppLanguage.French -> if (singular) "franc CFA" else "francs CFA"
        AppLanguage.English -> if (singular) "CFA franc" else "CFA francs"
    }
    return "$number $currency"
}

@Composable
internal fun spokenCfa(amount: Long): String = formatSpokenCfa(amount, LocalAppLanguage.current)
