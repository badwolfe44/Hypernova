package com.hypernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.feed.CardAction
import com.hypernova.launcher.feed.FeedCard
import com.hypernova.launcher.ui.theme.StyleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// What the launcher keeps by activity follows an app that swaps its launcher
// activity-alias, and nothing else moves.
class AppKeyMovesTest {

    private fun app(cls: String, user: Long = 0L) = LaunchableApp("com.vault", cls, cls, user)

    private val default = "0/com.vault/Default"
    private val masked = "0/com.vault/Masked"
    private val clockKey = "0/com.clock/Main"
    private val clock = LaunchableApp("com.clock", "Main", "Clock", 0L)
    private val moves = mapOf(default to masked)

    @Test
    fun aSwapMovesTheOldKeyToTheNewOne() {
        val moves = AppKeyMoves.moves(listOf(app("Default"), clock), listOf(app("Masked"), clock))
        assertEquals(mapOf(default to masked), moves)
    }

    @Test
    fun onlyASwapMovesAnything() {
        val both = listOf(app("Default"), app("Settings"))
        // An entry dropped while another stays: the remaining one was there
        // all along, so a hidden dropped entry mustn't hide it.
        assertTrue(AppKeyMoves.moves(both, listOf(app("Default"))).isEmpty())
        // Two came at once: which one would be a guess.
        assertTrue(AppKeyMoves.moves(listOf(app("Default")), listOf(app("A"), app("B"))).isEmpty())
        // Gone altogether (being updated, uninstalled, a locked profile).
        assertTrue(AppKeyMoves.moves(listOf(app("Default"), clock), listOf(clock)).isEmpty())
        // No list from before: nothing to tell a swap by.
        assertTrue(AppKeyMoves.moves(emptyList(), listOf(app("Masked"))).isEmpty())
        // Another profile's copy swapping moves only its own key.
        val work = AppKeyMoves.moves(
            listOf(app("Default"), app("Default", 10L)),
            listOf(app("Default"), app("Masked", 10L))
        )
        assertEquals(mapOf("10/com.vault/Default" to "10/com.vault/Masked"), work)
    }

    @Test
    fun hiddenBadgesPicksAndGroupsFollow() {
        val tab = DrawerGroup(name = "Private", members = setOf(default, "folder:f1", clockKey))
        val other = DrawerGroup(name = "Tools", members = setOf(clockKey))
        val prefs = mutablePreferencesOf(
            Pref.hiddenApps.key to setOf(default, clockKey),
            Pref.badgeApps.key to setOf(default),
            Pref.smartCategoryApps.key to setOf("$default|GAMES", "$clockKey|TOOLS"),
            Pref.drawerGroups.key to setOf(tab.encode(), other.encode())
        )
        AppKeyMoves.moveSettings(prefs, moves)
        assertEquals(setOf(masked, clockKey), prefs[Pref.hiddenApps.key])
        assertEquals(setOf(masked), prefs[Pref.badgeApps.key])
        assertEquals(setOf("$masked|GAMES", "$clockKey|TOOLS"), prefs[Pref.smartCategoryApps.key])
        val groups = prefs[Pref.drawerGroups.key].orEmpty()
            .mapNotNull { DrawerGroup.decode(it) }
            .associateBy { it.name }
        assertEquals(setOf(masked, "folder:f1", clockKey), groups.getValue("Private").members)
        assertEquals(other.members, groups.getValue("Tools").members)
    }

    // A store without any of these keys (a phone that never set them) is
    // left without them.
    @Test
    fun absentSettingsStayAbsent() {
        val prefs = mutablePreferencesOf()
        AppKeyMoves.moveSettings(prefs, moves)
        AppKeyMoves.moveUsage(prefs, moves)
        assertTrue(prefs.asMap().isEmpty())
    }

    @Test
    fun usageFollows() {
        val prefs = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("$default=7", "$clockKey=2"),
            UsageKeys.recentLaunches to setOf("$default=1700000000000"),
            UsageKeys.launchesToday to setOf("$default=3"),
            UsageKeys.launchDays to setOf("$default=20000:1,20001:4")
        )
        AppKeyMoves.moveUsage(prefs, moves)
        assertEquals(setOf("$masked=7", "$clockKey=2"), prefs[UsageKeys.launchCounts])
        assertEquals(setOf("$masked=1700000000000"), prefs[UsageKeys.recentLaunches])
        assertEquals(setOf("$masked=3"), prefs[UsageKeys.launchesToday])
        assertEquals(setOf("$masked=20000:1,20001:4"), prefs[UsageKeys.launchDays])
    }

    @Test
    fun anEntryTheNewActivityHasStays() {
        val entries = setOf("$default=7", "$masked=2")
        assertEquals(setOf("$masked=2"), AppKeyMoves.movedEntries(entries, moves, '='))
        val untouched = setOf("$clockKey=2")
        assertSame(untouched, AppKeyMoves.movedEntries(untouched, moves, '='))
    }

    @Test
    fun guestModePicksFollow() {
        assertEquals(setOf(masked, clockKey), AppKeyMoves.movedSet(setOf(default, clockKey), moves))
        val untouched = setOf(clockKey)
        assertSame(untouched, AppKeyMoves.movedSet(untouched, moves))
    }

    @Test
    fun theDrawerEditFollowsUnlessTheNewOneHasItsOwn() {
        val icon = AppOverride(customLabel = "Notes", iconShape = "SQUARE", searchKeywords = "safe", pauseBeforeOpening = true)
        val clockEdit = AppOverride(hideLabel = true)
        val moved = AppKeyMoves.movedOverrides(mapOf(default to icon, clockKey to clockEdit), moves)
        assertEquals(mapOf(masked to icon, clockKey to clockEdit), moved)

        val own = AppOverride(customLabel = "Calc")
        assertEquals(mapOf(masked to own), AppKeyMoves.movedOverrides(mapOf(default to icon, masked to own), moves))

        val untouched = mapOf(clockKey to clockEdit)
        assertSame(untouched, AppKeyMoves.movedOverrides(untouched, moves))
    }

    @Test
    fun feedCardsThatOpenTheAppFollow() {
        val featured = FeedCard(id = "a", featuredType = "APP", featuredTarget = "com.vault/Default@0")
        val noSerial = FeedCard(id = "b", featuredType = "APP", featuredTarget = "com.vault/Default")
        val chips = FeedCard(
            id = "c",
            actions = listOf(
                CardAction(type = "APP", target = "com.vault/Default@0", label = "Vault"),
                CardAction(type = "SHORTCUT", target = "com.vault|Default@0", label = "Short"),
                CardAction(type = "APP", target = "com.clock/Main@0", label = "Clock")
            )
        )
        val clockCard = FeedCard(id = "d", featuredType = "APP", featuredTarget = "com.clock/Main@0")
        val model = LauncherModel(feedCards = listOf(featured, noSerial, chips, clockCard))
        val after = AppKeyMoves.movedModel(model, moves).feedCards
        assertEquals("com.vault/Masked@0", after[0].featuredTarget)
        assertEquals("com.vault/Masked", after[1].featuredTarget)
        assertEquals(
            listOf("com.vault/Masked@0", "com.vault|Default@0", "com.clock/Main@0"),
            after[2].actions.map { it.target }
        )
        assertSame(clockCard, after[3])

        val untouched = LauncherModel(feedCards = listOf(clockCard))
        assertSame(untouched, AppKeyMoves.movedModel(untouched, moves))
    }

    @Test
    fun listHomeFavouritesFollow() {
        val style = StyleConfig(listHome = true, listHomeApps = listOf(clockKey, default, masked)).encode()
        val prefs = mutablePreferencesOf(Pref.styleConfig.key to style)
        AppKeyMoves.moveSettings(prefs, moves)
        val after = StyleConfig.decode(prefs[Pref.styleConfig.key].orEmpty())
        // In the old one's place, and only once.
        assertEquals(listOf(clockKey, masked), after.listHomeApps)
        assertTrue(after.listHome)

        // Style settings with no favourites, or none that move, stay as written.
        val none = StyleConfig(listHome = true).encode()
        assertNull(AppKeyMoves.movedStyleConfig(none, moves))
        assertNull(AppKeyMoves.movedStyleConfig("", moves))
        assertNull(AppKeyMoves.movedStyleConfig(StyleConfig(listHomeApps = listOf(clockKey)).encode(), moves))
    }

    @Test
    fun iconsPickedFromTheAppFollow() {
        val picked = AppOverride(iconPackPackage = AppIconSource.PACK, iconDrawableName = default)
        val pack = AppOverride(iconPackPackage = "com.pack", iconDrawableName = default)
        val overrides = AppKeyMoves.movedOverrides(mapOf(clockKey to picked, "0/com.pad/Main" to pack), moves)
        assertEquals(masked, overrides.getValue(clockKey).iconDrawableName)
        // A drawable of an icon pack that happens to be named alike stays.
        assertEquals(pack, overrides.getValue("0/com.pad/Main"))

        val copy = LauncherItem(id = "a", itemType = ItemType.APP, packageName = "com.clock", className = "Main", appEdit = picked)
        val folder = LauncherItem(
            id = "f", itemType = ItemType.FOLDER, customIconPack = AppIconSource.PACK, customIconName = default
        )
        val plain = LauncherItem(id = "p", itemType = ItemType.APP, packageName = "com.clock", className = "Main")
        val model = AppKeyMoves.movedModel(LauncherModel(items = listOf(copy, folder, plain)), moves)
        assertEquals(masked, model.items[0].appEdit?.iconDrawableName)
        assertEquals(masked, model.items[1].customIconName)
        assertSame(plain, model.items[2])

        val group = DrawerGroup(name = "Safe", members = setOf(clockKey), iconPack = AppIconSource.PACK, iconName = default)
        assertEquals(masked, AppKeyMoves.movedGroups(listOf(group), moves).single().iconName)

        val untouched = listOf(plain)
        assertSame(untouched, AppKeyMoves.movedItems(untouched, moves))
    }
}
