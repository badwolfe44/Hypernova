package com.supernova.launcher.ui

import com.supernova.launcher.R
import com.supernova.launcher.data.DeviceProfile
import com.supernova.launcher.data.LauncherPreferences
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.feed.CalendarCardSource
import com.supernova.launcher.ui.settings.PageDefaults
import com.supernova.launcher.ui.theme.StyleConfig
import com.supernova.launcher.ui.theme.SurfaceId
import com.supernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// At a glance (#128): what is stored and read back, data written before it,
// which event shows, the battery while charging, the song line, the details
// line's widths, where the band goes, and the Home page's reset.
class GlanceHeaderTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Kept in the style settings, as LauncherPrefs has no room for another
    // field. Style settings, stores and backups written before it have no
    // such keys, which read as off and 12 hours: no header, as before.
    @Test
    fun settingsAndBackupsWithoutTheKeysReadAsOff() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"],""" +
            """"loadAllPages":true,"pauseSeconds":9}"""
        val config = StyleConfig.decode(older)
        assertFalse(config.glanceHeader)
        assertEquals(12, config.glanceEventHours)
        assertTrue(config.loadAllPages)
        assertEquals(9, config.pauseSeconds)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertFalse(GlanceHeader.enabled(LauncherPrefs(styleConfig = older)))
        assertEquals(12, GlanceHeader.hours(LauncherPrefs(styleConfig = older)))
        assertFalse(GlanceHeader.enabled(LauncherPrefs()))
        assertFalse(GlanceHeader.enabled(LauncherPrefs(styleConfig = "not json")))

        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"infiniteScroll":true}""")
        assertFalse(GlanceHeader.enabled(backup))
        assertEquals(12, GlanceHeader.hours(backup))

        val store = LauncherPreferences.decode(
            androidx.datastore.preferences.core.mutablePreferencesOf(Pref.styleConfig.key to older)
        )
        assertFalse(GlanceHeader.enabled(store))
    }

    @Test
    fun theSettingsAreKeptBesideTheStyleSettingsAndInABackup() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = GlanceHeader.hoursInto(GlanceHeader.into(older, true), 3)
        val config = StyleConfig.decode(stored)
        assertTrue(config.glanceHeader)
        assertEquals(3, config.glanceEventHours)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), config.pinnedColors)
        assertEquals(
            StyleConfig.decode(older),
            StyleConfig.decode(GlanceHeader.hoursInto(GlanceHeader.into(stored, false), 12))
        )

        // Turned off at the default hours again, nothing is written.
        assertEquals("", GlanceHeader.into(GlanceHeader.into("", true), false))

        val prefs = LauncherPrefs(styleConfig = stored)
        val back = json.decodeFromString(LauncherPrefs.serializer(), json.encodeToString(LauncherPrefs.serializer(), prefs))
        assertTrue(GlanceHeader.enabled(back))
        assertEquals(3, GlanceHeader.hours(back))
    }

    @Test
    fun theHoursStayInTheirRange() {
        assertEquals(1, GlanceHeader.hours(GlanceHeader.hoursInto("", 0)))
        assertEquals(24, GlanceHeader.hours(GlanceHeader.hoursInto("", 99)))
        // A hand-edited backup's value out of range reads clamped.
        assertEquals(24, GlanceHeader.hours("""{"glanceEventHours":500}"""))
        assertEquals(1, GlanceHeader.hours("""{"glanceEventHours":-3}"""))
    }

    // The header stands above the pages, so it rebinds none of them; the
    // chrome pass reads the whole text and shows it.
    @Test
    fun theHeaderIsNotPartOfWhatAPageDraws() {
        val styled = StyleConfig().with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val on = GlanceHeader.hoursInto(GlanceHeader.into(styled, true), 5)
        assertEquals(StyleConfig.drawnKey(styled), StyleConfig.drawnKey(on))
        assertEquals("", StyleConfig.drawnKey(GlanceHeader.into("", true)))
    }

    @Test
    fun theNextTimedEventWithinTheHoursShows() {
        val now = 1_000_000_000L
        val hour = 60L * 60 * 1000
        val allDay = event(1, now - 2 * hour, allDay = true, end = now + 20 * hour)
        val soon = event(2, now + 2 * hour)
        val later = event(3, now + 5 * hour)
        val events = listOf(allDay, later, soon)
        // All-day events are left to the calendar card.
        assertEquals(soon, GlanceHeader.nextEvent(events, now, 12))
        assertEquals(soon, GlanceHeader.nextEvent(events, now, 3))
        assertNull(GlanceHeader.nextEvent(events, now, 1))
        assertNull(GlanceHeader.nextEvent(listOf(allDay), now, 24))
        assertNull(GlanceHeader.nextEvent(emptyList(), now, 24))
        // One under way shows while nothing starts before it ends; one over
        // since the read does not.
        val running = event(4, now - hour, end = now + hour)
        val over = event(5, now - 2 * hour, end = now - hour)
        assertEquals(running, GlanceHeader.nextEvent(listOf(soon, running, over), now, 12))
        assertEquals(soon, GlanceHeader.nextEvent(listOf(soon, over), now, 12))
        // Hours out of range are held to it.
        assertEquals(later, GlanceHeader.nextEvent(listOf(later), now, 99))
        assertNull(GlanceHeader.nextEvent(listOf(soon), now, 0))
    }

    // A long event under way (a working day, a trip over several days)
    // does not hide what comes up inside it: the next one to start before
    // it ends shows, and it shows again once nothing does.
    @Test
    fun aLongEventUnderWayGivesWayToTheNextOneInsideIt() {
        val now = 1_000_000_000L
        val hour = 60L * 60 * 1000
        val office = event(1, now - 2 * hour, end = now + 6 * hour)
        val meeting = event(2, now + 3 * hour)
        assertEquals(meeting, GlanceHeader.nextEvent(listOf(office, meeting), now, 12))
        // Past the window, the meeting is not next yet: the office shows.
        assertEquals(office, GlanceHeader.nextEvent(listOf(office, meeting), now, 2))
        val trip = event(3, now - 30 * hour, end = now + 50 * hour)
        assertEquals(meeting, GlanceHeader.nextEvent(listOf(trip, meeting), now, 12))
        assertEquals(trip, GlanceHeader.nextEvent(listOf(trip), now, 12))
        // Of two under way, the one ending first.
        val call = event(4, now - hour, end = now + hour)
        assertEquals(call, GlanceHeader.nextEvent(listOf(trip, call), now, 12))
        // One with no end read lasts: the next one shows.
        val open = event(5, now - hour, end = 0L)
        assertEquals(meeting, GlanceHeader.nextEvent(listOf(open, meeting), now, 12))
        assertEquals(open, GlanceHeader.nextEvent(listOf(open), now, 12))
    }

    @Test
    fun theBatteryShowsOnlyWhilePluggedIn() {
        assertEquals(85, GlanceHeader.chargingPercent(level = 85, scale = 100, plugged = 1))
        assertEquals(50, GlanceHeader.chargingPercent(level = 128, scale = 256, plugged = 2))
        assertEquals(100, GlanceHeader.chargingPercent(level = 120, scale = 100, plugged = 4))
        assertNull(GlanceHeader.chargingPercent(level = 85, scale = 100, plugged = 0))
        assertNull(GlanceHeader.chargingPercent(level = -1, scale = 100, plugged = 1))
        assertNull(GlanceHeader.chargingPercent(level = 85, scale = 0, plugged = 1))
    }

    @Test
    fun theSongLineShowsWhatIsPlaying() {
        assertEquals("Song · Band", GlanceHeader.songText("Song", "Band", playing = true))
        assertEquals("Song", GlanceHeader.songText(" Song ", "", playing = true))
        assertEquals("Band", GlanceHeader.songText("", "Band", playing = true))
        assertNull(GlanceHeader.songText("", " ", playing = true))
        assertNull(GlanceHeader.songText("Song", "Band", playing = false))
    }

    @Test
    fun theLongDetailsShareWhatTheShortOnesLeave() {
        val flex = listOf(true, false, false, true)
        // Everything fits: each keeps its own width.
        assertEquals(listOf(100, 40, 30, 80), GlanceHeader.fitWidths(listOf(100, 40, 30, 80), flex, 400))
        // Too long: a short event keeps its width, the song takes the rest.
        assertEquals(listOf(60, 40, 30, 70), GlanceHeader.fitWidths(listOf(60, 40, 30, 200), flex, 200))
        // Both long: half each.
        assertEquals(listOf(65, 40, 30, 65), GlanceHeader.fitWidths(listOf(300, 40, 30, 200), flex, 200))
        // No room left at all.
        assertEquals(listOf(0, 40, 30, 0), GlanceHeader.fitWidths(listOf(300, 40, 30, 200), flex, 50))
        assertEquals(emptyList<Int>(), GlanceHeader.fitWidths(emptyList(), emptyList(), 100))
    }

    // Under the status bar, or under a top search bar; the workspace starts
    // below the band.
    @Test
    fun theBandTakesItsOwnRoomAboveTheGrid() {
        val alone = GlanceHeader.place(statusInset = 60, barPagerTop = null, height = 150)
        assertEquals(60, alone.top)
        assertEquals(210, alone.pagerTop)
        val bar = BottomChrome.topBar(density = 2f, statusInset = 60)
        val under = GlanceHeader.place(statusInset = 60, barPagerTop = bar.pagerTop, height = 150)
        assertEquals(bar.pagerTop, under.top)
        assertEquals(bar.pagerTop + 150, under.pagerTop)
        // Taller at a larger font size.
        assertTrue(GlanceHeader.heightPx(2f, 1.3f) > GlanceHeader.heightPx(2f, 1f))
        assertTrue(GlanceHeader.heightPx(2f, 1f) > 0)
        // Lines measured taller (a tall font or script) get their room;
        // measured shorter, the band keeps its height.
        val usual = GlanceHeader.heightPx(2f, 1f)
        assertEquals(usual, GlanceHeader.heightPx(2f, 1f, measuredLines = 10))
        assertEquals(
            usual + 40,
            GlanceHeader.heightPx(2f, 1f, measuredLines = GlanceHeader.heightPx(2f, 1f) - 28 + 40)
        )
    }

    // The switch is on the Home screen page: its reset turns it off and
    // puts the hours back, keeping the rest of the style settings, its Undo
    // brings both back, and the Style tab's reset leaves them.
    @Test
    fun theHomePagesResetTurnsItOffAndItsUndoBringsItBack() {
        val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
        val styled = StyleConfig(pinnedColors = listOf("#112233"), nightLocation = "1,2")
            .with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f)).encode()
        val on = defaults.copy(styleConfig = GlanceHeader.hoursInto(GlanceHeader.into(styled, true), 4))

        val home = assertNotNull(PageDefaults.of(R.string.settings_section_home))
        val afterReset = PageDefaults.applied(on, home, defaults)
        assertFalse(GlanceHeader.enabled(afterReset))
        assertEquals(12, GlanceHeader.hours(afterReset))
        assertEquals(StyleConfig.decode(styled), StyleConfig.decode(afterReset.styleConfig))
        assertEquals(on, PageDefaults.applied(afterReset, home, on))
        assertFalse(PageDefaults.atDefaults(on, home, defaults))

        val style = assertNotNull(PageDefaults.of(R.string.style_tab))
        val afterStyle = PageDefaults.applied(on, style, defaults)
        assertTrue(GlanceHeader.enabled(afterStyle))
        assertEquals(4, GlanceHeader.hours(afterStyle))
    }

    private fun event(id: Long, begin: Long, allDay: Boolean = false, end: Long = begin + 30 * 60 * 1000) =
        CalendarCardSource.Event(
            eventId = id, title = "e$id", beginMs = begin, allDay = allDay,
            instanceBegin = begin, instanceEnd = end
        )
}
