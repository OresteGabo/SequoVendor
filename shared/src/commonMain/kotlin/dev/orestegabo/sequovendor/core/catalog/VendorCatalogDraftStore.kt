package dev.orestegabo.sequovendor.core.catalog

import androidx.compose.runtime.Composable

internal data class VendorCatalogDraftScope(
    val environment: String,
    val accountId: String,
    val merchantId: String,
    val purpose: String = "catalog",
    val entryId: String? = null,
) {
    init {
        require(environment.isNotBlank() && accountId.isNotBlank() && merchantId.isNotBlank())
        require(purpose.isNotBlank() && purpose.all { it in 'a'..'z' || it == '-' })
        require(entryId == null || entryId.isNotBlank())
    }

    val storageKey: String
        get() = listOfNotNull(environment, accountId, merchantId, entryId).joinToString(separator = "", prefix = "$purpose-v1:") {
            "${it.length}:$it"
        }
}

internal interface VendorCatalogDraftStore {
    suspend fun read(scope: VendorCatalogDraftScope): String?

    /** A successful return confirms local storage committed the payload. Null removes this scope. */
    suspend fun write(scope: VendorCatalogDraftScope, payload: String?)
}

@Composable
internal expect fun rememberVendorCatalogDraftStore(): VendorCatalogDraftStore

internal class InMemoryVendorCatalogDraftStore : VendorCatalogDraftStore {
    private val payloads = mutableMapOf<String, String>()

    override suspend fun read(scope: VendorCatalogDraftScope): String? =
        payloads[scope.storageKey]

    override suspend fun write(scope: VendorCatalogDraftScope, payload: String?) {
        if (payload == null) payloads.remove(scope.storageKey) else payloads[scope.storageKey] = payload
    }
}
