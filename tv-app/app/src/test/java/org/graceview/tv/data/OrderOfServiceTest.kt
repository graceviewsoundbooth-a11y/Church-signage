package org.graceview.tv.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class OrderOfServiceTest {
    private val zone = ZoneId.of("America/Chicago")
    private val start = ZonedDateTime.of(2026, 11, 8, 10, 30, 0, 0, zone)
    private val plan = Plan(
        title = "Worship Service", date = LocalDate.of(2026, 11, 8), serviceStart = start,
        items = listOf(
            PlanItem("Pre-Service", "header", 0, "", "pre"),
            PlanItem("Countdown Slides/Video", "media", 600, "", "pre"),
            PlanItem("Opening Worship", "header", 0, "", "during"),
            PlanItem("Made For More", "song", 369, "C", "during"),
            PlanItem("Welcome", "item", 60, "", "during"),
            PlanItem("Back To Life", "song", 254, "B", "during"),
        ),
        people = emptyList(), notes = emptyList(), updatedAt = 0L,
    )

    private fun times(rows: List<OosRow>) = rows.map { it.start?.toLocalTime()?.toString() }

    @Test
    fun keepsPlanOrderAndPreServiceEndsAtServiceTime() {
        val rows = GreenRoomLogic.orderOfService(plan, start.minusHours(1), emptyList())
        assertEquals(plan.items.map { it.title }, rows.map { it.title })
        assertEquals(listOf(null, "10:20", null, "10:30", "10:36:09", "10:37:09"), times(rows))
    }

    @Test
    fun proPresenterPlaylistItemSetsNow() {
        // Clock says Made For More, but ProPresenter is on Welcome.
        val rows = GreenRoomLogic.orderOfService(plan, start.plusMinutes(2), listOf("Welcome", "Some Presentation"))
        assertEquals(ItemState.Now, rows[4].state)
        assertEquals(ItemState.Done, rows[3].state)
        assertEquals(ItemState.Upcoming, rows[5].state)
    }

    @Test
    fun numberedVocalPositionsFillHandhelds() {
        val p = plan.copy(people = listOf(
            PlanPerson("Robert Santana", "2 Second", "Worship", "C", ""),
            PlanPerson("Colleen Dyson", "3 Third", "Worship", "C", ""),
            PlanPerson("Rick Kingham", "Drums", "Worship", "C", ""),
            PlanPerson("Declined Person", "1 First", "Worship", "D", ""),
            PlanPerson("Larry Womack", "Pastor", "Speakers", "C", ""),
        ))
        val settings = GreenRoomSettings(
            micSource = "Position name",
            micMap = listOf(
                MicMapRow("HH 1", null, ""), MicMapRow("HH 2", null, ""), MicMapRow("HH 3", null, ""),
                MicMapRow("HS 1", null, "", "pastor"),
            ),
        )
        val mics = GreenRoomLogic.mics(settings, p, null)
        assertEquals(listOf("", "Robert Santana", "Colleen Dyson", "Larry Womack"), mics.map { it.name })
        assertEquals(listOf("", "2 Second", "3 Third", "Pastor"), mics.map { it.role })
    }

    @Test
    fun clockSetsNowWithoutProPresenter() {
        val rows = GreenRoomLogic.orderOfService(plan, start.plusMinutes(2), emptyList())
        assertEquals(ItemState.Now, rows[3].state)
    }
    // ---- Christmas Eve 2026: ProPresenter names that differ from the plan's titles ----

    private val eveStart = ZonedDateTime.of(2026, 12, 24, 18, 0, 0, 0, zone)
    private val eve = Plan(
        title = "Christmas Eve", date = LocalDate.of(2026, 12, 24), serviceStart = eveStart,
        items = listOf(
            PlanItem("Pre-Service", "header", 0, "", "pre"),
            PlanItem("Countdown Slides/Video", "media", 300, "", "pre"),
            PlanItem("Worship", "header", 0, "", "during"),
            PlanItem("O Come All Ye Faithful/Sing to the King", "song", 360, "G", "during"),
            PlanItem("Hark Hallelujah", "song", 300, "A", "during"),
            PlanItem("Christmas Eve Offering", "item", 240, "", "during"),
            PlanItem("Message", "item", 1500, "", "during"),
        ),
        people = emptyList(), notes = emptyList(), updatedAt = 0L,
    )

    private fun nowTitle(rows: List<OosRow>) = rows.single { it.state == ItemState.Now }.title

    @Test
    fun looseNamesMatchChristmasEve() {
        // The clock alone would say the first song; each ProPresenter name should win over it.
        val t = eveStart.plusMinutes(1)
        assertEquals("Countdown Slides/Video", nowTitle(GreenRoomLogic.orderOfService(eve, t, listOf("Christmas Eve Countdown-1"))))
        assertEquals("Message", nowTitle(GreenRoomLogic.orderOfService(eve, t, listOf("Sermon - Christmas Eve 2026"))))
        assertEquals("Hark Hallelujah", nowTitle(GreenRoomLogic.orderOfService(eve, t, listOf("Hark Hallelujah - [ Graceview ]"))))
        assertEquals("O Come All Ye Faithful/Sing to the King", nowTitle(GreenRoomLogic.orderOfService(eve,
            eveStart.plusMinutes(8), listOf("Oh Come, All Ye Faithful-Sing to the King - [ Graceview ]"))))
    }

    @Test
    fun looseMatchRules() {
        assertTrue(ProMatch.looseMatch("You've Been So Good", "You_ve Been So Good - [ Default ]"))
        assertTrue(ProMatch.looseMatch("Offering", "Slides Giving"))
        assertTrue(ProMatch.looseMatch("Goodbye", "Slides GoodBye"))
        assertFalse(ProMatch.looseMatch("Christmas Eve Offering", "Christmas Eve Countdown-1"))
        assertFalse(ProMatch.looseMatch("Welcome", "Slides GoodBye"))
    }

    @Test
    fun playlistPositionWinsWhenItIsThisPlansPlaylist() {
        // Live on the 5th Planning Center item (Hark Hallelujah), under a name that matches nothing.
        val pos = ProPosition("Christmas Eve - December 24, 2026", 4, eve.items.size)
        val rows = GreenRoomLogic.orderOfService(eve, eveStart.plusMinutes(1), listOf("Some Other Name"), pos)
        assertEquals("Hark Hallelujah", nowTitle(rows))
    }

    @Test
    fun playlistPositionIgnoredWhenOutdatedOrOtherDay() {
        val t = eveStart.plusMinutes(1)
        // The playlist is missing items the plan has since gained: names, then the clock.
        val old = ProPosition("Christmas Eve - December 24, 2026", 4, eve.items.size - 1)
        assertEquals("O Come All Ye Faithful/Sing to the King", nowTitle(GreenRoomLogic.orderOfService(eve, t, emptyList(), old)))
        // Another day's playlist.
        val other = ProPosition("Worship Service - December 27, 2026", 4, eve.items.size)
        assertEquals("Message", nowTitle(GreenRoomLogic.orderOfService(eve, t, listOf("Message"), other)))
        // Live on an item ProPresenter added itself.
        assertNull(ProMatch.byPosition(eve.items, eve.date, ProPosition("December 24, 2026", null, eve.items.size)))
    }

    @Test
    fun playlistEntriesCountOnlyPlanningCenterItems() {
        val json = Json.parseToJsonElement("""
            {"id":{"uuid":"pl","name":"Christmas Eve - December 24, 2026","index":0},"items":[
              {"id":{"uuid":"a","name":"Pre-Service","index":0},"type":"header","is_pco":true},
              {"id":{"uuid":"x","name":"Slides Welcome","index":1},"type":"presentation","is_pco":false},
              {"id":{"uuid":"b","name":"Christmas Eve Countdown-1","index":2},"type":"presentation","is_pco":true},
              {"id":{"uuid":"c","name":"Slides GoodBye","index":3},"type":"presentation","is_pco":false}
            ]}""")
        val entries = ProPresenterClient.playlistEntries(json)
        assertEquals(ProPosition("P", 1, 2), ProPresenterClient.positionOf("P", entries, "b", 2))
        // Found by index when the uuid isn't given.
        assertEquals(ProPosition("P", 1, 2), ProPresenterClient.positionOf("P", entries, null, 2))
        // An item ProPresenter added itself has no place.
        assertEquals(ProPosition("P", null, 2), ProPresenterClient.positionOf("P", entries, "c", 3))
    }
}
