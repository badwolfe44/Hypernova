package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

// The Drawer groups page's Duplicate: a tab or folder copied with its apps,
// icon and place under a name of its own.
class DrawerGroupCopyTest {

    private val label = { number: Int -> if (number == 1) "Games copy" else "Games copy $number" }

    private val games = DrawerGroup("Games", setOf("0/a/A", "0/b/B"), order = 0, keepInMain = true, id = "#games")
    private val tools = DrawerGroup(
        "Tools", setOf("0/c/C"), order = 1, type = DrawerGroupType.FOLDER, smart = true,
        iconPack = "pack", iconName = "tools", iconRaw = true, id = "#tools", manualOrder = true
    )
    private val travel = DrawerGroup("Travel", setOf(TabFolders.keyOf("#tools")), order = 2, id = "#travel")
    private val other = DrawerGroup(
        "Other", setOf(TabFolders.keyOf("#tools")), order = 3, type = DrawerGroupType.FOLDER, id = "#other"
    )
    private val all = listOf(games, tools, travel, other)

    @Test
    fun theCopyIsNamedAfterTheGroup() {
        assertEquals("Games copy", DrawerGroupCopy.name(listOf("Games", "Tools"), label))
    }

    @Test
    fun aTakenCopyNameMovesOnToTheNextNumberCaseAside() {
        val taken = listOf("Games", "games COPY", "Games copy 2")
        assertEquals("Games copy 3", DrawerGroupCopy.name(taken, label))
    }

    @Test
    fun aTabIsCopiedWithItsAppsAndChoicesJustAfterIt() {
        val copied = DrawerGroupCopy.duplicated(all, "#games", "#copy", "Games copy")
        val copy = copied.single { it.id == "#copy" }
        assertEquals("Games copy", copy.name)
        assertEquals(games.members, copy.members)
        assertEquals(DrawerGroupType.TAB, copy.type)
        assertEquals(true, copy.keepInMain)
        assertEquals(
            listOf("#games", "#copy", "#tools", "#travel", "#other"),
            DrawerGroupOrder.sorted(copied).map { it.id }
        )
        assertEquals(listOf(0, 1, 2, 3, 4), DrawerGroupOrder.sorted(copied).map { it.order })
        // The original is untouched but for its number.
        assertEquals(games, copied.single { it.id == "#games" })
    }

    @Test
    fun aFolderIsCopiedWithItsIconOrderAndPlacesAsTheUsers() {
        val copied = DrawerGroupCopy.duplicated(all, "#tools", "#copy", "Tools copy")
        val copy = copied.single { it.id == "#copy" }
        assertEquals(tools.copy(name = "Tools copy", id = "#copy", smart = false, order = 2), copy)
        assertFalse(copy.smart)
        // Wherever the original sits, the copy sits too.
        val key = TabFolders.keyOf("#copy")
        assertEquals(travel.members + key, copied.single { it.id == "#travel" }.members)
        assertEquals(other.members + key, copied.single { it.id == "#other" }.members)
        assertEquals(games.members, copied.single { it.id == "#games" }.members)
        // The smart original becomes the user's too: the copy claims its
        // apps, and a regeneration would otherwise find none left for it
        // and drop it.
        assertEquals(tools.copy(smart = false, order = 1), copied.single { it.id == "#tools" })
    }

    @Test
    fun aLongNameIsCutSoTheCopyFitsTheNameField() {
        val long = "Photography and video apps" // 26 characters
        val copy = { base: String -> "$base copy" }
        assertEquals("Photography and video app copy", DrawerGroupCopy.fitted(long, 30, copy))
        // A space left at the cut goes, so the label never reads "and  copy".
        assertEquals("Photography and copy 2", DrawerGroupCopy.fitted("Photography and video", 23) { "$it copy 2" })
        // A name that fits is left whole.
        assertEquals("Games copy", DrawerGroupCopy.fitted("Games", 30, copy))
    }

    @Test
    fun aLongNamesNumberedCopyStaysApartFromTheFirst() {
        val base = "Twenty four characters!!" // 24 characters
        val name = DrawerGroupCopy.name(listOf(base, "$base copy")) { number ->
            DrawerGroupCopy.fitted(base, 30) { if (number == 1) "$it copy" else "$it copy $number" }
        }
        assertEquals("Twenty four characters! copy 2", name)
    }

    @Test
    fun aCharacterOfTwoCharsIsNeverSplit() {
        val emoji = "🎮" // one character, two chars
        // 12 chars with " c", max 11: the cut would land inside the second emoji.
        assertEquals("Games $emoji c", DrawerGroupCopy.fitted("Games $emoji$emoji", 11) { "$it c" })
    }

    @Test
    fun aGroupFromBeforeIdsIsCopiedUnderAFreshId() {
        val old = DrawerGroup("Social", setOf("0/d/D"))
        val copied = DrawerGroupCopy.duplicated(listOf(old), "Social", "#copy", "Social copy")
        assertEquals(listOf("Social", "#copy"), DrawerGroupOrder.sorted(copied).map { it.id })
    }

    @Test
    fun theCopyIsStoredInTheCurrentFormatAndDecodesBack() {
        val copied = DrawerGroupCopy.duplicated(all, "#tools", "#copy", "Tools copy")
        copied.forEach { assertEquals(it, DrawerGroup.decode(it.encode())) }
    }

    @Test
    fun nothingChangesForAGroupThatIsGoneOrAnIdInUse() {
        assertSame(all, DrawerGroupCopy.duplicated(all, "#gone", "#copy", "x"))
        assertSame(all, DrawerGroupCopy.duplicated(all, "#games", "#tools", "x"))
    }
}
