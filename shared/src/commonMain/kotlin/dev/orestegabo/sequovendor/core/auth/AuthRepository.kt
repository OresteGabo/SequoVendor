package dev.orestegabo.sequovendor.core.auth

import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.catalog.MediaUploadProgress
import dev.orestegabo.sequovendor.core.network.toApiFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class VerifiedVendorSession(val user: CurrentUser, val accessToken: String)

internal sealed interface VendorAccessRestore {
    data object NoSession : VendorAccessRestore
    data class ReauthenticationRequired(
        val previousUserId: String?,
        val wasApplicant: Boolean,
    ) : VendorAccessRestore {
        val applicantId get() = previousUserId.takeIf { wasApplicant }
    }
    data class Verified(val session: VerifiedVendorSession) : VendorAccessRestore
}

class AuthRepository(
    private val authApiClient: AuthApiClient,
    private val sessionStore: AuthSessionStore,
    private val secureSessionCache: SecureSessionCache,
) {
    private val sessionMutex = Mutex()

    suspend fun loginWithGoogle(idToken: String): AuthSession = sessionMutex.withLock {
        if (idToken.isBlank()) {
            throw GoogleIdTokenMissingException()
        }

        val response = authApiClient.loginWithGoogle(idToken)
        saveSession(response.session)
        response.session
    }

    suspend fun loginWithFacebook(accessToken: String): AuthSession = sessionMutex.withLock {
        if (accessToken.isBlank()) {
            throw FacebookAccessTokenMissingException()
        }

        val response = authApiClient.loginWithFacebook(accessToken)
        saveSession(response.session)
        response.session
    }

    suspend fun appleSignInChallenge(): AppleSignInChallenge = authApiClient.appleSignInChallenge()

    suspend fun loginWithApple(idToken: String, challengeId: String, authorizationCode: String? = null): AuthSession =
        sessionMutex.withLock {
            authApiClient.loginWithApple(idToken, challengeId, authorizationCode).session.also { saveSession(it) }
        }

    suspend fun signUpWithEmail(email: String, password: String, name: String?): AuthSession = sessionMutex.withLock {
        val response = authApiClient.signUpWithEmail(email = email, password = password, name = name)
        saveSession(response.session)
        response.session
    }

    suspend fun loginWithEmail(email: String, password: String): AuthSession = sessionMutex.withLock {
        val response = authApiClient.loginWithEmail(email = email, password = password)
        saveSession(response.session)
        response.session
    }

    suspend fun testAccountsAvailable() = authApiClient.testAccountsAvailable()
    suspend fun loginWithTestAccount(username: String, password: String): AuthSession = sessionMutex.withLock {
        val session = authApiClient.loginWithTestAccount(username, password)
        require(authApiClient.currentUser(session.accessToken).authorizedMerchantIds().isNotEmpty()) { "No shop membership." }
        saveSession(session)
        session
    }

    suspend fun localDevelopmentAccess(): LocalNativeAccess = authApiClient.localDevelopmentAccess()

    suspend fun loginWithDevelopmentAccount(accountKey: String): CurrentUser = sessionMutex.withLock {
        val response = authApiClient.developmentSession(accountKey)
        val verified = authApiClient.currentUser(response.accessToken)
        val isApplicant = verified.roles == setOf("CUSTOMER") && verified.merchantScopeIds.isEmpty() &&
            verified.merchantMemberships.isNullOrEmpty()
        if (verified.id != response.user.id || !verified.isActiveAccount() ||
            (verified.authorizedMerchantIds().isEmpty() && !isApplicant)
        ) {
            throw AuthApiException(403, AuthUserMessage.MerchantRoleRequired)
        }
        val session = AuthSession(response.accessToken, response.refreshToken, response.expiresIn)
        saveSession(session)
        sessionStore.saveRememberedUser(verified)
        verified
    }

    suspend fun currentUser(): CurrentUser? = restoreSavedSession()

    suspend fun restoreSavedSession(): CurrentUser? = sessionMutex.withLock {
        restoreStoredSession()?.user
    }

    internal suspend fun restoreVendorAccess(): VendorAccessRestore = sessionMutex.withLock {
        val saved = sessionStore.get() ?: return@withLock VendorAccessRestore.NoSession
        val previous = sessionStore.getRememberedUser()
        val verified = verifyStoredSession(saved, previous?.id)
        if (verified != null) return@withLock VendorAccessRestore.Verified(verified)
        // The rejected session has already been cleared. The prior account state only selects sign-in guidance.
        VendorAccessRestore.ReauthenticationRequired(
            previousUserId = previous?.id,
            wasApplicant = previous?.let { it.isActiveAccount() && it.authorizedMerchantIds().isEmpty() } == true,
        )
    }

    internal suspend fun rememberedVendorWithLocalSession(): CurrentUser? = sessionMutex.withLock {
        try {
            val saved = sessionStore.get() ?: return@withLock null
            if (saved.accessToken.isBlank() || saved.refreshToken.isBlank()) return@withLock null
            sessionStore.getRememberedUser()?.takeIf { it.id.isNotBlank() && it.authorizedShops().isNotEmpty() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Access to cached orders requires a readable local session and its remembered identity.
            null
        }
    }

    internal suspend fun restoreWorkspaceSession(expectedUserId: String): VerifiedVendorSession? = sessionMutex.withLock {
        restoreStoredSession(expectedUserId)
    }

    internal suspend fun requestAccountDeletion(expectedUserId: String): VendorAccountDeletionReceipt? =
        sessionMutex.withLock {
            val verified = restoreStoredSession(expectedUserId) ?: return@withLock null
            authApiClient.requestAccountDeletion(verified.accessToken).also { receipt ->
                require(receipt.id.isNotBlank() && receipt.userId == expectedUserId)
            }
        }

    internal suspend fun vendorApplication(expectedUserId: String): VendorApplicationStatus? =
        withApplicantSession(expectedUserId, authApiClient::vendorApplication)

    internal suspend fun submitVendorApplication(
        expectedUserId: String,
        draft: VendorApplicationDraft,
    ): VendorApplicationStatus? = withApplicantSession(expectedUserId) { accessToken ->
        recoverVendorApplicationWrite(accessToken, { it.state != VendorApplicationState.NEW }) {
            authApiClient.submitVendorApplication(accessToken, draft)
        }
    }

    internal suspend fun uploadVendorApplicationDocument(
        expectedUserId: String,
        document: VendorApplicationDocument,
        jpeg: ByteArray,
        onProgress: (MediaUploadProgress) -> Unit,
    ): VendorApplicationStatus? = withApplicantSession(expectedUserId) { accessToken ->
        recoverVendorApplicationWrite(accessToken, { status ->
            status.documentReview?.documents?.any {
                it.kind == document.kind && it.state == VendorApplicationDocumentState.RECEIVED &&
                    it.revision != document.revision
            } == true
        }) {
            authApiClient.uploadVendorApplicationDocument(accessToken, document, jpeg, onProgress)
        }
    }

    internal suspend fun resubmitVendorApplication(
        expectedUserId: String,
        draft: VendorApplicationDraft,
        correction: VendorApplicationCorrection,
    ): VendorApplicationStatus? = withApplicantSession(expectedUserId) { accessToken ->
        recoverVendorApplicationWrite(accessToken, correction::wasResolvedBy, recoverConflict = true) {
            authApiClient.resubmitVendorApplication(accessToken, draft, correction)
        }
    }

    private suspend fun recoverVendorApplicationWrite(
        accessToken: String,
        acceptsReadback: (VendorApplicationStatus) -> Boolean,
        recoverConflict: Boolean = false,
        write: suspend () -> VendorApplicationStatus,
    ): VendorApplicationStatus = try {
        write()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        val api = failure.toApiFailure()
        if (api.kind != ApiFailureKind.NetworkUnavailable && api.kind != ApiFailureKind.ServerUnavailable &&
            !(recoverConflict && api.statusCode == 409)
        ) throw failure

        // A dropped response or a racing revision may leave a newer application status on the server.
        val recovered = try {
            authApiClient.vendorApplication(accessToken)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        recovered?.takeIf(acceptsReadback) ?: throw failure
    }

    private suspend fun withApplicantSession(
        expectedUserId: String,
        request: suspend (String) -> VendorApplicationStatus,
    ): VendorApplicationStatus? = sessionMutex.withLock {
        if (sessionStore.getRememberedUser()?.id != expectedUserId) return@withLock null
        val saved = sessionStore.get() ?: return@withLock null
        try {
            request(saved.accessToken)
        } catch (failure: SequoVendorApiException) {
            if (failure.statusCode != 401) throw failure
            val verified = restoreStoredSession(expectedUserId) ?: return@withLock null
            try {
                request(verified.accessToken)
            } catch (rejected: SequoVendorApiException) {
                if (rejected.statusCode != 401) throw rejected
                // Approval can revoke the session between the profile check and this read.
                clearStoredCredentials()
                null
            }
        }
    }

    private suspend fun restoreStoredSession(expectedUserId: String? = null): VerifiedVendorSession? {
        val session = sessionStore.get() ?: return null
        val rememberedUserId = sessionStore.getRememberedUser()?.id
        if (expectedUserId != null && rememberedUserId != expectedUserId) return null
        return verifyStoredSession(session, rememberedUserId)
    }

    private suspend fun verifyStoredSession(saved: AuthSession, rememberedUserId: String?): VerifiedVendorSession? {
        var session = saved
        val user = try {
            try {
                authApiClient.currentUser(session.accessToken)
            } catch (failure: AuthApiException) {
                if (failure.statusCode != 401) throw failure

                session = authApiClient.refreshSession(session.refreshToken)
                saveSession(session)
                authApiClient.currentUser(session.accessToken)
            }
        } catch (failure: AuthApiException) {
            if (failure.statusCode !in setOf(401, 403, 404)) throw failure
            clearStoredCredentials()
            return null
        }

        if (!user.isActiveAccount() || (rememberedUserId != null && user.id != rememberedUserId)) {
            clearStoredCredentials()
            return null
        }
        sessionStore.saveRememberedUser(user)
        return VerifiedVendorSession(user, session.accessToken)
    }

    suspend fun getRememberedUser(): CurrentUser? =
        sessionStore.getRememberedUser()

    suspend fun rememberUser(user: CurrentUser) {
        sessionStore.saveRememberedUser(user)
    }

    suspend fun getSavedSession(): AuthSession? =
        sessionStore.get()

    suspend fun hasCachedRefreshToken(): Boolean =
        secureSessionCache.hasCachedRefreshToken()

    suspend fun migrateSavedSessionToSecureCache() {
        val session = sessionStore.get() ?: return
        secureSessionCache.cache(session)
    }

    suspend fun unlockCachedSession(promptConfig: BiometricPromptConfig = BiometricPromptConfig()): SecureSessionUnlockResult =
        secureSessionCache.unlockCachedSession(promptConfig)

    suspend fun clearLocalSession(): AuthSession? = sessionMutex.withLock {
        try {
            sessionStore.get()
        } finally {
            clearStoredCredentials()
        }
    }

    suspend fun revokeSession(session: AuthSession) {
        try {
            authApiClient.logout(session.refreshToken)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The local session has already been cleared.
        }
    }

    suspend fun logout() {
        clearLocalSession()?.let { revokeSession(it) }
    }

    fun close() {
        authApiClient.close()
    }

    // A successful rotation has already consumed the previous refresh token.
    private suspend fun saveSession(session: AuthSession) = withContext(NonCancellable) {
        sessionStore.save(session)
        secureSessionCache.cache(session)
    }

    private suspend fun clearStoredCredentials() = withContext(NonCancellable) {
        try {
            sessionStore.clear()
        } finally {
            secureSessionCache.clearSession()
        }
    }
}

class GoogleIdTokenMissingException : Exception(
    AuthUserMessage.GoogleSignInTemporarilyUnavailable.name,
)

class FacebookAccessTokenMissingException : Exception(
    AuthUserMessage.SocialSignInUnavailable.name,
)
