package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.formatSpokenCfa
import dev.orestegabo.sequovendor.feature.settings.formatVendorTime
import dev.orestegabo.sequovendor.ui.components.useStackedVendorValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VendorReadableValuesTest {
    @Test
    fun serverTimeUsesShopTimezoneAndSelectedLanguageAcrossDayBoundaries() {
        val serverTime = "2026-12-11T23:05:00Z"
        assertEquals(
            "12 décembre 2026 à 0 h 05 · Africa/Porto-Novo",
            formatVendorTime(serverTime, "Africa/Porto-Novo", AppLanguage.French),
        )
        assertEquals(
            "December 12, 2026 at 12:05 AM · Africa/Porto-Novo",
            formatVendorTime(serverTime, "Africa/Porto-Novo", AppLanguage.English),
        )
        assertEquals(
            "December 11, 2026 at 11:05 PM · UTC",
            formatVendorTime(serverTime, "Invalid timezone", AppLanguage.English),
        )
        assertNull(formatVendorTime("unknown", "Africa/Lome", AppLanguage.French))
    }

    @Test
    fun spokenMoneyKeepsTheWholeServerAmountAndExpandsTheCurrency() {
        assertEquals("18500 francs CFA", formatSpokenCfa(18_500, AppLanguage.French))
        assertEquals("1 CFA franc", formatSpokenCfa(1, AppLanguage.English))
        assertEquals("moins 1 franc CFA", formatSpokenCfa(-1, AppLanguage.French))
        assertEquals("minus 9223372036854775808 CFA francs", formatSpokenCfa(Long.MIN_VALUE, AppLanguage.English))
    }

    @Test
    fun narrowAndLargeTextLayoutsStackStatusAndValueLabels() {
        assertTrue(useStackedVendorValues(widthDp = 280f, fontScale = 1f))
        assertTrue(useStackedVendorValues(widthDp = 390f, fontScale = 2f))
        assertFalse(useStackedVendorValues(widthDp = 390f, fontScale = 1f))
        assertFalse(useStackedVendorValues(widthDp = 780f, fontScale = 2f))
    }
}
