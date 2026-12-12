package dev.orestegabo.sequovendor.core.notifications

import dev.orestegabo.sequovendor.core.auth.VendorWorkspaceKey
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import dev.orestegabo.sequovendor.model.VendorNotificationEventType
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodedPath
import io.ktor.websocket.Frame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlin.time.TimeSource

internal sealed interface VendorNegotiationSignal {
    /** Server accepted STOMP CONNECT and the subscription request has been sent. */
    data object Connected : VendorNegotiationSignal

    data class Updated(
        val threadId: String,
        val eventType: VendorNotificationEventType,
        val messageId: String,
    ) : VendorNegotiationSignal
}

internal class VendorNegotiationEvents(
    baseUrl: String = NetworkConfig.BaseUrl,
) : AutoCloseable {
    private val endpoint = negotiationSocketEndpoint(baseUrl, NetworkConfig.Environment == "LOCAL_FIXTURE")
    private val client = HttpClient {
        followRedirects = false
        expectSuccess = true
        install(HttpTimeout) { connectTimeoutMillis = HandshakeTimeoutMillis }
        install(WebSockets) { pingIntervalMillis = 20_000 }
    }

    /** The caller owns the foreground lifetime and restarts this collector after workspace or token changes. */
    suspend fun listen(
        workspace: VendorWorkspaceKey,
        accessToken: String,
        onSignal: suspend (VendorNegotiationSignal) -> Unit,
    ) {
        val socketUrl = endpoint ?: return
        if (workspace.localMode || workspace.userId.isBlank() || workspace.merchantId.isBlank() ||
            !validStompToken(accessToken)
        ) return

        var reconnectMillis = InitialReconnectMillis
        while (currentCoroutineContext().isActive) {
            val attempt = TimeSource.Monotonic.markNow()
            try {
                client.webSocket(urlString = socketUrl.toString(), request = {
                    bearerAuth(accessToken)
                    header(HttpHeaders.SecWebSocketProtocol, "v12.stomp")
                }) {
                    val decoder = NegotiationStompDecoder()
                    suspend fun nextRecord(): NegotiationStompRecord? {
                        while (true) {
                            decoder.next()?.let { return it }
                            val frame = incoming.receiveCatching().getOrNull() ?: return null
                            if (frame is Frame.Text || frame is Frame.Binary) {
                                require(frame.data.size <= MaxStompChars) { "Realtime frame exceeded the configured limit." }
                                decoder.append(frame.data.decodeToString(throwOnInvalidSequence = true))
                            }
                        }
                    }

                    send(Frame.Text(negotiationConnectFrame(socketUrl.host, accessToken)))
                    val connected = withTimeoutOrNull(HandshakeTimeoutMillis) { nextRecord() }
                    if (connected?.command != "CONNECTED" || connected.headers["version"] != "1.2") return@webSocket

                    send(Frame.Text(NegotiationSubscribeFrame))
                    currentCoroutineContext().ensureActive()
                    onSignal(VendorNegotiationSignal.Connected)

                    while (true) {
                        val record = nextRecord() ?: break
                        if (record.command == "ERROR") break
                        val signal = record.negotiationSignal(workspace) ?: continue
                        currentCoroutineContext().ensureActive()
                        onSignal(signal)
                    }
                }
            } catch (_: CancellationException) {
                // A peer closing the socket can cancel a send while the foreground collector is still active.
                currentCoroutineContext().ensureActive()
            } catch (_: Exception) {
                // A failed realtime connection leaves the authenticated HTTP inbox available.
            }

            val stableConnection = attempt.elapsedNow().inWholeMilliseconds >= StableAttemptMillis
            if (stableConnection) reconnectMillis = InitialReconnectMillis
            delay(reconnectMillis)
            if (!stableConnection) reconnectMillis = (reconnectMillis * 2).coerceAtMost(MaxReconnectMillis)
        }
    }

    override fun close() = client.close()
}

internal fun negotiationSocketEndpoint(baseUrl: String, localFixture: Boolean): Url? {
    val origin = runCatching { Url(baseUrl) }.getOrNull() ?: return null
    if (origin.host.isBlank() || origin.user != null || origin.password != null || origin.fragment.isNotEmpty() ||
        !origin.parameters.isEmpty() || origin.encodedPath !in setOf("", "/")
    ) return null
    val protocol = when {
        origin.protocol == URLProtocol.HTTPS -> URLProtocol.WSS
        origin.protocol == URLProtocol.HTTP && localFixture && origin.host in LocalSocketHosts -> URLProtocol.WS
        else -> return null
    }
    return URLBuilder(origin).apply {
        this.protocol = protocol
        encodedPath = "/ws"
    }.build()
}

internal fun negotiationConnectFrame(host: String, token: String): String {
    require(host.isNotBlank() && host.none { it.isWhitespace() || it.isISOControl() })
    require(validStompToken(token))
    return "CONNECT\naccept-version:1.2\nhost:$host\nAuthorization:Bearer $token\n" +
        "x-sequo-app-family:$SequoMerchantAppFamily\nheart-beat:0,0\n\n\u0000"
}

private fun validStompToken(token: String): Boolean =
    token.length in 1..8192 && token.none { it.isWhitespace() || it.isISOControl() }

internal class NegotiationStompDecoder {
    private var buffered = ""

    fun append(text: String) {
        require(buffered.length + text.length <= MaxStompChars) { "Realtime frame exceeded the configured limit." }
        buffered += text
    }

    fun next(): NegotiationStompRecord? {
        buffered = buffered.trimStart('\r', '\n')
        while (true) {
            val end = buffered.indexOf('\u0000')
            if (end < 0) return null
            val record = buffered.substring(0, end)
            buffered = buffered.substring(end + 1).trimStart('\r', '\n')
            parseStompRecord(record)?.let { return it }
        }
    }
}

internal data class NegotiationStompRecord(val command: String, val headers: Map<String, String>, val body: String) {
    fun negotiationSignal(workspace: VendorWorkspaceKey): VendorNegotiationSignal.Updated? {
        if (workspace.localMode || command != "MESSAGE" || headers["destination"] != BargainingDestination ||
            headers["subscription"] != BargainingSubscription
        ) return null

        val envelope = runCatching { defaultNetworkJson.decodeFromString<RealtimeNegotiationEnvelope>(body) }.getOrNull()
            ?: return null
        if (!NotificationId.matches(envelope.messageId) ||
            envelope.recipientUserId?.let { it != workspace.userId } == true ||
            envelope.appFamily?.let { it != SequoMerchantAppFamily } == true
        ) return null

        val eventType = when (envelope.eventType) {
            "BARGAINING_PROPOSAL_CREATED" -> VendorNotificationEventType.BARGAINING_PROPOSAL_CREATED
            "BARGAINING_ACCEPTED" -> VendorNotificationEventType.BARGAINING_ACCEPTED
            else -> return null
        }
        val threadId = merchantNegotiationThreadFromUrl(envelope.actionUrl) ?: return null
        val scope = envelope.payload?.let { encoded ->
            runCatching { defaultNetworkJson.decodeFromString<RealtimeNegotiationScope>(encoded) }.getOrNull()
        } ?: return null
        if (scope.merchantId != workspace.merchantId || scope.threadId != threadId) return null
        return VendorNegotiationSignal.Updated(threadId, eventType, envelope.messageId)
    }
}

private fun parseStompRecord(record: String): NegotiationStompRecord? {
    val separator = StompHeaderSeparator.find(record) ?: return null
    val lines = record.substring(0, separator.range.first).split('\n')
    val command = lines.first().trimEnd('\r')
    if (command.isBlank()) return null
    val headers = mutableMapOf<String, String>()
    for (line in lines.drop(1)) {
        val colon = line.indexOf(':')
        if (colon < 1) return null
        val name = line.substring(0, colon)
        if (name in headers) return null
        headers[name] = line.substring(colon + 1).trimEnd('\r')
    }
    val body = record.substring(separator.range.last + 1)
    headers["content-length"]?.let { length ->
        if (length.toIntOrNull() != body.encodeToByteArray().size) return null
    }
    return NegotiationStompRecord(command, headers, body)
}

@Serializable
private data class RealtimeNegotiationEnvelope(
    val messageId: String,
    val eventType: String,
    val actionUrl: String? = null,
    val payload: String? = null,
    val recipientUserId: String? = null,
    val appFamily: String? = null,
)

@Serializable
private data class RealtimeNegotiationScope(val merchantId: String, val threadId: String)

private const val BargainingDestination = "/user/queue/bargaining"
private const val BargainingSubscription = "vendor-bargaining"
private const val NegotiationSubscribeFrame = "SUBSCRIBE\nid:$BargainingSubscription\ndestination:$BargainingDestination\nack:auto\n\n\u0000"
private const val MaxStompChars = 16_384
private const val HandshakeTimeoutMillis = 8_000L
private const val InitialReconnectMillis = 1_000L
private const val MaxReconnectMillis = 30_000L
private const val StableAttemptMillis = 15_000L
private val LocalSocketHosts = setOf("localhost", "127.0.0.1", "10.0.2.2", "::1", "[::1]")
private val StompHeaderSeparator = Regex("\\r?\\n\\r?\\n")
private val NotificationId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")
