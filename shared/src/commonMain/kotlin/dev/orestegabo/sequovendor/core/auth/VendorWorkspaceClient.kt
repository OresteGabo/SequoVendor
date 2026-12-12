package dev.orestegabo.sequovendor.core.auth

import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.VendorWorkspaceRequestPolicy
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.workspaceMonotonicMillis
import dev.orestegabo.sequovendor.model.VendorSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine

/** A token refresh keeps the workspace and unsent drafts; another account/site does not. */
data class VendorWorkspaceKey(
    val userId: String,
    val merchantId: String,
    val localMode: Boolean,
    val workspaceGeneration: Long = 0,
)

fun VendorSession.workspaceKey() = VendorWorkspaceKey(userId, merchantId, localMode, workspaceGeneration)

internal fun createVendorWorkspaceClient(
    expected: VendorWorkspaceKey,
    currentSession: () -> VendorSession?,
    restoreSession: suspend () -> VerifiedVendorSession?,
    onRefreshed: (VerifiedVendorSession) -> Unit,
    onWorkspaceRevoked: (CurrentUser?) -> Unit,
    baseUrl: String = NetworkConfig.BaseUrl,
    engine: HttpClientEngine? = null,
    acceptsWrites: () -> Boolean = { true },
    onWriteCountChanged: (Int) -> Unit = {},
    monotonicMillis: () -> Long = workspaceMonotonicMillis(),
): HttpClient {
    fun current() = currentSession()?.workspaceKey() == expected

    suspend fun revalidate(): Boolean {
        if (!current()) return false
        val verified = restoreSession()?.takeIf {
            it.user.id == expected.userId && it.user.isActiveAccount() && it.accessToken.isNotBlank()
        }
        if (!current()) return false
        if (verified == null || expected.merchantId !in verified.user.authorizedMerchantIds()) {
            onWorkspaceRevoked(verified?.user)
            return false
        }
        onRefreshed(verified)
        return current()
    }

    return createSequoVendorHttpClient(
        baseUrl = baseUrl,
        accessTokenProvider = { currentSession()?.takeIf { it.workspaceKey() == expected }?.accessToken },
        refreshAccessToken = ::revalidate,
        engine = engine,
        onPermissionDenied = { revalidate() },
        isRequestCurrent = ::current,
        workspace = VendorWorkspaceRequestPolicy(expected.merchantId, acceptsWrites, onWriteCountChanged, monotonicMillis),
    )
}
