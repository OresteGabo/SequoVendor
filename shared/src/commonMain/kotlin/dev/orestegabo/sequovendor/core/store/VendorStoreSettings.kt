package dev.orestegabo.sequovendor.core.store

import dev.orestegabo.sequovendor.model.OpeningHoursDay
import dev.orestegabo.sequovendor.model.OpeningHoursException
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.model.TemporaryClosure
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

data class VendorStoreSettings(
    val open: Boolean,
    val acceptingOrders: Boolean,
    val timezone: String,
    val openingHours: List<OpeningHoursDay>,
    val temporaryExceptions: List<OpeningHoursException>,
    val temporaryClosure: TemporaryClosure?,
    val closureReason: String?,
)

internal fun StoreAvailabilityState.editableStoreSettings(): VendorStoreSettings {
    // The flags of an unconfigured record are placeholders. Preserve its effective ordering behavior.
    val legacyAllowsOrders = canAcceptOrders == true
    return VendorStoreSettings(
        open = if (configured) open else legacyAllowsOrders,
        acceptingOrders = if (configured) acceptingOrders else legacyAllowsOrders,
        timezone = timezone ?: "Africa/Lome",
        openingHours = openingHours,
        temporaryExceptions = temporaryExceptions,
        temporaryClosure = temporaryClosure,
        closureReason = closureReason,
    )
}

internal fun validStoreTimezone(zone: String): Boolean = zone.length in 1..80 &&
    runCatching { TimeZone.of(zone) }.isSuccess

internal fun validStoreDate(value: String): Boolean =
    runCatching { LocalDate.parse(value).toString() == value }.getOrDefault(false)

internal fun storeLocalTimestamp(iso: String?, zone: String): String? = iso?.let {
    runCatching {
        val local = Instant.parse(iso).toLocalDateTime(TimeZone.of(zone))
        val hour = local.hour.toString().padStart(2, '0')
        val minute = local.minute.toString().padStart(2, '0')
        "${local.date} $hour:$minute"
    }.getOrNull()
}

private val StoreLocalMinute = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}")

internal fun storeClosureInstant(local: String, zone: String): String? {
    if (!StoreLocalMinute.matches(local)) return null
    return runCatching {
        val timeZone = TimeZone.of(zone)
        val dateTime = LocalDateTime.parse(local.replace(' ', 'T'))
        val instant = dateTime.toInstant(timeZone)
        // A local time in a DST gap is shifted by the adapter. Require the entered time to exist.
        instant.takeIf { it.toLocalDateTime(timeZone) == dateTime }?.toString()
    }.getOrNull()
}
