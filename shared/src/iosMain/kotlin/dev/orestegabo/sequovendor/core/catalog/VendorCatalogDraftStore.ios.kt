package dev.orestegabo.sequovendor.core.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.orestegabo.sequovendor.core.auth.AuthKeychainStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberVendorCatalogDraftStore(): VendorCatalogDraftStore =
    remember { IosVendorCatalogDraftStore() }

private class IosVendorCatalogDraftStore : VendorCatalogDraftStore {
    private val keychain = AuthKeychainStore(service = "dev.orestegabo.sequovendor.catalog-drafts")

    override suspend fun read(scope: VendorCatalogDraftScope): String? = withContext(Dispatchers.Default) {
        keychain.get(scope.storageKey)
    }

    override suspend fun write(scope: VendorCatalogDraftScope, payload: String?) = withContext(Dispatchers.Default) {
        if (payload == null) keychain.clear(scope.storageKey) else keychain.save(scope.storageKey, payload)
    }
}
