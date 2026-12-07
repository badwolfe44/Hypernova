package com.hypernova.launcher.data.imports

import com.hypernova.launcher.data.LauncherRepository
import org.junit.Assert.assertEquals
import org.junit.Test

// What the dialog before restoring another launcher's backup says it holds.
class ImportSummaryTest {

    private fun intent(component: String) = IntentText.parse(
        "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;component=$component;end"
    )

    private fun app(id: Long, component: String, page: Int = 0, title: String = component.substringBefore('/')) =
        ForeignItem(id, ForeignKind.APP, ForeignPlace.DESKTOP, page = page, title = title, intent = intent(component))

    private fun installedOnly(vararg packages: String): (String, Long) -> Boolean =
        { pkg, _ -> pkg in packages }

    @Test
    fun countsIconsFoldersWidgetsAndPages() {
        val layout = ForeignLayout(
            listOf(
                app(1, "com.mail/.Main"),
                app(2, "com.maps/.Main", page = 2),
                ForeignItem(3, ForeignKind.FOLDER, ForeignPlace.DESKTOP, page = 1, title = "Work"),
                app(4, "com.chat/.Main").copy(place = ForeignPlace.FOLDER, parentId = 3),
                app(5, "com.dial/.Main").copy(place = ForeignPlace.DOCK),
                ForeignItem(
                    6, ForeignKind.APP_SHORTCUT, ForeignPlace.DESKTOP,
                    intent = intent("com.mail/.Main"), shortcutId = "compose"
                ),
                ForeignItem(7, ForeignKind.WIDGET, ForeignPlace.DESKTOP, widgetProvider = "com.clock/.Widget")
            ),
            ForeignGrid()
        )
        val summary = ImportSummary.of(layout) { _, _ -> true }
        assertEquals(5, summary.icons)
        assertEquals(1, summary.folders)
        assertEquals(1, summary.widgets)
        // Real page numbers keep the empty ones between.
        assertEquals(3, summary.pages)
        assertEquals(emptyList<String>(), summary.missingApps)
        assertEquals(emptyList<String>(), summary.missingWidgetApps)
    }

    @Test
    fun namesEachMissingAppOnceInBackupOrder() {
        val layout = ForeignLayout(
            listOf(
                app(1, "com.mail/.Main", title = "Mail"),
                app(2, "com.gone/.Main", title = "Gone"),
                app(3, "com.gone/.Other", title = "Gone again"),
                app(4, "com.blank/.Main", title = ""),
                ForeignItem(5, ForeignKind.WIDGET, ForeignPlace.DESKTOP, widgetProvider = "com.weather/.Widget"),
                // A web link needs no app.
                ForeignItem(6, ForeignKind.INTENT, ForeignPlace.DESKTOP, intent = IntentText.parse("https://x.org#Intent;end"))
            ),
            ForeignGrid()
        )
        val summary = ImportSummary.of(layout, installed = installedOnly("com.mail"))
        assertEquals(listOf("Gone", "com.blank"), summary.missingApps)
        // A widget of a missing app is left out, not kept greyed.
        assertEquals(listOf("com.weather"), summary.missingWidgetApps)
    }

    @Test
    fun anotherProfilesAppIsLookedUpForThatProfile() {
        val layout = ForeignLayout(
            listOf(app(1, "com.mail/.Main"), app(2, "com.mail/.Main").copy(userSerial = 10L, title = "Work mail")),
            ForeignGrid()
        )
        val summary = ImportSummary.of(layout) { _, serial -> serial == 0L }
        assertEquals(listOf("Work mail"), summary.missingApps)
    }

    @Test
    fun onASecondaryUserTheMainProfilesAppsAreLookedUpAsItsOwn() {
        val layout = ForeignLayout(
            listOf(
                app(1, "com.mail/.Main", title = "Mail"),
                app(2, "com.gone/.Main", title = "Gone"),
                app(3, "com.work/.Main", title = "Work").copy(userSerial = 10L)
            ),
            ForeignGrid()
        )
        val asked = mutableListOf<Long>()
        val summary = ImportSummary.of(layout, ownUserSerial = 7L) { pkg, serial ->
            asked += serial
            pkg == "com.mail" && serial == 7L
        }
        assertEquals(listOf(7L, 7L, 10L), asked)
        assertEquals(listOf("Gone", "Work"), summary.missingApps)
    }

    @Test
    fun aMissingAppIsNamedByItsIconNotItsShortcut() {
        fun shortcut(id: Long, component: String, title: String) = ForeignItem(
            id, ForeignKind.APP_SHORTCUT, ForeignPlace.DESKTOP,
            title = title, intent = intent(component), shortcutId = "s$id"
        )
        val layout = ForeignLayout(
            listOf(
                shortcut(1, "com.gmail/.Main", "Compose"),
                ForeignItem(2, ForeignKind.WIDGET, ForeignPlace.DESKTOP, title = "Inbox", widgetProvider = "com.cal/.Widget"),
                app(3, "com.gmail/.Main", title = "Gmail"),
                shortcut(4, "com.notes/.Main", "New note"),
                app(5, "com.cal/.Main", title = "Calendar")
            ),
            ForeignGrid()
        )
        val summary = ImportSummary.of(layout, installed = installedOnly())
        // In the order the backup first has each app; one only a shortcut
        // names goes by its package.
        assertEquals(listOf("Gmail", "Calendar", "com.notes"), summary.missingApps)
        // An app with an icon and a widget: its icon greyed, its widget left out.
        assertEquals(listOf("Calendar"), summary.missingWidgetApps)
    }

    @Test
    fun pageIdsCountOnlyThePagesUsed() {
        val layout = ForeignLayout(
            listOf(app(1, "a.b/.M", page = 7), app(2, "c.d/.M", page = 42), app(3, "e.f/.M", page = 42)),
            ForeignGrid(),
            literalPages = false
        )
        assertEquals(2, ImportSummary.of(layout) { _, _ -> true }.pages)
        // The pages the backup says it has, as the import makes them.
        val stated = layout.copy(grid = ForeignGrid(pageCount = 5))
        assertEquals(5, ImportSummary.of(stated) { _, _ -> true }.pages)
    }

    @Test
    fun pagesFollowTheStatedCountAndStayWithinTheLimit() {
        val stated = ForeignLayout(listOf(app(1, "a.b/.M")), ForeignGrid(pageCount = 4))
        assertEquals(4, ImportSummary.of(stated) { _, _ -> true }.pages)
        val far = ForeignLayout(listOf(app(1, "a.b/.M", page = 500)), ForeignGrid())
        assertEquals(LauncherRepository.MAX_PAGES, ImportSummary.of(far) { _, _ -> true }.pages)
        val empty = ForeignLayout(emptyList(), ForeignGrid())
        assertEquals(1, ImportSummary.of(empty) { _, _ -> true }.pages)
    }

    @Test
    fun aDrawerFolderOnHomeCountsWithItsApps() {
        val layout = ForeignLayout(
            listOf(app(1, "com.launcher/FOLDER:5", title = "Games")),
            ForeignGrid(),
            groups = listOf(
                ForeignGroup(
                    5, "Games", folder = true, order = 0,
                    apps = listOf(ForeignApp("com.chess", null), ForeignApp("com.go", "com.go.Main"))
                )
            )
        )
        val summary = ImportSummary.of(layout, installed = installedOnly("com.go"))
        assertEquals(1, summary.folders)
        assertEquals(2, summary.icons)
        assertEquals(listOf("com.chess"), summary.missingApps)
    }
}
