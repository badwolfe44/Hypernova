package com.hypernova.launcher.feed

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

    // The folder's id, which a gallery opens an album by.
    const val BUCKET_COLUMN = "bucket_id"

    // The album a card's header opens in the gallery, by the folder the
    // pictures the card shows are in (`bucket`, from sharedBucket): the
    // Screenshots card's, or the one album the Photos card is limited to.
    // Null opens the gallery app itself: Photos over every album or
    // several, nothing shown yet, or pictures from more than one folder.
    fun albumToOpen(kind: Kind, albums: Collection<String>, bucket: Long?): Long? =
        if (kind == Kind.SCREENSHOTS || albums.size == 1) bucket else null

    // The one folder id all these shown pictures share, or null when they
    // are in several or none is known. The cards match folders by name, so
    // two folders called "Screenshots" (or "Camera", one on the SD card)
    // both show, and opening only one of them would leave the others out.
    fun sharedBucket(buckets: List<Long?>): Long? = buckets.distinct().singleOrNull()

    // `albums`: the folders the Photos card is limited to, empty for every
    // one (the Screenshots card ignores them).
    fun selection(kind: Kind, albums: Collection<String> = emptyList()): String = when {
        kind == Kind.SCREENSHOTS -> "$FOLDER_COLUMN = ?"
        // A picture with no folder named is a photo too.
        albums.isEmpty() -> "($FOLDER_COLUMN IS NULL OR $FOLDER_COLUMN != ?)"
        else -> "($FOLDER_COLUMN != ? AND $FOLDER_COLUMN IN (${albums.joinToString(",") { "?" }}))"
    }

    fun selectionArgs(kind: Kind = Kind.SCREENSHOTS, albums: Collection<String> = emptyList()): Array<String> =
        if (kind == Kind.PHOTOS) arrayOf(SCREENSHOTS_FOLDER) + albums else arrayOf(SCREENSHOTS_FOLDER)

    // An album the Photos card can be limited to, with how many pictures
    // are in it (of those readable: with "Select photos", only the picks).
    data class Album(val name: String, val count: Int)

    // The albums among these pictures' folder names: the screenshots folder
    // is the other card's, and a picture with no folder can't be chosen.
    fun albumsOf(folders: List<String?>): List<Album> =
        folders.filterNotNull()
            .filter { it.isNotBlank() && it != SCREENSHOTS_FOLDER }
            .groupingBy { it }.eachCount()
            .map { (name, count) -> Album(name, count) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    // Ticked on the checklist: every album it listed is every album, stored
    // as empty so new ones join by themselves. Otherwise the ticked ones,
    // plus stored ones it didn't list (none of their pictures readable now,
    // as with "Select photos"), which stay as they were.
    // `partial`: only "Select photos" readable. Stored albums it didn't list
    // may then still hold pictures not picked, so they count as chosen: every
    // listed album ticked is every album only with none of those kept, and
    // nothing ticked still leaves them. Null: nothing ticked and nothing
    // kept that counts, which would show no photos (the switch's job).
    fun albumsAfter(
        stored: Set<String>,
        listed: List<String>,
        ticked: Set<String>,
        partial: Boolean = false
    ): Set<String>? {
        val kept = stored - listed.toSet()
        val keptCounts = partial && kept.isNotEmpty()
        return when {
            listed.none { it in ticked } && !keptCounts -> null
            listed.all { it in ticked } && !keptCounts -> emptySet()
            else -> kept + ticked
        }
    }

    // Every readable picture's folder name, for the checklist. Only read.
    fun readAlbums(context: android.content.Context): List<Album> = com.hypernova.launcher.runLogged("read albums") {
        val folders = ArrayList<String?>()
        context.contentResolver.query(
            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(FOLDER_COLUMN), null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) folders += cursor.getString(0)
        }
        albumsOf(folders)
    }.getOrNull().orEmpty()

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
