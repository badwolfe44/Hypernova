package com.hypernova.launcher.data

import androidx.datastore.preferences.core.MutablePreferences
import com.hypernova.launcher.feed.FeaturedType
import com.hypernova.launcher.feed.FeedCard
import com.hypernova.launcher.ui.theme.StyleConfig

// An app that swaps one launcher activity for another to change its icon or
// name (an activity-alias per look) would leave behind what the launcher
// keeps by activity, "userSerial/pkg/cls": whether it is hidden, its tabs and
// folders, its drawer Edit (with its search keywords, #116, and pause before
// opening, #123), its badge choice, its smart folder pick, the feed cards
// that open it, its usage (#131), its place in guest mode (#133) and among
// the List home screen's favourites (#134), and its icon where it was picked
// for another app, a placed copy or a folder under App icons (AppIconSource).
// Those follow it to the new activity. Only the keys move: nothing is stored
// in another form.
//
// Only a swap moves them: some of the app's activities went since the last
// list and exactly one new one came. An app that only drops one of its
// entries, keeping another it had all along, moves nothing, so a hidden
// entry it dropped can't hide the app itself.
object AppKeyMoves {

    // Each gone activity's key, "serial/pkg/cls", to the one that came.
    fun moves(before: List<LaunchableApp>, now: List<LaunchableApp>): Map<String, String> {
        if (before.isEmpty() || before == now) return emptyMap()
        val was = before.groupBy({ packageKey(it) }, ::key).mapValues { it.value.toSet() }
        return now.groupBy({ packageKey(it) }, ::key).flatMap { (pkg, keys) ->
            val had = was[pkg].orEmpty()
            val gone = had - keys.toSet()
            val came = keys.toSet() - had
            if (gone.isEmpty() || came.size != 1) emptyList() else gone.map { it to came.single() }
        }.toMap()
    }

    fun movedSet(keys: Set<String>, moves: Map<String, String>): Set<String> =
        if (keys.none { it in moves }) keys else keys.mapTo(LinkedHashSet()) { moves[it] ?: it }

    fun movedGroups(groups: List<DrawerGroup>, moves: Map<String, String>): List<DrawerGroup> =
        groups.map { group ->
            val icon = movedIconName(group.iconPack, group.iconName, moves)
            if (icon == null && group.members.none { it in moves }) {
                group
            } else {
                group.copy(members = movedSet(group.members, moves), iconName = icon ?: group.iconName)
            }
        }

    // An icon picked under App icons is named by its app's key ("serial/
    // pkg/cls", AppIconSource.nameFor): that name moved, or null when it
    // isn't one that moves.
    private fun movedIconName(pack: String?, name: String?, moves: Map<String, String>): String? =
        name?.takeIf { AppIconSource.isAppIcon(pack) }?.let { moves[it] }

    private fun movedEdit(edit: AppOverride, moves: Map<String, String>): AppOverride =
        movedIconName(edit.iconPackPackage, edit.iconDrawableName, moves)
            ?.let { edit.copy(iconDrawableName = it) } ?: edit

    // A drawer edit the new activity already has stays; the old one goes.
    // An edit of any app whose icon is the moved app's follows it too.
    fun movedOverrides(overrides: Map<String, AppOverride>, moves: Map<String, String>): Map<String, AppOverride> {
        val edited = overrides.mapValues { movedEdit(it.value, moves) }.takeIf { it != overrides } ?: overrides
        if (edited.keys.none { it in moves }) return edited
        val kept = edited.filterKeys { it !in moves }
        val carried = edited.filterKeys { it in moves }.mapKeys { moves.getValue(it.key) }
        return carried + kept
    }

    // Placed items whose icon was picked from the moved app: a copy's own
    // edit, a shortcut's, a folder's icon.
    fun movedItems(items: List<LauncherItem>, moves: Map<String, String>): List<LauncherItem> {
        if (moves.isEmpty()) return items
        var changed = false
        val next = items.map { item ->
            val moved = item.copy(
                appEdit = item.appEdit?.let { movedEdit(it, moves) },
                shortcutEdit = item.shortcutEdit?.let { movedEdit(it, moves) },
                customIconName = movedIconName(item.customIconPack, item.customIconName, moves) ?: item.customIconName
            )
            if (moved == item) item else moved.also { changed = true }
        }
        return if (changed) next else items
    }

    // The List home screen's favourites (#134), kept in the style settings:
    // the moved key in the old one's place, none twice. Null when nothing
    // moves, or the settings can't be read.
    fun movedStyleConfig(raw: String, moves: Map<String, String>): String? {
        val style = StyleConfig.decode(raw)
        val favourites = style.listHomeApps ?: return null
        if (favourites.none { it in moves }) return null
        return style.copy(listHomeApps = favourites.map { moves[it] ?: it }.distinct()).encode()
    }

    // Entries an app key starts, up to the last `separator`: a smart folder
    // pick ("key|CATEGORY") or the usage store's ("key=count", "key=time",
    // "key=day:count,..."). An entry the new activity already has stays and
    // the old one goes, as for the drawer edit.
    fun movedEntries(entries: Set<String>, moves: Map<String, String>, separator: Char): Set<String> {
        fun keyOf(entry: String) = entry.substringBeforeLast(separator, missingDelimiterValue = "")
        if (entries.none { keyOf(it) in moves }) return entries
        val held = entries.mapTo(HashSet(), ::keyOf)
        return entries.mapNotNullTo(LinkedHashSet()) { entry ->
            val key = keyOf(entry)
            val to = moves[key] ?: return@mapNotNullTo entry
            if (to in held) null else to + entry.substring(key.length)
        }
    }

    // Feed cards (and their action chips) that open the app, stored as
    // "pkg/cls@serial" (LaunchTarget).
    fun movedCards(cards: List<FeedCard>, moves: Map<String, String>): List<FeedCard> {
        if (moves.isEmpty()) return cards
        return cards.map { card ->
            val featured = card.featuredTarget
                ?.takeIf { card.featuredType == FeaturedType.APP.name }
                ?.let { movedTarget(it, moves) }
            val actions = card.actions.map { action ->
                if (action.type != FeaturedType.APP.name) return@map action
                movedTarget(action.target, moves)?.let { action.copy(target = it) } ?: action
            }
            if (featured == null && actions == card.actions) {
                card
            } else {
                card.copy(featuredTarget = featured ?: card.featuredTarget, actions = actions)
            }
        }
    }

    // The target pointed at the new activity, written as it was (with its
    // profile or without); null when it isn't one that moves.
    private fun movedTarget(target: String, moves: Map<String, String>): String? {
        val (body, serial) = LaunchTarget.parse(target)
        val to = moves["${serial ?: 0L}/$body"] ?: return null
        val movedBody = to.substringAfter('/')
        return if (serial == null) movedBody else "$movedBody@$serial"
    }

    // The layout's share: the drawer edits, the feed cards and the icons
    // picked from the app.
    fun movedModel(model: LauncherModel, moves: Map<String, String>): LauncherModel {
        val overrides = movedOverrides(model.appOverrides, moves)
        val cards = movedCards(model.feedCards, moves)
        val items = movedItems(model.items, moves)
        return if (overrides == model.appOverrides && cards == model.feedCards && items == model.items) {
            model
        } else {
            model.copy(appOverrides = overrides, feedCards = cards, items = items)
        }
    }

    // The settings' share of it, inside the edit that writes the layout's.
    fun moveSettings(prefs: MutablePreferences, moves: Map<String, String>) {
        listOf(Pref.hiddenApps.key, Pref.badgeApps.key).forEach { key ->
            prefs[key]?.let { keys -> movedSet(keys, moves).takeIf { it != keys }?.let { prefs[key] = it } }
        }
        prefs[Pref.smartCategoryApps.key]?.let { picks ->
            movedEntries(picks, moves, '|').takeIf { it != picks }?.let { prefs[Pref.smartCategoryApps.key] = it }
        }
        val groups = prefs[Pref.drawerGroups.key].orEmpty().mapNotNull { DrawerGroup.decode(it) }
        if (movedGroups(groups, moves) != groups) LauncherPreferences.editDrawerGroups(prefs) { movedGroups(it, moves) }
        prefs[Pref.styleConfig.key]?.let { movedStyleConfig(it, moves) }?.let { prefs[Pref.styleConfig.key] = it }
    }

    // The usage store's share (UsageKeys): launch counts, recent apps,
    // today's opens and the opens by day.
    fun moveUsage(prefs: MutablePreferences, moves: Map<String, String>) {
        listOf(UsageKeys.launchCounts, UsageKeys.recentLaunches, UsageKeys.launchesToday, UsageKeys.launchDays)
            .forEach { key ->
                prefs[key]?.let { entries ->
                    movedEntries(entries, moves, '=').takeIf { it != entries }?.let { prefs[key] = it }
                }
            }
    }

    private fun packageKey(app: LaunchableApp) = "${app.userSerial}/${app.packageName}"

    private fun key(app: LaunchableApp) = "${app.userSerial}/${app.packageName}/${app.className}"
}
