package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.AuthApiClient
import dev.orestegabo.sequovendor.core.auth.AuthApiException
import dev.orestegabo.sequovendor.core.auth.AuthRepository
import dev.orestegabo.sequovendor.core.auth.AuthSession
import dev.orestegabo.sequovendor.core.auth.AuthSessionStore
import dev.orestegabo.sequovendor.core.auth.AuthUserMessage
import dev.orestegabo.sequovendor.core.auth.BiometricAuthResult
import dev.orestegabo.sequovendor.core.auth.BiometricAuthenticator
import dev.orestegabo.sequovendor.core.auth.BiometricAvailability
import dev.orestegabo.sequovendor.core.auth.BiometricPromptConfig
import dev.orestegabo.sequovendor.core.auth.CurrentUser
import dev.orestegabo.sequovendor.core.auth.SecureSessionCache
import dev.orestegabo.sequovendor.core.auth.SecureTokenStorage
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationState
import dev.orestegabo.sequovendor.core.auth.authorizedMerchantIds
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorAuthRecoveryTest {
    @Test
    fun applicationUsesTheSignedInAccountAndResumesTheServerRecord() = runBlocking {
        val store = Store(rotatedSession, merchant)
        val draft = VendorApplicationDraft("Fixture Applicant", "Fixture Shop", "Lomé", "Bè", acknowledged = true)
        val repository = repository(store, Tokens(rotatedSession.refreshToken), MockEngine { request ->
            assertEquals("/api/partner-applications/vendor/me", request.url.encodedPath)
            assertTrue(request.url.parameters.isEmpty())
            assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
            if (request.method == HttpMethod.Post) {
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                assertEquals(setOf("displayName", "businessName", "city", "neighborhood", "acknowledged"), body.keys)
                assertEquals(draft.businessName, body.getValue("businessName").jsonPrimitive.content)
            }
            respond("""{"state":"PENDING","applicationId":"fixture-application","contactAvailable":true}""", headers = jsonHeaders)
        })

        try {
            assertNull(repository.submitVendorApplication("previous-account", draft))
            val receipt = assertNotNull(repository.submitVendorApplication(merchant.id, draft))
            assertEquals(VendorApplicationState.PENDING, receipt.state)
            assertEquals("fixture-application", receipt.applicationId)
            assertEquals(receipt, repository.vendorApplication(merchant.id))
        } finally {
            repository.close()
        }
    }

    @Test
    fun approvalRevocationClearsAnApplicantsSessionAndFreshSignInGetsTheShop() = runBlocking {
        val store = Store(expiredSession, merchant)
        val tokens = Tokens(expiredSession.refreshToken)
        var refreshAttempts = 0
        val repository = repository(store, tokens, MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/auth/refresh" -> {
                    refreshAttempts++
                    respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                }
                "/api/auth/social/GOOGLE" -> respond(rotatedJson, headers = jsonHeaders)
                "/api/auth/me" -> if (request.headers[HttpHeaders.Authorization] == "Bearer ${rotatedSession.accessToken}") {
                    respond(Json.encodeToString(merchant), headers = jsonHeaders)
                } else respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                "/api/partner-applications/vendor/me" -> if (request.headers[HttpHeaders.Authorization] == "Bearer ${rotatedSession.accessToken}") {
                    respond("""{"state":"APPROVED","contactAvailable":true,"approvedMerchantId":"shop","businessName":"Fixture Shop","area":"Lomé · Bè"}""", headers = jsonHeaders)
                } else respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                else -> error("Unexpected route")
            }
        })

        try {
            assertNull(repository.vendorApplication(merchant.id))
            assertEquals(1, refreshAttempts)
            assertNull(store.saved)
            assertNull(store.remembered)
            assertNull(tokens.saved)

            repository.loginWithGoogle("fixture-google-credential")
            assertEquals(setOf("shop"), assertNotNull(repository.restoreSavedSession()).authorizedMerchantIds())
            val application = assertNotNull(repository.vendorApplication(merchant.id))
            assertEquals(VendorApplicationState.APPROVED, application.state)
            assertEquals("shop", application.approvedMerchantId)
            assertEquals("Fixture Shop", application.businessName)
            assertEquals("Lomé · Bè", application.area)
        } finally {
            repository.close()
        }
    }

    @Test
    fun appleUsesOneDeviceForChallengeAndTokenExchangeAndRestoresWithoutEmail() = runBlocking {
        val store = Store()
        val tokens = Tokens()
        val requests = mutableListOf<String>()
        val device = Json.parseToJsonElement("""{"deviceId":"fixture-device","appSource":"SEQUO_HUB"}""")
        var profile = merchant.copy(provider = "APPLE")
        val repository = repository(store, tokens, MockEngine { request ->
            requests += request.url.encodedPath
            val response = when (request.url.encodedPath) {
                "/api/auth/apple/challenge" -> {
                    assertEquals(device, Json.parseToJsonElement((request.body as TextContent).text))
                    """{"challengeId":"fixture-challenge","nonce":"server-provided-nonce"}"""
                }
                "/api/auth/social/APPLE" -> {
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    assertEquals(setOf("token", "challengeId", "device"), body.keys)
                    assertEquals("fixture-apple-credential", body.getValue("token").jsonPrimitive.content)
                    assertEquals("fixture-challenge", body.getValue("challengeId").jsonPrimitive.content)
                    assertEquals(device, body.getValue("device"))
                    rotatedJson
                }
                "/api/auth/me" -> {
                    assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
                    Json.encodeToString(profile)
                }
                else -> error("Unexpected route")
            }
            respond(response, headers = jsonHeaders)
        })

        try {
            val challenge = repository.appleSignInChallenge()
            assertEquals("server-provided-nonce", challenge.nonce)
            assertEquals(rotatedSession, repository.loginWithApple("fixture-apple-credential", challenge.challengeId))
            val user = assertNotNull(repository.restoreSavedSession())
            assertEquals("APPLE", user.provider)
            assertNull(user.email)
            assertEquals(setOf("shop"), user.authorizedMerchantIds())
            assertEquals(user, store.remembered)
            assertEquals(rotatedSession, store.saved)
            assertEquals(rotatedSession.refreshToken, tokens.saved)

            profile = profile.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
            assertTrue(assertNotNull(repository.restoreSavedSession()).authorizedMerchantIds().isEmpty())
            assertEquals(listOf("/api/auth/apple/challenge", "/api/auth/social/APPLE", "/api/auth/me", "/api/auth/me"), requests)
        } finally {
            repository.close()
        }
    }

    @Test
    fun rejectedAppleExchangesLeaveExistingCredentialsIntact() = runBlocking {
        val store = Store(expiredSession, merchant)
        val tokens = Tokens(expiredSession.refreshToken)
        var code = HttpStatusCode.Conflict
        var responseBody = """{"code":"account_link_required","details":{"requiredProvider":"GOOGLE","attemptedProvider":"APPLE"}}"""
        val repository = repository(store, tokens, MockEngine { request ->
            assertEquals("/api/auth/social/APPLE", request.url.encodedPath)
            respond(responseBody, code, jsonHeaders)
        })

        try {
            val collision = assertFailsWith<AuthApiException> {
                repository.loginWithApple("fixture-apple-credential", "fixture-challenge")
            }
            assertEquals(AuthUserMessage.AccountUsesAnotherMethod, collision.userMessage)

            code = HttpStatusCode.Unauthorized
            responseBody = """{"code":"invalid_social_token"}"""
            val rejected = assertFailsWith<AuthApiException> {
                repository.loginWithApple("fixture-apple-credential", "fixture-rejected-challenge")
            }
            assertEquals(AuthUserMessage.SocialSignInFailed, rejected.userMessage)
            assertEquals(expiredSession, store.saved)
            assertEquals(merchant, store.remembered)
            assertEquals(expiredSession.refreshToken, tokens.saved)
        } finally {
            repository.close()
        }
    }

    @Test
    fun googleUsesExistingSourceAndRetainsAnAuthenticatedAccountWithoutAShop() = runBlocking {
        val store = Store()
        val tokens = Tokens()
        val requests = mutableListOf<String>()
        val repository = repository(store, tokens, MockEngine { request ->
            requests += request.url.encodedPath
            val response = when (request.url.encodedPath) {
                "/api/auth/social/GOOGLE" -> {
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    assertEquals(setOf("token", "device"), body.keys)
                    assertEquals("SEQUO_HUB", body.getValue("device").jsonObject.getValue("appSource").jsonPrimitive.content)
                    rotatedJson
                }
                "/api/auth/me" -> {
                    assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
                    noShopProfile
                }
                else -> error("Unexpected route")
            }
            respond(response, headers = jsonHeaders)
        })

        try {
            repository.loginWithGoogle("fixture-google-credential")
            val user = assertNotNull(repository.restoreSavedSession())
            assertEquals("merchant-user", user.id)
            assertTrue(user.authorizedMerchantIds().isEmpty())
            assertEquals(user, store.remembered)
            assertEquals(rotatedSession, store.saved)
            assertEquals(rotatedSession.refreshToken, tokens.saved)
            assertEquals(listOf("/api/auth/social/GOOGLE", "/api/auth/me"), requests)
        } finally {
            repository.close()
        }
    }

    @Test
    fun rejectedRefreshClearsSavedSessionAndBiometricCopy() = runBlocking {
        val store = Store(expiredSession, merchant)
        val tokens = Tokens(expiredSession.refreshToken)
        var requests = 0
        val repository = repository(store, tokens, MockEngine {
            requests++
            respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
        })

        try {
            assertNull(repository.restoreSavedSession())
            assertNull(store.saved)
            assertNull(store.remembered)
            assertNull(tokens.saved)
            assertNull(repository.restoreSavedSession())
            assertEquals(2, requests)
        } finally {
            repository.close()
        }
    }

    @Test
    fun failedProfileReadKeepsTheRotatedSessionAvailableForRetry() = runBlocking {
        val store = Store(expiredSession, merchant)
        val tokens = Tokens(expiredSession.refreshToken)
        var rotations = 0
        var profileOnline = false
        val repository = repository(store, tokens, MockEngine { request ->
            when {
                request.url.encodedPath == "/api/auth/refresh" -> {
                    rotations++
                    respond(rotatedJson, headers = jsonHeaders)
                }
                request.headers[HttpHeaders.Authorization] == "Bearer ${expiredSession.accessToken}" ->
                    respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                profileOnline -> respond(noShopProfile, headers = jsonHeaders)
                else -> respond("{}", HttpStatusCode.ServiceUnavailable, jsonHeaders)
            }
        })

        try {
            val failure = assertFailsWith<AuthApiException> { repository.restoreSavedSession() }
            assertEquals(AuthUserMessage.AuthenticationUnavailable, failure.userMessage)
            assertEquals(rotatedSession, store.saved)
            assertEquals(rotatedSession.refreshToken, tokens.saved)

            profileOnline = true
            val verified = assertNotNull(repository.restoreWorkspaceSession(merchant.id))
            assertEquals(merchant.id, verified.user.id)
            assertTrue(verified.user.authorizedMerchantIds().isEmpty())
            assertEquals(rotatedSession.accessToken, verified.accessToken)
            assertEquals(1, rotations)
        } finally {
            repository.close()
        }
    }

    @Test
    fun previousWorkspaceCannotAskForNewAccountsSession() = runBlocking {
        val store = Store(rotatedSession, merchant.copy(id = "other-user"))
        val tokens = Tokens(rotatedSession.refreshToken)
        val repository = repository(store, tokens, MockEngine { error("A previous account made an auth request") })

        try {
            assertNull(repository.restoreWorkspaceSession(merchant.id))
            assertEquals(rotatedSession, store.saved)
            assertEquals("other-user", store.remembered?.id)
        } finally {
            repository.close()
        }
    }

    @Test
    fun offlineSignOutClearsBothStoresAndAllowsAnotherAccountToRestore() = runBlocking {
        val store = Store(expiredSession, merchant)
        val tokens = Tokens(expiredSession.refreshToken)
        val nextMerchant = merchant.copy(id = "next-merchant-user", merchantScopeIds = setOf("next-shop"))
        val requests = mutableListOf<String>()
        val repository = repository(store, tokens, MockEngine { request ->
            requests += request.url.encodedPath
            when (request.url.encodedPath) {
                "/api/auth/logout" -> {
                    assertNull(store.saved)
                    assertNull(store.remembered)
                    assertNull(tokens.saved)
                    throw IOException("Synthetic connection failure")
                }
                "/api/auth/social/GOOGLE" -> respond(rotatedJson, headers = jsonHeaders)
                "/api/auth/me" -> {
                    assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
                    respond(Json.encodeToString(nextMerchant), headers = jsonHeaders)
                }
                else -> error("Unexpected route")
            }
        })

        try {
            repository.logout()
            assertNull(repository.restoreSavedSession())
            assertNull(repository.restoreWorkspaceSession(merchant.id))
            assertNull(repository.vendorApplication(merchant.id))
            assertEquals(listOf("/api/auth/logout"), requests)

            repository.loginWithGoogle("fixture-next-google-credential")
            val restored = assertNotNull(repository.restoreSavedSession())
            assertEquals(nextMerchant.id, restored.id)
            assertEquals(setOf("next-shop"), restored.authorizedMerchantIds())
            assertNull(repository.restoreWorkspaceSession(merchant.id))
            assertNull(repository.vendorApplication(merchant.id))
            assertEquals(nextMerchant, store.remembered)
            assertEquals(rotatedSession, store.saved)
            assertEquals(rotatedSession.refreshToken, tokens.saved)
            assertEquals(listOf("/api/auth/logout", "/api/auth/social/GOOGLE", "/api/auth/me"), requests)
        } finally {
            repository.close()
        }
    }

    private fun repository(store: Store, tokens: Tokens, engine: MockEngine): AuthRepository {
        val client = createSequoVendorHttpClient(baseUrl, engine = engine)
        return AuthRepository(AuthApiClient(baseUrl, client) { "fixture-device" }, store, SecureSessionCache(tokens, biometrics))
    }

    private class Store(var saved: AuthSession? = null, var remembered: CurrentUser? = null) : AuthSessionStore {
        override suspend fun save(session: AuthSession) { saved = session }
        override suspend fun get(): AuthSession? = saved
        override suspend fun saveRememberedUser(user: CurrentUser) { remembered = user }
        override suspend fun getRememberedUser(): CurrentUser? = remembered
        override suspend fun clear() { saved = null; remembered = null }
    }

    private class Tokens(var saved: String? = null) : SecureTokenStorage {
        override suspend fun saveRefreshToken(token: String) { saved = token }
        override suspend fun getRefreshToken(): String? = saved
        override suspend fun clearSession() { saved = null }
    }

    private val biometrics = object : BiometricAuthenticator {
        override val availability = BiometricAvailability.NotSupported
        override suspend fun authenticate(config: BiometricPromptConfig) = BiometricAuthResult.Unavailable(availability)
    }

    private val merchant = CurrentUser("merchant-user", provider = "GOOGLE", status = "ACTIVE", roles = setOf("MERCHANT_OWNER"), merchantScopeIds = setOf("shop"))
    private val expiredSession = AuthSession("fixture-expired", "fixture-refresh", 1)
    private val rotatedSession = AuthSession("fixture-fresh", "fixture-rotated", 3600)
    private val rotatedJson = Json.encodeToString(rotatedSession)
    private val noShopProfile = """{"id":"merchant-user","provider":"GOOGLE","status":"ACTIVE","roles":["CUSTOMER"],"merchantScopeIds":[]}"""
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val baseUrl = "http://127.0.0.1:55840"
}
