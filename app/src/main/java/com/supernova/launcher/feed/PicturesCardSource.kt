package com.supernova.launcher.feed

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.supernova.launcher.runLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Latest-pictures card, for photos or for screenshots: a row of thumbnails,
// the newest first. Behind the images permission, with the same in-card grant
// state the contacts card has. One query on show, no observer: the feed asks
// again every time it opens, and thumbnails of pictures that haven't changed
// are kept from the last time (in memory only). Nothing leaves the phone.
class PicturesCardSource(
    private val context: Context,
    private val scope: CoroutineScope,
    private val kind: PicturesQuery.Kind,
    // The albums the Photos card is limited to, empty for all of them.
    private val albums: () -> Set<String> = { emptySet() }
) : CardSource<PicturesCardSource.PicturesState> {

    sealed class PicturesState {
        object NeedsPermission : PicturesState()
        // `partial`: only the pictures picked at "Select photos" are readable.
        // `anyChosen`: with partial access, whether any picture at all was
        // picked, which this card's own (photos or screenshots) query can't
        // tell when it comes back empty.
        // `filtered`: the Photos card is limited to chosen albums.
        // `album`: the folder the header opens in the gallery, null for the
        // gallery app itself (PicturesQuery.albumToOpen).
        data class Pictures(
            val pictures: List<Picture>,
            val partial: Boolean = false,
            val anyChosen: Boolean = true,
            val filtered: Boolean = false,
            val album: Long? = null
        ) : PicturesState()
    }

    data class Picture(val uri: Uri, val thumbnail: Bitmap?)

    override val state = MutableStateFlow<PicturesState?>(null)

    private var shown = false
    private var queryJob: Job? = null

    // The last thumbnails by picture id, with the picture's modified time:
    // a feed open only decodes pictures that are new or edited.
    @Volatile
    private var kept: Map<Long, Pair<Long, Picture>> = emptyMap()

    private fun granted(): Boolean =
        PicturesQuery.hasAccess(context)

    override fun onShown() {
        if (shown) return
        shown = true
        refresh()
    }

    override fun onHidden() {
        if (!shown) return
        shown = false
        queryJob?.cancel()
        queryJob = null
        // The last row stays, so the card doesn't vanish and pop back in on
        // the next open; refresh() replaces it.
    }

    fun refresh() {
        if (!shown) return
        if (!granted()) {
            state.value = PicturesState.NeedsPermission
            return
        }
        queryJob?.cancel()
        val chosen = if (kind == PicturesQuery.Kind.PHOTOS) albums() else emptySet()
        queryJob = scope.launch {
            val (pictures, bucket) = withContext(Dispatchers.IO) { queryLatest(chosen) }
            val partial = PicturesQuery.hasPartialAccessOnly(context)
            val anyChosen = !partial || pictures.isNotEmpty() || withContext(Dispatchers.IO) { anyReadable() }
            val album = PicturesQuery.albumToOpen(kind, chosen, bucket)
            if (shown) state.value = PicturesState.Pictures(pictures, partial, anyChosen, chosen.isNotEmpty(), album)
        }
    }

    // Whether any picture at all can be read: one row asked for.
    private fun anyReadable(): Boolean = runLogged("read any picture") {
        val args = Bundle().apply { putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, 1) }
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID), args, null
        )?.use { it.moveToFirst() } ?: false
    }.getOrDefault(true)

    // The newest pictures, with the folder id they all share (null for
    // none, or for pictures from several folders: PicturesQuery.sharedBucket).
    private fun queryLatest(albums: Set<String>): Pair<List<Picture>, Long?> = runLogged("read latest pictures") {
        val args = Bundle().apply {
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, PicturesQuery.selection(kind, albums))
            putStringArray(
                android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, PicturesQuery.selectionArgs(kind, albums)
            )
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.Images.Media.DATE_ADDED} DESC")
            putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, PicturesQuery.MAX_PICTURES)
        }
        @Suppress("DEPRECATION")
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.ImageColumns.ORIENTATION,
            MediaStore.Images.Media.DATE_MODIFIED,
            PicturesQuery.BUCKET_COLUMN
        )
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, args, null
        )?.use { cursor ->
            val before = kept
            val now = LinkedHashMap<Long, Pair<Long, Picture>>()
            val buckets = ArrayList<Long?>()
            while (cursor.moveToNext() && now.size < PicturesQuery.MAX_PICTURES) {
                val id = cursor.getLong(0)
                val modified = cursor.getLong(2)
                buckets += if (cursor.isNull(3)) null else cursor.getLong(3)
                val picture = before[id]?.takeIf { it.first == modified }?.second
                    ?: Picture(
                        ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                        null
                    ).let { it.copy(thumbnail = thumbnail(it.uri, cursor.getInt(1))) }
                now[id] = modified to picture
            }
            // A picture whose thumbnail failed is tried again next time.
            kept = now.filterValues { it.second.thumbnail != null }
            now.values.map { it.second } to PicturesQuery.sharedBucket(buckets)
        }
    }.getOrNull() ?: (emptyList<Picture>() to null)

    // Small and upright, off the main thread. From Android 10 MediaStore's
    // own thumbnail, already turned the way the photo was taken; before
    // that a sampled decode of the file, turned by its orientation (a
    // portrait photo is often stored as landscape pixels plus a tag).
    private fun thumbnail(uri: Uri, orientation: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return@runCatching context.contentResolver.loadThumbnail(uri, android.util.Size(TILE_PX, TILE_PX), null)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = PicturesQuery.sampleSize(bounds.outWidth, bounds.outHeight, TILE_PX)
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (decoded == null || orientation % 360 == 0) return@runCatching decoded
        val turn = android.graphics.Matrix().apply { postRotate(orientation.toFloat()) }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, turn, true)
    }.getOrNull()

    private companion object {
        const val TILE_PX = 192
    }
}
