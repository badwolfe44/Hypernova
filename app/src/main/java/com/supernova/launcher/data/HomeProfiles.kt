package com.supernova.launcher.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

// Home profiles (#132): whole home layouts saved under a name ("Work",
// "Weekend") and switched between. A profile holds what the home screen
// shows - its pages, the dock, the folders and the widgets - and nothing
// else: the settings, feed cards and per-app looks stay as they are.
//
// The layouts are kept in a file of their own (HomeProfileStore), in the
// layout document's own format, so a later model version migrates them as
// it does the layout. Which profile the layout on show is lives beside the
// layout in the store (StoreKeys.activeHomeProfile), written in the same
// edit, so a switch cut short never leaves one profile's layout under the
// other's name.
@Serializable
data class HomeProfile(
    val id: String,
    val name: String,
    // Only the version, items, pageCount and defaultPage are used.
    val layout: LauncherModel = LauncherModel(version = CURRENT_MODEL_VERSION),
    val savedAtEpochMs: Long = 0L
)

@Serializable
data class HomeProfileList(
    val version: Int = 1,
    val profiles: List<HomeProfile> = emptyList(),
    // Set once a switch has run on this install: the first one takes an
    // automatic backup before it.
    val switched: Boolean = false
)

// What Settings shows: the profiles, and which one the home screen is.
data class HomeProfilesState(val profiles: List<HomeProfile>, val activeId: String?) {
    val active: HomeProfile? get() = profiles.firstOrNull { it.id == activeId }
}

// The list's changes, pure for tests.
internal object HomeProfiles {

    const val NAME_MAX = 40

    // A name as typed: trimmed and held to a length; null for a blank one.
    fun cleanName(raw: String): String? = raw.trim().take(NAME_MAX).takeIf { it.isNotEmpty() }

    // The part of the layout document a profile holds.
    fun layoutOf(model: LauncherModel): LauncherModel = LauncherModel(
        version = model.version,
        items = model.items,
        pageCount = model.pageCount,
        defaultPage = model.defaultPage
    )

    // The layout on show with a profile's pages, dock and folders in place
    // of its own; its feed cards, order and per-app looks stay.
    fun withLayout(current: LauncherModel, layout: LauncherModel): LauncherModel {
        val read = ModelBounds.clamped(ModelMigrations.migrate(layout))
        return current.copy(items = read.items, pageCount = read.pageCount, defaultPage = read.defaultPage)
    }

    fun added(list: HomeProfileList, id: String, name: String, layout: LauncherModel, now: Long): HomeProfileList =
        list.copy(profiles = list.profiles + HomeProfile(id, name, layoutOf(layout), now))

    fun renamed(list: HomeProfileList, id: String, name: String): HomeProfileList =
        list.copy(profiles = list.profiles.map { if (it.id == id) it.copy(name = name) else it })

    fun updated(list: HomeProfileList, id: String, layout: LauncherModel, now: Long): HomeProfileList =
        list.copy(
            profiles = list.profiles.map {
                if (it.id == id) it.copy(layout = layoutOf(layout), savedAtEpochMs = now) else it
            }
        )

    fun removed(list: HomeProfileList, id: String): HomeProfileList =
        list.copy(profiles = list.profiles.filterNot { it.id == id })

    // The stored active id, or null when it names no profile (deleted, or
    // a restore that brought other profiles).
    fun activeIn(list: HomeProfileList, activeId: String?): String? =
        activeId?.takeIf { id -> list.profiles.any { it.id == id } }

    // The profile a Switch home profile gesture goes to: the one after the
    // active one, round to the first. Null with nothing else to go to.
    fun next(list: HomeProfileList, activeId: String?): HomeProfile? {
        val profiles = list.profiles
        if (profiles.isEmpty()) return null
        val at = profiles.indexOfFirst { it.id == activeId }
        if (at < 0) return profiles.first()
        return profiles[(at + 1) % profiles.size].takeIf { it.id != activeId }
    }

    // Where the Switch home profile action (a gesture, the Home button)
    // goes from the layout on show. From a layout no profile holds (its
    // profile deleted, a reset, a restore) it doesn't go: that layout would
    // then be kept only in Automatic backups, which Settings' Switch to asks
    // about first and an action can't.
    fun actionTarget(list: HomeProfileList, activeId: String?): ActionTarget {
        if (list.profiles.isNotEmpty() && activeIn(list, activeId) == null) return ActionTarget.Unsaved
        return next(list, activeId)?.let(ActionTarget::To) ?: ActionTarget.None
    }

    sealed interface ActionTarget {
        data class To(val profile: HomeProfile) : ActionTarget
        object None : ActionTarget
        object Unsaved : ActionTarget
    }

    // A switch from the layout on show to `targetId`: the list with that
    // layout saved back into its own profile first (when it is one), and
    // the layout to show. Null when the target is gone.
    fun switched(
        list: HomeProfileList,
        activeId: String?,
        current: LauncherModel,
        targetId: String,
        now: Long
    ): Pair<HomeProfileList, LauncherModel>? {
        val target = list.profiles.firstOrNull { it.id == targetId } ?: return null
        val from = activeIn(list, activeId)
        val saved = if (from != null && from != targetId) updated(list, from, current, now) else list
        return saved.copy(switched = true) to withLayout(current, target.layout)
    }

    // Every widget host id a saved layout holds, the widgets waiting in a
    // stack (#130) included. Kept bound while the profile isn't on show, so
    // its widgets come back as they were.
    fun widgetIds(profiles: List<HomeProfile>): Set<Int> =
        profiles.flatMapTo(HashSet()) { profile ->
            profile.layout.items.flatMap { item ->
                listOfNotNull(item.appWidgetId) + item.stackWidgets.mapNotNull { it.appWidgetId }
            }
        }

    // Each saved layout through `transform` (a restore's checks, a widget
    // id map), its version kept.
    fun mapLayouts(profiles: List<HomeProfile>, transform: (LauncherModel) -> LauncherModel): List<HomeProfile> =
        profiles.map { it.copy(layout = layoutOf(transform(it.layout))) }
}

// The profiles' file. Missing reads as none; a file that is there but can't
// be read is null and is never written over, as the layout isn't.
internal class HomeProfileStore(private val dir: File) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val file: File get() = File(dir, FILE)

    fun read(): HomeProfileList? {
        val file = file
        if (!file.exists()) return HomeProfileList()
        return runCatching { json.decodeFromString<HomeProfileList>(file.readText()) }.getOrNull()
    }

    // Written whole to a side file first, then moved over the old one, so a
    // write cut short leaves the last good list.
    fun write(list: HomeProfileList) {
        dir.mkdirs()
        val partial = File(dir, "$FILE.part")
        partial.writeText(json.encodeToString(list))
        Files.move(
            partial.toPath(), file.toPath(),
            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE
        )
    }

    companion object {
        const val FILE = "home_profiles.json"
    }
}
