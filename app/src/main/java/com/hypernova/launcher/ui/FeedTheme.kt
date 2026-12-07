package com.hypernova.launcher.ui

import android.content.Context
import android.content.res.Configuration
import com.hypernova.launcher.data.SettingEnumSerializer

// The feed page's light or dark, apart from the launcher's own: the colors the
// feed draws its cards and bar with are the ones the theme would give them
// in that mode. Follow, the default, is the launcher's.
@kotlinx.serialization.Serializable(with = FeedTheme.Names::class)
enum class FeedTheme {
    FOLLOW,
    LIGHT,
    DARK;

    // Its name in the store and in a backup, read back leniently.
    object Names : SettingEnumSerializer<FeedTheme>("FeedTheme", entries, FOLLOW)

    // A context that reads as this theme, for resolving the feed's colors
    // against; the context itself while following.
    fun contextFor(base: Context): Context {
        if (this == FOLLOW) return base
        val config = Configuration(base.resources.configuration)
        config.uiMode = uiModeFor(config.uiMode, this)
        return base.createConfigurationContext(config)
    }

    companion object {
        fun fromName(name: String): FeedTheme = Names.parse(name)

        // The ui mode with its night bits set as this theme says, every other
        // bit (the screen type) left as it was.
        fun uiModeFor(uiMode: Int, theme: FeedTheme): Int {
            val night = when (theme) {
                FOLLOW -> return uiMode
                LIGHT -> Configuration.UI_MODE_NIGHT_NO
                DARK -> Configuration.UI_MODE_NIGHT_YES
            }
            return (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        }
    }
}
