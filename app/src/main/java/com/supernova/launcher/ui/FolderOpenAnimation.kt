package com.supernova.launcher.ui

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.SettingEnumSerializer
import com.supernova.launcher.ui.theme.StyleConfig
import kotlin.math.hypot
import kotlin.math.max

// Folder open animation (#39, Settings > Folders): how an opened folder's
// card arrives, in either open style (FolderMode), and leaves again the
// same way backwards. DEFAULT is the card growing out of the tapped icon,
// as folders always opened; CIRCLE reveals the card in a circle spreading
// from the icon; ZOOM grows it a little from its own middle as it fades in;
// FADE only fades it in; NONE shows and hides it at once. Disable
// animations (and the system's setting, while the launcher follows it)
// still turns every one of them off. Kept in the style settings
// (StyleConfig.folderOpenAnimation), as LauncherPrefs has no room for
// another field; settings and backups from before it read as DEFAULT.
@kotlinx.serialization.Serializable(with = FolderOpenAnimation.Names::class)
enum class FolderOpenAnimation {
    DEFAULT,
    CIRCLE,
    ZOOM,
    FADE,
    NONE;

    // Its name in the store and in a backup, read back leniently: a name
    // this version does not know reads as DEFAULT.
    object Names : SettingEnumSerializer<FolderOpenAnimation>("FolderOpenAnimation", entries, DEFAULT)

    companion object {
        // The scale ZOOM grows the card from and shrinks it back to.
        const val ZOOM_FROM = 0.85f

        fun of(styleConfig: String): FolderOpenAnimation = StyleConfig.decode(styleConfig).folderOpenAnimation

        fun of(prefs: LauncherPrefs): FolderOpenAnimation = of(prefs.styleConfig)

        // The style settings' text with the choice set, all else kept.
        fun into(styleConfig: String, animation: FolderOpenAnimation): String =
            StyleConfig.decode(styleConfig).copy(folderOpenAnimation = animation).encode()

        // The radius a circle centred at (x, y) needs to cover a card
        // width by height whose top left is (0, 0): the distance to its
        // farthest corner. The centre may lie outside the card (the icon
        // a full-screen folder opened from).
        fun revealRadius(x: Float, y: Float, width: Int, height: Int): Float {
            val dx = max(x, width - x)
            val dy = max(y, height - y)
            return hypot(dx, dy)
        }

        // How far through an open lasting durationMs one is, elapsedMs
        // after it started, from 0 to 1: where a close begun partway
        // through an opening circle starts shrinking it from.
        fun progress(elapsedMs: Long, durationMs: Long): Float =
            if (durationMs <= 0L) 1f else (elapsedMs.toFloat() / durationMs).coerceIn(0f, 1f)
    }
}
