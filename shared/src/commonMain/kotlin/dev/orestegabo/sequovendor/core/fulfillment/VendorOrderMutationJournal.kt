package dev.orestegabo.sequovendor.core.fulfillment

import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal sealed interface PendingVendorOrderMutation {
    val partId: String
    val merchantId: String

    @Serializable
    @SerialName("cancellation")
    data class Cancellation(val attempt: MerchantCancellationAttempt) : PendingVendorOrderMutation {
        override val partId: String get() = attempt.subOrderId
        override val merchantId: String get() = attempt.merchantId
    }

    @Serializable
    @SerialName("response")
    data class Response(val attempt: VendorOrderResponseAttempt) : PendingVendorOrderMutation {
        override val partId: String get() = attempt.partId
        override val merchantId: String get() = attempt.merchantId
    }

    @Serializable
    @SerialName("packing")
    data class Packing(val attempt: VendorPackingAttempt) : PendingVendorOrderMutation {
        override val partId: String get() = attempt.partId
        override val merchantId: String get() = attempt.merchantId
    }
}

/** Encrypted recovery record for an order write that may already have reached the server. */
internal class VendorOrderMutationJournal(
    private val storage: VendorCatalogDraftStore,
    private val scope: VendorCatalogDraftScope,
) {
    init {
        require(scope.purpose == "order-mutations")
    }

    suspend fun load(): ApiResult<List<PendingVendorOrderMutation>> = locked {
        ApiResult.Success(read())
    }

    suspend fun record(operation: PendingVendorOrderMutation): ApiResult<Unit> = locked {
        if (!belongsToScope(operation)) return@locked ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
        val current = read()
        when (current.firstOrNull { it.partId == operation.partId }) {
            operation -> ApiResult.Success(Unit)
            null -> {
                storage.write(scope, Json.encodeToString(current + operation))
                ApiResult.Success(Unit)
            }
            else -> ApiResult.Failure(ApiFailure(ApiFailureKind.Unexpected, statusCode = 409))
        }
    }

    /** A late completion may remove only the operation it resolved. */
    suspend fun clear(operation: PendingVendorOrderMutation): ApiResult<Unit> = locked {
        if (!belongsToScope(operation)) return@locked ApiResult.Failure(ApiFailure(ApiFailureKind.PermissionDenied))
        val current = read()
        if (operation in current) {
            val remaining = current - operation
            storage.write(scope, remaining.takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) })
        }
        ApiResult.Success(Unit)
    }

    private suspend fun read(): List<PendingVendorOrderMutation> {
        val payload = storage.read(scope) ?: return emptyList()
        val operations = Json.decodeFromString<List<PendingVendorOrderMutation>>(payload)
        check(operations.all(::belongsToScope) && operations.distinctBy { it.partId }.size == operations.size)
        return operations
    }

    private fun belongsToScope(operation: PendingVendorOrderMutation): Boolean =
        operation.partId.isNotBlank() && operation.merchantId == scope.merchantId &&
            (operation !is PendingVendorOrderMutation.Cancellation || operation.attempt.actorUserId == scope.accountId)

    private suspend fun <T> locked(block: suspend () -> ApiResult<T>): ApiResult<T> = mutex.withLock {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ApiResult.Failure(ApiFailure(ApiFailureKind.LocalStorageUnavailable))
        }
    }

    private companion object {
        // The store is shared by workspaces, including a workspace being reopened after sign-out.
        val mutex = Mutex()
    }
}
