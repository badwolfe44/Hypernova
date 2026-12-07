package com.hypernova.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.feed.PicturesQuery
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

    // keep: the checklist kind under which the unsaved ticks wait out a
    // recreate in viewModel.openChecklist, for a screen that opens it again
    // (Settings, as its app checklists, B126); null keeps nothing.
    fun show(context: Context, scope: CoroutineScope, viewModel: LauncherViewModel, keep: String? = null) {
        scope.launch {
            val albums = withContext(Dispatchers.IO) { PicturesQuery.readAlbums(context.applicationContext) }
            val partial = PicturesQuery.hasPartialAccessOnly(context)
            val activity = context as? Activity
            if (activity != null && (activity.isFinishing || activity.isDestroyed)) return@launch
            if (albums.isEmpty()) {
                if (keep != null && viewModel.openChecklist?.kind == keep) viewModel.openChecklist = null
                Toast.makeText(context, R.string.feed_photos_albums_none_found, Toast.LENGTH_LONG).show()
                return@launch
            }
            val stored = viewModel.state.value.prefs.feedPhotosAlbums
            val labels = albums.map { context.getString(R.string.feed_photos_album_label, it.name, it.count) }
                .toTypedArray()
            val names = albums.map { it.name }
            val checked = BooleanArray(albums.size) { stored.isEmpty() || albums[it].name in stored }
            var open: LauncherViewModel.OpenChecklist? = null
            if (keep != null) {
                viewModel.openChecklist?.takeIf { it.kind == keep }?.let { kept ->
                    val byName = kept.keys.indices.associate { kept.keys[it] to kept.ticks[it] }
                    names.forEachIndexed { index, name -> byName[name]?.let { checked[index] = it } }
                }
                open = LauncherViewModel.OpenChecklist(keep, names, checked)
                viewModel.openChecklist = open
            }
            val dialog = MaterialAlertDialogBuilder(context)
                .setTitle(R.string.feed_photos_albums)
                .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .create()
            // OK is taken over so a refusal leaves the checklist open with
            // its ticks, rather than closing it as a dialog button would.
            dialog.setOnShowListener {
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                    val after = PicturesQuery.albumsAfter(
                        viewModel.state.value.prefs.feedPhotosAlbums,
                        names,
                        names.filterIndexed { index, _ -> checked[index] }.toSet(),
                        partial
                    )
                    // None chosen would show nothing: that is the switch's job.
                    if (after == null) {
                        Toast.makeText(context, R.string.feed_photos_albums_none_ticked, Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    viewModel.set(Pref.feedPhotosAlbums, after)
                    dialog.dismiss()
                }
            }
            // Closed by OK, Cancel or Back, or with the screen for good: the
            // ticks go. Closed by a recreate, they wait for the next screen.
            if (open != null) {
                dialog.setOnDismissListener {
                    if (activity?.isChangingConfigurations != true && viewModel.openChecklist === open) {
                        viewModel.openChecklist = null
                    }
                }
            }
            dialog.show()
            OpenDialogs.track(dialog)
        }
    }
}
