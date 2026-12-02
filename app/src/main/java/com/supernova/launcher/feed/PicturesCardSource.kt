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
// again every time it opens. Nothing is stored, and nothing leaves the phone.
class PicturesCardSource(
    private val context: Context,
    private val scope: CoroutineScope,
    private val kind: PicturesQuery.Kind
) : CardSource<PicturesCardSource.PicturesState> {

    sealed class PicturesState {
        object NeedsPermission : PicturesState()
        data class Pictures(val pictures: List<Picture>) : PicturesState()
    }

    data class Picture(val uri: Uri, val thumbnail: Bitmap?)

    override val state = MutableStateFlow<PicturesState?>(null)

    private var shown = false
    private var queryJob: Job? = null

    private fun granted(): Boolean =
        context.checkSelfPermission(PicturesQuery.permissionFor(Build.VERSION.SDK_INT)) ==
            PackageManager.PERMISSION_GRANTED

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
        state.value = null
    }

    fun refresh() {
        if (!shown) return
        if (!granted()) {
            state.value = PicturesState.NeedsPermission
            return
        }
        queryJob?.cancel()
        queryJob = scope.launch {
            val pictures = withContext(Dispatchers.IO) { queryLatest() }
            if (shown) state.value = PicturesState.Pictures(pictures)
        }
    }

    private fun queryLatest(): List<Picture> = runLogged("read latest pictures") {
        val args = Bundle().apply {
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, PicturesQuery.selection(kind))
            putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, PicturesQuery.selectionArgs())
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.Images.Media.DATE_ADDED} DESC")
            putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, PicturesQuery.MAX_PICTURES)
        }
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID), args, null
        )?.use { cursor ->
            val pictures = ArrayList<Picture>()
            while (cursor.moveToNext() && pictures.size < PicturesQuery.MAX_PICTURES) {
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cursor.getLong(0))
                pictures.add(Picture(uri, thumbnail(uri)))
            }
            pictures
        }
    }.getOrNull().orEmpty()

    // Decoded small, off the main thread: held at about tile size.
    private fun thumbnail(uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = PicturesQuery.sampleSize(bounds.outWidth, bounds.outHeight, TILE_PX)
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull()

    private companion object {
        const val TILE_PX = 192
    }
}
