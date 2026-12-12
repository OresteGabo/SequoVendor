package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.notifications.VendorPushPermission
import dev.orestegabo.sequovendor.ui.notifications.devicePermissionPresentation
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.notifications_push_connected
import sequovendor.shared.generated.resources.notifications_push_denied
import sequovendor.shared.generated.resources.notifications_push_settings
import sequovendor.shared.generated.resources.notifications_push_sync_failed
import sequovendor.shared.generated.resources.notifications_push_unconfigured
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VendorNotificationPermissionTest {
    @Test
    fun deniedPermissionTakesPrecedenceOverAnEarlierDeviceRegistration() {
        val presentation = devicePermissionPresentation(VendorPushPermission.DENIED, connected = true, syncFailed = false)
        assertEquals(Res.string.notifications_push_denied, presentation.detail)
        assertEquals(Res.string.notifications_push_settings, presentation.action)
    }

    @Test
    fun unconfiguredBuildAndRegistrationOutageHaveDistinctRecoveryCopy() {
        val unconfigured = devicePermissionPresentation(VendorPushPermission.UNCONFIGURED, connected = false, syncFailed = false)
        val outage = devicePermissionPresentation(VendorPushPermission.GRANTED, connected = false, syncFailed = true)
        val recovered = devicePermissionPresentation(VendorPushPermission.GRANTED, connected = true, syncFailed = false)

        assertEquals(Res.string.notifications_push_unconfigured, unconfigured.detail)
        assertNull(unconfigured.action)
        assertEquals(Res.string.notifications_push_sync_failed, outage.detail)
        assertEquals(Res.string.notifications_push_connected, recovered.detail)
    }
}
