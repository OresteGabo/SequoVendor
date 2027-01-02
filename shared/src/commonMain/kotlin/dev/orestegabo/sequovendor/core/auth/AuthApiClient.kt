package dev.orestegabo.sequovendor.core.auth

import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.core.catalog.MediaUploadProgress
import dev.orestegabo.sequovendor.core.store.MaxStorefrontPhotoBytes
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.onUpload
import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.contentType
import io.ktor.http.HttpHeaders
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

class AuthApiClient(
    private val baseUrl: String = NetworkConfig.BaseUrl,
    private val httpClient: HttpClient = createSequoVendorHttpClient(baseUrl),
    private val environment: String = NetworkConfig.Environment,
    private val deviceIdProvider: () -> String,
) {
    suspend fun testAccountsAvailable(): Boolean = httpClient.get(NetworkConfig.apiUrl("auth/test-accounts", baseUrl)).body<TestCapability>().enabled
    suspend fun loginWithTestAccount(username: String, password: String): AuthSession =
        httpClient.post(NetworkConfig.apiUrl("auth/test-accounts/session", baseUrl)) {
            setBody(TestLoginRequest(username, password, "VENDOR", TestLoginDevice(deviceIdProvider(), "SEQUO_HUB")))
        }.body()

    suspend fun localDevelopmentAccess(): LocalNativeAccess {
        if (!localNativeAuthAllowed(environment, baseUrl)) return LocalNativeAccess(false)
        val capability = httpClient.get(NetworkConfig.apiUrl("auth/development-access", baseUrl)) {
            parameter("appSource", "SEQUO_VENDOR")
        }.body<LocalNativeAccess>()
        if (!capability.enabled || capability.mode != "LOCAL_FIXTURE") return LocalNativeAccess(false)
        require(capability.accounts.isNotEmpty() && capability.accounts.size <= 2 &&
            capability.accounts.map { it.key }.distinct().size == capability.accounts.size &&
            capability.accounts.all { it.key in setOf("yawa", "mawuli") && it.label.isNotBlank() && it.label.length <= 120 })
        return capability
    }

    internal suspend fun developmentSession(accountKey: String): LocalNativeSession {
        val capability = localDevelopmentAccess()
        require(capability.enabled && capability.accounts.any { it.key == accountKey }) { "Local test account is unavailable." }
        return httpClient.post(NetworkConfig.apiUrl("auth/development-session", baseUrl)) {
            setBody(LocalNativeSessionRequest(appSource = "SEQUO_VENDOR", accountKey = accountKey, deviceId = deviceIdProvider()))
        }.body()
    }

    suspend fun loginWithGoogle(idToken: String): AuthApiResponse {
        return loginWithSocialToken(SocialLoginProvider.Google, idToken)
    }

    suspend fun loginWithFacebook(accessToken: String): AuthApiResponse {
        return loginWithSocialToken(SocialLoginProvider.Facebook, accessToken)
    }

    suspend fun appleSignInChallenge(): AppleSignInChallenge = try {
        httpClient.post(NetworkConfig.apiUrl("auth/apple/challenge", baseUrl)) {
            headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(socialLoginDevice())
        }.body<AppleSignInChallenge>().also {
            require(it.challengeId.isNotBlank() && it.nonce.isNotBlank()) { "Invalid Apple sign-in challenge." }
        }
    } catch (error: SequoVendorApiException) {
        throw AuthApiException(
            statusCode = error.statusCode,
            userMessage = socialLoginFailureMessage(SocialLoginProvider.Apple, error.statusCode, error.responseBody),
            cause = error,
        )
    }

    suspend fun loginWithApple(idToken: String, challengeId: String, authorizationCode: String? = null): AuthApiResponse {
        require(idToken.isNotBlank() && challengeId.isNotBlank()) { "Apple sign-in requires a token and a challenge." }
        return loginWithSocialToken(SocialLoginProvider.Apple, idToken, challengeId, authorizationCode?.takeIf(String::isNotBlank))
    }

    private fun socialLoginDevice() = DeviceRequest(deviceIdProvider(), AppSource.SequoHub)

    private suspend fun loginWithSocialToken(
        provider: SocialLoginProvider,
        token: String,
        challengeId: String? = null,
        authorizationCode: String? = null,
    ): AuthApiResponse {
        val response = try {
            httpClient.post(NetworkConfig.apiUrl("auth/social/${provider.wireName}", baseUrl)) {
                headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                setBody(
                    SocialLoginRequest(
                        token = token,
                        device = socialLoginDevice(),
                        challengeId = challengeId,
                        authorizationCode = authorizationCode,
                    ),
                )
            }
        } catch (error: SequoVendorApiException) {
            throw AuthApiException(
                statusCode = error.statusCode,
                userMessage = socialLoginFailureMessage(provider, error.statusCode, error.responseBody),
                cause = error,
            )
        }
        return response.toAuthApiResponse(provider)
    }

    suspend fun signUpWithEmail(email: String, password: String, name: String?): AuthApiResponse {
        val response = try {
            httpClient.post(NetworkConfig.apiUrl("auth/signup", baseUrl)) {
                headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                setBody(EmailSignUpRequest(email = email, password = password, name = name?.takeIf { it.isNotBlank() }))
            }
        } catch (error: SequoVendorApiException) {
            throw AuthApiException(
                statusCode = error.statusCode,
                userMessage = emailAuthFailureMessage(error.statusCode, error.responseBody),
                cause = error,
            )
        }
        return response.toAuthApiResponse()
    }

    suspend fun loginWithEmail(email: String, password: String): AuthApiResponse {
        val response = try {
            httpClient.post(NetworkConfig.apiUrl("auth/login", baseUrl)) {
                headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                setBody(EmailLoginRequest(email = email, password = password))
            }
        } catch (error: SequoVendorApiException) {
            throw AuthApiException(
                statusCode = error.statusCode,
                userMessage = emailAuthFailureMessage(error.statusCode, error.responseBody),
                cause = error,
            )
        }
        return response.toAuthApiResponse()
    }

    suspend fun currentUser(accessToken: String): CurrentUser {
        return try {
            httpClient.get(NetworkConfig.apiUrl("auth/me", baseUrl)) {
                bearerAuth(accessToken)
            }.body()
        } catch (error: SequoVendorApiException) {
            throw AuthApiException(
                statusCode = error.statusCode,
                userMessage = sessionFailureMessage(error.statusCode, AuthUserMessage.ProfileLoadFailed),
                cause = error,
            )
        }
    }

    internal suspend fun requestAccountDeletion(accessToken: String): VendorAccountDeletionReceipt =
        httpClient.post(NetworkConfig.apiUrl("account/deletion-requests", baseUrl)) {
            bearerAuth(accessToken)
            setBody(AccountDeletionRequest(confirmation = "DELETE_MY_ACCOUNT"))
        }.body()

    internal suspend fun vendorApplication(accessToken: String): VendorApplicationStatus =
        httpClient.get(NetworkConfig.apiUrl("partner-applications/vendor/me", baseUrl)) {
            parameter("reviewVersion", 2)
            bearerAuth(accessToken)
        }.vendorApplicationStatus()

    internal suspend fun submitVendorApplication(
        accessToken: String,
        draft: VendorApplicationDraft,
    ): VendorApplicationStatus = httpClient.post(NetworkConfig.apiUrl("partner-applications/vendor/me", baseUrl)) {
        parameter("reviewVersion", 2)
        bearerAuth(accessToken)
        headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        val answers = defaultNetworkJson.encodeToJsonElement(draft.withNormalizedName().copy(applicationVersion = 2)).jsonObject
        setBody(JsonObject(answers + ("documentsRequired" to JsonPrimitive(true))))
    }.vendorApplicationStatus()

    internal suspend fun uploadVendorApplicationDocument(
        accessToken: String,
        document: VendorApplicationDocument,
        jpeg: ByteArray,
        onProgress: (MediaUploadProgress) -> Unit,
    ): VendorApplicationStatus {
        require(document.acceptsPhoto)
        require(jpeg.size in 1..MaxStorefrontPhotoBytes)
        val multipart = MultiPartFormDataContent(formData {
            append("attachment", jpeg, Headers.build {
                append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                append(HttpHeaders.ContentDisposition, "filename=\"document.jpg\"")
            })
            append("expectedDocumentRevision", document.revision)
        })
        val path = "partner-applications/vendor/me/documents/${document.kind.name}"
        return httpClient.post(NetworkConfig.apiUrl(path, baseUrl)) {
            bearerAuth(accessToken)
            timeout {
                requestTimeoutMillis = 120_000L
                socketTimeoutMillis = 120_000L
            }
            onUpload { sent, total -> onProgress(MediaUploadProgress(sent, total)) }
            contentType(multipart.contentType)
            setBody(multipart)
        }.vendorApplicationStatus()
    }

    internal suspend fun resubmitVendorApplication(
        accessToken: String,
        draft: VendorApplicationDraft,
        correction: VendorApplicationCorrection,
    ): VendorApplicationStatus = httpClient.post(NetworkConfig.apiUrl("partner-applications/vendor/me/resubmit", baseUrl)) {
        bearerAuth(accessToken)
        headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        val answers = defaultNetworkJson.encodeToJsonElement(draft.withNormalizedName().copy(applicationVersion = 2)).jsonObject
        setBody(JsonObject(answers + mapOf(
            "expectedApplicationUpdatedAt" to JsonPrimitive(correction.expectedUpdatedAt),
            "idempotencyKey" to JsonPrimitive(requireNotNull(correction.idempotencyKey)),
        )))
    }.vendorApplicationStatus()

    suspend fun refreshSession(refreshToken: String): AuthSession {
        return try {
            httpClient.post(NetworkConfig.apiUrl("auth/refresh", baseUrl)) {
                headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                setBody(RefreshRequest(refreshToken = refreshToken, deviceId = deviceIdProvider()))
            }.body()
        } catch (error: SequoVendorApiException) {
            throw AuthApiException(
                statusCode = error.statusCode,
                userMessage = sessionFailureMessage(error.statusCode, AuthUserMessage.SessionRestoreFailed),
                cause = error,
            )
        }
    }

    suspend fun logout(refreshToken: String) {
        try {
            httpClient.post(NetworkConfig.apiUrl("auth/logout", baseUrl)) {
                headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                setBody(LogoutRequest(refreshToken))
            }
        } catch (_: SequoVendorApiException) {
            // Local logout must still complete when the network is unavailable.
        }
    }

    fun close() {
        httpClient.close()
    }

    private suspend fun HttpResponse.toAuthApiResponse(provider: SocialLoginProvider = SocialLoginProvider.Google): AuthApiResponse {
        val statusCode = status.value
        if (statusCode !in 200..299) {
            throw AuthApiException(
                statusCode = statusCode,
                userMessage = socialLoginFailureMessage(provider, statusCode, bodyAsText()),
            )
        }

        return AuthApiResponse(
            statusCode = statusCode,
            session = body(),
        )
    }
}

private fun sessionFailureMessage(statusCode: Int, fallback: AuthUserMessage): AuthUserMessage = when (statusCode) {
    429 -> AuthUserMessage.TooManyAttempts
    in 500..599 -> AuthUserMessage.AuthenticationUnavailable
    else -> fallback
}

private fun isSuspendedAccountError(statusCode: Int, responseBody: String?): Boolean =
    statusCode == 403 && responseBody?.let {
        runCatching { defaultNetworkJson.decodeFromString<GoogleLoginErrorResponse>(it).code }.getOrNull()
    } == "account_suspended"

private fun emailAuthFailureMessage(statusCode: Int, responseBody: String?): AuthUserMessage {
    if (isSuspendedAccountError(statusCode, responseBody)) return AuthUserMessage.AccountSuspended
    return when (statusCode) {
        400 -> AuthUserMessage.EmailFormatInvalid
        401 -> AuthUserMessage.EmailPasswordIncorrect
        409 -> AuthUserMessage.AccountUsesAnotherMethod
        429 -> AuthUserMessage.TooManyAttempts
        else -> AuthUserMessage.AuthenticationUnavailable
    }
}

private fun socialLoginFailureMessage(provider: SocialLoginProvider, statusCode: Int, responseBody: String?): AuthUserMessage {
    if (isSuspendedAccountError(statusCode, responseBody)) return AuthUserMessage.AccountSuspended
    if (provider != SocialLoginProvider.Google) {
        return when (statusCode) {
            401 -> AuthUserMessage.SocialSignInFailed
            409 -> AuthUserMessage.AccountUsesAnotherMethod
            429 -> AuthUserMessage.TooManyAttempts
            else -> AuthUserMessage.SocialSignInUnavailable
        }
    }

    val googleError = responseBody
        ?.takeIf { it.isNotBlank() }
        ?.let { body ->
            runCatching { defaultNetworkJson.decodeFromString<GoogleLoginErrorResponse>(body) }.getOrNull()
        }

    return when (googleError?.reason ?: googleError?.code ?: googleError?.error) {
        "forbidden", "access_denied" -> {
            AuthUserMessage.GoogleSignInUnavailable
        }
        "invalid_audience" -> {
            AuthUserMessage.GoogleSignInTemporarilyUnavailable
        }
        "missing_allowed_audience" -> {
            AuthUserMessage.GoogleSignInTemporarilyUnavailable
        }
        "expired_token" -> AuthUserMessage.GoogleSignInExpired
        "missing_email" -> AuthUserMessage.GoogleMissingEmail
        "unverified_email" -> AuthUserMessage.GoogleEmailUnverified
        "invalid_issuer", "invalid_signature", "malformed_token", "invalid_token" -> {
            AuthUserMessage.GoogleSignInCouldNotVerify
        }
        "account_link_required" -> {
            AuthUserMessage.AccountUsesAnotherMethod
        }
        else -> when {
            statusCode == 403 -> AuthUserMessage.GoogleSignInUnavailable
            else -> AuthUserMessage.GoogleSignInUnavailable
        }
    }
}

data class AuthApiResponse(
    val statusCode: Int,
    val session: AuthSession,
)

@Serializable
data class CurrentUser(
    val id: String,
    val email: String? = null,
    val phoneNumber: String? = null,
    val name: String? = null,
    @SerialName("displayName")
    val backendDisplayName: String? = null,
    val provider: String,
    val status: String,
    val active: Boolean = true,
    val roles: Set<String> = emptySet(),
    val merchantScopeIds: Set<String> = emptySet(),
    val publicReference: String? = null,
    val merchantMemberships: List<VendorShopMembership>? = null,
    val firstName: String? = null,
    val lastName: String? = null,
) {
    val displayName: String
        get() = backendDisplayName?.takeIf { it.isNotBlank() }
            ?: name?.takeIf { it.isNotBlank() }
            ?: email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
            ?: "Sequo merchant"
}

internal fun CurrentUser.isActiveAccount(): Boolean = active && status.equals("ACTIVE", ignoreCase = true)

@Serializable
data class VendorShopMembership(
    val merchantId: String,
    val name: String,
    val roles: Set<String> = emptySet(),
    val supportReference: String? = null,
) {
    val isOwner: Boolean get() = "MERCHANT_OWNER" in roles
}

private val vendorShopRoles = setOf("MERCHANT_OWNER", "MERCHANT_STAFF")

fun CurrentUser.authorizedShops(): List<VendorShopMembership> {
    if (!isActiveAccount() || roles.none { it in vendorShopRoles }) return emptyList()
    val scopeIds = merchantScopeIds.filter(String::isNotBlank).toSet()
    // Older servers and remembered profiles provide IDs without a shop-specific role.
    val memberships = merchantMemberships ?: return scopeIds.map { VendorShopMembership(it, "") }
    return memberships.asSequence()
        .filter { it.merchantId in scopeIds }
        .map { it.copy(roles = it.roles.intersect(vendorShopRoles)) }
        .filter { it.roles.isNotEmpty() }
        .distinctBy { it.merchantId }
        .toList()
}

fun CurrentUser.authorizedMerchantIds(): Set<String> = authorizedShops().mapTo(mutableSetOf()) { it.merchantId }

fun CurrentUser.hasMerchantAccess(): Boolean = authorizedMerchantIds().isNotEmpty()

class AuthApiException(
    val statusCode: Int,
    val userMessage: AuthUserMessage,
    override val cause: Throwable? = null,
) : Exception(userMessage.name, cause)

enum class AuthUserMessage {
    EmailFormatInvalid,
    EmailPasswordIncorrect,
    AccountUsesAnotherMethod,
    TooManyAttempts,
    AuthenticationUnavailable,
    SocialSignInFailed,
    SocialSignInUnavailable,
    GoogleSignInUnavailable,
    GoogleSignInTemporarilyUnavailable,
    GoogleSignInExpired,
    GoogleMissingEmail,
    GoogleEmailUnverified,
    GoogleSignInCouldNotVerify,
    ProfileLoadFailed,
    SessionRestoreFailed,
    MerchantRoleRequired,
    AccountSuspended,
}

@Serializable
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
)

@Serializable
private class SocialLoginRequest(
    val token: String,
    val device: DeviceRequest,
    val challengeId: String? = null,
    val authorizationCode: String? = null,
)

@Serializable
private data class DeviceRequest(
    val deviceId: String,
    val appSource: AppSource,
)

@Serializable
private data class EmailSignUpRequest(
    val email: String,
    val password: String,
    val name: String? = null,
)

@Serializable
private data class EmailLoginRequest(
    val email: String,
    val password: String,
)

@Serializable
private data class RefreshRequest(
    val refreshToken: String,
    val deviceId: String,
)

@Serializable
private data class AccountDeletionRequest(val confirmation: String)

@Serializable
internal data class VendorAccountDeletionReceipt(
    val id: String,
    val userId: String,
    val accessRevocationDeferred: Boolean,
)

@Serializable
private data class LogoutRequest(
    val refreshToken: String,
)

@Serializable
private data class AuthErrorResponse(
    val code: String? = null,
    val message: String? = null,
    val requiredProvider: String? = null,
)

@Serializable
private data class GoogleLoginErrorResponse(
    val error: String? = null,
    val reason: String? = null,
    val code: String? = null,
    val message: String? = null,
)

@Serializable
private enum class SocialLoginProvider {
    @SerialName("GOOGLE")
    Google,

    @SerialName("FACEBOOK")
    Facebook,

    @SerialName("APPLE")
    Apple;

    val wireName: String
        get() = when (this) {
            Google -> "GOOGLE"
            Facebook -> "FACEBOOK"
            Apple -> "APPLE"
        }

    val displayName: String
        get() = when (this) {
            Google -> "Google"
            Facebook -> "Facebook"
            Apple -> "Apple"
        }
}

@Serializable
private enum class AppSource {
    @SerialName("SEQUO_HUB")
    SequoHub,
}

@Serializable private data class TestCapability(val enabled: Boolean = false)
@Serializable private data class TestLoginRequest(val username:String,val password:String,val appFamily:String,val device:TestLoginDevice)
@Serializable private data class TestLoginDevice(val deviceId:String,val appSource:String)

private val vendorStatusJson = Json(defaultNetworkJson) { coerceInputValues = true }

private suspend fun HttpResponse.vendorApplicationStatus(): VendorApplicationStatus =
    vendorStatusJson.decodeFromString(bodyAsText())
