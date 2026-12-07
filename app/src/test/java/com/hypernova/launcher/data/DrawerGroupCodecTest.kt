package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The drawer-group wire format must stay backward-decodable in both
// directions: entries written by old builds (fewer segments) decode with safe
// defaults, and entries written by this build degrade gracefully when an old
// build reads only the first three segments.
class DrawerGroupCodecTest {

    @Test
    fun decodesLegacyTwoSegmentEntry() {
        val group = DrawerGroup.decode("Games|0/com.a/com.a.Main,0/com.b/com.b.Main")
        assertEquals("Games", group?.name)
        assertEquals(setOf("0/com.a/com.a.Main", "0/com.b/com.b.Main"), group?.members)
        assertEquals(Int.MAX_VALUE, group?.order)
        assertEquals(DrawerGroupType.TAB, group?.type)
        assertFalse(group!!.smart)
    }

    @Test
    fun decodesLegacyThreeSegmentEntry() {
        val group = DrawerGroup.decode("Work|0/com.a/com.a.Main|2")
        assertEquals("Work", group?.name)
        assertEquals(2, group?.order)
        assertEquals(DrawerGroupType.TAB, group?.type)
        assertFalse(group!!.smart)
    }

    @Test
    fun roundTripsFolderTypeAndSmartFlag() {
        val original = DrawerGroup(
            name = "Social",
            members = setOf("0/com.whatsapp/com.whatsapp.Main"),
            order = 1,
            type = DrawerGroupType.FOLDER,
            smart = true
        )
        assertEquals(original, DrawerGroup.decode(original.encode()))
    }

    @Test
    fun roundTripsUserFolderWithoutSmartFlag() {
        val original = DrawerGroup(
            name = "Tools",
            members = setOf("0/com.a/com.a.Main"),
            order = 0,
            type = DrawerGroupType.FOLDER,
            smart = false
        )
        val decoded = DrawerGroup.decode(original.encode())
        assertEquals(original, decoded)
        assertFalse(decoded!!.smart)
    }

    @Test
    fun roundTripsDefaultTabGroup() {
        val original = DrawerGroup("Games", setOf("0/com.a/com.a.Main"), order = 3)
        assertEquals(original, DrawerGroup.decode(original.encode()))
    }

    @Test
    fun newEncodingDegradesToTabInOldBuilds() {
        // Mirror of the pre-v5 decoder: split('|'), read parts 0..2 only.
        val encoded = DrawerGroup(
            name = "Finance",
            members = setOf("0/com.phonepe/com.phonepe.Main"),
            order = 4,
            type = DrawerGroupType.FOLDER,
            smart = true
        ).encode()

        val parts = encoded.split('|')
        assertEquals("Finance", parts[0])
        assertEquals("0/com.phonepe/com.phonepe.Main", parts[1])
        assertEquals(4, parts[2].toInt())
        // The extra segments ride along without corrupting the first three.
        assertEquals("FOLDER", parts[3])
        assertEquals(DrawerGroup.SMART_MARKER, parts[4])
    }

    @Test
    fun unknownTypeSegmentFallsBackToTab() {
        // A future build writing a new type must still decode here as TAB.
        val group = DrawerGroup.decode("X|0/com.a/com.a.Main|1|HOLOGRAM|")
        assertEquals(DrawerGroupType.TAB, group?.type)
        assertFalse(group!!.smart)
    }

    @Test
    fun blankNameStaysUndecodable() {
        assertNull(DrawerGroup.decode("|a,b|1|FOLDER|smart"))
    }

    @Test
    fun smartMarkerIsExactMatch() {
        val decoded = DrawerGroup.decode("A|k|1|FOLDER|smartish")
        assertTrue(decoded != null && !decoded.smart)
    }

    // Keep apps in main app tab: kept, moved, or never chosen (a group
    // from before the choice, which keeps its old behaviour).
    @Test
    fun roundTripsKeepInMainChoice() {
        val kept = DrawerGroup("Media", setOf("0/com.a/com.a.Main"), 0, DrawerGroupType.TAB, keepInMain = true)
        val moved = kept.copy(name = "Chat", keepInMain = false)
        assertEquals(kept, DrawerGroup.decode(kept.encode()))
        assertEquals(moved, DrawerGroup.decode(moved.encode()))
    }

    @Test
    fun groupWithoutKeepSegmentHasNoChoice() {
        assertNull(DrawerGroup.decode("Games|0/com.a/com.a.Main|1|FOLDER|smart")!!.keepInMain)
        val unchosen = DrawerGroup("Tools", emptySet(), 2, DrawerGroupType.FOLDER)
        assertEquals("Tools||2|FOLDER|", unchosen.encode())
    }

    @Test
    fun customIconRoundTrips() {
        val photo = DrawerGroup("A", setOf("k"), 1, DrawerGroupType.FOLDER, iconBase64 = "aGk+/w==", iconRaw = true)
        assertEquals(photo, DrawerGroup.decode(photo.encode()))
        val pack = photo.copy(
            keepInMain = true, iconBase64 = null, iconPack = "com.pack", iconName = "star", iconRaw = false
        )
        assertEquals(pack, DrawerGroup.decode(pack.encode()))
    }

    @Test
    fun noIconKeepsTheOldFormat() {
        val group = DrawerGroup("A", setOf("k"), 1, DrawerGroupType.FOLDER)
        assertEquals("A|k|1|FOLDER|", group.encode())
        assertEquals("A|k|1|FOLDER||keep", group.copy(keepInMain = true).encode())
    }

    @Test
    fun anEntryFromBeforeIdsHasItsNameAsItsId() {
        assertEquals("Games", DrawerGroup.decode("Games|k|1|FOLDER|")!!.id)
        assertEquals("Games", DrawerGroup.decode("Games|k|1|FOLDER||keep||star||")!!.id)
    }

    @Test
    fun anIdOtherThanTheNameComesLastAndRoundTrips() {
        val group = DrawerGroup("A", setOf("k"), 1, DrawerGroupType.FOLDER, id = "#0a1b2c3d4e5f")
        assertEquals("A|k|1|FOLDER|||||||#0a1b2c3d4e5f", group.encode())
        assertEquals(group, DrawerGroup.decode(group.encode()))
        val icon = group.copy(keepInMain = false, iconBase64 = "aGk+/w==", iconRaw = true)
        assertEquals(icon, DrawerGroup.decode(icon.encode()))
        // Old builds read the name and members where they always were.
        val parts = icon.encode().split('|')
        assertEquals("A", parts[0])
        assertEquals("k", parts[1])
    }

    @Test
    fun twoGroupsMayShareANameUnderTheirIds() {
        val one = DrawerGroup("Google", setOf("a"), type = DrawerGroupType.TAB)
        val two = DrawerGroup("Google", setOf("b"), type = DrawerGroupType.FOLDER, id = DrawerGroup.newId())
        val stored = setOf(one.encode(), two.encode())
        assertEquals(2, stored.size)
        assertEquals(setOf(one, two), stored.mapNotNull(DrawerGroup::decode).toSet())
    }

    @Test
    fun newIdsAreDistinctAndStoreSafely() {
        val ids = List(100) { DrawerGroup.newId() }
        assertEquals(100, ids.toSet().size)
        ids.forEach { id -> assertTrue(id.startsWith("#") && id.none { it == '|' || it == ',' || it == '%' }) }
    }

    // A folder in an order of its own (#76): every entry from before the
    // flag, of every older shape, decodes without it, in the drawer's order.
    @Test
    fun entriesWithoutTheOrderedFlagFollowTheDrawersOrder() {
        listOf(
            "Games|0/com.a/com.a.Main",
            "Work|0/com.a/com.a.Main|2",
            "A|k|1|FOLDER|",
            "A|k|1|FOLDER||keep",
            "Games|k|1|FOLDER||keep||star||",
            "A|k|1|FOLDER|||||||#0a1b2c3d4e5f"
        ).forEach { raw -> assertFalse(raw, DrawerGroup.decode(raw)!!.manualOrder) }
    }

    @Test
    fun theOrderedFlagRoundTripsWithItsMembersInOrder() {
        val group = DrawerGroup(
            "A", linkedSetOf("0/c/c.M", "0/a/a.M", "0/b/b.M"), 1, DrawerGroupType.FOLDER, manualOrder = true
        )
        assertEquals("A|0/c/c.M,0/a/a.M,0/b/b.M|1|FOLDER|||||||A|ordered", group.encode())
        val decoded = DrawerGroup.decode(group.encode())!!
        assertEquals(group, decoded)
        assertEquals(listOf("0/c/c.M", "0/a/a.M", "0/b/b.M"), decoded.members.toList())
        assertEquals("A", decoded.id)
        // With an id, an icon and a keep choice too.
        val full = group.copy(id = "#0a1b2c3d4e5f", keepInMain = true, iconPack = "com.pack", iconName = "star")
        assertEquals(full, DrawerGroup.decode(full.encode()))
        // Old builds read the name and members where they always were.
        val parts = full.encode().split('|')
        assertEquals("A", parts[0])
        assertEquals("0/c/c.M,0/a/a.M,0/b/b.M", parts[1])
    }

    // Hide label (upstream #426), one place after the order segment, which
    // the original project uses for it instead.
    @Test
    fun aHiddenLabelRoundTripsWithAndWithoutTheOrderedFlag() {
        listOf("Games", "#0123456789ab").forEach { id ->
            listOf(false, true).forEach { ordered ->
                val original = DrawerGroup(
                    "Games", setOf("0/com.a/com.a.Main"), order = 1, type = DrawerGroupType.FOLDER, id = id,
                    manualOrder = ordered, hideLabel = true
                )
                val decoded = DrawerGroup.decode(original.encode())!!
                assertEquals(original, decoded)
                assertEquals("", decoded.shownLabel)
                assertEquals("Games", decoded.name)
            }
        }
        val plain = DrawerGroup("A", setOf("k"), 1, DrawerGroupType.FOLDER, hideLabel = true)
        assertEquals("A|k|1|FOLDER|||||||A||hide", plain.encode())
        assertEquals("A|k|1|FOLDER|||||||A|ordered|hide", plain.copy(manualOrder = true).encode())
    }

    @Test
    fun groupsSavedByThisForkBeforeHideLabelStillDecode() {
        listOf(
            "Games|0/com.a/com.a.Main",
            "Work|0/com.a/com.a.Main|2",
            "A|k|1|FOLDER|",
            "A|k|1|FOLDER||keep",
            "Games|k|1|FOLDER||keep||star||",
            "A|k|1|FOLDER|||||||#0a1b2c3d4e5f",
            "A|k|1|FOLDER|||||||A|ordered",
            "A|k|1|FOLDER|||||||#0a1b2c3d4e5f|ordered"
        ).forEach { raw ->
            val group = DrawerGroup.decode(raw)!!
            assertFalse(raw, group.hideLabel)
            assertEquals(raw, group.name, group.shownLabel)
        }
        val ordered = DrawerGroup.decode("A|k|1|FOLDER|||||||#0a1b2c3d4e5f|ordered")!!
        assertTrue(ordered.manualOrder)
        assertEquals("#0a1b2c3d4e5f", ordered.id)
    }

    @Test
    fun groupsInUpstreamsFormatStillDecode() {
        // Upstream writes "hide" straight after the id, where this fork keeps "ordered".
        val hidden = DrawerGroup.decode("Games|k|1|FOLDER|||||||#0123456789ab|hide")!!
        assertTrue(hidden.hideLabel)
        assertFalse(hidden.manualOrder)
        assertEquals("#0123456789ab", hidden.id)
        assertEquals("Games", hidden.name)
        val shown = DrawerGroup.decode("Games|k|1|FOLDER|||||||#0123456789ab")!!
        assertFalse(shown.hideLabel)
        // Saved again, it takes this fork's place for it.
        assertEquals(hidden, DrawerGroup.decode(hidden.encode()))
    }

    @Test
    fun withoutTheFlagTheEncodingIsUnchanged() {
        val group = DrawerGroup("A", setOf("k"), 1, DrawerGroupType.FOLDER)
        assertEquals("A|k|1|FOLDER|", group.encode())
        assertEquals("A|k|1|FOLDER|||||||#0a1b2c3d4e5f", group.copy(id = "#0a1b2c3d4e5f").encode())
    }
}
