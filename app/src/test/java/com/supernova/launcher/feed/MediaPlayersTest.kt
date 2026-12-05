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
        assertEquals("music", MediaPlayers.choose(players, setOf("music"), null))
        assertEquals("podcasts", MediaPlayers.choose(players, setOf("podcasts", "video"), null))
        assertEquals("podcasts", MediaPlayers.choose(players, emptySet(), null))
        assertNull(MediaPlayers.choose(emptyList<String>(), emptySet(), null))
    }

    // A pick holds even while another player plays, and gives way once the
    // picked player is gone.
    @Test
    fun aPickHoldsWhileItsPlayerIsActive() {
        val players = listOf("podcasts", "music")
        assertEquals("podcasts", MediaPlayers.choose(players, setOf("music"), "podcasts"))
        assertEquals("music", MediaPlayers.choose(players, setOf("music"), "video"))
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
