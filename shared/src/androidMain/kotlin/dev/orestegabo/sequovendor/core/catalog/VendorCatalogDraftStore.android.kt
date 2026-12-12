package dev.orestegabo.sequovendor.core.catalog

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberVendorCatalogDraftStore(): VendorCatalogDraftStore {
    val context = LocalContext.current.applicationContext
    val isPreview = LocalInspectionMode.current
    return remember(context, isPreview) {
        if (isPreview) InMemoryVendorCatalogDraftStore() else AndroidVendorCatalogDraftStore(context)
    }
}

private class AndroidVendorCatalogDraftStore(context: Context) : VendorCatalogDraftStore {
    private val preferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "sequo_catalog_drafts",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override suspend fun read(scope: VendorCatalogDraftScope): String? = withContext(Dispatchers.IO) {
        preferences.getString(scope.storageKey, null)
    }

    override suspend fun write(scope: VendorCatalogDraftScope, payload: String?) = withContext(Dispatchers.IO) {
        val saved = preferences.edit().apply {
            if (payload == null) remove(scope.storageKey) else putString(scope.storageKey, payload)
        }.commit()
        check(saved) { "Catalog draft storage is unavailable." }
    }
}
