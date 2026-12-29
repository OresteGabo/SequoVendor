package dev.orestegabo.sequovendor.core.network

import dev.orestegabo.sequovendor.core.auth.AuthApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.accept
import io.ktor.client.request.bearerAuth
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.AttributeKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.StringResource
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.error_local_write_storage_detail
import sequovendor.shared.generated.resources.error_generic_detail
import sequovendor.shared.generated.resources.error_not_found_detail
import sequovendor.shared.generated.resources.error_offline_detail
import sequovendor.shared.generated.resources.error_permission_detail
import sequovendor.shared.generated.resources.error_rate_limited_detail
import sequovendor.shared.generated.resources.error_server_detail
import sequovendor.shared.generated.resources.error_session_detail
import kotlin.time.TimeSource

fun createSequoVendorHttpClient(
    baseUrl: String = NetworkConfig.BaseUrl,
    json: Json = defaultNetworkJson,
    accessTokenProvider: (() -> String?)? = null,
    refreshAccessToken: (suspend () -> Boolean)? = null,
    engine: HttpClientEngine? = null,
    onPermissionDenied: (suspend () -> Unit)? = null,
    isRequestCurrent: () -> Boolean = { true },
    workspace: VendorWorkspaceRequestPolicy? = null,
): HttpClient {
    val configure: io.ktor.client.HttpClientConfig<*>.() -> Unit = {
    expectSuccess = true

    defaultRequest {
        url.takeFrom(baseUrl)
        headers.append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        accept(ContentType.Application.Json)
        accessTokenProvider?.invoke()?.takeIf { it.isNotBlank() }?.let { bearerAuth(it) }
    }

    install(HttpTimeout) {
        requestTimeoutMillis = 30_000
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 30_000
    }

    install(ContentNegotiation) {
        json(json)
    }

    if (accessTokenProvider != null && refreshAccessToken != null) {
        install(bearerRefreshRetryPlugin(accessTokenProvider, refreshAccessToken, onPermissionDenied, isRequestCurrent, workspace))
    }

    HttpResponseValidator {
        handleResponseExceptionWithRequest { cause, _ ->
            when (cause) {
                is ClientRequestException -> throw SequoVendorApiException(
                    statusCode = cause.response.status.value,
                    responseBody = cause.response.protocolErrorFields(),
                    retryAfterMillis = retryAfterDelayMillis(cause.response.headers[HttpHeaders.RetryAfter]),
                    message = "Sequo API rejected the request.",
                )
                is ServerResponseException -> throw SequoVendorApiException(
                    statusCode = cause.response.status.value,
                    responseBody = cause.response.protocolErrorFields(),
                    retryAfterMillis = retryAfterDelayMillis(cause.response.headers[HttpHeaders.RetryAfter]),
                    message = "Sequo API failed.",
                )
                is HttpRequestTimeoutException -> throw SequoVendorNetworkException(
                    message = "Sequo API request timed out.",
                )
            }
        }
    }
    }

    return if (engine == null) HttpClient(configure) else HttpClient(engine, configure)
}

private val requestMerchantId = AttributeKey<String>("VendorRequestMerchantId")

/** Use this for requests that carry their merchant ID in the body. */
internal fun HttpRequestBuilder.bindMerchant(merchantId: String) {
    attributes.put(requestMerchantId, merchantId)
}

class VendorWorkspaceRequestPolicy internal constructor(
    internal val merchantId: String,
    internal val acceptsWrites: () -> Boolean,
    internal val onWriteCountChanged: (Int) -> Unit,
    private val nowMillis: () -> Long = workspaceMonotonicMillis(),
) {
    private val rateLimit = Mutex()
    private var retryAtMillis = 0L

    internal suspend fun checkRateLimit() {
        val remaining = rateLimit.withLock { retryAtMillis - nowMillis() }
        if (remaining > 0) {
            throw SequoVendorApiException(429, null, remaining, "Sequo API asked the workspace to wait.")
        }
    }

    internal suspend fun recordRateLimit(response: HttpResponse) {
        if (response.status != HttpStatusCode.TooManyRequests) return
        val delayMillis = retryAfterDelayMillis(response.headers[HttpHeaders.RetryAfter]) ?: return
        rateLimit.withLock {
            val now = nowMillis()
            retryAtMillis = maxOf(retryAtMillis, now + minOf(delayMillis, Long.MAX_VALUE - now))
        }
    }
}

private fun bearerRefreshRetryPlugin(
    accessTokenProvider: () -> String?,
    refreshAccessToken: suspend () -> Boolean,
    onPermissionDenied: (suspend () -> Unit)?,
    isRequestCurrent: () -> Boolean,
    workspace: VendorWorkspaceRequestPolicy?,
) = createClientPlugin("SequoVendorBearerRefreshRetry") {
    on(Send) { request ->
        fun requireCurrentRequest() {
            if (!isRequestCurrent()) throw CancellationException("Merchant workspace changed.")
        }

        val orderPath = "${NetworkConfig.ApiBasePath}/merchant/sub-orders"
        val path = request.url.encodedPath
        val orderRead = workspace != null && request.method == HttpMethod.Get && (path == orderPath || path.startsWith("$orderPath/"))

        suspend fun <T> revalidateAfterDenial(fallback: T, call: suspend () -> T): T = try {
            call()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Access was already denied by the orders API. A lost revalidation response cannot make that a cacheable outage.
            val kind = failure.toApiFailure().kind
            if (!orderRead || (kind != ApiFailureKind.NetworkUnavailable && kind != ApiFailureKind.ServerUnavailable)) throw failure
            fallback
        }

        requireCurrentRequest()
        val isWorkspaceWrite = workspace != null && request.method != HttpMethod.Get && request.method != HttpMethod.Head
        if (workspace != null) {
            val queryIds = request.url.parameters.getAll("merchantId").orEmpty()
            val bodyId = request.attributes.getOrNull(requestMerchantId)
            if (queryIds.any { it != workspace.merchantId } || (bodyId != null && bodyId != workspace.merchantId)) {
                throw CancellationException("Request does not belong to the current merchant workspace.")
            }
            if (isWorkspaceWrite && !workspace.acceptsWrites()) {
                throw CancellationException("Merchant workspace is switching.")
            }
        }
        if (isWorkspaceWrite) workspace.onWriteCountChanged(1)
        try {
            workspace?.checkRateLimit()
            requireCurrentRequest()
            val firstCall = proceed(request)
            requireCurrentRequest()
            workspace?.recordRateLimit(firstCall.response)
            if (firstCall.response.status == HttpStatusCode.Forbidden) {
                revalidateAfterDenial(Unit) { onPermissionDenied?.invoke() }
                requireCurrentRequest()
                return@on firstCall
            }
            if (firstCall.response.status != HttpStatusCode.Unauthorized) return@on firstCall

            val refreshed = revalidateAfterDenial(false, refreshAccessToken)
            requireCurrentRequest()
            if (!refreshed) return@on firstCall
            val token = accessTokenProvider()?.takeIf(String::isNotBlank) ?: return@on firstCall
            val retryRequest = HttpRequestBuilder().takeFrom(request)
            retryRequest.headers.remove(HttpHeaders.Authorization)
            retryRequest.bearerAuth(token)
            workspace?.checkRateLimit()
            requireCurrentRequest()
            val retryCall = proceed(retryRequest)
            requireCurrentRequest()
            workspace?.recordRateLimit(retryCall.response)
            if (retryCall.response.status == HttpStatusCode.Forbidden) {
                revalidateAfterDenial(Unit) { onPermissionDenied?.invoke() }
            }
            requireCurrentRequest()
            retryCall
        } finally {
            if (isWorkspaceWrite) workspace.onWriteCountChanged(-1)
        }
    }
}

val defaultNetworkJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
}

private val apiErrorLabels = setOf("code", "reason", "error")
private val catalogPolicyCodes = setOf("catalog_classification_invalid", "catalog_publication_blocked")
private val apiErrorLabelPattern = Regex("[A-Za-z][A-Za-z0-9_-]{0,95}")

private suspend fun HttpResponse.protocolErrorFields(): String? {
    val body = try {
        bodyAsText()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        return null
    }
    if (body.length > 16_384) return null
    val fields = runCatching { defaultNetworkJson.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
    val knownFields = fields.filter { (name, value) ->
        name in apiErrorLabels && value is JsonPrimitive && value.isString && apiErrorLabelPattern.matches(value.content)
    }
    val code = (knownFields["code"] as? JsonPrimitive)?.content
    val catalogReason = if (code in catalogPolicyCodes) {
        ((fields["details"] as? JsonObject)?.get("reason") as? JsonPrimitive)
            ?.takeIf { it.isString && apiErrorLabelPattern.matches(it.content) }
    } else null
    val safeFields = if (catalogReason == null) knownFields else knownFields + ("reason" to catalogReason)
    return safeFields.takeIf { it.isNotEmpty() }?.let { JsonObject(it).toString() }
}

internal fun workspaceMonotonicMillis(): () -> Long {
    val started = TimeSource.Monotonic.markNow()
    return { started.elapsedNow().inWholeMilliseconds }
}

class SequoVendorApiException(
    val statusCode: Int,
    val responseBody: String?,
    val retryAfterMillis: Long? = null,
    override val message: String,
    override val cause: Throwable? = null,
) : Exception(message, cause)

class SequoVendorNetworkException(
    override val message: String,
    override val cause: Throwable? = null,
) : Exception(message, cause)

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Failure(val error: ApiFailure) : ApiResult<Nothing>
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data object Empty : UiState<Nothing>
    data class Content<T>(val value: T) : UiState<T>
    data class Failed(val error: ApiFailure) : UiState<Nothing>
}

data class ApiFailure(
    val kind: ApiFailureKind,
    val statusCode: Int? = null,
    val retryAfterMillis: Long? = null,
    val code: String? = null,
    val reason: String? = null,
) {
    val userMessage: StringResource
        get() = kind.userMessage
}

enum class ApiFailureKind(val userMessage: StringResource) {
    LocalStorageUnavailable(Res.string.error_local_write_storage_detail),
    NetworkUnavailable(Res.string.error_offline_detail),
    SessionExpired(Res.string.error_session_detail),
    PermissionDenied(Res.string.error_permission_detail),
    NotFound(Res.string.error_not_found_detail),
    RateLimited(Res.string.error_rate_limited_detail),
    ServerUnavailable(Res.string.error_server_detail),
    Unexpected(Res.string.error_generic_detail),
}

suspend inline fun <T> safeApiCall(crossinline block: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        ApiResult.Failure(error.toApiFailure())
    }

fun <T> ApiResult<T>.toUiState(isEmpty: (T) -> Boolean = { false }): UiState<T> =
    when (this) {
        is ApiResult.Success -> if (isEmpty(value)) UiState.Empty else UiState.Content(value)
        is ApiResult.Failure -> UiState.Failed(error)
    }

fun Throwable.toApiFailure(): ApiFailure =
    when (this) {
        is SequoVendorApiException -> {
            val fields = responseBody?.let { runCatching { defaultNetworkJson.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            val code = (fields?.get("code") as? JsonPrimitive)?.content?.takeIf { it in catalogPolicyCodes }
            statusCode.toApiFailure(retryAfterMillis).copy(
                code = code,
                reason = (fields?.get("reason") as? JsonPrimitive)?.content?.takeIf { code != null },
            )
        }
        is AuthApiException -> statusCode.toApiFailure((cause as? SequoVendorApiException)?.retryAfterMillis)
        is SequoVendorNetworkException,
        is HttpRequestTimeoutException,
        is ConnectTimeoutException,
        is SocketTimeoutException,
        is IOException,
        -> ApiFailure(ApiFailureKind.NetworkUnavailable)
        else -> ApiFailure(ApiFailureKind.Unexpected)
    }

private fun Int.toApiFailure(retryAfterMillis: Long?): ApiFailure = ApiFailure(
    kind = when (this) {
        401 -> ApiFailureKind.SessionExpired
        403 -> ApiFailureKind.PermissionDenied
        404 -> ApiFailureKind.NotFound
        429 -> ApiFailureKind.RateLimited
        in 500..599 -> ApiFailureKind.ServerUnavailable
        else -> ApiFailureKind.Unexpected
    },
    statusCode = this,
    retryAfterMillis = retryAfterMillis,
)

fun retryAfterDelayMillis(retryAfterHeader: String?): Long? {
    val seconds = retryAfterHeader
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.toLongOrNull()
        ?: return null

    return seconds.coerceIn(0L, Long.MAX_VALUE / 1_000L) * 1_000L
}
