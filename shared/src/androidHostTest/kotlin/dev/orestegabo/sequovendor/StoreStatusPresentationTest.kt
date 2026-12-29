package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.model.StoreAvailabilityState
import dev.orestegabo.sequovendor.ui.components.VendorStatusTone
import dev.orestegabo.sequovendor.ui.dashboard.isDashboardOnline
import dev.orestegabo.sequovendor.ui.moderation.showModerationSuspension
import dev.orestegabo.sequovendor.ui.store.storeStatusText
import dev.orestegabo.sequovendor.ui.store.storeStatusTone
import kotlin.test.*

class StoreStatusPresentationTest {
    private fun state(raw: String?, configured: Boolean = true, open: Boolean = false) =
        StoreAvailabilityState(open = open, openStatus = raw, weekdayHours = "", weekendHours = "", configured = configured)

    @Test fun activeSuspensionOverridesStaleOpenAvailabilityWithoutChangingSettings() {
        val stale = state("OPEN", open = true).copy(
            acceptingOrders = true,
            canAcceptOrders = true,
            updatedAt = "2026-12-22T10:00:00Z",
        )
        val displayed = stale.showModerationSuspension()
        assertEquals(false, displayed.canAcceptOrders)
        assertTrue(displayed.open)
        assertTrue(displayed.acceptingOrders)
        assertEquals(stale.updatedAt, displayed.updatedAt)
        assertEquals("Shop temporarily suspended", storeStatusText(displayed, AppLanguage.English))
        assertEquals("Boutique temporairement suspendue", storeStatusText(displayed, AppLanguage.French))
        assertEquals(VendorStatusTone.Critical, storeStatusTone(displayed, true))
        assertEquals("Open", storeStatusText(stale, AppLanguage.English))
    }

    @Test fun legacySetupIsExplicitEvenWhenServerAllowsExistingOrders() {
        val legacy = state("NOT_CONFIGURED", configured = false).copy(canAcceptOrders = true)
        assertEquals("Setup needed", storeStatusText(legacy, AppLanguage.English))
        assertEquals("À configurer", storeStatusText(legacy, AppLanguage.French))
        assertEquals("Marchand inactif", storeStatusText(state("MERCHANT_INACTIVE", false), AppLanguage.French))
    }

    @Test fun dashboardBadgeRequiresConfirmedAvailability() {
        val accepting = state("OPEN", open = true).copy(canAcceptOrders = true)
        val legacy = accepting.copy(openStatus = "NOT_CONFIGURED", configured = false)

        assertTrue(accepting.isDashboardOnline(statusCurrent = true))
        assertTrue(legacy.isDashboardOnline(statusCurrent = true))
        assertFalse(legacy.copy(canAcceptOrders = null).isDashboardOnline(statusCurrent = true))
        assertFalse(accepting.isDashboardOnline(statusCurrent = false))
        assertFalse(accepting.copy(canAcceptOrders = false).isDashboardOnline(statusCurrent = true))
        assertFalse(accepting.copy(openStatus = "OUTSIDE_HOURS").isDashboardOnline(statusCurrent = true))
        assertFalse(accepting.showModerationSuspension().isDashboardOnline(statusCurrent = true))
    }

    @Test fun everySupportedStateHasFriendlyTranslatedText() {
        listOf("OPEN", "PAUSED", "NOT_ACCEPTING_ORDERS", "TEMPORARILY_CLOSED",
            "CLOSED_BY_EXCEPTION", "OUTSIDE_HOURS", "MERCHANT_INACTIVE", "UNAVAILABLE").forEach { raw ->
            AppLanguage.entries.forEach { language ->
                val label = storeStatusText(state(raw), language)
                assertNotEquals(raw, label)
                assertFalse(label.contains('_'))
                assertTrue(label.isNotBlank())
            }
        }
        assertEquals("Hors horaires", storeStatusText(state("OUTSIDE_HOURS"), AppLanguage.French))
    }

    @Test fun unknownStateDoesNotClaimOpenAndSupportedLegacyBooleanStillWorks() {
        assertEquals("Unavailable", storeStatusText(state("FUTURE_UNKNOWN", open = true), AppLanguage.English))
        assertEquals("Open", storeStatusText(state(null, open = true), AppLanguage.English))
        assertEquals("Paused", storeStatusText(state(null, open = false), AppLanguage.English))
    }

    @Test fun staleOrUnrecognizedStatesDoNotSignalCurrentOrderability() {
        val acceptingOrders = state("OPEN", open = true).copy(canAcceptOrders = true)
        assertEquals(VendorStatusTone.Active, storeStatusTone(acceptingOrders, isCurrent = true))
        assertEquals(VendorStatusTone.Neutral, storeStatusTone(acceptingOrders, isCurrent = false))
        assertEquals(VendorStatusTone.Critical, storeStatusTone(acceptingOrders.copy(openStatus = "FUTURE_UNKNOWN"), isCurrent = true))
        assertEquals(VendorStatusTone.Attention, storeStatusTone(acceptingOrders.copy(openStatus = "OUTSIDE_HOURS"), isCurrent = true))
    }
}
