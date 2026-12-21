package dev.orestegabo.sequovendor.core.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.rememberVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

@Composable
internal fun rememberVendorApplicationDraftStore(
    accountId: String,
    apiBaseUrl: String,
    correction: VendorApplicationCorrection? = null,
): VendorApplicationDraftStore {
    val encryptedStore = rememberVendorCatalogDraftStore()
    return remember(encryptedStore, accountId, apiBaseUrl, correction) {
        VendorApplicationDraftStore(encryptedStore, accountId, apiBaseUrl)
    }
}

internal class VendorApplicationDraftStore(
    private val encryptedStore: VendorCatalogDraftStore,
    accountId: String,
    apiBaseUrl: String,
    environment: String = NetworkConfig.Environment,
) {
    private val scope = VendorCatalogDraftScope(
        environment = "$environment@${apiBaseUrl.trimEnd('/')}",
        accountId = accountId,
        merchantId = "first-shop",
        purpose = "vendor-application",
    )
    private val mutex = Mutex()
    private var submitted = false

    suspend fun load(): VendorApplicationProgress? = mutex.withLock {
        if (submitted) return@withLock null
        val saved = encryptedStore.read(scope) ?: return@withLock null
        val fields = defaultNetworkJson.parseToJsonElement(saved).jsonObject
        if ("draft" in fields) {
            defaultNetworkJson.decodeFromJsonElement<VendorApplicationProgress>(fields)
        } else {
            VendorApplicationProgress(draft = defaultNetworkJson.decodeFromJsonElement(fields))
        }
    }

    suspend fun save(progress: VendorApplicationProgress) = mutex.withLock {
        if (!submitted) {
            encryptedStore.write(scope, defaultNetworkJson.encodeToString(VendorApplicationProgress.serializer(), progress))
        }
    }

    suspend fun clearAfterSubmission() = withContext(NonCancellable) {
        mutex.withLock {
            submitted = true
            encryptedStore.write(scope, null)
        }
    }
}
