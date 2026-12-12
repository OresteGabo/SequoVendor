package dev.orestegabo.sequovendor.core.store

import dev.orestegabo.sequovendor.core.catalog.PendingWriteStorageUnavailable
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorPendingWrites
import dev.orestegabo.sequovendor.core.catalog.toPendingWriteFailure
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.toApiFailure
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Real sessions never turn a failed server read/save into a local open store. */
@OptIn(ExperimentalUuidApi::class)
internal class NetworkVendorStoreRepository(
    private val client: VendorStoreApiClient,
    draftStore: VendorCatalogDraftStore? = null,
    private val draftScope: VendorCatalogDraftScope? = null,
) : VendorStoreRepository {
    private val snapshots = mutableMapOf<String, StoreAvailabilityState>()
    private val pending = VendorPendingWrites(draftStore, draftScope, PendingStoreSettings.serializer())
    private val requests = Mutex()

    override suspend fun getAvailability(merchantId: String): ApiResult<StoreAvailabilityState> =
        scoped(merchantId) { readAvailability(merchantId, pending.read(merchantId)) }

    override suspend fun setOpen(
        merchantId: String,
        open: Boolean,
        temporaryClosureReason: String?,
    ): ApiResult<StoreAvailabilityState> = scoped(merchantId) {
        val state = snapshots[merchantId] ?: return@scoped conflict()
        val settings = state.editableStoreSettings().copy(
            open = open,
            closureReason = temporaryClosureReason?.trim()?.takeIf(String::isNotBlank) ?: state.closureReason,
        )
        save(merchantId, settings, manualOpenChangeReason(open), state.updatedAt)
    }

    override suspend fun saveSettings(
        merchantId: String,
        settings: VendorStoreSettings,
        reason: String,
        expectedUpdatedAt: String?,
    ): ApiResult<StoreAvailabilityState> = scoped(merchantId) {
        save(merchantId, settings, reason, expectedUpdatedAt)
    }

    private suspend fun save(
        merchantId: String,
        settings: VendorStoreSettings,
        reason: String,
        expectedUpdatedAt: String?,
    ): ApiResult<StoreAvailabilityState> {
        if (pending.read(merchantId) != null || expectedUpdatedAt == null ||
            snapshots[merchantId]?.updatedAt != expectedUpdatedAt
        ) return conflict()
        if (reason.isBlank() || reason.trim().length > 1000) {
            return ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, 400))
        }
        val request = VendorStoreUpdateRequest(
            settings.open, settings.acceptingOrders, settings.timezone,
            settings.openingHours, settings.temporaryExceptions, settings.temporaryClosure, settings.closureReason,
            reason.trim(), expectedUpdatedAt, Uuid.random().toString(),
        )
        val intent = PendingStoreSettings(request)
        pending.write(merchantId, intent)
        return submit(merchantId, intent)
    }

    private suspend fun submit(merchantId: String, intent: PendingStoreSettings): ApiResult<StoreAvailabilityState> {
        snapshots.remove(merchantId)
        val mutation = try {
            client.update(merchantId, intent.request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val failure = error.toApiFailure()
            // Losing access on a retry does not resolve an earlier unanswered write.
            if (failure.statusCode in setOf(400, 409, 422)) pending.write(merchantId, null)
            return ApiResult.Failure(failure)
        }
        check(mutation.operation.idempotencyKey == intent.request.idempotencyKey)
        val acknowledged = intent.copy(acknowledged = true)
        pending.write(merchantId, acknowledged)
        return readAvailability(merchantId, acknowledged)
    }

    private suspend fun readAvailability(merchantId: String, intent: PendingStoreSettings?): ApiResult.Success<StoreAvailabilityState> {
        val actual = client.get(merchantId)
        // The PUT receipt or a matching audit entry proves this intent was written.
        if (intent != null && (intent.acknowledged || actual.history.any { it.idempotencyKey == intent.request.idempotencyKey })) {
            pending.write(merchantId, null)
        }
        snapshots[merchantId] = actual
        return ApiResult.Success(actual)
    }

    override fun hasPending(merchantId: String): Boolean =
        isScoped(merchantId) && pending.cached(merchantId) != null

    override suspend fun retryPending(merchantId: String): ApiResult<StoreAvailabilityState> = scoped(merchantId) {
        val read = readAvailability(merchantId, pending.read(merchantId))
        pending.cached(merchantId)?.let { submit(merchantId, it) } ?: read
    }

    override suspend fun discardPendingAfterRead(merchantId: String): Boolean = requests.withLock {
        if (!isScoped(merchantId) || !snapshots.containsKey(merchantId) || pending.cached(merchantId) == null) {
            return@withLock false
        }
        try {
            pending.write(merchantId, null)
            true
        } catch (_: PendingWriteStorageUnavailable) {
            false
        }
    }

    override fun close() = client.close()

    private fun isScoped(merchantId: String): Boolean = draftScope == null || merchantId == draftScope.merchantId

    private suspend fun scoped(
        merchantId: String,
        action: suspend () -> ApiResult<StoreAvailabilityState>,
    ): ApiResult<StoreAvailabilityState> = requests.withLock {
        if (!isScoped(merchantId)) return@withLock ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied, 403))
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            snapshots.remove(merchantId)
            ApiResult.Failure(error.toPendingWriteFailure())
        }
    }

    private fun conflict() = ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, 409))

    @Serializable
    private data class PendingStoreSettings(val request: VendorStoreUpdateRequest, val acknowledged: Boolean = false)
}

internal fun createVendorStoreRepository(
    localMode: Boolean,
    initial: StoreAvailabilityState,
    draftStore: VendorCatalogDraftStore? = null,
    draftScope: VendorCatalogDraftScope? = null,
    apiClient: () -> VendorStoreApiClient,
): VendorStoreRepository = if (localMode) LocalVendorStoreRepository(initial)
else NetworkVendorStoreRepository(apiClient(), draftStore, draftScope)
