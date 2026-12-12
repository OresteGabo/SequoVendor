package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.core.network.toApiFailure
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer

/** Stores a reviewed request before sending it. Every entry remains scoped to its account and shop. */
internal class VendorPendingWrites<T : Any>(
    private val store: VendorCatalogDraftStore?,
    private val scope: VendorCatalogDraftScope?,
    private val serializer: KSerializer<T>,
) {
    init {
        require((store == null) == (scope == null))
    }

    private val loaded = mutableMapOf<String, T>()

    fun cached(id: String): T? = loaded[id]

    suspend fun read(id: String): T? {
        val key = storageScope(id) ?: return loaded[id]
        val entry = storage {
            requireNotNull(store).read(key)?.let { defaultNetworkJson.decodeFromString(serializer, it) }
        }
        remember(id, entry)
        return entry
    }

    suspend fun write(id: String, entry: T?) {
        storageScope(id)?.let { key ->
            storage { requireNotNull(store).write(key, entry?.let { defaultNetworkJson.encodeToString(serializer, it) }) }
        }
        remember(id, entry)
    }

    private fun storageScope(id: String) = scope?.copy(entryId = id)

    private fun remember(id: String, entry: T?) {
        if (entry == null) loaded.remove(id) else loaded[id] = entry
    }

    private suspend fun <R> storage(block: suspend () -> R): R = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        throw PendingWriteStorageUnavailable()
    }
}

internal class PendingWriteStorageUnavailable : Exception("Pending request storage is unavailable.")

internal fun Exception.toPendingWriteFailure(): ApiFailure = if (this is PendingWriteStorageUnavailable) {
    ApiFailure(ApiFailureKind.LocalStorageUnavailable)
} else {
    toApiFailure()
}
