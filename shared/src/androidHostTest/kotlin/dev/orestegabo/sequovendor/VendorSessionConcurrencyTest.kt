package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.activity.MerchantActivityApiClient
import dev.orestegabo.sequovendor.core.auth.*
import dev.orestegabo.sequovendor.core.catalog.CatalogApiClient
import dev.orestegabo.sequovendor.core.catalog.NetworkVendorCatalogRepository
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDrafts
import dev.orestegabo.sequovendor.core.network.*
import dev.orestegabo.sequovendor.model.CatalogProduct
import dev.orestegabo.sequovendor.model.CatalogProductStatus
import dev.orestegabo.sequovendor.model.DemoVendorData
import dev.orestegabo.sequovendor.model.VendorSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlin.test.*

class VendorSessionConcurrencyTest {
    private val base = "http://127.0.0.1:55840"
    private val profile = """{"id":"user-a","provider":"GOOGLE","status":"ACTIVE","roles":["MERCHANT_OWNER"],"merchantScopeIds":["merchant-a"]}"""
    private val merchantUser = CurrentUser("user-a", provider = "GOOGLE", status = "ACTIVE", roles = setOf("MERCHANT_OWNER"), merchantScopeIds = setOf("merchant-a"))
    private val merchantSession = VendorSession("merchant-a", "A", "expired", localMode = false, userId = "user-a")
    private fun reply(body: String, status: HttpStatusCode = HttpStatusCode.OK) = Pair(body, status)
    private class Store : AuthSessionStore {
        var session: AuthSession? = AuthSession("expired", "refresh-original", 1); var user: CurrentUser? = null
        override suspend fun save(session: AuthSession) { this.session = session }
        override suspend fun get() = session
        override suspend fun saveRememberedUser(user: CurrentUser) { this.user = user }
        override suspend fun getRememberedUser() = user
        override suspend fun clear() { session = null; user = null }
    }
    private class Tokens : SecureTokenStorage {
        var token: String? = null
        override suspend fun saveRefreshToken(token: String) { this.token = token }
        override suspend fun getRefreshToken() = token
        override suspend fun clearSession() { token = null }
    }
    private val biometrics = object : BiometricAuthenticator {
        override val availability = BiometricAvailability.NotSupported
        override suspend fun authenticate(config: BiometricPromptConfig) = BiometricAuthResult.Unavailable(availability)
    }

    @Test fun membershipLabelsAndRolesAreConfirmedSeparatelyForEachShop() {
        val owner = VendorShopMembership("merchant-a", "Cedar", setOf("MERCHANT_OWNER"))
        val staff = VendorShopMembership("merchant-b", "Indigo", setOf("MERCHANT_STAFF"))
        val foreign = VendorShopMembership("merchant-c", "Other", setOf("MERCHANT_OWNER"))
        val profile = merchantUser.copy(
            roles = setOf("MERCHANT_OWNER", "MERCHANT_STAFF"),
            merchantScopeIds = setOf(owner.merchantId, staff.merchantId),
            merchantMemberships = listOf(owner, staff, foreign),
        )
        assertEquals(listOf(owner, staff), profile.authorizedShops())
        assertTrue(profile.authorizedShops()[0].isOwner)
        assertFalse(profile.authorizedShops()[1].isOwner)
        assertEquals(setOf(owner.merchantId), profile.copy(merchantMemberships = listOf(owner)).authorizedMerchantIds())
        assertTrue(profile.copy(status = "SUSPENDED").authorizedShops().isEmpty())
        val legacy = profile.copy(merchantMemberships = null).authorizedShops()
        assertEquals(setOf(owner.merchantId, staff.merchantId), legacy.map { it.merchantId }.toSet())
        assertTrue(legacy.all { it.name.isEmpty() && it.roles.isEmpty() })
    }

    @Test fun pendingFinanceFromPreviousShopIsDiscardedAndItsClientCannotSendAgain() = runBlocking<Unit> {
        val initial = merchantSession.copy(workspaceGeneration = 1)
        var current = initial
        val payoutStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val paths = mutableListOf<String>()
        createVendorWorkspaceClient(
            expected = initial.workspaceKey(),
            currentSession = { current },
            restoreSession = { fail("Previous shop cannot refresh") },
            onRefreshed = { fail("Previous shop cannot replace the session") },
            onWorkspaceRevoked = { fail("Previous shop cannot clear the session") },
            baseUrl = base,
            engine = MockEngine { request ->
                assertEquals("merchant-a", request.url.parameters["merchantId"])
                paths += request.url.encodedPath
                if (request.url.encodedPath.endsWith("merchant-payouts")) {
                    payoutStarted.complete(Unit)
                    release.await()
                }
                respond("[]", headers = headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ).use { client ->
            val load = async { assertFailsWith<CancellationException> { MerchantActivityApiClient(base, client).load("merchant-a") } }
            payoutStarted.await()
            current = initial.copy(merchantId = "merchant-b", workspaceGeneration = 2)
            release.complete(Unit)
            load.await()
            assertFailsWith<CancellationException> {
                client.post("/api/merchant/sub-orders/stale/accept") { bindMerchant("merchant-a") }
            }
        }
        assertEquals(listOf("/api/merchant/sub-orders", "/api/returns/merchant", "/api/settlements/merchant-payouts"), paths)
    }

    @Test fun workspaceChecksBothRequestScopesAndTracksWritesUntilCompletion() = runBlocking<Unit> {
        var acceptsWrites = false
        var writes = 0
        var sends = 0
        val sent = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        createVendorWorkspaceClient(
            expected = merchantSession.workspaceKey(),
            currentSession = { merchantSession },
            restoreSession = { fail("No refresh expected") },
            onRefreshed = {},
            onWorkspaceRevoked = {},
            baseUrl = base,
            engine = MockEngine {
                sends++
                sent.complete(Unit)
                finish.await()
                respond("{}")
            },
            acceptsWrites = { acceptsWrites },
            onWriteCountChanged = { writes += it },
        ).use { client ->
            assertFailsWith<CancellationException> {
                client.get("/api/merchant/sub-orders") { parameter("merchantId", "merchant-b") }
            }
            assertFailsWith<CancellationException> {
                client.post("/api/merchant/sub-orders/current/accept") { bindMerchant("merchant-a") }
            }
            acceptsWrites = true
            assertFailsWith<CancellationException> {
                client.post("/api/merchant/sub-orders/stale/accept") { bindMerchant("merchant-b") }
            }
            val write = async { client.post("/api/merchant/sub-orders/current/accept") { bindMerchant("merchant-a") } }
            sent.await()
            assertEquals(1, writes)
            finish.complete(Unit)
            write.await()
            assertEquals(0, writes)
            assertEquals(1, sends)
        }
    }

    @Test fun savedDraftsReturnOnlyToTheirOriginalShopInTheSameAccount() = runBlocking<Unit> {
        val catalog = createSequoVendorHttpClient(base, engine = MockEngine {
            respond("[]", headers = headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val api = CatalogApiClient(base, catalog)
        try {
            val cedar = VendorCatalogDrafts()
            val indigo = VendorCatalogDrafts()
            val product = DemoVendorData.products().first().copy(merchantId = null, status = CatalogProductStatus.DRAFT)
            NetworkVendorCatalogRepository(api, cedar).saveDraftLocally("merchant-a", product)

            fun products(result: ApiResult<List<CatalogProduct>>) =
                assertIs<ApiResult.Success<List<CatalogProduct>>>(result).value
            assertTrue(products(NetworkVendorCatalogRepository(api, indigo).listProducts("merchant-b")).isEmpty())
            assertTrue(products(NetworkVendorCatalogRepository(api).listProducts("merchant-a")).isEmpty())
            val restored = products(NetworkVendorCatalogRepository(api, cedar).listProducts("merchant-a")).single()
            assertEquals("merchant-a", restored.merchantId)
            assertEquals(product.name, restored.name)
        } finally {
            catalog.close()
        }
    }
    @Test fun concurrentExpiredWorkspaceReadsRotateRefreshOnlyOnce() = runBlocking<Unit> {
        val store = Store(); var rotations = 0
        val client = createSequoVendorHttpClient(base, engine = MockEngine { request ->
            val (body, status) = when (request.url.encodedPath) {
                "/api/auth/refresh" -> { rotations++; delay(25); reply("""{"accessToken":"fresh","refreshToken":"refresh-new","expiresIn":3600}""") }
                else -> if (request.headers[HttpHeaders.Authorization] == "Bearer expired") reply("{}", HttpStatusCode.Unauthorized) else reply(profile)
            }
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val repository = AuthRepository(AuthApiClient(base, client) { "vendor-device" }, store, SecureSessionCache(Tokens(), biometrics))
        try {
            val results = (1..6).map { async { repository.restoreSavedSession() } }.awaitAll()
            assertEquals(1, rotations); assertTrue(results.all { it?.id == "user-a" }); assertEquals("fresh", store.session?.accessToken)
        } finally { repository.close() }
    }
    @Test fun logoutCannotBeUndoneByAnInFlightRefresh() = runBlocking<Unit> {
        val store = Store(); val tokens = Tokens(); val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val client = createSequoVendorHttpClient(base, engine = MockEngine { request ->
            val (body, status) = when (request.url.encodedPath) {
                "/api/auth/refresh" -> { started.complete(Unit); release.await(); reply("""{"accessToken":"fresh","refreshToken":"refresh-new","expiresIn":3600}""") }
                "/api/auth/logout" -> reply("{}")
                else -> if (request.headers[HttpHeaders.Authorization] == "Bearer expired") reply("{}", HttpStatusCode.Unauthorized) else reply(profile)
            }
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val repository = AuthRepository(AuthApiClient(base, client) { "vendor-device" }, store, SecureSessionCache(tokens, biometrics))
        try {
            val restoring = async { repository.restoreSavedSession() }; started.await()
            val logout = async { repository.logout() }; yield(); release.complete(Unit)
            restoring.await(); logout.await()
            assertNull(store.session); assertNull(store.user); assertNull(tokens.token)
        } finally { repository.close() }
    }
    @Test fun expiredOldWorkspaceCannotRefreshOrSendTheNextAccountsToken() = runBlocking<Unit> {
        val expected = VendorSession("merchant-a", "A", "token-a", localMode = false, userId = "user-a")
        var current = expected; var refreshes = 0; val headers = mutableListOf<String?>()
        val client = createVendorWorkspaceClient(expected.workspaceKey(), { current }, { refreshes++; null },
            { fail("Previous workspace cannot update the new account") }, { fail("Previous workspace cannot sign out the new account") }, base,
            MockEngine { request ->
                headers += request.headers[HttpHeaders.Authorization]
                current = expected.copy(userId = "user-b", merchantId = "merchant-b", accessToken = "token-b")
                respond("{}", HttpStatusCode.Unauthorized)
            })
        try {
            assertFailsWith<CancellationException> { client.get("/api/merchant/sub-orders") }
            assertFailsWith<CancellationException> { client.get("/api/merchant/sub-orders") }
            assertEquals(listOf<String?>("Bearer token-a"), headers); assertEquals(0, refreshes)
        } finally { client.close() }
    }
    @Test fun sameWorkspaceRefreshPreservesIdentityAndRequiresActiveMerchantScope() = runBlocking<Unit> {
        val initial = merchantSession
        var current = initial; val observed = mutableListOf<String?>()
        val verified = merchantUser
        val client = createVendorWorkspaceClient(initial.workspaceKey(), { current }, { VerifiedVendorSession(verified, "fresh") },
            { current = current.copy(accessToken = it.accessToken) }, { fail("Merchant retains access") }, base,
            MockEngine { request -> observed += request.headers[HttpHeaders.Authorization]; respond("{}", if (observed.size == 1) HttpStatusCode.Unauthorized else HttpStatusCode.OK) })
        try { client.get("/api/merchant/sub-orders"); assertEquals(listOf<String?>("Bearer expired", "Bearer fresh"), observed); assertEquals(initial.workspaceKey(), current.workspaceKey()) }
        finally { client.close() }
        assertTrue(verified.copy(status = "SUSPENDED").authorizedMerchantIds().isEmpty())
        assertNotEquals(initial.workspaceKey(), initial.copy(merchantId = "merchant-b").workspaceKey())
        assertNotEquals(initial.workspaceKey(), initial.copy(userId = "user-b").workspaceKey())
    }

    @Test fun revokedWorkspaceIsClearedWithoutReplayingItsRequest() = runBlocking<Unit> {
        val withoutShop = merchantUser.copy(merchantScopeIds = emptySet())
        val withoutRole = merchantUser.copy(roles = setOf("CUSTOMER"))
        val cases = listOf(
            VerifiedVendorSession(withoutShop, "fresh") to withoutShop,
            VerifiedVendorSession(withoutRole, "fresh") to withoutRole,
            VerifiedVendorSession(merchantUser.copy(active = false), "fresh") to null,
            null to null,
        )
        for ((verified, expectedUser) in cases) {
            var requests = 0
            val revocations = mutableListOf<CurrentUser?>()
            createVendorWorkspaceClient(
                expected = merchantSession.workspaceKey(),
                currentSession = { merchantSession },
                restoreSession = { verified },
                onRefreshed = { fail("Revoked workspace cannot refresh") },
                onWorkspaceRevoked = { revocations += it },
                baseUrl = base,
                engine = MockEngine { requests++; respond("{}", HttpStatusCode.Unauthorized) },
            ).use { client ->
                assertFailsWith<SequoVendorApiException> { client.get("/api/merchant/sub-orders") }
            }
            assertEquals(1, requests)
            assertEquals(listOf(expectedUser), revocations)
        }
    }

    @Test fun forbiddenOperationWithRetainedMembershipStaysARecoverablePermissionError() = runBlocking<Unit> {
        val verified = VerifiedVendorSession(merchantUser, "existing")
        var probes = 0
        var requests = 0
        createVendorWorkspaceClient(
            expected = merchantSession.workspaceKey(),
            currentSession = { merchantSession },
            restoreSession = { probes++; verified },
            onRefreshed = { assertEquals(verified, it) },
            onWorkspaceRevoked = { fail("Operation permission is separate from shop membership") },
            baseUrl = base,
            engine = MockEngine { requests++; respond("{}", HttpStatusCode.Forbidden) },
        ).use { client ->
            val result = safeApiCall { client.get("/api/merchant/sub-orders") }
            assertEquals(ApiFailureKind.PermissionDenied, assertIs<ApiResult.Failure>(result).error.kind)
        }
        assertEquals(1, requests)
        assertEquals(1, probes)
    }

    @Test fun delayedVerificationCannotClearANewerWorkspaceForTheSameShopAndAccount() = runBlocking<Unit> {
        var current = merchantSession.copy(workspaceGeneration = 1)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        createVendorWorkspaceClient(
            expected = current.workspaceKey(),
            currentSession = { current },
            restoreSession = { started.complete(Unit); release.await(); null },
            onRefreshed = { fail("Old response cannot refresh a replacement workspace") },
            onWorkspaceRevoked = { fail("Old response cannot clear a replacement workspace") },
            baseUrl = base,
            engine = MockEngine { respond("{}", HttpStatusCode.Unauthorized) },
        ).use { client ->
            val request = async { assertFailsWith<CancellationException> { client.get("/api/merchant/sub-orders") } }
            started.await()
            current = current.copy(accessToken = "replacement", workspaceGeneration = 2)
            release.complete(Unit)
            request.await()
        }
        assertEquals("replacement", current.accessToken)
    }

    @Test fun temporaryProfileFailureRetainsWorkspaceAndSafeErrorKind() = runBlocking<Unit> {
        val upstream = SequoVendorApiException(429, null, retryAfterMillis = 2_000, message = "Fixture rate limit")
        createVendorWorkspaceClient(
            expected = merchantSession.workspaceKey(),
            currentSession = { merchantSession },
            restoreSession = { throw AuthApiException(429, AuthUserMessage.ProfileLoadFailed, upstream) },
            onRefreshed = { fail("No confirmed profile available") },
            onWorkspaceRevoked = { fail("Transient profile errors retain the workspace") },
            baseUrl = base,
            engine = MockEngine { respond("{}", HttpStatusCode.Unauthorized) },
        ).use { client ->
            val result = safeApiCall { client.get("/api/merchant/sub-orders") }
            assertEquals(ApiFailure(ApiFailureKind.RateLimited, 429, 2_000), assertIs<ApiResult.Failure>(result).error)
        }
    }

    @Test fun offlineIdentityRequiresASavedSessionAndAnActiveShopMember() = runBlocking<Unit> {
        val store = Store()
        val client = createSequoVendorHttpClient(base, engine = MockEngine { fail("Local identity must not query the server") })
        val repository = AuthRepository(AuthApiClient(base, client) { "vendor-device" }, store, SecureSessionCache(Tokens(), biometrics))
        try {
            assertNull(repository.rememberedVendorWithLocalSession())
            store.user = merchantUser.copy(status = "SUSPENDED")
            assertNull(repository.rememberedVendorWithLocalSession())
            store.user = merchantUser.copy(merchantScopeIds = emptySet())
            assertNull(repository.rememberedVendorWithLocalSession())
            store.user = merchantUser
            assertEquals(merchantUser, repository.rememberedVendorWithLocalSession())
            repository.clearLocalSession()
            assertNull(repository.rememberedVendorWithLocalSession())
            store.user = merchantUser
            assertNull(repository.rememberedVendorWithLocalSession())
        } finally {
            repository.close()
        }
    }

    @Test fun orderReadsKeepKnownAccessDenialsWhenFollowUpCannotReachTheServer() = runBlocking<Unit> {
        val cases = listOf(
            Triple(HttpStatusCode.Unauthorized, ApiFailureKind.SessionExpired, SequoVendorNetworkException("Fixture offline")),
            Triple(HttpStatusCode.Forbidden, ApiFailureKind.PermissionDenied, SequoVendorApiException(503, null, message = "Fixture unavailable")),
        )
        for ((status, kind, revalidationFailure) in cases) {
            createVendorWorkspaceClient(
                expected = merchantSession.workspaceKey(),
                currentSession = { merchantSession },
                restoreSession = { throw revalidationFailure },
                onRefreshed = { fail("No confirmed profile available") },
                onWorkspaceRevoked = { fail("A temporary profile error leaves membership unverified") },
                baseUrl = base,
                engine = MockEngine { respond("{}", status) },
            ).use { client ->
                val order = safeApiCall { client.get("/api/merchant/sub-orders/part") }
                assertEquals(ApiFailure(kind, status.value), assertIs<ApiResult.Failure>(order).error)
                val catalog = safeApiCall { client.get("/api/merchant/catalog/products") }
                assertEquals(revalidationFailure.toApiFailure(), assertIs<ApiResult.Failure>(catalog).error)
                val accept = safeApiCall { client.post("/api/merchant/sub-orders/part/accept") { bindMerchant("merchant-a") } }
                assertEquals(revalidationFailure.toApiFailure(), assertIs<ApiResult.Failure>(accept).error)
            }
        }
    }

    @Test fun refreshedOrderReadPreservesRetryDenialAndDoesNotMaskCancellation() = runBlocking<Unit> {
        var current = merchantSession
        var probes = 0
        var cancel = false
        createVendorWorkspaceClient(
            expected = merchantSession.workspaceKey(),
            currentSession = { current },
            restoreSession = {
                probes++
                when {
                    cancel -> throw CancellationException("Workspace closed")
                    probes == 1 -> VerifiedVendorSession(merchantUser, "fresh")
                    else -> throw SequoVendorNetworkException("Fixture offline")
                }
            },
            onRefreshed = { verified -> current = current.copy(accessToken = verified.accessToken) },
            onWorkspaceRevoked = { fail("No verified revocation") },
            baseUrl = base,
            engine = MockEngine { request ->
                val status = if (request.headers[HttpHeaders.Authorization] == "Bearer fresh") HttpStatusCode.Forbidden else HttpStatusCode.Unauthorized
                respond("{}", status)
            },
        ).use { client ->
            val order = safeApiCall { client.get("/api/merchant/sub-orders") }
            assertEquals(ApiFailure(ApiFailureKind.PermissionDenied, 403), assertIs<ApiResult.Failure>(order).error)
            assertEquals(2, probes)
            cancel = true
            assertFailsWith<CancellationException> { client.get("/api/merchant/sub-orders") }
        }
    }

    @Test fun rateLimitSuspendsSendsUntilServerWindowExpiresWithoutReplayingWrites() = runBlocking<Unit> {
        var now = 0L
        val requests = mutableListOf<HttpMethod>()
        createVendorWorkspaceClient(
            expected = merchantSession.workspaceKey(),
            currentSession = { merchantSession },
            restoreSession = { fail("A rate limit must not refresh the account") },
            onRefreshed = {},
            onWorkspaceRevoked = {},
            baseUrl = base,
            monotonicMillis = { now },
            engine = MockEngine { request ->
                requests += request.method
                if (requests.size == 1) {
                    respond(
                        """{"code":"rate_limited","message":"fixture private detail","details":{"recipient":"fixture"}}""",
                        HttpStatusCode.TooManyRequests,
                        headersOf(HttpHeaders.RetryAfter, "2"),
                    )
                } else respond("{}")
            },
        ).use { client ->
            val limited = assertFailsWith<SequoVendorApiException> {
                client.post("/api/merchant/sub-orders/current/accept") { bindMerchant("merchant-a") }
            }
            assertEquals("""{"code":"rate_limited"}""", limited.responseBody)
            assertNull(limited.cause)
            assertEquals(ApiFailure(ApiFailureKind.RateLimited, 429, 2_000), limited.toApiFailure())
            now = 500
            val throttled = safeApiCall { client.get("/api/merchant/sub-orders") }
            assertEquals(ApiFailure(ApiFailureKind.RateLimited, 429, 1_500), assertIs<ApiResult.Failure>(throttled).error)
            assertEquals(listOf(HttpMethod.Post), requests)
            now = 2_000
            client.get("/api/merchant/sub-orders")
        }
        assertEquals(listOf(HttpMethod.Post, HttpMethod.Get), requests)
    }

    @Test fun cancellationIsNotPublishedAsAnOrdinaryNetworkFailure() = runBlocking<Unit> {
        assertFailsWith<CancellationException> { safeApiCall<Unit> { throw CancellationException("Local fixture left the screen") } }
    }
    @Test fun localFixtureEntryRequiresBuildLoopbackAndPositiveServerCapability() = runBlocking<Unit> {
        assertTrue(localNativeAuthAllowed("LOCAL_FIXTURE", base))
        for (url in listOf("https://api.sequoservice.com", "http://127.0.0.1.attacker.invalid", "http://user@127.0.0.1", "http://127.0.0.1/?target=external", "http://127.0.0.1:99999"))
            assertFalse(localNativeAuthAllowed("LOCAL_FIXTURE", url))
        assertFalse(localNativeAuthAllowed("PRODUCTION", base)); assertFalse(localNativeAuthAllowed("STAGING", base))
        var calls = 0
        val client = createSequoVendorHttpClient(base, engine = MockEngine { calls++; respond("{}") })
        val ordinary = AuthApiClient(base, client, environment = "PRODUCTION") { "vendor-device" }
        try { assertFalse(ordinary.localDevelopmentAccess().enabled); assertFailsWith<IllegalArgumentException> { ordinary.developmentSession("yawa") }; assertEquals(0, calls) }
        finally { ordinary.close() }
        var posts = 0
        val disabledClient = createSequoVendorHttpClient(base, engine = MockEngine { request ->
            if (request.method == HttpMethod.Post) posts++
            respond("""{"enabled":false,"mode":null,"accounts":[]}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val disabled = AuthApiClient(base, disabledClient, environment = "LOCAL_FIXTURE") { "vendor-device" }
        try { assertFailsWith<IllegalArgumentException> { disabled.developmentSession("yawa") }; assertEquals(0, posts) }
        finally { disabled.close() }
    }
    @Test fun localFixturePersistsVerifiedMerchantAndApplicantSessions() = runBlocking<Unit> {
        val store = Store().apply { session = null }; val tokens = Tokens(); val paths = mutableListOf<String>()
        var foreignResponse = false
        var currentProfile = profile
        val client = createSequoVendorHttpClient(base, engine = MockEngine { request ->
            paths += request.url.encodedPath
            val body = when (request.url.encodedPath) {
                "/api/auth/development-access" -> {
                    assertEquals("SEQUO_VENDOR", request.url.parameters["appSource"])
                    """{"enabled":true,"mode":"LOCAL_FIXTURE","accounts":[{"key":"yawa","label":"Yawa — local test"}]}"""
                }
                "/api/auth/development-session" -> {
                    val raw = (request.body as io.ktor.http.content.TextContent).text
                    assertTrue(raw.contains("\"appSource\":\"SEQUO_VENDOR\"")); assertTrue(raw.contains("\"accountKey\":\"yawa\"")); assertFalse(raw.contains("password"))
                    val sessionProfile = if (foreignResponse) currentProfile.replace("user-a", "user-b") else currentProfile
                    """{"accessToken":"fixture-access","refreshToken":"fixture-refresh","expiresIn":3600,"user":$sessionProfile}"""
                }
                "/api/auth/me" -> {
                    assertEquals("Bearer fixture-access", request.headers[HttpHeaders.Authorization])
                    currentProfile
                }
                "/api/partner-applications/vendor/me" -> {
                    assertEquals("Bearer fixture-access", request.headers[HttpHeaders.Authorization])
                    """{"state":"NEW","contactAvailable":true}"""
                }
                else -> error("Unexpected route")
            }
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val repository = AuthRepository(AuthApiClient(base, client, environment = "LOCAL_FIXTURE") { "vendor-device" }, store, SecureSessionCache(tokens, biometrics))
        try {
            val user = repository.loginWithDevelopmentAccount("yawa")
            assertEquals("user-a", user.id); assertEquals(setOf("merchant-a"), user.authorizedMerchantIds())
            assertEquals("fixture-access", store.session?.accessToken); assertEquals("fixture-refresh", tokens.token)
            assertEquals(listOf("/api/auth/development-access", "/api/auth/development-session", "/api/auth/me"), paths)
            store.clear()
            tokens.clearSession()
            val applicantProfile = """{"id":"user-a","provider":"GOOGLE","status":"ACTIVE","roles":["CUSTOMER"],"merchantScopeIds":[]}"""
            currentProfile = applicantProfile
            val applicant = repository.loginWithDevelopmentAccount("yawa")
            assertTrue(applicant.authorizedMerchantIds().isEmpty())
            assertEquals(applicant, repository.restoreSavedSession())
            assertEquals("NEW", repository.vendorApplication(applicant.id)?.state?.name)

            store.clear()
            tokens.clearSession()
            currentProfile = applicantProfile.replace("ACTIVE", "SUSPENDED")
            assertFailsWith<AuthApiException> { repository.loginWithDevelopmentAccount("yawa") }
            currentProfile = applicantProfile.replace("CUSTOMER", "ADMIN")
            assertFailsWith<AuthApiException> { repository.loginWithDevelopmentAccount("yawa") }
            currentProfile = applicantProfile
            foreignResponse = true
            assertFailsWith<AuthApiException> { repository.loginWithDevelopmentAccount("yawa") }
            assertNull(store.session); assertNull(tokens.token)
        } finally { repository.close() }
    }

}
