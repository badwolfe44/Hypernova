package com.hypernova.launcher.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// Settings > Home screen > Rotate wallpaper (#126): a picture from a folder
// the user picked set as the wallpaper every hour, every 12 hours, every
// day or each time the screen turns on, shuffled or in name order, on the
// home screen, the lock screen or both.
//
// Device-local like Scheduled export (ScheduledExport), never a
// LauncherPrefs field and so never in the launcher's own backup file: the
// folder is a grant this install holds, which means nothing on another
// phone. Every key is optional; a store without them reads as off, today's
// behaviour.
enum class RotationFrequency(val intervalMs: Long) {
    HOURLY(HOUR_MS),
    TWELVE_HOURS(HOUR_MS * 12),
    DAILY(HOUR_MS * 24),
    // No interval: the next picture is set as the screen goes off, so it is
    // there when the screen next turns on (WallpaperRotator).
    SCREEN_ON(0L)
}

enum class RotationOrder { SHUFFLE, IN_ORDER }

// Where the picture goes, as Image from files offers.
enum class RotationTarget { HOME, LOCK, BOTH }

// How the last change went. NONE until one has run.
enum class RotationOutcome { NONE, OK, FOLDER_GONE, NO_IMAGES, FAILED }

data class WallpaperRotation(
    val enabled: Boolean = false,
    // The folder's tree URI as the picker gave it, empty for none.
    val folder: String = "",
    // What the folder is called, as the picker's provider named it then.
    val folderName: String = "",
    val frequency: RotationFrequency = RotationFrequency.DAILY,
    val order: RotationOrder = RotationOrder.SHUFFLE,
    val target: RotationTarget = RotationTarget.HOME,
    // The name of the picture set last: In order goes on from it, and
    // Shuffle doesn't pick it twice in a row.
    val lastFile: String = "",
    // In order only: the last name a try passed over without finding a
    // picture that opens, so the next goes on beyond it rather than trying
    // the same unreadable files again; empty once a picture is set.
    val passedTo: String = "",
    // When a picture was last set, 0 for never.
    val lastChangedAt: Long = 0L,
    // When the last try ran, whatever came of it, 0 for never.
    val lastAttemptAt: Long = 0L,
    val outcome: RotationOutcome = RotationOutcome.NONE,
    // What went wrong, for FAILED.
    val error: String = ""
) {
    val active: Boolean get() = enabled && folder.isNotEmpty()

    // Whether a new picture is owed at `now`; screenOff when the screen has
    // just gone off, the only time Each time the screen turns on is. As for
    // Scheduled export a little early counts (a twentieth of the interval),
    // so the changes don't drift later each time; a failed try waits an
    // hour before the next, so a folder that has gone isn't asked after on
    // every return to the home screen. A clock set back counts as due.
    fun isDue(now: Long, screenOff: Boolean = false): Boolean {
        if (!active) return false
        if (lastAttemptAt in (now - RETRY_MS + 1)..now && outcome != RotationOutcome.OK) return false
        // A folder with no picture set from it yet (one just picked) is owed
        // its first at once, whatever the schedule.
        if (lastChangedAt == 0L) return true
        if (frequency == RotationFrequency.SCREEN_ON) return screenOff
        if (lastChangedAt > now) return true
        return now - lastChangedAt >= frequency.intervalMs - frequency.intervalMs / EARLY_PARTS
    }

    // A part of a picture, in its pixels.
    data class Crop(val left: Int, val top: Int, val width: Int, val height: Int)

    companion object {
        const val RETRY_MS = HOUR_MS
        const val EARLY_PARTS = 20
        // How many pictures one change tries before it gives up: a folder
        // full of files that won't open isn't read to the end each time.
        const val MAX_TRIES = 10

        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")

        // Whether a file in the folder is a picture: by the type its
        // provider gives, or by its name where the provider doesn't know.
        fun isImage(name: String, mime: String?): Boolean {
            if (mime != null && mime.startsWith("image/")) return true
            if (mime != null && mime != "application/octet-stream" && mime.isNotEmpty()) return false
            return name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS
        }

        // The folder's pictures in the order to try them: In order goes on
        // by name from the last one set, around to the first; Shuffle takes
        // them at random. The last one set comes last either way, so a
        // folder of one picture still has it, and one that won't open is
        // passed over for the next. In order starts beyond `from` instead
        // where a try has passed unreadable files over since (passedTo).
        fun candidates(
            names: List<String>,
            order: RotationOrder,
            last: String,
            random: Random = Random,
            from: String = ""
        ): List<String> {
            val distinct = names.distinct()
            val others = distinct.filter { it != last }
            val start = from.ifEmpty { last }
            val ordered = when (order) {
                RotationOrder.IN_ORDER -> {
                    val sorted = others.sortedWith(NAME_ORDER)
                    if (start.isEmpty()) sorted else {
                        val after = sorted.filter { NAME_ORDER.compare(it, start) > 0 }
                        after + (sorted - after.toSet())
                    }
                }
                RotationOrder.SHUFFLE -> others.shuffled(random)
            }
            return if (last in distinct) ordered + last else ordered
        }

        private val NAME_ORDER: Comparator<String> =
            compareBy<String, String>(String.CASE_INSENSITIVE_ORDER) { it }.thenBy { it }

        // The power-of-two sample the picture is decoded at: as small as
        // still covers a screen of screenWidth by screenHeight whichever way
        // up the picture turns out (the decoder may give its size before a
        // photo's rotation is applied), and never more than
        // WallpaperCrop.MAX_DECODE_PIXELS in all.
        fun sampleSize(imageWidth: Int, imageHeight: Int, screenWidth: Int, screenHeight: Int): Int {
            val short = min(imageWidth, imageHeight)
            val needed = max(screenWidth, screenHeight).coerceAtLeast(1)
            var sample = 1
            while (short / (sample * 2) >= needed) sample *= 2
            val pixels = imageWidth.toLong() * imageHeight
            while (pixels / (sample.toLong() * sample) > com.hypernova.launcher.ui.WallpaperCrop.MAX_DECODE_PIXELS) {
                sample *= 2
            }
            return sample
        }

        // The middle of a width by height picture with the screen's shape:
        // all of its height and the middle of its width for a wider one, and
        // the other way round for a taller one.
        fun coverCrop(width: Int, height: Int, screenWidth: Int, screenHeight: Int): Crop {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            val screenRatio = screenWidth.coerceAtLeast(1).toDouble() / screenHeight.coerceAtLeast(1)
            return if (w.toDouble() / h > screenRatio) {
                val cropWidth = (h * screenRatio).roundToInt().coerceIn(1, w)
                Crop((w - cropWidth) / 2, 0, cropWidth, h)
            } else {
                val cropHeight = (w / screenRatio).roundToInt().coerceIn(1, h)
                Crop(0, (h - cropHeight) / 2, w, cropHeight)
            }
        }

        // A home screen that scrolls its wallpaper gets the picture beyond
        // the framed part to scroll across, as Image from files gives it
        // (WallpaperCrop.widenForScrolling): `framed` (coverCrop's) widened
        // within a width by height picture for a home page at homeOffset
        // (0..1) across the wallpaper, up to WallpaperCrop.PARALLAX_SPAN of
        // its width. The framed part as it is where the picture has nothing
        // beyond it.
        fun widenForScrolling(framed: Crop, width: Int, height: Int, homeOffset: Float): Crop {
            val w = width.coerceAtLeast(1).toFloat()
            val h = height.coerceAtLeast(1).toFloat()
            val box = com.hypernova.launcher.ui.WallpaperCrop.Box(
                framed.left / w, framed.top / h, (framed.left + framed.width) / w, (framed.top + framed.height) / h
            )
            val wide = com.hypernova.launcher.ui.WallpaperCrop.widenForScrolling(box, homeOffset)
            val left = (wide.left * w).roundToInt().coerceIn(0, framed.left)
            val right = (wide.right * w).roundToInt().coerceIn(framed.left + framed.width, width.coerceAtLeast(1))
            return framed.copy(left = left, width = right - left)
        }

        // What the store holds, on the defaults above: a missing or unknown
        // value keeps its default.
        fun read(values: Preferences): WallpaperRotation = WallpaperRotation(
            enabled = values[Keys.enabled] ?: false,
            folder = values[Keys.folder].orEmpty(),
            folderName = values[Keys.folderName].orEmpty(),
            frequency = enumOr(values[Keys.frequency], RotationFrequency.DAILY),
            order = enumOr(values[Keys.order], RotationOrder.SHUFFLE),
            target = enumOr(values[Keys.target], RotationTarget.HOME),
            lastFile = values[Keys.lastFile].orEmpty(),
            passedTo = values[Keys.passedTo].orEmpty(),
            lastChangedAt = values[Keys.lastChangedAt] ?: 0L,
            lastAttemptAt = values[Keys.lastAttemptAt] ?: 0L,
            outcome = enumOr(values[Keys.outcome], RotationOutcome.NONE),
            error = values[Keys.error].orEmpty()
        )

        private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            name?.let { stored -> enumValues<E>().firstOrNull { it.name == stored } } ?: default

        fun writeEnabled(target: MutablePreferences, on: Boolean) {
            target[Keys.enabled] = on
        }

        fun writeFolder(target: MutablePreferences, uri: String, name: String) {
            target[Keys.folder] = uri
            target[Keys.folderName] = name
            // A new folder starts afresh: its first picture is owed now.
            target.remove(Keys.lastFile)
            target.remove(Keys.passedTo)
            target.remove(Keys.lastChangedAt)
            target.remove(Keys.lastAttemptAt)
            target.remove(Keys.outcome)
            target.remove(Keys.error)
        }

        fun writeFrequency(target: MutablePreferences, value: RotationFrequency) {
            target[Keys.frequency] = value.name
        }

        fun writeOrder(target: MutablePreferences, value: RotationOrder) {
            target[Keys.order] = value.name
        }

        fun writeTarget(target: MutablePreferences, value: RotationTarget) {
            target[Keys.target] = value.name
        }

        // A try's outcome; `file` is the picture set, for OK, and `passed`
        // the last name an In order try passed over, for NO_IMAGES.
        @Suppress("LongParameterList")
        fun writeOutcome(
            target: MutablePreferences,
            at: Long,
            outcome: RotationOutcome,
            file: String = "",
            error: String = "",
            passed: String = ""
        ) {
            target[Keys.lastAttemptAt] = at
            target[Keys.outcome] = outcome.name
            target[Keys.error] = error
            if (outcome == RotationOutcome.OK) {
                target[Keys.lastChangedAt] = at
                target[Keys.lastFile] = file
                target.remove(Keys.passedTo)
            } else if (outcome == RotationOutcome.NO_IMAGES && passed.isNotEmpty()) {
                target[Keys.passedTo] = passed
            }
        }
    }

    // The store keys. Device-local state like ScheduledExport's: never
    // written by LauncherPreferences.writeAll, so a restore or a reset of
    // the settings leaves them be.
    internal object Keys {
        val enabled: Preferences.Key<Boolean> = booleanPreferencesKey("wallpaper_rotation_enabled")
        val folder: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_folder")
        val folderName: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_folder_name")
        val frequency: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_frequency")
        val order: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_order")
        val target: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_target")
        val lastFile: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_last_file")
        val passedTo: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_passed_to")
        val lastChangedAt: Preferences.Key<Long> = longPreferencesKey("wallpaper_rotation_last_changed")
        val lastAttemptAt: Preferences.Key<Long> = longPreferencesKey("wallpaper_rotation_last_attempt")
        val outcome: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_outcome")
        val error: Preferences.Key<String> = stringPreferencesKey("wallpaper_rotation_error")
    }
}

private const val HOUR_MS = 60 * 60 * 1000L
