package dev.orestegabo.sequovendor.core.notifications

import dev.orestegabo.sequovendor.core.network.ApiResult
import dev.orestegabo.sequovendor.core.network.ApiFailure
import dev.orestegabo.sequovendor.core.network.ApiFailureKind
import dev.orestegabo.sequovendor.core.network.safeApiCall
import dev.orestegabo.sequovendor.model.VendorNotification
import dev.orestegabo.sequovendor.model.VendorNotificationPreference
import dev.orestegabo.sequovendor.model.VendorNotificationPreferenceEventType

interface VendorNotificationsRepository {
    suspend fun registerFcmToken(
        deviceId: String, fcmToken: String, platform: String, locale: String? = null, timezone: String? = null,
    ): ApiResult<Unit>
    suspend fun revokeDevice(deviceId: String): ApiResult<Unit>
    suspend fun inbox(includeArchived: Boolean = false): ApiResult<List<VendorNotification>>
    suspend fun notification(messageId: String): ApiResult<VendorNotification>
    suspend fun markRead(messageId: String): ApiResult<VendorNotification>
    suspend fun archive(messageId: String): ApiResult<VendorNotification>
    suspend fun unarchive(messageId: String): ApiResult<VendorNotification>
    suspend fun effectivePreference(eventType: VendorNotificationPreferenceEventType): ApiResult<VendorNotificationPreference>
    suspend fun savePreference(preference: VendorNotificationPreference): ApiResult<VendorNotificationPreference>
}

internal data class VendorNotificationInboxSnapshot(
    val notifications: List<VendorNotification>,
    val isOffline: Boolean,
)

internal suspend fun VendorNotificationsRepository.loadInboxSnapshot(
    includeArchived: Boolean = false,
): VendorNotificationInboxSnapshot = when (val result = inbox(includeArchived)) {
    is ApiResult.Success -> VendorNotificationInboxSnapshot(result.value, isOffline = false)
    is ApiResult.Failure -> VendorNotificationInboxSnapshot(emptyList(), isOffline = true)
}

class NetworkVendorNotificationsRepository(
    private val apiClient: NotificationsApiClient,
) : VendorNotificationsRepository {
    override suspend fun registerFcmToken(
        deviceId: String, fcmToken: String, platform: String, locale: String?, timezone: String?,
    ): ApiResult<Unit> =
        safeApiCall {
            val device = apiClient.registerFcmToken(deviceId, fcmToken, platform, locale = locale, timezone = timezone)
            check(device.deviceId == deviceId && device.appFamily == SequoMerchantAppFamily &&
                device.platform == platform && device.status == "ACTIVE") { "Device registration was not confirmed." }
        }

    override suspend fun revokeDevice(deviceId: String): ApiResult<Unit> =
        safeApiCall { apiClient.revokeDevice(deviceId) }

    override suspend fun inbox(includeArchived: Boolean): ApiResult<List<VendorNotification>> =
        safeApiCall { apiClient.inbox(includeArchived = includeArchived) }

    override suspend fun notification(messageId: String): ApiResult<VendorNotification> =
        safeApiCall { apiClient.notification(messageId) }

    override suspend fun markRead(messageId: String): ApiResult<VendorNotification> =
        safeApiCall { apiClient.markRead(messageId) }

    override suspend fun archive(messageId: String): ApiResult<VendorNotification> =
        safeApiCall { apiClient.archive(messageId) }

    override suspend fun unarchive(messageId: String): ApiResult<VendorNotification> =
        safeApiCall { apiClient.unarchive(messageId) }

    override suspend fun effectivePreference(eventType: VendorNotificationPreferenceEventType): ApiResult<VendorNotificationPreference> =
        safeApiCall { apiClient.effectivePreference(eventType.toApiEventType()) }

    override suspend fun savePreference(preference: VendorNotificationPreference): ApiResult<VendorNotificationPreference> =
        safeApiCall { apiClient.savePreference(preference) }
}

class FakeVendorNotificationsRepository(
    initialNotifications: List<VendorNotification>,
) : VendorNotificationsRepository {
    private var messages = initialNotifications
    private var preference = VendorNotificationPreference()

    override suspend fun registerFcmToken(
        deviceId: String, fcmToken: String, platform: String, locale: String?, timezone: String?,
    ): ApiResult<Unit> = ApiResult.Success(Unit)

    override suspend fun revokeDevice(deviceId: String): ApiResult<Unit> =
        ApiResult.Success(Unit)

    override suspend fun inbox(includeArchived: Boolean): ApiResult<List<VendorNotification>> =
        ApiResult.Success(messages.filter { includeArchived || !it.archived })

    override suspend fun notification(messageId: String): ApiResult<VendorNotification> =
        ApiResult.Failure(ApiFailure(ApiFailureKind.NotFound))

    override suspend fun markRead(messageId: String): ApiResult<VendorNotification> =
        update(messageId) { it.copy(readAt = it.readAt ?: "Local update") }

    override suspend fun archive(messageId: String): ApiResult<VendorNotification> =
        update(messageId) { it.copy(readAt = it.readAt ?: "Local update", archivedAt = it.archivedAt ?: "Local update") }

    override suspend fun unarchive(messageId: String): ApiResult<VendorNotification> =
        update(messageId) { it.copy(archivedAt = null) }

    override suspend fun effectivePreference(eventType: VendorNotificationPreferenceEventType): ApiResult<VendorNotificationPreference> =
        ApiResult.Success(preference)

    override suspend fun savePreference(preference: VendorNotificationPreference): ApiResult<VendorNotificationPreference> {
        this.preference = preference
        return ApiResult.Success(preference)
    }

    private fun update(
        messageId: String,
        transform: (VendorNotification) -> VendorNotification,
    ): ApiResult<VendorNotification> {
        val updated = transform(messages.first { it.id == messageId })
        messages = messages.map { if (it.id == messageId) updated else it }
        return ApiResult.Success(updated)
    }
}
