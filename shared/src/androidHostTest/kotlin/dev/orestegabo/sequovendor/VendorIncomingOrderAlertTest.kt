package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.orders.FiniteVendorIncomingOrderAlert
import dev.orestegabo.sequovendor.core.orders.VendorAlertCancellation
import dev.orestegabo.sequovendor.core.orders.VendorIncomingOrderPlayback
import dev.orestegabo.sequovendor.core.orders.decodeVendorIncomingReceipts
import dev.orestegabo.sequovendor.core.orders.encodeVendorIncomingReceipt
import dev.orestegabo.sequovendor.core.orders.vendorIncomingReceiptKey
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.ui.orders.incomingOrderCountdown
import kotlin.test.*
import sequovendor.shared.generated.resources.*

class VendorIncomingOrderAlertTest {
    @Test fun responseCountdownKeepsTheServerWindowAndSpellsOutItsDuration() {
        val french = incomingOrderCountdown(Res.string.incoming_order_response_countdown, 14 * 60_000L + 58_250L, AppLanguage.French)
        assertEquals("Répondez dans 14:59", french.visible)
        assertEquals("Répondez dans 14 minutes 59 secondes", french.spoken)
        val english = incomingOrderCountdown(Res.string.incoming_order_response_countdown, 60_001L, AppLanguage.English)
        assertEquals("Respond within 1:01", english.visible)
        assertEquals("Respond within 1 minute 1 second", english.spoken)
    }

    @Test fun alertCountdownUsesItsOwnWindowAndClampsElapsedTimeToZero() {
        val firstMinute = incomingOrderCountdown(Res.string.incoming_order_alert_countdown, 60_000L, AppLanguage.French)
        assertEquals("L’alerte se ferme dans 1:00", firstMinute.visible)
        assertEquals("L’alerte se ferme dans 1 minute", firstMinute.spoken)
        val elapsed = incomingOrderCountdown(Res.string.incoming_order_alert_countdown, -1L, AppLanguage.English)
        assertEquals("Alert closes in 0:00", elapsed.visible)
        assertEquals("Alert closes in 0 seconds", elapsed.spoken)
    }

    @Test fun serverRemainingWindowIsBoundedAndSameOrderCannotExtendIt() {
        val fixture = AlertFixture()
        fixture.alert.start("paid-order", 90_000)
        assertEquals(1, fixture.starts)
        fixture.advanceTo(30_000)
        fixture.alert.start("paid-order", 60_000)
        assertEquals(1, fixture.starts)
        fixture.advanceTo(59_999)
        assertTrue(fixture.playing)
        fixture.advanceTo(60_000)
        assertFalse(fixture.playing)
        fixture.advanceTo(60_001)
        assertFalse(fixture.playing)
    }

    @Test fun oldFortyFiveSecondServerSnapshotKeepsItsOriginalStopTime() {
        val fixture = AlertFixture()
        fixture.alert.start("old-policy-order", 45_000)
        fixture.advanceTo(44_999)
        assertTrue(fixture.playing)
        fixture.advanceTo(45_000)
        assertFalse(fixture.playing)
    }

    @Test fun updatedServerDeadlineCanShortenAnActiveAlert() {
        val fixture = AlertFixture()
        fixture.alert.start("paid-order", 60_000)
        fixture.advanceTo(5_000)
        fixture.alert.start("paid-order", 1_000)
        fixture.advanceTo(6_000)
        assertFalse(fixture.playing)
    }

    @Test fun countdownTicksDoNotRescheduleTheSameNativeDeadline() {
        val fixture = AlertFixture()
        fixture.alert.start("paid-order", 60_000)
        for (elapsed in 250L..2_000L step 250) {
            fixture.advanceTo(elapsed)
            fixture.alert.start("paid-order", 60_000 - elapsed)
        }
        assertEquals(1, fixture.starts)
        assertEquals(1, fixture.timers.size)
        fixture.advanceTo(60_000)
        assertFalse(fixture.playing)
    }

    @Test fun playbackSetupCannotLeaveAnExpiredAlertRunning() {
        val fixture = AlertFixture()
        fixture.preparationMillis = 1_000
        fixture.alert.start("late-paid-order", 1_000)
        assertFalse(fixture.playing)
        assertTrue(fixture.timers.isEmpty())
    }

    @Test fun cancelledOldTimerCannotStopAnotherOrderAndStopIsIdempotent() {
        val fixture = AlertFixture()
        fixture.alert.start("first", 10_000)
        val stale = fixture.timers.last().callback
        fixture.advanceTo(1_000)
        fixture.alert.start("second", 20_000)
        stale()
        assertTrue(fixture.playing)
        fixture.alert.stop()
        fixture.alert.stop()
        fixture.advanceTo(30_000)
        assertFalse(fixture.playing)
        assertEquals(2, fixture.starts)
    }

    @Test fun expiredBlankOrBackgroundRequestsNeverPlay() {
        val fixture = AlertFixture()
        fixture.alert.start("paid-order", 0)
        fixture.alert.start(" ", 60_000)
        fixture.foreground = false
        fixture.alert.start("paid-order", 60_000)
        assertEquals(0, fixture.starts)
        assertFalse(fixture.playing)
    }

    @Test fun disposedAlertCannotBeRestartedByAnOldUiCallback() {
        val fixture = AlertFixture()
        fixture.alert.start("paid-order", 60_000)
        fixture.alert.dispose()
        fixture.alert.start("another-order", 60_000)
        fixture.advanceTo(70_000)
        assertFalse(fixture.playing)
        assertEquals(1, fixture.starts)
    }

    @Test fun receiptsAreScopedBoundedAndCorruptionFailsClosed() {
        assertNotEquals(vendorIncomingReceiptKey("owner|merchant-a|api"), vendorIncomingReceiptKey("owner|merchant-b|api"))
        var encoded: String? = null
        repeat(260) { encoded = encodeVendorIncomingReceipt(decodeVendorIncomingReceipts(encoded), "order-$it") }
        val ids = decodeVendorIncomingReceipts(encoded)
        assertEquals(256, ids.size)
        assertFalse("order-0" in ids)
        assertEquals("order-259", ids.last())
        assertEquals(256, decodeVendorIncomingReceipts(encodeVendorIncomingReceipt(ids, "order-259")).size)
        assertFailsWith<IllegalStateException> { decodeVendorIncomingReceipts("not-json") }
        assertFailsWith<IllegalStateException> { decodeVendorIncomingReceipts("[\"same\",\"same\"]") }
    }

    private class AlertFixture {
        data class Timer(val at: Long, val callback: () -> Unit, var cancelled: Boolean = false)
        var now = 0L
        var starts = 0
        var playing = false
        var foreground = true
        var preparationMillis = 0L
        val timers = mutableListOf<Timer>()
        val alert = FiniteVendorIncomingOrderAlert(
            nowMillis = { now },
            schedule = { delay, callback ->
                val timer = Timer(now + delay, callback)
                timers += timer
                VendorAlertCancellation { timer.cancelled = true }
            },
            playback = object : VendorIncomingOrderPlayback {
                override fun start() {
                    starts++
                    now += preparationMillis
                    playing = true
                }
                override fun stop() { playing = false }
            },
            isForeground = { foreground },
        )
        fun advanceTo(time: Long) {
            now = time
            timers.toList().filter { !it.cancelled && it.at <= now }.forEach {
                it.cancelled = true
                it.callback()
            }
        }
    }
}
