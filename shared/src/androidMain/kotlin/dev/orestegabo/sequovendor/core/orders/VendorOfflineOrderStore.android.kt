package dev.orestegabo.sequovendor.core.orders

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberVendorOfflineOrderStore(): VendorOfflineOrderStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { VendorOfflineOrderStore(AndroidOfflineOrderStorage(context)) }
}

private class AndroidOfflineOrderStorage(context: Context) : VendorOfflineOrderStorage {
    private val preferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "sequo_offline_orders",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override suspend fun read(): String? = withContext(Dispatchers.IO) { preferences.getString("snapshots-v1", null) }

    override suspend fun write(payload: String?) {
        withContext(Dispatchers.IO) {
            val updated = preferences.edit().apply {
                if (payload == null) remove("snapshots-v1") else putString("snapshots-v1", payload)
            }.commit()
            check(updated)
        }
    }
}
