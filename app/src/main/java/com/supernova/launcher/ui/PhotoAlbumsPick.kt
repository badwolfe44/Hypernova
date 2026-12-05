package com.supernova.launcher.ui

import android.app.Activity
import android.content.Context
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.data.Pref
import com.supernova.launcher.feed.PicturesQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Which albums feed the Latest photos card: a checklist of the folders the
// readable pictures are in (Camera, Download, WhatsApp Images...), all ticked
// while the card shows every album. With "Select photos" only the picks'
// albums are listed, and ones not listed stay as they were. The pictures are
// only read, off the main thread; the caller makes sure they can be.
object PhotoAlbumsPick {

    fun show(context: Context, scope: CoroutineScope, viewModel: LauncherViewModel) {
        scope.launch {
            val albums = withContext(Dispatchers.IO) { PicturesQuery.readAlbums(context.applicationContext) }
            val activity = context as? Activity
            if (activity != null && (activity.isFinishing || activity.isDestroyed)) return@launch
            if (albums.isEmpty()) {
                Toast.makeText(context, R.string.feed_photos_albums_none_found, Toast.LENGTH_LONG).show()
                return@launch
            }
            val stored = viewModel.state.value.prefs.feedPhotosAlbums
            val labels = albums.map { context.getString(R.string.feed_photos_album_label, it.name, it.count) }
                .toTypedArray()
            val checked = BooleanArray(albums.size) { stored.isEmpty() || albums[it].name in stored }
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.feed_photos_albums)
                .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton(R.string.ok) { _, _ ->
                    // None ticked would show nothing: that is the switch's job.
                    if (checked.none { it }) {
                        Toast.makeText(context, R.string.feed_photos_albums_none_ticked, Toast.LENGTH_LONG).show()
                        return@setPositiveButton
                    }
                    val names = albums.map { it.name }
                    viewModel.set(
                        Pref.feedPhotosAlbums,
                        PicturesQuery.albumsAfter(
                            viewModel.state.value.prefs.feedPhotosAlbums,
                            names,
                            names.filterIndexed { index, _ -> checked[index] }.toSet()
                        )
                    )
                }
                .setNegativeButton(R.string.cancel, null)
                .showTracked()
        }
    }
}
