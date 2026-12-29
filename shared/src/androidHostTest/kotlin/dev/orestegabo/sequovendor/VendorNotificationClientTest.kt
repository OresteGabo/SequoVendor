package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.VendorWorkspaceKey
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.core.notifications.FakeVendorNotificationsRepository
import dev.orestegabo.sequovendor.core.notifications.NetworkVendorNotificationsRepository
import dev.orestegabo.sequovendor.core.notifications.NotificationsApiClient
import dev.orestegabo.sequovendor.core.notifications.VendorPushActions
import dev.orestegabo.sequovendor.core.notifications.VendorPushBridge
import dev.orestegabo.sequovendor.core.notifications.loadInboxSnapshot
import dev.orestegabo.sequovendor.core.notifications.negotiationLinkFor
import dev.orestegabo.sequovendor.core.notifications.orderLinkFor
import dev.orestegabo.sequovendor.model.DemoVendorData
import dev.orestegabo.sequovendor.model.VendorNotification
import dev.orestegabo.sequovendor.model.VendorNotificationEventType
import dev.orestegabo.sequovendor.model.VendorNotificationPreference
import dev.orestegabo.sequovendor.model.VendorNotificationPreferenceEventType
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorNotificationClientTest {
    private val origin = "http://127.0.0.1:1"
    private val workspace = VendorWorkspaceKey("vendor-fixture", "current-shop", localMode = false)
    private fun message(
        family: String = "SEQUO_MERCHANT",
        userId: String = workspace.userId,
        merchantId: String = workspace.merchantId,
        action: String = "sequo://merchant/sub-orders/current-order",
        eventType: String = "ORDER_CREATED",
    ) = """
        {"id":"server-message","eventId":"event-fixture","recipientUserId":"$userId","merchantId":"$merchantId",
         "appFamily":"$family","eventType":"$eventType","severity":"INFO",
         "title":"Server order","body":"A server notification","actionUrl":"$action","createdAt":"2026-11-08T10:00:00Z"}
    """.trimIndent()

    @Test
    fun emptyServerInboxStaysEmptyAndARejectedReadClearsServerRowsUntilRetry() = runBlocking<Unit> {
        var status = HttpStatusCode.OK
        var body = "[]"
        val client = createSequoVendorHttpClient(origin, accessTokenProvider = { "fixture-vendor" }, engine = MockEngine { request ->
            assertEquals("/api/notifications/inbox", request.url.encodedPath)
            assertEquals("Bearer fixture-vendor", request.headers[HttpHeaders.Authorization])
            assertEquals(workspace.merchantId, request.url.parameters["merchantId"])
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val repository = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace))
        try {
            val empty = repository.loadInboxSnapshot()
            assertTrue(empty.notifications.isEmpty())
            assertFalse(empty.isOffline)
            body = "[${message()}]"
            assertEquals(listOf("server-message"), repository.loadInboxSnapshot().notifications.map { it.id })
            for (failure in listOf(HttpStatusCode.ServiceUnavailable, HttpStatusCode.Unauthorized)) {
                status = failure
                body = "{}"
                val rejected = repository.loadInboxSnapshot()
                assertTrue(rejected.notifications.isEmpty())
                assertTrue(rejected.isOffline)
            }
            status = HttpStatusCode.OK
            body = "[${message()}]"
            val recovered = repository.loadInboxSnapshot()
            assertEquals(listOf("server-message"), recovered.notifications.map { it.id })
            assertFalse(recovered.isOffline)
        } finally { client.close() }
    }

    @Test
    fun previousShopPreviousAccountAndCustomerFamilyCannotSupplyMerchantInboxOrOrderLink() = runBlocking<Unit> {
        val client = createSequoVendorHttpClient(origin, engine = MockEngine {
            val oldRows = listOf(message("SEQUO_CUSTOMER"), message(merchantId = "previous-shop"), message(userId = "previous-user"))
            respond((oldRows + message()).joinToString(",", "[", "]"), HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val snapshot = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace)).loadInboxSnapshot()
            val current = snapshot.notifications.single()
            assertEquals("current-order", current.orderLinkFor(workspace))
            assertNull(current.orderLinkFor(workspace.copy(merchantId = "previous-shop")))
            assertNull(current.orderLinkFor(workspace.copy(userId = "previous-user")))
            for (unsupported in listOf(
                "sequo://orders/current-order", "https://example.invalid/merchant/sub-orders/current-order",
                "sequo://merchant/sub-orders/../current-order", "sequo://merchant/sub-orders/current-order?merchantId=previous-shop",
                "sequo://merchant/sub-orders/current-order%2Fprevious-order",
            )) assertNull(current.copy(actionUrl = unsupported).orderLinkFor(workspace))
            assertFalse(snapshot.isOffline)
        } finally { client.close() }
    }

    @Test
    fun reclassificationIsReadAsACatalogNoticeInTheMerchantInbox() = runBlocking<Unit> {
        val client = createSequoVendorHttpClient(origin, engine = MockEngine { request ->
            assertEquals(workspace.merchantId, request.url.parameters["merchantId"])
            respond(
                """[{"id":"catalog-notice","eventId":"catalog-change","recipientUserId":"${workspace.userId}",
                    "merchantId":"${workspace.merchantId}","appFamily":"SEQUO_MERCHANT",
                    "eventType":"MERCHANT_PRODUCT_RECLASSIFIED","severity":"INFO",
                    "title":"Catégorie de produit mise à jour","body":"La catégorie de votre tissu a été corrigée.",
                    "actionUrl":null,"createdAt":"2026-11-08T10:00:00Z"}]""".trimIndent(),
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"),
            )
        })
        try {
            val inbox = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace)).loadInboxSnapshot()
            val notice = inbox.notifications.single()
            assertEquals(VendorNotificationEventType.MERCHANT_PRODUCT_RECLASSIFIED, notice.eventType)
            assertEquals("Catégorie de produit mise à jour", notice.title)
            assertEquals("La catégorie de votre tissu a été corrigée.", notice.body)
            assertNull(notice.orderLinkFor(workspace))
            assertNull(notice.negotiationLinkFor(workspace))
            assertFalse(inbox.isOffline)
        } finally { client.close() }
    }

    @Test
    fun inboxMutationsAreShopScopedAndPreferencesRemainAccountScoped() = runBlocking<Unit> {
        val client = createSequoVendorHttpClient(origin, engine = MockEngine { request ->
            val body = when (request.url.encodedPath) {
                "/api/notifications/inbox/server-message/read" -> {
                    assertEquals(workspace.merchantId, request.url.parameters["merchantId"])
                    message(merchantId = "previous-shop")
                }
                "/api/notifications/preferences/SEQUO_MERCHANT/effective" -> {
                    assertNull(request.url.parameters["merchantId"])
                    """{"appFamily":"SEQUO_MERCHANT","eventType":"ORDER_CREATED"}"""
                }
                else -> error("Unexpected route")
            }
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val notifications = NotificationsApiClient(origin, client, workspace)
            assertFailsWith<IllegalStateException> { notifications.markRead("server-message") }
            assertEquals("SEQUO_MERCHANT", notifications.effectivePreference("ORDER_CREATED").appFamily)
        } finally { client.close() }
    }

    @Test
    fun savingMutedAlertsSendsEveryPreferenceBooleanAsAccountScopedJson() = runBlocking<Unit> {
        val client = createSequoVendorHttpClient(origin, engine = MockEngine { request ->
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("/api/notifications/preferences/SEQUO_MERCHANT", request.url.encodedPath)
            assertNull(request.url.parameters["merchantId"])
            val body = request.body as TextContent
            assertEquals("application", body.contentType.contentType)
            assertEquals("json", body.contentType.contentSubtype)
            val values = Json.parseToJsonElement(body.text).jsonObject
            assertEquals(JsonPrimitive("ALL"), values["eventType"])
            assertEquals(JsonPrimitive(false), values["pushEnabled"])
            assertEquals(JsonPrimitive(true), values["inAppEnabled"])
            assertEquals(JsonPrimitive(false), values["smsEnabled"])
            respond(body.text, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val saved = NotificationsApiClient(origin, client, workspace).savePreference(
                VendorNotificationPreference(pushEnabled = false, inAppEnabled = true, smsEnabled = false),
            )
            assertFalse(saved.pushEnabled)
            assertTrue(saved.inAppEnabled)
            assertFalse(saved.smsEnabled)
        } finally { client.close() }
    }

    @Test
    fun afterPreferenceServiceRecoveryOrderOverridePersistsWithoutEditingAccountDefaults() = runBlocking<Unit> {
        val scope = VendorNotificationPreferenceEventType.ORDER_CREATED
        val route = "/api/notifications/preferences/SEQUO_MERCHANT"
        var backendAvailable = false
        var persisted = """{"appFamily":"SEQUO_MERCHANT","eventType":"ORDER_CREATED","pushEnabled":true,
            "quietHoursStart":"20:00","quietHoursEnd":"08:00"}"""
        var saves = 0
        val client = createSequoVendorHttpClient(origin, engine = MockEngine { request ->
            assertNull(request.url.parameters["merchantId"])
            if (!backendAvailable) {
                respond("{}", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                when (request.method) {
                    HttpMethod.Get -> {
                        assertEquals("$route/effective", request.url.encodedPath)
                        assertEquals(scope.name, request.url.parameters["eventType"])
                    }
                    HttpMethod.Put -> {
                        assertEquals(route, request.url.encodedPath)
                        val body = (request.body as TextContent).text
                        val values = Json.parseToJsonElement(body).jsonObject
                        assertEquals(JsonPrimitive(scope.name), values["eventType"])
                        assertEquals(JsonPrimitive(false), values["pushEnabled"])
                        assertEquals(JsonPrimitive("20:00"), values["quietHoursStart"])
                        assertEquals(JsonPrimitive("08:00"), values["quietHoursEnd"])
                        persisted = body
                        saves++
                    }
                    else -> error("Unexpected preference operation")
                }
                respond(persisted, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        })
        try {
            val repository = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace))
            assertEquals(ApiFailureKind.ServerUnavailable, assertIs<ApiResult.Failure>(repository.effectivePreference(scope)).error.kind)
            backendAvailable = true
            val preference = assertIs<ApiResult.Success<VendorNotificationPreference>>(repository.effectivePreference(scope)).value
            assertEquals(scope, preference.eventType)
            val saved = assertIs<ApiResult.Success<VendorNotificationPreference>>(
                repository.savePreference(preference.copy(pushEnabled = false)),
            ).value
            val reopened = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace))
            assertEquals(saved, assertIs<ApiResult.Success<VendorNotificationPreference>>(reopened.effectivePreference(scope)).value)
            assertEquals(1, saves)
        } finally { client.close() }
    }

    @Test
    fun readsAndWritesRejectPreferenceResponsesForAnotherFamilyOrEvent() = runBlocking<Unit> {
        val client = createSequoVendorHttpClient(origin, engine = MockEngine { request ->
            val wrongScope = when (request.method) {
                HttpMethod.Get -> """{"appFamily":"SEQUO_CUSTOMER","eventType":"ORDER_CREATED"}"""
                HttpMethod.Put -> """{"appFamily":"SEQUO_MERCHANT","eventType":"ALL"}"""
                else -> error("Unexpected preference operation")
            }
            respond(wrongScope, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val scope = VendorNotificationPreferenceEventType.ORDER_CREATED
            val repository = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace))
            assertIs<ApiResult.Failure>(repository.effectivePreference(scope))
            assertIs<ApiResult.Failure>(repository.savePreference(VendorNotificationPreference(eventType = scope)))
        } finally { client.close() }
    }

    @Test
    fun pushRegistrationSendsExplicitMerchantFamilyAndRevokesTheSameDevice() = runBlocking<Unit> {
        var registerAttempts = 0
        val client = createSequoVendorHttpClient(origin, engine = MockEngine { request ->
            when (request.method) {
                HttpMethod.Post -> {
                    registerAttempts++
                    assertEquals("/api/notifications/devices/fcm", request.url.encodedPath)
                    val body = request.body as TextContent
                    assertEquals("application/json", body.contentType.toString())
                    val values = Json.parseToJsonElement(body.text).jsonObject
                    assertEquals(JsonPrimitive("SEQUO_MERCHANT"), values["appFamily"])
                    assertEquals(JsonPrimitive("device-fixture"), values["deviceId"])
                    assertEquals(JsonPrimitive("IOS"), values["platform"])
                    assertEquals(JsonPrimitive("fr"), values["locale"])
                    assertEquals(JsonPrimitive("Africa/Lome"), values["timezone"])
                    val expected = if (registerAttempts == 1) "fixture-initial-" else "fixture-rotated-"
                    assertTrue(values["fcmToken"].toString().contains(expected))
                    respond(
                        """{"id":"device-row","deviceId":"device-fixture","appFamily":"SEQUO_MERCHANT","platform":"IOS","status":"ACTIVE"}""",
                        HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
                HttpMethod.Delete -> {
                    assertEquals("/api/notifications/devices/SEQUO_MERCHANT/device-fixture", request.url.encodedPath)
                    respond("", HttpStatusCode.NoContent)
                }
                else -> error("Unexpected route")
            }
        })
        try {
            val repository = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace))
            val stub = "-".repeat(32)
            assertIs<ApiResult.Success<Unit>>(repository.registerFcmToken("device-fixture", "fixture-initial-$stub", "IOS", "fr", "Africa/Lome"))
            assertIs<ApiResult.Success<Unit>>(repository.registerFcmToken("device-fixture", "fixture-rotated-$stub", "IOS", "fr", "Africa/Lome"))
            assertIs<ApiResult.Success<Unit>>(repository.revokeDevice("device-fixture"))
            assertEquals(2, registerAttempts)
        } finally { client.close() }
    }

    @Test
    fun tappedInboxReadMustMatchTheSignedInRecipientShopAndFamily() = runBlocking<Unit> {
        var status = HttpStatusCode.OK
        var body = message()
        var reads = 0
        val client = createSequoVendorHttpClient(origin, engine = MockEngine { request ->
            reads++
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/notifications/inbox/server-message", request.url.encodedPath)
            assertEquals(workspace.merchantId, request.url.parameters["merchantId"])
            assertEquals("SEQUO_MERCHANT", request.url.parameters["appFamily"])
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val repository = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace))
            val matching = assertIs<ApiResult.Success<VendorNotification>>(repository.notification("server-message"))
            assertEquals("current-order", matching.value.orderLinkFor(workspace))
            for (foreign in listOf(message("SEQUO_CUSTOMER"), message(merchantId = "other-shop"), message(userId = "other-user"))) {
                body = foreign
                assertIs<ApiResult.Failure>(repository.notification("server-message"))
            }
            for ((rejected, kind) in listOf(
                HttpStatusCode.Unauthorized to ApiFailureKind.SessionExpired,
                HttpStatusCode.Forbidden to ApiFailureKind.PermissionDenied,
                HttpStatusCode.NotFound to ApiFailureKind.NotFound,
                HttpStatusCode.ServiceUnavailable to ApiFailureKind.ServerUnavailable,
            )) {
                status = rejected
                assertEquals(kind, assertIs<ApiResult.Failure>(repository.notification("server-message")).error.kind)
            }
            assertIs<ApiResult.Failure>(repository.notification("../other-shop"))
            assertEquals(8, reads)
        } finally { client.close() }
    }

    @Test
    fun nativeEnvelopeHoldsColdTapAndDeduplicatesWithoutAcceptingArbitraryLinks() {
        try {
            VendorPushBridge.receiveTap("SEQUO_CUSTOMER", "fixture-cold-tap")
            VendorPushBridge.receiveTap("SEQUO_MERCHANT", "sequo://merchant/sub-orders/fixture-cold-tap")
            assertNull(VendorPushBridge.notifications.value.pendingTap)
            VendorPushBridge.receiveTap("SEQUO_MERCHANT", "fixture-cold-tap")
            assertEquals("fixture-cold-tap", VendorPushBridge.notifications.value.pendingTap)
            VendorPushBridge.setSessionEligible(true)
            assertEquals("fixture-cold-tap", VendorPushBridge.notifications.value.pendingTap)
            VendorPushBridge.finishTap("fixture-cold-tap")
            VendorPushBridge.receiveTap("SEQUO_MERCHANT", "fixture-cold-tap")
            assertNull(VendorPushBridge.notifications.value.pendingTap)
            VendorPushBridge.receiveTap("SEQUO_MERCHANT", "fixture-signout-tap")
            VendorPushBridge.setSessionEligible(false)
            assertNull(VendorPushBridge.notifications.value.pendingTap)
        } finally { VendorPushBridge.setSessionEligible(false) }

        val actions = VendorPushActions().deliver("first").deliver("second")
        assertEquals(actions, actions.deliver("first"))
        assertEquals("second", VendorPushActions().tap("first").tap("second").finishTap("first").pendingTap)
    }

    @Test
    fun notificationOpensOnlyAValidNegotiationLinkForItsRecipientAndWorkspace() = runBlocking<Unit> {
        val link = "sequo://merchant/bargaining/threads/thread-1"
        val row = message(action = link, eventType = "BARGAINING_PROPOSAL_CREATED")
        val client = createSequoVendorHttpClient(origin, engine = MockEngine {
            respond("[$row]", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val saved = NetworkVendorNotificationsRepository(NotificationsApiClient(origin, client, workspace))
                .loadInboxSnapshot().notifications.single()
            assertEquals("thread-1", saved.negotiationLinkFor(workspace))
            assertNull(saved.orderLinkFor(workspace))
            assertNull(saved.negotiationLinkFor(workspace.copy(merchantId = "previous-shop")))
            assertNull(saved.negotiationLinkFor(workspace.copy(userId = "previous-user")))
            assertNull(saved.negotiationLinkFor(workspace.copy(localMode = true)))
            assertNull(saved.copy(appFamily = "SEQUO_CUSTOMER").negotiationLinkFor(workspace))
            assertNull(saved.copy(actionUrl = "$link?shop=other").negotiationLinkFor(workspace))
        } finally { client.close() }
    }

    @Test
    fun explicitDemoRetainsItsRepositoryAndDoesNotReseedAnArchivedInbox() = runBlocking<Unit> {
        val demo = DemoVendorData.notifications()
        val repository = FakeVendorNotificationsRepository(demo)
        assertEquals(demo, repository.loadInboxSnapshot().notifications)
        demo.forEach { repository.archive(it.id) }
        assertTrue(repository.loadInboxSnapshot().notifications.isEmpty())
        assertEquals(demo.size, repository.loadInboxSnapshot(includeArchived = true).notifications.size)
    }
}
