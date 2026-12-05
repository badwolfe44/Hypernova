package com.supernova.launcher.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPlayersTest {

    // With nothing picked the card follows the player that plays, as before
    // the switcher; with nothing playing, the first one.
    @Test
    fun followsThePlayingPlayerElseTheFirst() {
        val players = listOf("podcasts", "music", "video")
        val all = players.toSet()
        assertEquals("music", MediaPlayers.choose(players, setOf("music"), null, all))
        assertEquals("podcasts", MediaPlayers.choose(players, setOf("podcasts", "video"), null, all))
        assertEquals("podcasts", MediaPlayers.choose(players, emptySet(), null, all))
        assertNull(MediaPlayers.choose(emptyList<String>(), emptySet(), null, emptySet()))
    }

    // A pick holds even while another player plays, and gives way once the
    // picked player is gone.
    @Test
    fun aPickHoldsWhileItsPlayerIsActive() {
        val players = listOf("podcasts", "music")
        val all = players.toSet()
        assertEquals("podcasts", MediaPlayers.choose(players, setOf("music"), "podcasts", all))
        assertEquals("music", MediaPlayers.choose(players, setOf("music"), "video", all))
    }

    // A picked player whose track info goes blank gives way to the one
    // playing, so the card and its switcher stay up.
    @Test
    fun aPickGivesWayOnceItsPlayerHasNothingToShow() {
        val players = listOf("podcasts", "music")
        assertEquals("music", MediaPlayers.choose(players, setOf("music"), "podcasts", setOf("music")))
        assertEquals("podcasts", MediaPlayers.choose(players, setOf("music"), "podcasts", setOf("podcasts", "music")))
    }

    // Players with nothing to show are left out, except the one followed.
    @Test
    fun offersPlayersWithContentAndTheFollowedOne() {
        val players = listOf("podcasts", "music", "video")
        assertEquals(listOf("music", "video"), MediaPlayers.offered(players, setOf("music", "video"), "music"))
        assertEquals(listOf("podcasts", "video"), MediaPlayers.offered(players, setOf("video"), "podcasts"))
    }

    // One player has nothing to switch to.
    @Test
    fun switcherShowsForTwoOrMore() {
        assertFalse(MediaPlayers.switcherShown(0))
        assertFalse(MediaPlayers.switcherShown(1))
        assertTrue(MediaPlayers.switcherShown(2))
    }
}
