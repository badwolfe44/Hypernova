package com.supernova.launcher.ui

import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.widget.doAfterTextChanged
import com.supernova.launcher.R
import com.supernova.launcher.databinding.SheetCardEditorBinding
import com.supernova.launcher.feed.CardAction
import com.supernova.launcher.feed.CardCountdowns
import com.supernova.launcher.feed.CardItems
import com.supernova.launcher.feed.CardNotes
import com.supernova.launcher.feed.CardPlace
import com.supernova.launcher.feed.CardPlaces
import com.supernova.launcher.feed.CardToggles
import com.supernova.launcher.feed.FeaturedType
import com.supernova.launcher.feed.FeedCard
import com.supernova.launcher.feed.FeedCard.Companion.WIDGET_HEIGHT_MAX_DP
import com.supernova.launcher.feed.FeedCard.Companion.WIDGET_HEIGHT_MIN_DP
import com.supernova.launcher.feed.FeedCard.Companion.WIDGET_HEIGHT_STEP_DP
import java.util.UUID

// The card editor, one sheet for every kind of card:
// - apps and shortcuts: a live preview, the list (up to six, the first
//   optionally a large tile), Pin to top;
// - a widget: the widget with Change, its height (Fill the page or a set
//   height), Card background, Pin to top, and shortcuts under it;
// - places: a live preview and the list of saved places, each a name and
//   an address or coordinates, typed in (CardPlaces);
// - countdowns: a live preview and the list of dates, each a title, a day,
//   an optional time and Every year (CardCountdowns);
// - notes: a live preview and Edit note, which opens the note sheet; the
//   card's name is the note's title (CardNotes);
// - quick toggles: a live preview and its buttons as chips, each moving
//   earlier or later, with an x to take it off, and + Add for one not on
//   the card (CardToggles);
// - Your week: a live preview and a line on what it counts (YourWeek).
// Only Save commits; Cancel and Back leave the card as it was. Remove offers
// Undo.
object CustomCardEditorSheet {

    // The host's widget flow for a widget card: the picker, then the bind
    // into a card id already saved. Null where no widget can be bound
    // (Settings): Change then hides.
    class WidgetFlow(
        val pick: (onPicked: (android.appwidget.AppWidgetProviderInfo) -> Unit) -> Unit,
        val bind: (info: android.appwidget.AppWidgetProviderInfo, cardId: String) -> Unit
    )

    // The editor's working copy, committed only on Save. A widget card's
    // height is not here: the feed resizes it in place (Resize in the
    // card's menu).
    private class Draft(base: FeedCard) {
        val items = CardItems.of(base).toMutableList()
        var fillPage = base.fillPage
        // Null: the feed only.
        var drawerSchedule = base.drawerSchedule
        // Null: in the feed at all times.
        var feedSchedule = base.feedSchedule
        // A places card's places.
        val places = base.places.toMutableList()
        // A countdowns card's dates, less those whose day is over (the
        // card no longer shows them), so a save drops them.
        val countdowns = CardCountdowns.current(base.countdowns, java.time.LocalDate.now()).toMutableList()
        // A notes card's note.
        var note = CardNotes.of(base)
        // A quick toggles card's buttons, in their order: the whole pick,
        // with those this phone lacks, which the editor doesn't show.
        val toggles = CardToggles.chosen(base).toMutableList()
    }

    fun show(
        activity: AppCompatActivity,
        viewModel: LauncherViewModel,
        existing: FeedCard?,
        widgetFlow: WidgetFlow? = null,
        // What the Undo bar after Remove sits above (Settings' tab bar);
        // null puts it at the screen's bottom.
        undoAnchor: View? = null,
        // With no card to edit, make a places card rather than one of apps
        // and shortcuts.
        newPlaces: Boolean = false,
        // Or a countdowns card.
        newCountdowns: Boolean = false,
        // Or a notes card.
        newNotes: Boolean = false,
        // Or a quick toggles card.
        newToggles: Boolean = false,
        // Or a Your week card (#131).
        newWeek: Boolean = false
    ) {
        val binding = SheetCardEditorBinding.inflate(LayoutInflater.from(activity))
        val dialog = Sheets.open(activity)
        dialog.setContentView(binding.root)
        // A stray drag or tap outside never throws the edits away; Back and
        // Cancel do, on purpose.
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.onBackPressedDispatcher.addCallback(dialog) { dialog.dismiss() }

        val base = existing ?: UUID.randomUUID().toString().let { id ->
            when {
                newPlaces -> FeedCard.newPlacesCard(id)
                newCountdowns -> FeedCard.newCountdownsCard(id)
                newNotes -> FeedCard.newNotesCard(id)
                newToggles -> FeedCard.newTogglesCard(id)
                newWeek -> FeedCard.newWeekCard(id)
                else -> FeedCard(id = id)
            }
        }
        val widget = CardItems.isWidget(base)
        val places = CardPlaces.isPlaces(base)
        val countdowns = CardCountdowns.isCountdowns(base)
        val notes = CardNotes.isNotes(base)
        val toggles = CardToggles.isToggles(base)
        val week = com.supernova.launcher.feed.YourWeek.isWeek(base)
        val draft = Draft(base)
        binding.cardName.setText(base.name)
        binding.cardFrame.isChecked = base.showFrame
        binding.cardFullscreen.isChecked = draft.fillPage
        binding.cardLargeTile.isChecked = CardItems.largeTile(base)

        fun buildCard(): FeedCard = CardItems.apply(
            base.copy(
                name = binding.cardName.text?.toString()?.trim().orEmpty(),
                showFrame = if (widget) binding.cardFrame.isChecked else base.showFrame,
                fillPage = widget && draft.fillPage,
                drawerSchedule = draft.drawerSchedule,
                feedSchedule = draft.feedSchedule,
                places = if (places) CardPlaces.cleaned(draft.places) else base.places,
                countdowns = if (countdowns) CardCountdowns.cleaned(draft.countdowns) else base.countdowns,
                note = if (notes) CardNotes.cleaned(draft.note) else base.note,
                toggles = if (toggles) CardToggles.storedFor(base, draft.toggles) else base.toggles
            ),
            draft.items,
            binding.cardLargeTile.isChecked
        )

        // ---- Which rows this kind of card has ----
        val shortcutsOnly = if (widget) View.GONE else View.VISIBLE
        val widgetOnly = if (widget) View.VISIBLE else View.GONE
        binding.cardPreviewWell.visibility = shortcutsOnly
        binding.cardLargeTileRow.visibility =
            if (places || countdowns || notes || toggles || week) View.GONE else shortcutsOnly
        binding.cardWidgetRow.visibility = widgetOnly
        binding.cardFrameRow.visibility = widgetOnly
        binding.cardFullscreenRow.visibility = widgetOnly
        // What fullscreen costs is said under the switch whether it is on
        // or off, so the choice is made knowing it; the shortcuts and the
        // card background above stay editable either way.
        binding.cardFullscreenNote.visibility = widgetOnly
        binding.cardItemsLabel.setText(
            when {
                widget -> R.string.card_widget_items
                places -> R.string.card_places_label
                countdowns -> R.string.card_countdowns_label
                notes -> R.string.card_notes_label
                toggles -> R.string.card_toggles_buttons
                week -> R.string.card_week_label
                else -> R.string.card_items_label
            }
        )

        binding.cardFullscreen.setOnCheckedChangeListener { _, checked -> draft.fillPage = checked }
        binding.cardFullscreenRow.setOnClickListener { binding.cardFullscreen.toggle() }

        bindSchedule(
            activity,
            ScheduleViews(
                binding.cardDrawerRow, binding.cardDrawer, binding.cardDrawerSummary, binding.cardDrawerSchedule,
                binding.cardDrawerDays, binding.cardDrawerFrom, binding.cardDrawerUntil,
                R.string.card_drawer_off, R.string.card_drawer_pick_from, R.string.card_drawer_pick_until
            ),
            get = { draft.drawerSchedule },
            set = { draft.drawerSchedule = it }
        )
        bindSchedule(
            activity,
            ScheduleViews(
                binding.cardFeedRow, binding.cardFeed, binding.cardFeedSummary, binding.cardFeedSchedule,
                binding.cardFeedDays, binding.cardFeedFrom, binding.cardFeedUntil,
                R.string.card_feed_schedule_off, R.string.card_feed_pick_from, R.string.card_feed_pick_until
            ),
            get = { draft.feedSchedule },
            set = { draft.feedSchedule = it }
        )

        // ---- Preview (apps and shortcuts) ----
        val previewBinder = CardViewBinder(
            CardViewBinder.Callbacks(
                onLaunchTarget = { _, _, _ -> },
                widgetView = { null },
                iconForTarget = { target -> iconForTarget(viewModel, target) },
                labelForTarget = { target -> labelForTarget(viewModel, target) },
                onMenu = null,
                yourWeek = viewModel::yourWeek
            )
        )
        val look = com.supernova.launcher.ui.theme.Styles
            .resolve(activity, viewModel.state.value.prefs)
            .of(com.supernova.launcher.ui.theme.SurfaceId.CARDS)
        previewBinder.setAppearance(look.surface, look.text, look.accent)
        val previewBinding = previewBinder.inflate(binding.cardPreview)
        // The well gives the preview its own margin.
        (previewBinding.root.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.setMargins(0, 0, 0, 0)
        binding.cardPreview.addView(previewBinding.root)
        val refreshPreview = { if (!widget) previewBinder.bind(previewBinding, buildCard()) }
        binding.cardName.doAfterTextChanged { refreshPreview() }
        binding.cardLargeTile.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        binding.cardLargeTileRow.setOnClickListener { binding.cardLargeTile.toggle() }
        binding.cardFrameRow.setOnClickListener { binding.cardFrame.toggle() }

        // ---- The widget, and Change ----
        if (widget) {
            val info = base.appWidgetId?.let {
                android.appwidget.AppWidgetManager.getInstance(activity).getAppWidgetInfo(it)
            }
            binding.cardWidgetLabel.text = info?.loadLabel(activity.packageManager)
                ?: activity.getString(R.string.card_widget_unavailable)
            binding.cardWidgetIcon.setImageDrawable(info?.loadIcon(activity, 0))
            binding.cardWidgetChange.visibility = if (widgetFlow == null) View.GONE else View.VISIBLE
            binding.cardWidgetChange.setOnClickListener {
                widgetFlow?.pick { picked ->
                    // Saved first, so the new widget binds to the card as
                    // edited; the editor closes and the feed shows it.
                    viewModel.upsertFeedCard(buildCard())
                    widgetFlow.bind(picked, base.id)
                    dialog.dismiss()
                }
            }
        }

        // An apps-and-shortcuts card saves once it holds one: empty, it was
        // a blank plate in the feed. A places card, once it holds a place;
        // a countdowns card, once it holds a date. A notes card saves empty:
        // it asks for its note on the card. A quick toggles card, once it
        // holds a button. A Your week card has nothing to fill: it saves at once.
        if (week) {
            binding.cardItems.removeAllViews()
            binding.cardItemsCount.text = ""
            binding.cardItems.addView(
                TextView(activity).apply {
                    setText(R.string.card_week_about)
                    setTextColor(androidx.core.content.ContextCompat.getColor(activity, R.color.textSecondary))
                    textSizeOf(R.dimen.text_secondary)
                }
            )
        } else if (toggles) {
            bindToggles(activity, viewModel, binding, draft) {
                refreshPreview()
                binding.cardSave.isEnabled = draft.toggles.isNotEmpty()
            }
        } else if (notes) {
            bindNote(activity, binding, draft) { refreshPreview() }
        } else if (countdowns) {
            bindCountdowns(activity, binding, draft) {
                refreshPreview()
                binding.cardSave.isEnabled = draft.countdowns.isNotEmpty()
            }
        } else if (places) {
            bindPlaces(activity, viewModel, binding, draft) {
                refreshPreview()
                binding.cardSave.isEnabled = draft.places.isNotEmpty()
            }
        } else {
            bindItems(activity, viewModel, binding, draft) {
                refreshPreview()
                binding.cardSave.isEnabled = widget || draft.items.isNotEmpty()
            }
        }

        // ---- Buttons ----
        binding.cardRemove.visibility = if (existing == null) View.GONE else View.VISIBLE
        binding.cardRemove.setOnClickListener {
            val removed = existing ?: return@setOnClickListener
            val index = viewModel.feedCards().indexOfFirst { it.id == removed.id }
            viewModel.removeFeedCard(removed.id)
            dialog.dismiss()
            com.google.android.material.snackbar.Snackbar
                .make(
                    activity.findViewById(android.R.id.content),
                    R.string.card_removed,
                    com.google.android.material.snackbar.Snackbar.LENGTH_LONG
                )
                .setAction(R.string.undo) { viewModel.restoreFeedCard(removed, index.coerceAtLeast(0)) }
                .addCallback(FeedCardRoutes.releaseWidgetUnlessUndone(viewModel, removed))
                .apply { if (undoAnchor != null) anchorView = undoAnchor }
                .show()
        }
        binding.cardCancel.setOnClickListener { dialog.dismiss() }
        binding.cardSave.setOnClickListener {
            viewModel.upsertFeedCard(buildCard())
            dialog.dismiss()
        }

        refreshPreview()
        dialog.show()
    }

    // ---- Show in app drawer, Show in the feed at set times ----
    // One schedule's rows: the switch row with its summary, and the days and
    // times under it.
    private class ScheduleViews(
        val row: View,
        val toggle: android.widget.CompoundButton,
        val summary: TextView,
        val block: View,
        val days: LinearLayout,
        val from: TextView,
        val until: TextView,
        // The summary while off, and the time pickers' titles.
        val offText: Int,
        val pickFromTitle: Int,
        val pickUntilTitle: Int
    )

    // A switch, and under it while on the days (every day to start with) and
    // the times (all day to start with). Turned off, the schedule goes: for
    // the drawer, the card is the feed's only; for the feed, it is always
    // there.
    private fun bindSchedule(
        activity: AppCompatActivity,
        views: ScheduleViews,
        get: () -> com.supernova.launcher.feed.DrawerSchedule?,
        set: (com.supernova.launcher.feed.DrawerSchedule?) -> Unit
    ) {
        val dayChips = ArrayList<TextView>()
        fun refresh() {
            val schedule = get()
            views.block.visibility = if (schedule == null) View.GONE else View.VISIBLE
            views.summary.text = schedule?.let { scheduleSummary(activity, it) }
                ?: activity.getString(views.offText)
            if (schedule == null) return
            val days = schedule.days.ifEmpty { ALL_DAYS }
            dayChips.forEachIndexed { index, chip -> styleDayChip(chip, (index + 1) in days) }
            views.from.text = activity.getString(R.string.card_drawer_from, timeText(activity, schedule.startMinute))
            views.until.text = activity.getString(R.string.card_drawer_until, timeText(activity, schedule.endMinute))
        }
        views.toggle.isChecked = get() != null
        views.toggle.setOnCheckedChangeListener { _, checked ->
            set(if (checked) get() ?: com.supernova.launcher.feed.DrawerSchedule() else null)
            refresh()
        }
        views.row.setOnClickListener { views.toggle.toggle() }
        ALL_DAYS.forEach { day ->
            val name = java.time.DayOfWeek.of(day)
            val chip = TextView(activity).apply {
                text = name.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
                contentDescription = name.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                gravity = Gravity.CENTER
                textSize = DAY_CHIP_SP
                setPadding(0, activity.dp(8), 0, activity.dp(8))
                setOnClickListener {
                    val schedule = get() ?: return@setOnClickListener
                    val days = schedule.days.ifEmpty { ALL_DAYS }.toMutableSet()
                    // Never no day at all: that card would never show.
                    if (day in days && days.size > 1) days.remove(day) else days.add(day)
                    // Every day is kept as none listed.
                    val stored = if (days.size == ALL_DAYS.size) emptyList() else days.sorted()
                    set(schedule.copy(days = stored))
                    refresh()
                }
            }
            dayChips += chip
            views.days.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (day < ALL_DAYS.last()) activity.dp(4) else 0
                }
            )
        }
        // The phone's own 12- or 24-hour clock, as the theme schedule's.
        fun pickTime(minute: Int, title: Int, onPicked: (Int) -> Unit) {
            android.app.TimePickerDialog(
                activity, { _, hour, min -> onPicked(hour * 60 + min) },
                minute / 60, minute % 60, android.text.format.DateFormat.is24HourFormat(activity)
            ).apply { setTitle(activity.getString(title)) }.show()
        }
        views.from.setOnClickListener {
            val schedule = get() ?: return@setOnClickListener
            pickTime(schedule.startMinute, views.pickFromTitle) {
                set(get()?.copy(startMinute = it))
                refresh()
            }
        }
        views.until.setOnClickListener {
            val schedule = get() ?: return@setOnClickListener
            pickTime(schedule.endMinute, views.pickUntilTitle) {
                set(get()?.copy(endMinute = it))
                refresh()
            }
        }
        refresh()
    }

    // A picked day is filled; the rest are outlined.
    private fun styleDayChip(chip: TextView, picked: Boolean) {
        val context = chip.context
        val ink = context.getColor(R.color.textPrimary)
        chip.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = context.dp(DAY_CHIP_RADIUS_DP).toFloat()
            if (picked) {
                setColor((DAY_CHIP_FILL_ALPHA shl 24) or (ink and 0xFFFFFF))
            } else {
                setStroke(context.dp(1), (DAY_CHIP_STROKE_ALPHA shl 24) or (ink and 0xFFFFFF))
            }
        }
        chip.setTextColor(if (picked) ink else context.getColor(R.color.textSecondary))
        chip.isSelected = picked
    }

    // "Every day, all day" or "Mon, Wed, 08:00 to 10:00".
    private fun scheduleSummary(context: Context, schedule: com.supernova.launcher.feed.DrawerSchedule): String {
        val days = schedule.days.filter { it in ALL_DAYS }.sorted()
        val dayText = if (days.isEmpty() || days.size == ALL_DAYS.size) {
            context.getString(R.string.card_drawer_every_day)
        } else {
            days.joinToString(", ") {
                java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
            }
        }
        val window = if (schedule.startMinute == schedule.endMinute) {
            context.getString(R.string.card_drawer_all_day)
        } else {
            context.getString(
                R.string.card_drawer_window, timeText(context, schedule.startMinute), timeText(context, schedule.endMinute)
            )
        }
        return context.getString(R.string.card_drawer_summary, dayText, window)
    }

    private fun timeText(context: Context, minute: Int): String {
        val time = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, minute / 60)
            set(java.util.Calendar.MINUTE, minute % 60)
        }
        return android.text.format.DateFormat.getTimeFormat(context).format(time.time)
    }

    private val ALL_DAYS = (1..7).toList()
    private const val DAY_CHIP_SP = 13f
    private const val DAY_CHIP_RADIUS_DP = 16
    private const val DAY_CHIP_FILL_ALPHA = 0x33
    private const val DAY_CHIP_STROKE_ALPHA = 0x40

    private fun bindItems(
        activity: AppCompatActivity,
        viewModel: LauncherViewModel,
        binding: SheetCardEditorBinding,
        draft: Draft,
        onChanged: () -> Unit
    ) {
        val items = draft.items
        lateinit var refresh: () -> Unit
        // One list of apps with their icons: a tap adds the app, or one of
        // its shortcuts when it has any. It was a text list of names, and a
        // separate shortcut list that dead-ended on an app with none.
        fun add() {
            ActionPickerSheet.showApps(activity, viewModel, activity.getString(R.string.card_add_action)) { pick ->
                when (pick) {
                    is ActionPick.App -> items.add(
                        CardAction(
                            FeaturedType.APP.name,
                            "${pick.app.packageName}/${pick.app.className}@${pick.app.userSerial}",
                            pick.app.label
                        )
                    )
                    is ActionPick.Shortcut -> items.add(
                        CardAction(
                            FeaturedType.SHORTCUT.name,
                            "${pick.app.packageName}|${pick.shortcutId}@${pick.app.userSerial}",
                            pick.label
                        )
                    )
                    else -> return@showApps
                }
                refresh()
            }
        }
        fun move(at: Int, anchor: View) {
            val entries = buildList<Pair<Int, () -> Unit>> {
                if (at > 0) add(R.string.card_item_earlier to { items.add(at - 1, items.removeAt(at)) })
                if (at < items.lastIndex) add(R.string.card_item_later to { items.add(at + 1, items.removeAt(at)) })
            }
            if (entries.isEmpty()) return
            ChoiceMenu.showActions(anchor, viewModel.state.value.prefs, entries.map { activity.getString(it.first) }) {
                entries[it].second()
                refresh()
            }
        }
        refresh = {
            val flow = binding.cardItems
            flow.removeAllViews()
            items.forEachIndexed { index, item ->
                val label = item.label.ifBlank {
                    labelForTarget(viewModel, item.target)
                        ?: com.supernova.launcher.data.LaunchTarget.split(item.target).first
                }
                flow.addView(itemChip(activity, iconForTarget(viewModel, item.target), label,
                    onTap = { anchor -> move(index, anchor) },
                    onRemove = {
                        items.removeAt(index)
                        refresh()
                    }
                ))
            }
            if (items.size < CardItems.MAX) {
                flow.addView(addChip(activity) { add() })
            }
            binding.cardItemsCount.text = activity.getString(R.string.card_items_count, items.size, CardItems.MAX)
            onChanged()
        }
        refresh()
    }

    // ---- Places ----
    // The places as chips, each opening Edit, Move earlier and Move later,
    // with an x to remove it, and + Add while there is room.
    private fun bindPlaces(
        activity: AppCompatActivity,
        viewModel: LauncherViewModel,
        binding: SheetCardEditorBinding,
        draft: Draft,
        onChanged: () -> Unit
    ) {
        val places = draft.places
        lateinit var refresh: () -> Unit
        fun menu(at: Int, anchor: View) {
            val entries = buildList<Pair<Int, () -> Unit>> {
                add(
                    R.string.card_menu_edit to {
                        editPlace(activity, places[at]) {
                            places[at] = it
                            refresh()
                        }
                    }
                )
                if (at > 0) add(R.string.card_item_earlier to { places.add(at - 1, places.removeAt(at)) })
                if (at < places.lastIndex) add(R.string.card_item_later to { places.add(at + 1, places.removeAt(at)) })
            }
            ChoiceMenu.showActions(anchor, viewModel.state.value.prefs, entries.map { activity.getString(it.first) }) {
                entries[it].second()
                refresh()
            }
        }
        refresh = {
            val flow = binding.cardItems
            flow.removeAllViews()
            places.forEachIndexed { index, place ->
                val pin = AppCompatResources.getDrawable(activity, R.drawable.ic_place)?.mutate()
                    ?.apply { setTint(activity.getColor(R.color.textPrimary)) }
                flow.addView(itemChip(activity, pin, place.name.ifBlank { CardPlaces.displayAddress(place.address) },
                    onTap = { anchor -> menu(index, anchor) },
                    onRemove = {
                        places.removeAt(index)
                        refresh()
                    }
                ))
            }
            if (places.size < CardPlaces.MAX) {
                flow.addView(
                    addChip(activity) {
                        editPlace(activity, null) {
                            places.add(it)
                            refresh()
                        }
                    }
                )
            }
            binding.cardItemsCount.text = activity.getString(R.string.card_items_count, places.size, CardPlaces.MAX)
            onChanged()
        }
        refresh()
    }

    // One place's name and where it is. Save needs one of the two; the
    // fields come back trimmed.
    private fun editPlace(activity: AppCompatActivity, place: CardPlace?, onSaved: (CardPlace) -> Unit) {
        val name = android.widget.EditText(activity).apply {
            hint = activity.getString(R.string.card_place_name)
            setText(place?.name.orEmpty())
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine()
        }
        val address = android.widget.EditText(activity).apply {
            hint = activity.getString(R.string.card_place_address)
            setText(place?.address.orEmpty())
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine()
        }
        val fields = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(DialogField.wrap(name))
            addView(DialogField.wrap(address))
        }
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
            .setTitle(if (place == null) R.string.card_place_add else R.string.card_place_edit)
            .setMessage(R.string.card_place_message)
            .setView(fields)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val picked = CardPlace(name.text?.toString().orEmpty().trim(), address.text?.toString().orEmpty().trim())
            if (picked.name.isEmpty() && picked.address.isEmpty()) {
                address.error = activity.getString(R.string.card_place_empty)
                return@setOnClickListener
            }
            onSaved(picked)
            dialog.dismiss()
        }
    }

    // ---- Countdowns ----
    // The dates as chips, in the order they were added (the card itself
    // shows them soonest first), each opening its dialog, with an x to
    // remove it, and + Add while there is room.
    private fun bindCountdowns(
        activity: AppCompatActivity,
        binding: SheetCardEditorBinding,
        draft: Draft,
        onChanged: () -> Unit
    ) {
        val countdowns = draft.countdowns
        lateinit var refresh: () -> Unit
        refresh = {
            val flow = binding.cardItems
            flow.removeAllViews()
            countdowns.forEachIndexed { index, countdown ->
                val icon = AppCompatResources.getDrawable(activity, R.drawable.ic_search_event)?.mutate()
                    ?.apply { setTint(activity.getColor(R.color.textPrimary)) }
                flow.addView(itemChip(activity, icon, countdown.title.ifBlank { countdown.date },
                    onTap = {
                        CountdownDialog.show(activity, countdown) {
                            countdowns[index] = it
                            refresh()
                        }
                    },
                    onRemove = {
                        countdowns.removeAt(index)
                        refresh()
                    }
                ))
            }
            if (countdowns.size < CardCountdowns.MAX) {
                flow.addView(
                    addChip(activity) {
                        CountdownDialog.show(activity, null) {
                            countdowns.add(it)
                            refresh()
                        }
                    }
                )
            }
            binding.cardItemsCount.text = activity.getString(R.string.card_items_count, countdowns.size, CardCountdowns.MAX)
            onChanged()
        }
        refresh()
    }

    // ---- Notes ----
    // Edit note opens the note sheet on the draft: what it writes shows in
    // the preview, and the editor's Save keeps it (Cancel drops it with the
    // rest), so the sheet says so rather than "saved as you type".
    private fun bindNote(
        activity: AppCompatActivity,
        binding: SheetCardEditorBinding,
        draft: Draft,
        onChanged: () -> Unit
    ) {
        binding.cardItems.removeAllViews()
        binding.cardItemsCount.text = ""
        binding.cardItems.addView(
            actionChip(activity, activity.getString(R.string.card_note_edit)) {
                NoteSheet.show(
                    activity,
                    binding.cardName.text?.toString()?.trim().orEmpty()
                        .ifEmpty { activity.getString(R.string.card_notes_label) },
                    draft.note,
                    savesAsYouType = false
                ) {
                    draft.note = it
                    onChanged()
                }
            }
        )
        onChanged()
    }

    // ---- Quick toggles ----
    // The buttons as chips, in the card's order, each opening Move earlier
    // and Move later, with an x to take it off, and + Add, which lists the
    // ones not on the card. Only what this phone has is offered: no
    // Flashlight without a flash, no NFC without NFC. Those the pick has
    // anyway stay in it, unseen (CardToggles.withHidden). Whether there is
    // a flash may be looked up as the sheet opens: the chips follow.
    private fun bindToggles(
        activity: AppCompatActivity,
        viewModel: LauncherViewModel,
        binding: SheetCardEditorBinding,
        draft: Draft,
        onChanged: () -> Unit
    ) {
        var hasFlash = Torch.available(activity)
        val hasNfc = CardViewBinder.hasNfc(activity)
        val toggles = draft.toggles
        lateinit var refresh: () -> Unit
        fun shown() = toggles.filter { CardToggles.available(it, hasFlash, hasNfc) }
        fun change(edited: List<com.supernova.launcher.feed.QuickToggle>) {
            val all = CardToggles.withHidden(edited, toggles.toList(), hasFlash, hasNfc)
            toggles.clear()
            toggles.addAll(all)
            refresh()
        }
        fun move(at: Int, anchor: View) {
            val visible = shown()
            val entries = buildList<Pair<Int, Int>> {
                if (at > 0) add(R.string.card_item_earlier to at - 1)
                if (at < visible.lastIndex) add(R.string.card_item_later to at + 1)
            }
            if (entries.isEmpty()) return
            ChoiceMenu.showActions(anchor, viewModel.state.value.prefs, entries.map { activity.getString(it.first) }) {
                change(CardToggles.moved(shown(), at, entries[it].second))
            }
        }
        fun icon(toggle: com.supernova.launcher.feed.QuickToggle) =
            AppCompatResources.getDrawable(activity, CardViewBinder.toggleIcon(toggle))?.mutate()
                ?.apply { setTint(activity.getColor(R.color.textPrimary)) }
        refresh = {
            val flow = binding.cardItems
            flow.removeAllViews()
            val visible = shown()
            visible.forEachIndexed { index, toggle ->
                flow.addView(itemChip(activity, icon(toggle), activity.getString(CardViewBinder.toggleLabel(toggle)),
                    onTap = { anchor -> move(index, anchor) },
                    onRemove = { change(shown() - toggle) }
                ))
            }
            val addable = CardToggles.addable(visible, hasFlash, hasNfc)
            if (addable.isNotEmpty()) {
                lateinit var chip: View
                chip = addChip(activity) {
                    ChoiceMenu.showActions(
                        chip, viewModel.state.value.prefs,
                        addable.map { activity.getString(CardViewBinder.toggleLabel(it)) }
                    ) {
                        change(shown() + addable[it])
                    }
                }
                flow.addView(chip)
            }
            binding.cardItemsCount.text = activity.getString(
                R.string.card_items_count, visible.size, visible.size + addable.size
            )
            onChanged()
        }
        refresh()
        Torch.whenKnown(activity) {
            hasFlash = Torch.available(activity)
            refresh()
        }
    }

    private fun itemChip(
        context: Context,
        icon: android.graphics.drawable.Drawable?,
        label: String,
        onTap: (View) -> Unit,
        onRemove: () -> Unit
    ): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = AppCompatResources.getDrawable(context, R.drawable.bg_item_chip)
        foreground = AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
        minimumHeight = context.dp(44)
        setPaddingRelative(context.dp(if (icon != null) 8 else 14), 0, 0, 0)
        // An app icon's shadow falls outside it.
        clipChildren = false
        contentDescription = label
        setOnClickListener(onTap)
        if (icon != null) {
            val size = context.dp(24)
            addView(
                ImageView(context).apply { setImageDrawable(icon.constantState?.newDrawable()?.mutate() ?: icon) },
                LinearLayout.LayoutParams(size, size).apply { marginEnd = context.dp(8) }
            )
        }
        addView(TextView(context).apply {
            text = label
            maxLines = 1
            maxWidth = context.dp(180)
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(context.getColor(R.color.textPrimary))
            textSize = 14f
        })
        // A text ×, not a drawable: the remove button.
        addView(
            TextView(context).apply {
                text = "×"
                gravity = Gravity.CENTER
                textSize = 18f
                setTextColor(context.getColor(R.color.textSecondary))
                background = AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
                contentDescription = context.getString(R.string.card_item_remove, label)
                setOnClickListener { onRemove() }
            },
            LinearLayout.LayoutParams(context.dp(40), context.dp(44))
        )
    }

    private fun addChip(context: Context, onTap: () -> Unit): View =
        actionChip(context, context.getString(R.string.card_items_add), onTap)

    private fun actionChip(context: Context, label: String, onTap: () -> Unit): View = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        minHeight = context.dp(44)
        setPadding(context.dp(16), 0, context.dp(16), 0)
        background = AppCompatResources.getDrawable(context, R.drawable.bg_dashed_pill)
        foreground = AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
        setTextColor(context.getColor(R.color.textPrimary))
        textSize = 14f
        setOnClickListener { onTap() }
    }

    // Preview-side target resolution, mirroring LauncherActivity's routes
    // without needing the activity.
    private fun appForTarget(viewModel: LauncherViewModel, target: String): com.supernova.launcher.data.LaunchableApp? {
        val (body, serial) = com.supernova.launcher.data.LaunchTarget.split(target)
        val pkg = if (body.contains('|')) body.substringBefore('|') else body.substringBefore('/')
        val cls = if (body.contains('|')) "" else body.substringAfter('/', "")
        if (pkg.isEmpty()) return null
        return viewModel.state.value.apps.firstOrNull {
            it.packageName == pkg && (cls.isEmpty() || it.className == cls) && it.userSerial == serial
        } ?: com.supernova.launcher.data.LaunchableApp(pkg, cls, "", serial)
    }

    internal fun iconForTarget(viewModel: LauncherViewModel, target: String): android.graphics.drawable.Drawable? {
        val app = appForTarget(viewModel, target) ?: return null
        val body = com.supernova.launcher.data.LaunchTarget.split(target).first
        if (body.contains('|')) {
            val id = body.substringAfter('|')
            viewModel.shortcutsFor(app.packageName, app.userSerial).firstOrNull { it.id == id }
                ?.let { shortcut -> viewModel.appCatalog().shortcutIcon(shortcut)?.let { return it } }
        }
        return viewModel.appCatalog().iconFor(app)
    }

    internal fun labelForTarget(viewModel: LauncherViewModel, target: String): String? {
        val app = appForTarget(viewModel, target) ?: return null
        val appLabel = app.label.takeIf { it.isNotBlank() }
            ?: viewModel.state.value.apps.firstOrNull {
                it.packageName == app.packageName && it.userSerial == app.userSerial
            }?.label
        val body = com.supernova.launcher.data.LaunchTarget.split(target).first
        if (!body.contains('|')) return appLabel
        val id = body.substringAfter('|')
        val shortcut = viewModel.shortcutsFor(app.packageName, app.userSerial).firstOrNull { it.id == id }
        val shortcutLabel = (shortcut?.shortLabel ?: shortcut?.longLabel)?.toString()
        return when {
            shortcutLabel != null && appLabel != null -> "$appLabel: $shortcutLabel"
            else -> shortcutLabel ?: appLabel
        }
    }
}
