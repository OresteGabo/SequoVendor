package dev.orestegabo.sequovendor.core.catalog

import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Stores a bounded photo in the same encrypted, account-scoped storage as other vendor drafts. */
@OptIn(ExperimentalUuidApi::class)
internal class VendorPhotoDrafts(
    private val store: VendorCatalogDraftStore,
    private val workspace: VendorCatalogDraftScope,
) {
    private val lock = Mutex()

    suspend fun read(entry: String): PendingPhotoDraft? = lock.withLock {
        val scope = workspace.copy(entryId = entry)
        val manifest = readManifest(scope) ?: return@withLock null
        val jpeg = if (manifest.chunkCount == 0) null else Base64.decode(buildString {
            repeat(manifest.chunkCount) { index ->
                append(checkNotNull(store.read(chunk(scope, manifest, index))) { "Photo draft data is incomplete." })
            }
        }).also { check(it.size == manifest.byteCount) }
        PendingPhotoDraft(jpeg, manifest.revision, manifest.intent)
    }

    /** Data chunks are written first. An interrupted replacement leaves the previous manifest readable. */
    suspend fun write(entry: String, pending: PendingPhotoDraft?) = lock.withLock {
        withContext(NonCancellable) {
            val scope = workspace.copy(entryId = entry)
            val previous = readManifest(scope)
            if (pending == null) {
                store.write(scope, null)
            } else {
                val parts = pending.jpeg?.let { Base64.encode(it).chunked(ChunkLength) }.orEmpty()
                val manifest = Manifest(Uuid.random().toString(), pending.revision, pending.intent, pending.jpeg?.size ?: 0, parts.size)
                try {
                    parts.forEachIndexed { index, part -> store.write(chunk(scope, manifest, index), part) }
                    store.write(scope, defaultNetworkJson.encodeToString(manifest))
                } catch (failure: Exception) {
                    removeChunks(scope, manifest)
                    throw failure
                }
            }
            if (previous != null) removeChunks(scope, previous)
        }
    }

    private suspend fun readManifest(scope: VendorCatalogDraftScope): Manifest? =
        store.read(scope)?.let { defaultNetworkJson.decodeFromString<Manifest>(it) }?.also {
            check(it.byteCount in 0..MaxDraftBytes && it.chunkCount in 0..MaxChunks)
        }

    private suspend fun removeChunks(scope: VendorCatalogDraftScope, manifest: Manifest) {
        repeat(manifest.chunkCount) { index ->
            runCatching { store.write(chunk(scope, manifest, index), null) }
        }
    }

    private fun chunk(scope: VendorCatalogDraftScope, manifest: Manifest, index: Int) =
        scope.copy(purpose = "photo-data", entryId = "${manifest.generation}:$index")

    @Serializable
    private data class Manifest(
        val generation: String,
        val revision: String?,
        val intent: String,
        val byteCount: Int,
        val chunkCount: Int,
    )

    private companion object {
        const val ChunkLength = 12_000
        const val MaxChunks = (4 * ((MaxDraftBytes + 2) / 3) + ChunkLength - 1) / ChunkLength
    }
}

internal data class PendingPhotoDraft(val jpeg: ByteArray?, val revision: String?, val intent: String) {
    init { require(jpeg == null || jpeg.size in 1..MaxDraftBytes) }
}

private const val MaxDraftBytes = 1_000_000

data class MediaUploadProgress(val sentBytes: Long, val totalBytes: Long?) {
    val fraction: Float? get() =
        totalBytes?.takeIf { it > 0 }?.let { (sentBytes.toDouble() / it).coerceIn(0.0, 1.0).toFloat() }
}
