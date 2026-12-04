package com.supernova.launcher.feed

import android.annotation.SuppressLint
import android.Manifest
import kotlin.math.max

// What the Photos and Screenshots cards ask the media store, kept apart from
// the source so it can be tested without a device: which pictures each card
// shows, which permission reads them, and how far to shrink one for its tile.
object PicturesQuery {

    enum class Kind { PHOTOS, SCREENSHOTS }

    // Screenshots are the pictures in the folder the system saves them to;
    // the Photos card is every other picture.
    const val SCREENSHOTS_FOLDER = "Screenshots"

    // How many pictures a card shows.
    const val MAX_PICTURES = 6

    private const val FOLDER_COLUMN = "bucket_display_name"

    fun selection(kind: Kind): String = when (kind) {
        Kind.SCREENSHOTS -> "$FOLDER_COLUMN = ?"
        // A picture with no folder named is a photo too.
        Kind.PHOTOS -> "($FOLDER_COLUMN IS NULL OR $FOLDER_COLUMN != ?)"
    }

    fun selectionArgs(): Array<String> = arrayOf(SCREENSHOTS_FOLDER)

    // Android 13 split the one storage permission by kind of file; before it
    // pictures came with the storage permission itself.
    // READ_MEDIA_IMAGES only from Android 13, which the sdk check guards;
    // lint can't see through the parameter.
    @SuppressLint("InlinedApi")
    fun permissionFor(sdk: Int): String =
        if (sdk >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    // What a card asks for. From Android 14 the partial-access permission
    // goes in the same request, so "Select photos" is a choice the launcher
    // keeps; asked for alone, the full one came back each time as a grant
    // for that session only, and the cards asked again (B6).
    @SuppressLint("InlinedApi")
    fun requestFor(sdk: Int): Array<String> =
        if (sdk >= 34) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else {
            arrayOf(permissionFor(sdk))
        }

    // Whether the cards can read pictures: all of them, or those picked.
    @SuppressLint("InlinedApi")
    fun hasAccess(context: android.content.Context, sdk: Int = android.os.Build.VERSION.SDK_INT): Boolean {
        fun granted(permission: String) =
            context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return granted(permissionFor(sdk)) ||
            (sdk >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
    }

    // Only the pictures picked at Android 14's "Select photos": the card
    // then offers to choose again, since the picks are all it can see.
    @SuppressLint("InlinedApi")
    fun hasPartialAccessOnly(context: android.content.Context, sdk: Int = android.os.Build.VERSION.SDK_INT): Boolean {
        fun granted(permission: String) =
            context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return sdk >= 34 && !granted(permissionFor(sdk)) &&
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    }

    // The power of two to sample a picture of this size down by, so its
    // shorter side stays at least `target` pixels: a tile is small and a
    // full photo is not.
    fun sampleSize(width: Int, height: Int, target: Int): Int {
        if (width <= 0 || height <= 0 || target <= 0) return 1
        var size = 1
        val shorter = minOf(width, height)
        while (shorter / (size * 2) >= target) size *= 2
        return max(1, size)
    }
}
