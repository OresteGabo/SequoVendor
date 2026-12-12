package dev.orestegabo.sequovendor.core.auth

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
actual fun rememberSecureTokenStorage(): SecureTokenStorage {
    val context = LocalContext.current.applicationContext
    val isPreview = LocalInspectionMode.current
    return remember(context, isPreview) {
        if (isPreview) {
            PreviewSecureTokenStorage()
        } else {
            AndroidSecureTokenStorage(context = context)
        }
    }
}

private class AndroidSecureTokenStorage(
    context: Context,
) : SecureTokenStorage {
    private val preferences = EncryptedSharedPreferences.create(
        context,
        "sequo_secure_tokens",
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    override suspend fun saveRefreshToken(token: String) = withContext(Dispatchers.IO) {
        check(preferences.edit().putString(RefreshTokenKey, token).commit()) {
            "Secure session storage is unavailable. Please try again."
        }
    }

    override suspend fun getRefreshToken(): String? =
        preferences.getString(RefreshTokenKey, null)

    override suspend fun clearSession() = withContext(Dispatchers.IO) {
        check(preferences.edit().remove(RefreshTokenKey).commit()) {
            "Secure session storage is unavailable. Please try again."
        }
    }

    private companion object {
        const val RefreshTokenKey = "refresh_token"
    }
}

/**
 * A non-encrypted implementation for use in Compose Previews where AndroidKeyStore is unavailable.
 */
private class PreviewSecureTokenStorage : SecureTokenStorage {
    private var refreshToken: String? = null

    override suspend fun saveRefreshToken(token: String) {
        refreshToken = token
    }

    override suspend fun getRefreshToken(): String? = refreshToken

    override suspend fun clearSession() {
        refreshToken = null
    }
}
