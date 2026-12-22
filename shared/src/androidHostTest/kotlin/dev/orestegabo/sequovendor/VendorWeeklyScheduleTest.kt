package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.model.OpeningHoursDay
import dev.orestegabo.sequovendor.ui.store.groupWeeklySchedule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VendorWeeklyScheduleTest {
    private fun open(day: Int, closesAt: String = "20:00") = OpeningHoursDay(day, "08:00", closesAt)
    private fun closed(day: Int) = OpeningHoursDay(day, "", "", closed = true)

    @Test
    fun completeUniformWeekdaysAndWeekendAreGroupedSeparately() {
        val hours = (1..5).map { open(it) } + (6..7).map { open(it, "18:00") }
        val rows = groupWeeklySchedule(hours.reversed())

        assertEquals(listOf(1..5, 6..7), rows.map { it.days })
        assertEquals(listOf("20:00", "18:00"), rows.map { it.schedule.closesAt })
    }

    @Test
    fun mixedWeekdaysKeepEachDayAndUniformClosedWeekendStillGroups() {
        val hours = (1..4).map { open(it) } + listOf(open(5, "18:00"), closed(6), closed(7))
        val rows = groupWeeklySchedule(hours)

        assertEquals(listOf(1..1, 2..2, 3..3, 4..4, 5..5, 6..7), rows.map { it.days })
        assertEquals("18:00", rows[4].schedule.closesAt)
        assertTrue(rows.last().schedule.closed)
    }

    @Test
    fun partialSchedulesDoNotClaimFullGroupsAndManualHoursHaveNoRows() {
        val hours = (1..4).map { open(it) } + open(6)

        assertEquals(listOf(1..1, 2..2, 3..3, 4..4, 6..6), groupWeeklySchedule(hours).map { it.days })
        assertTrue(groupWeeklySchedule(emptyList()).isEmpty())
    }
}
