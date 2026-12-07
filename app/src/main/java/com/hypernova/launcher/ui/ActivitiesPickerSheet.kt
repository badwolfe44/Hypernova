package com.hypernova.launcher.ui

import android.content.ComponentName
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.color.MaterialColors
import com.hypernova.launcher.R
import com.hypernova.launcher.data.ActivityApp
import com.hypernova.launcher.data.ActivityCatalog
import com.hypernova.launcher.data.ActivityChoice
import com.hypernova.launcher.databinding.SheetActivitiesPickerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The activity an Activities pick lands as: started by its component, and
// labelled as the picker showed it.
data class ActivityPick(val component: ComponentName, val label: String)

// The Activities picker (the widget sheet's Activities row): every
// installed app, launcher icon or not, as the widget sheet's collapsible
// cards with its count of activities; a card opens into the activities, each
// with its icon, its name and its class (ActivityListAdapter, which the
// action picker's Activities tab shares). A tap on one hands it back. The
// search field above narrows the list as the widget sheet's does.
class ActivitiesPickerSheet private constructor(
    private val activity: ComponentActivity,
    private val icons: WidgetPickerIcons,
    private val onPick: (ActivityPick) -> Unit
) {

    private val sheet = Sheets.open(activity)
    private val binding = SheetActivitiesPickerBinding.inflate(LayoutInflater.from(sheet.context))
    private val adapter = ActivityListAdapter(activity, activity.lifecycleScope, icons, ::picked, ::listChanged)
    private val pm = activity.packageManager

    private fun show() {
        // Most of the window: the list runs to every installed package.
        val window = activity.resources.displayMetrics.heightPixels
        val listHeight = (window - activity.dp(CHROME_DP)).coerceAtLeast(activity.dp(MIN_LIST_DP))
        binding.activitiesFrame.updateLayoutParams { height = listHeight }
        fitAboveKeyboard(listHeight)
        binding.activitiesSearch.doAfterTextChanged { adapter.filter(it?.toString().orEmpty()) }
        binding.activitiesRecycler.layoutManager = LinearLayoutManager(sheet.context)
        binding.activitiesRecycler.adapter = adapter
        binding.activitiesFastScroller.attach(binding.activitiesRecycler, binding.activitiesFastScrollBubble)
        binding.activitiesFastScroller.sections = { ActivityRows.sections(adapter.rows, LabelSections::of) }
        val text = sheet.context.getColor(R.color.textPrimary)
        binding.activitiesFastScroller.setColors(
            thumb = MaterialColors.getColor(binding.root, androidx.appcompat.R.attr.colorAccent),
            track = (FAST_SCROLL_TRACK_ALPHA shl 24) or (text and 0xFFFFFF),
            bubbleText = sheet.context.getColor(R.color.onAccent)
        )
        sheet.setContentView(binding.root)
        sheet.show()

        activity.lifecycleScope.launch {
            val apps = withContext(Dispatchers.IO) { ActivityCatalog.load(pm, activity.packageName) }
            if (!sheet.isShowing) return@launch
            binding.activitiesProgress.visibility = View.GONE
            adapter.submit(apps)
        }
    }

    // A new list in place: back to its top for a new query, and "No
    // activities" for a list with none or a search that matched none.
    private fun listChanged(newQuery: Boolean) {
        if (newQuery) binding.activitiesRecycler.scrollToPosition(0)
        val empty = adapter.rows.isEmpty()
        binding.activitiesEmpty.isVisible = empty
        binding.activitiesFastScroller.isVisible = !empty
    }

    // The window shrinks over the keyboard (the widget sheet's way), and the
    // list with it, so the search field stays in sight while typing.
    private fun fitAboveKeyboard(listHeight: Int) {
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val parent = sheet.findViewById<View>(com.google.android.material.R.id.coordinator) ?: return
        parent.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top == oldBottom - oldTop) return@addOnLayoutChangeListener
            val frame = binding.activitiesFrame
            val chrome = binding.root.height - frame.height
            val fits = (bottom - top - chrome - activity.dp(KEYBOARD_GAP_DP))
                .coerceIn(activity.dp(MIN_TYPING_LIST_DP), listHeight)
            if (frame.layoutParams.height != fits) frame.post { frame.updateLayoutParams { height = fits } }
        }
    }

    private fun picked(app: ActivityApp, choice: ActivityChoice) {
        sheet.dismiss()
        onPick(ActivityPick(ComponentName(app.packageName, choice.className), choice.label))
    }

    companion object {
        // The window less the status bar, the sheet's handle, title and search
        // field, and a gap above the sheet; and the least the list gets, in landscape.
        private const val CHROME_DP = 266
        private const val MIN_LIST_DP = 240
        // Over the keyboard: the gap left above the sheet, and the least the
        // list keeps.
        private const val KEYBOARD_GAP_DP = 24
        private const val MIN_TYPING_LIST_DP = 120
        // The drawer's track: its text colour at Launcher3's 30/255.
        private const val FAST_SCROLL_TRACK_ALPHA = 30

        fun show(activity: ComponentActivity, icons: WidgetPickerIcons, onPick: (ActivityPick) -> Unit) =
            ActivitiesPickerSheet(activity, icons, onPick).show()
    }
}
