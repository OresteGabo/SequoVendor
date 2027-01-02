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
import dev.orestegabo.sequovendor.core.auth.VendorAccessRestore
import dev.orestegabo.sequovendor.core.auth.VendorApplicationCorrection
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationHistoryEvent
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraftStore
import dev.orestegabo.sequovendor.core.auth.VendorApplicationProgress
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocumentKind
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDocumentState
import dev.orestegabo.sequovendor.core.auth.VendorApplicationState
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.core.auth.VendorShopMembership
import dev.orestegabo.sequovendor.core.auth.correctionProgress
import dev.orestegabo.sequovendor.core.auth.authorizedMerchantIds
import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.network.SequoVendorApiException
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorAuthRecoveryTest {
    @Test
    fun applicationUsesTheSignedInAccountAndResumesTheServerRecord() = runBlocking {
        val store = Store(rotatedSession, merchant)
        val draft = VendorApplicationDraft(
            businessName = "Fixture Shop",
            city = "Lomé",
            neighborhood = "Bè",
            acknowledged = true,
            firstName = "  Anne Marie  ",
            lastName = "  de Sousa  ",
        )
        val repository = repository(store, Tokens(rotatedSession.refreshToken), MockEngine { request ->
            assertEquals("/api/partner-applications/vendor/me", request.url.encodedPath)
            assertEquals("2", request.url.parameters["reviewVersion"])
            assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
            if (request.method == HttpMethod.Post) {
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                assertEquals(
                    setOf(
                        "displayName", "firstName", "lastName", "businessName", "city", "neighborhood",
                        "acknowledged", "applicationVersion", "documentsRequired",
                    ),
                    body.keys,
                )
                assertEquals("Anne Marie de Sousa", body.getValue("displayName").jsonPrimitive.content)
                assertEquals("Anne Marie", body.getValue("firstName").jsonPrimitive.content)
                assertEquals("de Sousa", body.getValue("lastName").jsonPrimitive.content)
                assertEquals("true", body.getValue("documentsRequired").jsonPrimitive.content)
                assertEquals("2", body.getValue("applicationVersion").jsonPrimitive.content)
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
    fun applicantUploadsPrivateEvidenceAgainstTheCurrentDocumentRevision() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
        val revision = "original-revision"
        val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte())
        var uploads = 0
        val repository = repository(Store(rotatedSession, applicant), Tokens(rotatedSession.refreshToken), MockEngine { request ->
            assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
            val post = request.method == HttpMethod.Post
            if (post) {
                uploads++
                assertEquals("/api/partner-applications/vendor/me/documents/IDENTITY_PHOTO", request.url.encodedPath)
                val multipart = assertIs<OutgoingContent.ReadChannelContent>(request.body)
                assertTrue(multipart.contentType.toString().startsWith("multipart/form-data;"))
                request.headers[HttpHeaders.ContentType]?.let {
                    assertEquals(multipart.contentType.toString(), it)
                }
                val bytes = multipart.readFrom().readRemaining().readByteArray()
                val contents = bytes.decodeToString()
                assertTrue(bytes.toList().windowed(jpeg.size).contains(jpeg.toList()))
                assertTrue(contents.contains("name=attachment") || contents.contains("name=\"attachment\""))
                assertTrue(contents.contains("filename=\"document.jpg\""))
                assertTrue(contents.contains("Content-Type: image/jpeg", ignoreCase = true))
                assertTrue(contents.contains("name=expectedDocumentRevision") || contents.contains("name=\"expectedDocumentRevision\""))
                assertTrue(contents.contains(revision))
            } else {
                assertEquals("/api/partner-applications/vendor/me", request.url.encodedPath)
            }
            val document = if (post) {
                """{"kind":"IDENTITY_PHOTO","state":"RECEIVED","revision":"new-revision"}"""
            } else {
                """{"kind":"IDENTITY_PHOTO","state":"REPLACEMENT_REQUESTED","revision":"$revision","replacementReason":"Blurry"}"""
            }
            respond(
                """{"state":"PENDING","contactAvailable":true,"documentReview":{"required":true,"documents":[$document]}}""",
                headers = jsonHeaders,
            )
        })

        try {
            val document = assertNotNull(repository.vendorApplication(applicant.id)?.documentReview).documents.single()
            assertEquals(VendorApplicationDocumentKind.IDENTITY_PHOTO, document.kind)
            assertEquals(VendorApplicationDocumentState.REPLACEMENT_REQUESTED, document.state)
            assertEquals("Blurry", document.replacementReason)
            assertTrue(document.acceptsPhoto)
            assertNull(repository.uploadVendorApplicationDocument("previous-account", document, jpeg) {})
            val received = assertNotNull(repository.uploadVendorApplicationDocument(applicant.id, document, jpeg) {})
            val receipt = assertNotNull(received.documentReview).documents.single()
            assertEquals(VendorApplicationDocumentState.RECEIVED, receipt.state)
            assertEquals("new-revision", receipt.revision)
            assertEquals(1, uploads)
        } finally {
            repository.close()
        }
    }

    @Test
    fun applicationRetryAfterALostResponseUsesTheSameBodyAndRecoversOneApplication() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
        val authStore = Store(rotatedSession, applicant)
        val localStorage = InMemoryVendorCatalogDraftStore()
        val draft = VendorApplicationDraft(
            "Fixture Applicant", "Fixture Shop", "Lomé", "Bè", "Next to the market",
            acknowledged = true, shopRole = "OWNER", categories = listOf("FASHION"),
            latitude = 6.14, longitude = 1.21,
        )
        var savedApplication: String? = null
        var acceptedBody: String? = null
        var posts = 0
        var disconnected = false
        val repository = repository(authStore, Tokens(rotatedSession.refreshToken), MockEngine { request ->
            assertEquals("/api/partner-applications/vendor/me", request.url.encodedPath)
            assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
            if (request.method == HttpMethod.Post) {
                posts++
                val body = (request.body as TextContent).text
                if (savedApplication == null) {
                    acceptedBody = body
                    savedApplication = "fixture-application"
                    disconnected = true
                    throw IOException("Synthetic connection failure after saving the application")
                }
                assertEquals(acceptedBody, body)
                val fields = Json.parseToJsonElement(body).jsonObject
                assertEquals("2", fields.getValue("applicationVersion").jsonPrimitive.content)
                assertEquals("OWNER", fields.getValue("shopRole").jsonPrimitive.content)
                assertEquals(Json.parseToJsonElement("""["FASHION"]"""), fields.getValue("categories"))
                assertEquals("6.14", fields.getValue("latitude").jsonPrimitive.content)
                assertEquals("1.21", fields.getValue("longitude").jsonPrimitive.content)
            }
            if (disconnected) throw IOException("Synthetic connection still unavailable")
            respond(
                """{"state":"PENDING","applicationId":"$savedApplication","contactAvailable":true,"accountEmail":"applicant@example.test"}""",
                headers = jsonHeaders,
            )
        })

        try {
            VendorApplicationDraftStore(localStorage, applicant.id, baseUrl).save(VendorApplicationProgress(draft))
            assertFailsWith<IOException> { repository.submitVendorApplication(applicant.id, draft) }
            disconnected = false
            val reopened = VendorApplicationDraftStore(localStorage, applicant.id, baseUrl)
            val receipt = assertNotNull(repository.submitVendorApplication(applicant.id, assertNotNull(reopened.load()).draft))
            assertEquals(2, posts)
            assertEquals("fixture-application", receipt.applicationId)
            assertEquals("applicant@example.test", receipt.accountEmail)
            assertEquals(receipt, repository.vendorApplication(applicant.id))
            reopened.clearAfterSubmission()
            assertNull(VendorApplicationDraftStore(localStorage, applicant.id, baseUrl).load())
        } finally {
            repository.close()
        }
    }

    @Test
    fun applicationChecksForItsReceiptWhenTheSubmissionResponseIsLost() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
        val requests = mutableListOf<HttpMethod>()
        val repository = repository(Store(rotatedSession, applicant), Tokens(rotatedSession.refreshToken), MockEngine { request ->
            requests += request.method
            if (request.method == HttpMethod.Post) throw IOException("Synthetic lost response")
            respond("""{"state":"PENDING","applicationId":"fixture-application","contactAvailable":true}""", headers = jsonHeaders)
        })

        try {
            val draft = VendorApplicationDraft("Fixture Applicant", "Shop", "Lomé", "Bè", acknowledged = true)
            val recovered = assertNotNull(repository.submitVendorApplication(applicant.id, draft))
            assertEquals("fixture-application", recovered.applicationId)
            assertEquals(listOf(HttpMethod.Post, HttpMethod.Get), requests)
        } finally {
            repository.close()
        }
    }

    @Test
    fun actionNeededUsesPublicHistoryAndAnOlderDraftCanBeCorrected() = runBlocking {
        val repository = repository(Store(rotatedSession, merchant), Tokens(rotatedSession.refreshToken), MockEngine { request ->
            assertEquals("/api/partner-applications/vendor/me", request.url.encodedPath)
            assertEquals("2", request.url.parameters["reviewVersion"])
            respond(
                """{
                  "state":"ACTION_NEEDED","applicationId":"fixture-application","contactAvailable":true,
                  "updatedAt":"2026-12-18T10:00:00Z","requestedSections":["PICKUP"],"applicantMessage":"Please add directions.",
                  "draft":{"displayName":"Fixture Applicant","businessName":"Fixture Shop","categories":null},
                  "history":[{"type":"CHANGES_REQUESTED","occurredAt":"2026-12-18T10:00:00Z","message":"Please add directions.",
                              "sections":["PICKUP"],"internalReason":"Private note"}]
                }""",
                headers = jsonHeaders,
            )
        })
        try {
            val current = assertNotNull(repository.vendorApplication(merchant.id))
            assertEquals(VendorApplicationState.ACTION_NEEDED, current.state)
            assertEquals("Please add directions.", current.applicantMessage)
            assertEquals(VendorApplicationHistoryEvent.CHANGES_REQUESTED, current.history.single().type)
            assertEquals(listOf(VendorApplicationStep.PICKUP), current.history.single().sections)
            val progress = assertNotNull(current.correctionProgress())
            assertEquals(VendorApplicationStep.PICKUP, progress.step)
            assertTrue(progress.paused)
            assertTrue(progress.draft.categories.isEmpty())
            assertEquals(VendorApplicationCorrection("fixture-application", "2026-12-18T10:00:00Z"), progress.correction)
        } finally {
            repository.close()
        }
    }

    @Test
    fun resubmitPreservesTheConfirmedPayloadAndKeyForRetryAndChecksForACommittedRevision() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
        val correction = VendorApplicationCorrection("fixture-application", "2026-12-18T10:00:00Z", "fixture-correction")
        val draft = VendorApplicationDraft(
            displayName = "Fixture Applicant",
            city = "Lomé",
            neighborhood = "Bè",
            acknowledged = true,
        )
        val local = InMemoryVendorCatalogDraftStore()
        val accepted = mutableListOf<String>()
        val repository = repository(Store(rotatedSession, applicant), Tokens(rotatedSession.refreshToken), MockEngine { request ->
            when (request.method) {
                HttpMethod.Post -> {
                    assertEquals("/api/partner-applications/vendor/me/resubmit", request.url.encodedPath)
                    val raw = (request.body as TextContent).text
                    val fields = Json.parseToJsonElement(raw).jsonObject
                    assertEquals(draft.displayName, fields.getValue("displayName").jsonPrimitive.content)
                    assertTrue("firstName" !in fields)
                    assertTrue("lastName" !in fields)
                    assertEquals("Lomé", fields.getValue("city").jsonPrimitive.content)
                    assertEquals("Bè", fields.getValue("neighborhood").jsonPrimitive.content)
                    assertEquals("true", fields.getValue("acknowledged").jsonPrimitive.content)
                    assertEquals(correction.idempotencyKey, fields.getValue("idempotencyKey").jsonPrimitive.content)
                    assertEquals(correction.expectedUpdatedAt, fields.getValue("expectedApplicationUpdatedAt").jsonPrimitive.content)
                    assertTrue("draft" !in fields)
                    accepted += raw
                    throw IOException("Synthetic dropped response")
                }
                HttpMethod.Get -> {
                    assertEquals("/api/partner-applications/vendor/me", request.url.encodedPath)
                    if (accepted.size == 1) respond(
                        """{"state":"ACTION_NEEDED","applicationId":"fixture-application","contactAvailable":true,
                              "updatedAt":"2026-12-18T10:00:00Z"}""", headers = jsonHeaders,
                    ) else respond(
                        """{"state":"PENDING","applicationId":"fixture-application","contactAvailable":true,
                              "updatedAt":"2026-12-18T10:30:00Z"}""", headers = jsonHeaders,
                    )
                }
                else -> error("Unexpected request")
            }
        })
        try {
            VendorApplicationDraftStore(local, applicant.id, baseUrl).save(VendorApplicationProgress(
                draft, step = VendorApplicationStep.REVIEW, correction = correction,
            ))
            assertNull(repository.resubmitVendorApplication("another-account", draft, correction))
            assertFailsWith<IOException> { repository.resubmitVendorApplication(applicant.id, draft, correction) }
            val restored = assertNotNull(VendorApplicationDraftStore(local, applicant.id, baseUrl).load())
            val current = assertNotNull(repository.resubmitVendorApplication(applicant.id, restored.draft, assertNotNull(restored.correction)))
            assertEquals(VendorApplicationState.PENDING, current.state)
            assertEquals(2, accepted.size)
            assertEquals(accepted.first(), accepted.last())
        } finally {
            repository.close()
        }
    }

    @Test
    fun coldApprovalResumeRetainsApplicantContextBeforeSameAccountReauthentication() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet(), merchantMemberships = emptyList())
        val approvedMerchant = merchant.copy(
            roles = setOf("CUSTOMER", "MERCHANT_OWNER"),
            merchantMemberships = listOf(VendorShopMembership("shop", "Fixture Shop", setOf("MERCHANT_OWNER"))),
        )
        val store = Store(expiredSession, applicant)
        val tokens = Tokens(expiredSession.refreshToken)
        val requests = mutableListOf<String>()
        val repository = repository(store, tokens, MockEngine { request ->
            val path = request.url.encodedPath
            val authorization = request.headers[HttpHeaders.Authorization]
            requests += path
            when (path) {
                "/api/auth/refresh" -> respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                "/api/auth/social/GOOGLE" -> respond(rotatedJson, headers = jsonHeaders)
                "/api/auth/me" -> if (authorization == "Bearer ${rotatedSession.accessToken}") {
                    respond(Json.encodeToString(approvedMerchant), headers = jsonHeaders)
                } else {
                    assertEquals("Bearer ${expiredSession.accessToken}", authorization)
                    respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                }
                "/api/partner-applications/vendor/me" -> {
                    assertEquals("Bearer ${rotatedSession.accessToken}", authorization)
                    respond("""{"state":"APPROVED","contactAvailable":true,"approvedMerchantId":"shop","businessName":"Fixture Shop","area":"Lomé · Bè"}""", headers = jsonHeaders)
                }
                else -> error("Unexpected route $path")
            }
        })

        try {
            val reconnect = assertIs<VendorAccessRestore.ReauthenticationRequired>(repository.restoreVendorAccess())
            assertTrue(reconnect.wasApplicant)
            assertNull(store.saved)
            assertNull(store.remembered)
            assertNull(tokens.saved)
            assertEquals(VendorAccessRestore.NoSession, repository.restoreVendorAccess())
            assertEquals(listOf("/api/auth/me", "/api/auth/refresh"), requests)

            repository.loginWithGoogle("fixture-google-credential")
            val verified = assertIs<VendorAccessRestore.Verified>(repository.restoreVendorAccess()).session
            assertEquals(applicant.id, verified.user.id)
            assertEquals(setOf("shop"), verified.user.authorizedMerchantIds())
            assertEquals(rotatedSession.accessToken, verified.accessToken)
            assertEquals(rotatedSession, store.saved)
            assertEquals(rotatedSession.refreshToken, tokens.saved)
            val application = assertNotNull(repository.vendorApplication(applicant.id))
            assertEquals(VendorApplicationState.APPROVED, application.state)
            assertEquals("shop", application.approvedMerchantId)
            assertEquals("Fixture Shop", application.businessName)
            assertEquals("Lomé · Bè", application.area)
        } finally {
            repository.close()
        }
    }

    @Test
    fun repeatedUnauthorizedApplicationReadClearsStoresAfterAValidProfileRead() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
        val store = Store(rotatedSession, applicant)
        val tokens = Tokens(rotatedSession.refreshToken)
        val requests = mutableListOf<String>()
        val repository = repository(store, tokens, MockEngine { request ->
            val path = request.url.encodedPath
            requests += path
            assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
            when (path) {
                "/api/auth/me" -> respond(Json.encodeToString(applicant), headers = jsonHeaders)
                "/api/partner-applications/vendor/me" -> respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                else -> error("Unexpected route $path")
            }
        })

        try {
            assertNull(repository.vendorApplication(applicant.id))
            assertNull(store.saved)
            assertNull(store.remembered)
            assertNull(tokens.saved)
            assertEquals(listOf("/api/partner-applications/vendor/me", "/api/auth/me", "/api/partner-applications/vendor/me"), requests)
        } finally {
            repository.close()
        }
    }

    @Test
    fun temporaryApplicationFailureAfterAValidProfileReadPreservesTheSessionForRetry() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
        val store = Store(rotatedSession, applicant)
        val tokens = Tokens(rotatedSession.refreshToken)
        var applicationRequests = 0
        val repository = repository(store, tokens, MockEngine { request ->
            when (val path = request.url.encodedPath) {
                "/api/auth/me" -> respond(Json.encodeToString(applicant), headers = jsonHeaders)
                "/api/partner-applications/vendor/me" -> when (++applicationRequests) {
                    1 -> respond("{}", HttpStatusCode.Unauthorized, jsonHeaders)
                    2 -> respond("{}", HttpStatusCode.ServiceUnavailable, jsonHeaders)
                    else -> respond("""{"state":"PENDING","applicationId":"fixture-application","contactAvailable":true}""", headers = jsonHeaders)
                }
                else -> error("Unexpected route $path")
            }
        })

        try {
            val failure = assertFailsWith<SequoVendorApiException> { repository.vendorApplication(applicant.id) }
            assertEquals(503, failure.statusCode)
            assertEquals(rotatedSession, store.saved)
            assertEquals(applicant, store.remembered)
            assertEquals(rotatedSession.refreshToken, tokens.saved)
            assertEquals(VendorApplicationState.PENDING, repository.vendorApplication(applicant.id)?.state)
            assertEquals(3, applicationRequests)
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
                    assertEquals(setOf("token", "challengeId", "device", "authorizationCode"), body.keys)
                    assertEquals("fixture-apple-credential", body.getValue("token").jsonPrimitive.content)
                    assertEquals("fixture-apple-authorization-code", body.getValue("authorizationCode").jsonPrimitive.content)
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
            assertEquals(
                rotatedSession,
                repository.loginWithApple("fixture-apple-credential", challenge.challengeId, "fixture-apple-authorization-code"),
            )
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
    fun onlyExplicitSuspensionErrorsShowTheSupportScreen() = runBlocking {
        var responseBody = """{"code":"account_suspended"}"""
        val repository = repository(Store(), Tokens(), MockEngine { request ->
            assertTrue(request.url.encodedPath in setOf("/api/auth/social/APPLE", "/api/auth/social/GOOGLE"))
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals(false, "authorizationCode" in body)
            respond(responseBody, HttpStatusCode.Forbidden, jsonHeaders)
        })

        try {
            val google = assertFailsWith<AuthApiException> {
                repository.loginWithGoogle("fixture-google-credential")
            }
            assertEquals(AuthUserMessage.AccountSuspended, google.userMessage)
            val apple = assertFailsWith<AuthApiException> {
                repository.loginWithApple("fixture-apple-credential", "fixture-challenge")
            }
            assertEquals(AuthUserMessage.AccountSuspended, apple.userMessage)

            responseBody = """{"code":"access_denied"}"""
            val unrelatedForbidden = assertFailsWith<AuthApiException> {
                repository.loginWithApple("fixture-apple-credential", "fixture-challenge")
            }
            assertEquals(AuthUserMessage.SocialSignInUnavailable, unrelatedForbidden.userMessage)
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

    @Test
    fun accountDeletionUsesRefreshedAccountCredentialsAndKeepsTheServerReceipt() = runBlocking {
        val store = Store(expiredSession, merchant)
        val requests = mutableListOf<String>()
        val repository = repository(store, Tokens(expiredSession.refreshToken), MockEngine { request ->
            val route = request.url.encodedPath
            requests += route
            when (route) {
                "/api/auth/me" -> {
                    if (request.headers[HttpHeaders.Authorization] == "Bearer ${expiredSession.accessToken}") {
                        respond("", HttpStatusCode.Unauthorized)
                    } else {
                        respond(Json.encodeToString(merchant), headers = jsonHeaders)
                    }
                }
                "/api/auth/refresh" -> respond(rotatedJson, headers = jsonHeaders)
                "/api/account/deletion-requests" -> {
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("Bearer ${rotatedSession.accessToken}", request.headers[HttpHeaders.Authorization])
                    val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    assertEquals(setOf("confirmation"), body.keys)
                    assertEquals("DELETE_MY_ACCOUNT", body.getValue("confirmation").jsonPrimitive.content)
                    respond(
                        """{"id":"receipt-123","userId":"merchant-user","status":"REQUESTED","requestedAt":"2026-12-31T12:00:00Z","accessRevocationDeferred":true}""",
                        headers = jsonHeaders,
                    )
                }
                else -> error("Unexpected API route")
            }
        })

        try {
            assertNull(repository.requestAccountDeletion("previous-account"))
            assertTrue(requests.isEmpty())
            val receipt = assertNotNull(repository.requestAccountDeletion(merchant.id))
            assertEquals("receipt-123", receipt.id)
            assertTrue(receipt.accessRevocationDeferred)
            assertEquals(rotatedSession, store.saved)
            assertEquals(
                listOf("/api/auth/me", "/api/auth/refresh", "/api/auth/me", "/api/account/deletion-requests"),
                requests,
            )
        } finally {
            repository.close()
        }
    }

    @Test
    fun accountDeletionDoesNotResendAfterUnconfirmedResponse() = runBlocking {
        val applicant = merchant.copy(roles = setOf("CUSTOMER"), merchantScopeIds = emptySet())
        val store = Store(rotatedSession, applicant)
        var requests = 0
        val repository = repository(store, Tokens(rotatedSession.refreshToken), MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/auth/me" -> respond(Json.encodeToString(applicant), headers = jsonHeaders)
                "/api/account/deletion-requests" -> {
                    requests++
                    respond("", HttpStatusCode.ServiceUnavailable)
                }
                else -> error("Unexpected API route")
            }
        })

        try {
            val failure = assertFailsWith<SequoVendorApiException> {
                repository.requestAccountDeletion(applicant.id)
            }
            assertEquals(503, failure.statusCode)
            assertEquals(1, requests)
            assertEquals(rotatedSession, store.saved)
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
