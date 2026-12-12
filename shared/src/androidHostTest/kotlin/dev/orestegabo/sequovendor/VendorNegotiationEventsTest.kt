package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.VendorWorkspaceKey
import dev.orestegabo.sequovendor.core.notifications.NegotiationStompDecoder
import dev.orestegabo.sequovendor.core.notifications.VendorNegotiationSignal
import dev.orestegabo.sequovendor.core.notifications.negotiationConnectFrame
import dev.orestegabo.sequovendor.core.notifications.negotiationSocketEndpoint
import dev.orestegabo.sequovendor.model.VendorNotificationEventType
import io.ktor.http.URLProtocol
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class VendorNegotiationEventsTest {
    private val workspace = VendorWorkspaceKey("fixture-owner", "fixture-shop", localMode = false)

    @Test
    fun socketEndpointAllowsConfiguredTlsAndExplicitLocalFixtureOnly() {
        val secure = assertNotNull(negotiationSocketEndpoint("https://fixture.invalid:8443", localFixture = false))
        assertEquals(URLProtocol.WSS, secure.protocol)
        assertEquals("/ws", secure.encodedPath)
        assertEquals(8443, secure.port)
        assertNull(negotiationSocketEndpoint("http://fixture.invalid", localFixture = true))
        assertNull(negotiationSocketEndpoint("http://127.0.0.1:8080", localFixture = false))
        val local = assertNotNull(negotiationSocketEndpoint("http://127.0.0.1:8080", localFixture = true))
        assertEquals(URLProtocol.WS, local.protocol)
        assertEquals("/ws", local.encodedPath)
        assertNull(negotiationSocketEndpoint("https://fixture.invalid/another-route", localFixture = false))
        assertNull(negotiationSocketEndpoint("https://fixture.invalid?other=true", localFixture = false))
        assertNull(negotiationSocketEndpoint("https://alias@fixture.invalid", localFixture = false))
    }

    @Test
    fun connectsWithNativeMerchantHeadersAndRejectsHeaderInjection() {
        val frame = negotiationConnectFrame("fixture.invalid", "synthetic-token")
        assertTrue(frame.startsWith("CONNECT\naccept-version:1.2\n"))
        assertTrue(frame.contains("\nAuthorization:Bearer synthetic-token\n"))
        assertTrue(frame.contains("\nx-sequo-app-family:SEQUO_MERCHANT\n"))
        assertTrue(frame.endsWith("\n\n\u0000"))
        assertFailsWith<IllegalArgumentException> { negotiationConnectFrame("fixture.invalid", "one\ntwo") }
    }

    @Test
    fun decodesHeartbeatSplitRecordsAndCoalescedFramesWithoutExposingMessageBody() {
        val decoder = NegotiationStompDecoder()
        decoder.append("\r\nCONNECTED\r\nversion:1.2\r\n\r\n\u0000\n")
        val wire = message(body())
        decoder.append(wire.take(18))
        assertEquals("CONNECTED", decoder.next()?.command)
        assertNull(decoder.next())
        decoder.append(wire.drop(18) + message(body(event = "BARGAINING_ACCEPTED")))
        assertEquals(
            VendorNegotiationSignal.Updated("fixture-thread", VendorNotificationEventType.BARGAINING_PROPOSAL_CREATED, "fixture-notice"),
            decoder.next()?.negotiationSignal(workspace),
        )
        assertEquals(VendorNotificationEventType.BARGAINING_ACCEPTED, decoder.next()?.negotiationSignal(workspace)?.eventType)
        assertNull(decoder.next())
    }

    @Test
    fun onlyMerchantThreadSignalsWithinTheSelectedWorkspaceAreAccepted() {
        fun signal(
            data: String,
            scope: VendorWorkspaceKey = workspace,
            dest: String = "/user/queue/bargaining",
            subscription: String = "vendor-bargaining",
        ) = NegotiationStompDecoder().run {
            append(message(data, dest, subscription))
            next()?.negotiationSignal(scope)
        }

        assertNotNull(signal(body()))
        assertNotNull(signal(body(user = workspace.userId, family = "SEQUO_MERCHANT")))
        assertNull(signal(body(merchant = "other-shop")))
        assertNull(signal(body(thread = "other-thread")))
        assertNull(signal(body(user = "different-user")))
        assertNull(signal(body(family = "SEQUO_CUSTOMER")))
        assertNull(signal(body(link = "sequo://bargaining/threads/fixture-thread")))
        assertNull(signal(body(link = "sequo://merchant/bargaining/threads/fixture-thread?unknown=x")))
        assertNull(signal(body(), scope = workspace.copy(localMode = true)))
        assertNull(signal(body(event = "BARGAINING_COUNTERED")))
        assertNull(signal(body(event = "ORDER_CREATED")))
        assertNull(signal(body(notificationId = "")))
        assertNull(signal(body(), dest = "/user/queue/notifications"))
        assertNull(signal(body(), subscription = "other-subscription"))
        assertNull(signal("{invalid"))
    }

    @Test
    fun rejectsInvalidUtf8ByteLengthAndOversizedIncompleteFrames() {
        val decoder = NegotiationStompDecoder()
        val data = body()
        decoder.append(message(data).replace("content-length:${data.encodeToByteArray().size}", "content-length:${data.length}"))
        assertNull(decoder.next())
        assertFailsWith<IllegalArgumentException> { decoder.append("x".repeat(17_000)) }
    }

    private fun body(
        event: String = "BARGAINING_PROPOSAL_CREATED",
        merchant: String = "fixture-shop",
        thread: String = "fixture-thread",
        link: String = "sequo://merchant/bargaining/threads/fixture-thread",
        user: String? = null,
        family: String? = null,
        notificationId: String = "fixture-notice",
    ) = buildJsonObject {
        put("messageId", notificationId)
        put("eventType", event)
        put("actionUrl", link)
        put("title", "Proposition synthétique")
        put("body", "L’offre est prête.")
        put("payload", buildJsonObject {
            put("merchantId", merchant)
            put("threadId", thread)
        }.toString())
        user?.let { put("recipientUserId", it) }
        family?.let { put("appFamily", it) }
    }.toString()

    private fun message(
        body: String,
        dest: String = "/user/queue/bargaining",
        subscription: String = "vendor-bargaining",
    ): String = "MESSAGE\ndestination:$dest\nsubscription:$subscription\ncontent-type:application/json\n" +
        "content-length:${body.encodeToByteArray().size}\n\n$body\u0000"
}
