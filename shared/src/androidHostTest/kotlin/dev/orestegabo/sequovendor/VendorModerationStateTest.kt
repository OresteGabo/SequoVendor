package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.moderation.VendorModerationClient
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.ui.moderation.VendorModerationState
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorModerationStateTest {
    @Test
    fun lostReplyResponseRetainsDraftAndReusesRequestForSameCaseVersion() = runBlocking {
        val sent = mutableListOf<String>()
        val headers = headersOf(HttpHeaders.ContentType, "application/json")
        val response = """{"id":"case-1","status":"AWAITING_VENDOR","version":2147483648,"canReply":true,"entries":[]}"""
        val replied = """{"id":"case-1","status":"OPEN","version":2147483649,"canReply":false,"entries":[]}"""
        val engine = MockEngine { request ->
            assertEquals("shop-1", request.url.parameters["merchantId"])
            if (request.method == HttpMethod.Get) {
                assertEquals("/api/merchant/moderation", request.url.encodedPath)
                respond("""{"suspension":null,"cases":[$response]}""", headers = headers)
            } else {
                assertEquals(HttpMethod.Post, request.method)
                assertEquals("/api/merchant/moderation/case-1/reply", request.url.encodedPath)
                val body = (request.body as TextContent).text
                val fields = Json.parseToJsonElement(body).jsonObject
                assertEquals("2147483648", fields.getValue("expectedVersion").jsonPrimitive.content)
                assertEquals("An entrance was closed.", fields.getValue("message").jsonPrimitive.content)
                assertTrue(fields.getValue("requestId").jsonPrimitive.content.isNotBlank())
                sent += body
                if (sent.size == 1) respond("{}", HttpStatusCode.ServiceUnavailable, headers)
                else respond(replied, headers = headers)
            }
        }
        createSequoVendorHttpClient("https://fixture.example", engine = engine).use { http ->
            val state = VendorModerationState(VendorModerationClient("shop-1", http))
            state.refresh()
            val case = assertNotNull(state.snapshot).cases.single()
            state.drafts[case.id] = "An entrance was closed."
            state.reply(case)
            assertNotNull(state.replyFailures[case.id])
            assertEquals("An entrance was closed.", state.drafts[case.id])
            state.reply(case)
            assertEquals(sent[0], sent[1])
            assertNull(state.drafts[case.id])
            assertEquals(2147483649L, assertNotNull(state.snapshot).cases.single().version)
            assertEquals(true, state.sentCases[case.id])
        }
    }
}
