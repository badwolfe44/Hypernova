package com.supernova.launcher.feed

import com.supernova.launcher.data.LaunchableApp

// The Games card's apps: the games on the phone, the ones played most first.
object FeedGames {

    // How many games the card shows.
    const val MAX_GAMES = 5

    // The most launched first; games launched as often (or never) by name, so
    // the card does not shuffle between two opens.
    fun pick(games: List<LaunchableApp>, launches: (LaunchableApp) -> Int, limit: Int = MAX_GAMES): List<LaunchableApp> =
        games.sortedWith(
            compareByDescending<LaunchableApp> { launches(it) }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        ).take(limit)
}
