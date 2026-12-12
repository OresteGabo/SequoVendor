package dev.orestegabo.sequovendor.core.store

import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

interface VendorStoreRepository {
    fun close() {}
    fun hasPending(merchantId: String): Boolean = false
    suspend fun retryPending(merchantId: String): ApiResult<StoreAvailabilityState> = getAvailability(merchantId)
    suspend fun discardPendingAfterRead(merchantId: String): Boolean = false

    suspend fun getAvailability(merchantId: String): ApiResult<StoreAvailabilityState>

    suspend fun setOpen(
        merchantId: String,
        open: Boolean,
        temporaryClosureReason: String? = null,
    ): ApiResult<StoreAvailabilityState>

    suspend fun saveSettings(
        merchantId: String,
        settings: VendorStoreSettings,
        reason: String,
        expectedUpdatedAt: String?,
    ): ApiResult<StoreAvailabilityState>
}

class LocalVendorStoreRepository(
    initialAvailability: StoreAvailabilityState,
) : VendorStoreRepository {
    private var availability = initialAvailability

    override suspend fun getAvailability(merchantId: String): ApiResult<StoreAvailabilityState> =
        ApiResult.Success(availability.copy(merchantId = merchantId).withEffectiveStatus())

    override suspend fun setOpen(
        merchantId: String,
        open: Boolean,
        temporaryClosureReason: String?,
    ): ApiResult<StoreAvailabilityState> = saveSettings(merchantId, availability.editableStoreSettings().copy(
        open = open,
        closureReason = temporaryClosureReason?.trim()?.takeIf(String::isNotBlank) ?: availability.closureReason,
    ), manualOpenChangeReason(open), availability.updatedAt)

    override suspend fun saveSettings(
        merchantId: String,
        settings: VendorStoreSettings,
        reason: String,
        expectedUpdatedAt: String?,
    ): ApiResult<StoreAvailabilityState> {
        availability = availability.copy(
            merchantId = merchantId,
            open = settings.open,
            acceptingOrders = settings.acceptingOrders,
            timezone = settings.timezone,
            openingHours = settings.openingHours,
            temporaryExceptions = settings.temporaryExceptions,
            temporaryClosure = settings.temporaryClosure,
            closureReason = settings.closureReason,
            configured = true,
            updatedAt = Clock.System.now().toString(),
        ).withEffectiveStatus()
        return ApiResult.Success(availability)
    }

    private fun StoreAvailabilityState.withEffectiveStatus(): StoreAvailabilityState {
        val now = Clock.System.now()
        val zone = TimeZone.of(editableStoreSettings().timezone)
        val local = now.toLocalDateTime(zone)
        val exception = temporaryExceptions.firstOrNull { it.date == local.date.toString() }
        val weekly = openingHours.firstOrNull { it.dayOfWeek == local.dayOfWeek.ordinal + 1 }
        fun within(start: String?, end: String?) = start != null && end != null &&
            runCatching { local.time >= LocalTime.parse(start) && local.time < LocalTime.parse(end) }.getOrDefault(false)
        val temporary = temporaryClosure?.let {
            runCatching { now >= Instant.parse(it.startsAt) && now < Instant.parse(it.endsAt) }.getOrDefault(false)
        } == true
        val effective = when {
            !open -> "PAUSED"
            !acceptingOrders -> "NOT_ACCEPTING_ORDERS"
            temporary -> "TEMPORARILY_CLOSED"
            exception != null -> if (!exception.closed && within(exception.opensAt, exception.closesAt)) "OPEN" else "CLOSED_BY_EXCEPTION"
            openingHours.isEmpty() -> "OPEN"
            weekly != null && !weekly.closed && within(weekly.opensAt, weekly.closesAt) -> "OPEN"
            else -> "OUTSIDE_HOURS"
        }
        return copy(openStatus = effective, canAcceptOrders = effective == "OPEN")
    }
}

internal fun manualOpenChangeReason(open: Boolean): String =
    if (open) "Merchant opened the store manually" else "Merchant closed the store manually"
