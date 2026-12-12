package dev.orestegabo.sequovendor.core.notifications

import dev.orestegabo.sequovendor.core.auth.VendorWorkspaceKey
import dev.orestegabo.sequovendor.core.network.NetworkConfig
import dev.orestegabo.sequovendor.core.network.createSequoVendorHttpClient
import dev.orestegabo.sequovendor.model.VendorNotification
import dev.orestegabo.sequovendor.model.VendorNotificationPreference
import dev.orestegabo.sequovendor.model.VendorNotificationPreferenceEventType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType

class NotificationsApiClient(
    private val baseUrl: String = NetworkConfig.BaseUrl,
    private val httpClient: HttpClient = createSequoVendorHttpClient(baseUrl),
    private val workspace: VendorWorkspaceKey,
) {
    init {
        require(!workspace.localMode) { "Notifications require a live workspace." }
    }

    suspend fun registerFcmToken(
        deviceId: String,
        fcmToken: String,
        platform: String,
        appVersion: String? = null,
        locale: String? = null,
        timezone: String? = null,
    ): DeviceFcmTokenResponseDto =
        httpClient.post(NetworkConfig.apiUrl("notifications/devices/fcm", baseUrl)) {
            contentType(ContentType.Application.Json)
            setBody(
                RegisterFcmTokenRequestDto(
                    deviceId = deviceId,
                    fcmToken = fcmToken,
                    appFamily = SequoMerchantAppFamily,
                    platform = platform,
                    appVersion = appVersion,
                    locale = locale,
                    timezone = timezone,
                ),
            )
        }.body()

    suspend fun revokeDevice(deviceId: String) {
        require(VendorNotificationId.matches(deviceId)) { "Invalid device ID." }
        httpClient.delete(NetworkConfig.apiUrl("notifications/devices/$SequoMerchantAppFamily/$deviceId", baseUrl))
    }

    suspend fun inbox(
        includeArchived: Boolean = false,
        limit: Int = 50,
    ): List<VendorNotification> =
        httpClient.get(NetworkConfig.apiUrl("notifications/inbox", baseUrl)) {
            parameter("appFamily", SequoMerchantAppFamily)
            parameter("merchantId", workspace.merchantId)
            parameter("includeArchived", includeArchived)
            parameter("limit", limit)
        }.body<List<NotificationMessageDto>>()
            .map { it.toDomain() }
            .filter { it.belongsTo(workspace) }

    suspend fun notification(messageId: String): VendorNotification =
        httpClient.get(messageUrl(messageId)) {
            parameter("appFamily", SequoMerchantAppFamily)
            parameter("merchantId", workspace.merchantId)
        }.workspaceMessage(messageId)

    suspend fun markRead(messageId: String): VendorNotification =
        httpClient.patch(messageUrl(messageId, "read")) {
            parameter("merchantId", workspace.merchantId)
        }.workspaceMessage(messageId)

    suspend fun archive(messageId: String): VendorNotification =
        httpClient.post(messageUrl(messageId, "archive")) {
            parameter("merchantId", workspace.merchantId)
        }.workspaceMessage(messageId)

    suspend fun unarchive(messageId: String): VendorNotification =
        httpClient.delete(messageUrl(messageId, "archive")) {
            parameter("merchantId", workspace.merchantId)
        }.workspaceMessage(messageId)

    private fun messageUrl(messageId: String, action: String? = null): String {
        require(VendorNotificationId.matches(messageId)) { "Invalid notification ID." }
        val path = "notifications/inbox/$messageId"
        return NetworkConfig.apiUrl(if (action == null) path else "$path/$action", baseUrl)
    }

    private suspend fun HttpResponse.workspaceMessage(messageId: String): VendorNotification =
        body<NotificationMessageDto>().toDomain().also { message ->
            check(message.id == messageId && message.belongsTo(workspace)) { "Notification did not match the workspace." }
        }

    suspend fun effectivePreference(eventType: String): VendorNotificationPreference =
        httpClient.get(NetworkConfig.apiUrl("notifications/preferences/$SequoMerchantAppFamily/effective", baseUrl)) {
            parameter("eventType", eventType)
        }.body<NotificationPreferenceDto>()
            .also { preference ->
                check(preference.appFamily == SequoMerchantAppFamily &&
                    preference.eventType in setOf("ALL", eventType)) { "Notification preference did not match the requested scope." }
            }
            .toDomain()

    suspend fun savePreference(preference: VendorNotificationPreference): VendorNotificationPreference =
        httpClient.put(NetworkConfig.apiUrl("notifications/preferences/$SequoMerchantAppFamily", baseUrl)) {
            contentType(ContentType.Application.Json)
            setBody(preference.toDto())
        }.body<NotificationPreferenceDto>()
            .also { saved ->
                check(saved.appFamily == SequoMerchantAppFamily && saved.eventType == preference.eventType.name) {
                    "Notification preference save was not confirmed for the requested scope."
                }
            }
            .toDomain()

}

fun VendorNotificationPreferenceEventType.toApiEventType(): String =
    when (this) {
        VendorNotificationPreferenceEventType.ALL -> "ORDER_CREATED"
        else -> name
    }
