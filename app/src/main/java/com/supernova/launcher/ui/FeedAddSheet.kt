package com.supernova.launcher.ui

import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.supernova.launcher.data.Pref
import com.supernova.launcher.databinding.SheetFeedAddBinding

// Add to feed: a widget (straight to the picker, no editor), apps and
// shortcuts, places, countdowns, notes, quick toggles or Your week (the card editor), and the ready-made cards as
// switches. The
// switches write at once, like settings toggles; calendar and contacts ask
// for their access as they turn on.
object FeedAddSheet {

    fun show(
        activity: AppCompatActivity,
        viewModel: LauncherViewModel,
        // Null where no widget can be bound from here: the row hides.
        onWidget: (() -> Unit)?,
        onShortcuts: () -> Unit,
        onPlaces: () -> Unit,
        onCountdowns: () -> Unit,
        onNotes: () -> Unit,
        onToggles: () -> Unit,
        onWeek: () -> Unit,
        requestCalendar: () -> Unit,
        requestContacts: () -> Unit,
        requestPictures: () -> Unit
    ) {
        val binding = SheetFeedAddBinding.inflate(LayoutInflater.from(activity))
        val dialog = Sheets.open(activity)
        dialog.setContentView(binding.root)
        if (onWidget == null) {
            binding.addWidget.visibility = android.view.View.GONE
        } else {
            binding.addWidget.setOnClickListener {
                dialog.dismiss()
                onWidget()
            }
        }
        binding.addShortcuts.setOnClickListener {
            dialog.dismiss()
            onShortcuts()
        }
        binding.addPlaces.setOnClickListener {
            dialog.dismiss()
            onPlaces()
        }
        binding.addCountdowns.setOnClickListener {
            dialog.dismiss()
            onCountdowns()
        }
        binding.addNotes.setOnClickListener {
            dialog.dismiss()
            onNotes()
        }
        binding.addToggles.setOnClickListener {
            dialog.dismiss()
            onToggles()
        }
        binding.addWeek.setOnClickListener {
            dialog.dismiss()
            onWeek()
        }
        val prefs = viewModel.state.value.prefs
        fun ready(row: android.view.View, switch: SwitchCompat, on: Boolean, set: (Boolean) -> Unit) {
            switch.isChecked = on
            switch.setOnCheckedChangeListener { _, checked -> set(checked) }
            row.setOnClickListener { switch.toggle() }
        }
        ready(binding.readyMedia, binding.readyMediaSwitch, prefs.feedShowMedia) {
            viewModel.set(Pref.feedShowMedia, it)
            if (it) {
                PermissionPrompts.explainNotificationAccess(
                    activity, com.supernova.launcher.R.string.notification_access_media
                )
            }
        }
        ready(binding.readyCalendar, binding.readyCalendarSwitch, prefs.feedShowCalendar) {
            viewModel.set(Pref.feedShowCalendar, it)
            if (it) requestCalendar()
        }
        ready(binding.readyContacts, binding.readyContactsSwitch, prefs.feedShowContacts) {
            viewModel.set(Pref.feedShowContacts, it)
            if (it) requestContacts()
        }
        ready(binding.readyPhotos, binding.readyPhotosSwitch, prefs.feedShowPhotos) {
            viewModel.set(Pref.feedShowPhotos, it)
            if (it) requestPictures()
        }
        ready(binding.readyScreenshots, binding.readyScreenshotsSwitch, prefs.feedShowScreenshots) {
            viewModel.set(Pref.feedShowScreenshots, it)
            if (it) requestPictures()
        }
        ready(binding.readyGames, binding.readyGamesSwitch, prefs.feedShowGames) {
            viewModel.set(Pref.feedShowGames, it)
        }
        ready(binding.readyShortcuts, binding.readyShortcutsSwitch, prefs.feedShowFrequentShortcuts) {
            viewModel.set(Pref.feedShowFrequentShortcuts, it)
        }
        dialog.show()
    }
}
