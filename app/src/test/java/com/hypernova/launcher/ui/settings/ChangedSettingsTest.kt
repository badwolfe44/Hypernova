package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import com.hypernova.launcher.ui.theme.StyleConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The Changed settings page (#90): a row is listed when what it shows
// differs from a fresh install's, by page, with its value now and its
// default; nothing else is.
class ChangedSettingsTest {

    private val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
    private val onOff = { on: Boolean -> if (on) "On" else "Off" }

    private fun toggle(title: Int, visibleIf: (LauncherPrefs) -> Boolean = { true }) =
        SettingItem.Toggle(title, get = { it.dockEnabled }, set = {}, visibleIf = visibleIf)

    private val slider = SettingItem.Slider(
        11, min = 2, max = 9, get = { it.drawerColumns }, set = {}, display = { "$it columns" }
    )
    private val choice = SettingItem.Row(12, subtitle = { it.drawerStyle.name }, onClick = {})
    private val action = SettingItem.Row(13, onClick = {})

    private fun changes(prefs: LauncherPrefs, vararg pages: SettingsSection) =
        ChangedSettings.of(pages.toList(), prefs, defaults, onOff)

    @Test
    fun freshSettingsHaveNothingChanged() {
        val page = SettingsSection(1, listOf(toggle(10), slider, choice, action))

        assertTrue(changes(defaults, page).isEmpty())
    }

    @Test
    fun eachChangedRowIsListedWithItsValueAndDefault() {
        val page = SettingsSection(1, listOf(SettingItem.Header(9), toggle(10), slider, choice, action))
        val prefs = defaults.copy(
            dockEnabled = !defaults.dockEnabled,
            drawerColumns = defaults.drawerColumns + 1
        )

        val found = changes(prefs, page)

        assertEquals(listOf(10, 11), found.map { it.row.title })
        assertEquals(onOff(!defaults.dockEnabled), found[0].now)
        assertEquals(onOff(defaults.dockEnabled), found[0].default)
        assertEquals("${defaults.drawerColumns + 1} columns", found[1].now)
        assertEquals("${defaults.drawerColumns} columns", found[1].default)
    }

    @Test
    fun rowsAreGroupedByPageInPageOrder() {
        val dock = SettingsSection(1, listOf(toggle(10)))
        val drawer = SettingsSection(2, listOf(slider))
        val prefs = defaults.copy(dockEnabled = !defaults.dockEnabled, drawerColumns = 3)

        assertEquals(listOf(2, 1), changes(prefs, drawer, dock).map { it.page })
    }

    @Test
    fun aRowNoSettingCanBringBackOrNamingTheUsersOwnThingIsLeftOut() {
        val page = SettingsSection(1, listOf(toggle(10, visibleIf = { false }), toggle(0)))

        assertTrue(changes(defaults.copy(dockEnabled = !defaults.dockEnabled), page).isEmpty())
    }

    @Test
    fun aRowASettingHidesIsStillListed() {
        val hidden = toggle(10).hiddenWhen { SettingItem.HiddenBy(3, SettingItem.HiddenBy.Needs.ON) }
        val page = SettingsSection(1, listOf(hidden))

        assertEquals(listOf(10), changes(defaults.copy(dockEnabled = !defaults.dockEnabled), page).map { it.row.title })
    }

    @Test
    fun aNoticesTextIsNotASetting() {
        val notice = SettingItem.Row(
            14, subtitle = { it.drawerStyle.name }, onClick = {}, look = SettingItem.RowLook(tappable = false)
        )
        val prefs = defaults.copy(drawerStyle = com.hypernova.launcher.ui.DrawerStyle.entries.first { it != defaults.drawerStyle })

        assertEquals(listOf(12), changes(prefs, SettingsSection(1, listOf(notice, choice))).map { it.row.title })
    }

    @Test
    fun aStyleTargetCountsWhenItsSurfaceChanges() {
        val target = SettingItem.StyleTarget(15, SurfaceId.DOCK, {})
        val other = SettingItem.StyleTarget(16, SurfaceId.FOLDER, {})
        val styled = StyleConfig.decode(defaults.styleConfig)
            .with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.4f)).encode()

        val found = changes(defaults.copy(styleConfig = styled), SettingsSection(1, listOf(target, other))).single()

        assertEquals(15, found.row.title)
        assertNull(found.now)
        assertNull(found.default)
    }

    @Test
    fun aStatusRowIsNeverRead() {
        var reads = 0
        val status = SettingItem.Row(
            18, subtitle = { reads++; "read ${reads}" }, onClick = {}, look = SettingItem.RowLook(status = true)
        )

        assertTrue(changes(defaults, SettingsSection(1, listOf(status))).isEmpty())
        assertEquals(0, reads)
    }

    @Test
    fun aRowKeptOutsideTheSettingsIsComparedThroughOutside() {
        // Its subtitle reads its own store, the same whatever the settings.
        val export = SettingItem.Row(19, subtitle = { "Weekly" }, onClick = {})
        val page = SettingsSection(1, listOf(export, choice))
        fun found(now: String) = ChangedSettings.of(
            listOf(page), defaults, defaults, onOff,
            outside = { row -> if (row.title == 19) now to "Off" else null }
        )

        val changed = found("Weekly").single()
        assertEquals(19, changed.row.title)
        assertEquals("Weekly", changed.now)
        assertEquals("Off", changed.default)
        assertTrue(found("Off").isEmpty())
    }

    @Test
    fun aRowWhoseValueFailsIsTakenAsUnchanged() {
        val broken = SettingItem.Row(17, subtitle = { error("no value") }, onClick = {})

        assertTrue(changes(defaults.copy(dockEnabled = !defaults.dockEnabled), SettingsSection(1, listOf(broken))).isEmpty())
    }

    // A switch kept beside the settings (#105) is changed when its own value
    // differs from the default it carries, whatever the settings hold.
    @Test
    fun aSwitchKeptOutsideIsJudgedAgainstItsOwnDefault() {
        var on = false
        val outside = SettingItem.Toggle(21, get = { on }, set = {}).keptOutside(false)
        val page = SettingsSection(1, listOf(outside))

        assertTrue(changes(defaults, page).isEmpty())
        on = true
        val changed = changes(defaults, page).single()
        assertEquals("On", changed.now)
        assertEquals("Off", changed.default)
    }
}
