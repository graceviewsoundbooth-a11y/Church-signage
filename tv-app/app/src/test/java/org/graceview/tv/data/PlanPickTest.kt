package org.graceview.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PlanPickTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun at(month: Int, day: Int, hour: Int, min: Int = 0) = ZonedDateTime.of(2026, month, day, hour, min, 0, 0, zone)

    // Christmas Eve 2026 is a Thursday; the next Worship Service is Sunday Dec 27.
    private val now = at(12, 24, 17, 0)
    private val today = now.toLocalDate()
    private val lastSunday = PlanRef("1", "Worship Service", "p20", "", at(12, 20, 10, 30))
    private val nextSunday = PlanRef("1", "Worship Service", "p27", "", at(12, 27, 10, 30))
    private val christmasEve = PlanRef("2", "Special Services", "pce", "Christmas Eve 2026", at(12, 24, 18, 0))

    @Test
    fun mainServiceTypePlanTodayWins() {
        val sunday = PlanRef("1", "Worship Service", "p24", "", at(12, 24, 10, 30))
        assertEquals("p24", PlanPick.choose(today, now, sunday, null) { listOf(christmasEve) }?.id)
        assertEquals("p24", PlanPick.choose(today, now, lastSunday, sunday) { listOf(christmasEve) }?.id)
    }

    @Test
    fun specialServiceInAnotherServiceTypeShowsOnItsDay() {
        assertEquals("pce", PlanPick.choose(today, now, lastSunday, nextSunday) { listOf(christmasEve) }?.id)
    }

    @Test
    fun specialServiceStillShowsAfterItStarts() {
        val later = at(12, 24, 19, 0)
        assertEquals("pce", PlanPick.choose(later.toLocalDate(), later, lastSunday, nextSunday) { listOf(christmasEve) }?.id)
    }

    @Test
    fun rehearsalNightWithNothingElseTodayShowsNextSunday() {
        val thursday = at(12, 17, 19, 0)
        var looked = false
        val pick = PlanPick.choose(thursday.toLocalDate(), thursday, lastSunday, nextSunday) { looked = true; listOf(christmasEve) }
        assertEquals("p27", pick?.id)
        assertEquals(true, looked)
    }

    @Test
    fun otherServiceTypesAreOnlyAskedWhenTheMainOneHasNothingToday() {
        val sunday = PlanRef("1", "Worship Service", "p24", "", at(12, 24, 10, 30))
        var looked = false
        PlanPick.choose(today, now, sunday, null) { looked = true; emptyList() }
        assertEquals(false, looked)
    }

    @Test
    fun twoSpecialServicesTodayPicksTheOneNearestNow() {
        val early = PlanRef("3", "Events", "pearly", "Christmas Eve Lunch", at(12, 24, 11, 0))
        assertEquals("pce", PlanPick.choose(today, now, lastSunday, nextSunday) { listOf(early, christmasEve) }?.id)
    }

    @Test
    fun nothingAnywhereGivesNoPlan() {
        assertNull(PlanPick.choose(today, now, lastSunday, null) { emptyList() })
    }
}
