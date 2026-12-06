package com.supernova.launcher.ui

import android.graphics.drawable.Drawable
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchTarget
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.feed.FeaturedType
import com.supernova.launcher.feed.FeedCard
import com.supernova.launcher.feed.FeedOrder
import java.util.UUID

// Custom cards, wherever they show (the feed, the drawer, search): how one
// is drawn, what its targets launch, its menu, adding one, and its editor.
// Each surface takes a binder from here, so the cards look and act the same
// on all of them.
class FeedCardRoutes(
    private val activity: AppCompatActivity,
    private val viewModel: LauncherViewModel,
    private val actions: () -> ActionRunner,
    private val widgets: () -> WidgetController,
    // A ready-made card turned on from the add sheet that needs its access.
    private val requestCalendar: () -> Unit,
    private val requestContacts: () -> Unit,
    private val requestPictures: () -> Unit
) {

    private val widgetFlow = CustomCardEditorSheet.WidgetFlow(
        pick = { onPicked -> widgets().showPickerForCard(onPicked) },
        bind = { info, cardId -> widgets().bindToCard(info, cardId) }
    )

    fun edit(
        card: FeedCard?,
        newPlaces: Boolean = false,
        newCountdowns: Boolean = false,
        newNotes: Boolean = false,
        newToggles: Boolean = false,
        newWeek: Boolean = false
    ) {
        CustomCardEditorSheet.show(
            activity, viewModel, card, widgetFlow = widgetFlow,
            newPlaces = newPlaces, newCountdowns = newCountdowns, newNotes = newNotes, newToggles = newToggles,
            newWeek = newWeek
        )
    }

    // Add card: the add sheet.
    fun add() {
        FeedAddSheet.show(
            activity, viewModel,
            onWidget = ::addWidget,
            onShortcuts = { edit(null) },
            onPlaces = { edit(null, newPlaces = true) },
            onCountdowns = { edit(null, newCountdowns = true) },
            onNotes = { edit(null, newNotes = true) },
            onToggles = { edit(null, newToggles = true) },
            onWeek = { edit(null, newWeek = true) },
            requestCalendar = requestCalendar,
            requestContacts = requestContacts,
            requestPictures = requestPictures
        )
    }

    // A widget card goes straight to the picker; the card is made once the
    // widget is bound (LauncherRepository.setCardWidget), with no editor.
    fun addWidget() {
        widgetFlow.pick { info -> widgetFlow.bind(info, UUID.randomUUID().toString()) }
    }

    fun launchTarget(type: FeaturedType, target: String) {
        when (type) {
            FeaturedType.APP -> actions().launchApp(target)
            FeaturedType.SHORTCUT -> actions().launchShortcut(target)
            FeaturedType.WIDGET, FeaturedType.PLACES, FeaturedType.COUNTDOWNS, FeaturedType.NOTES,
            FeaturedType.TOGGLES, FeaturedType.WEEK -> Unit
        }
    }

    // A quick toggles card's button: the flashlight turns on or off right
    // there; the rest open the phone's own panel for it, else its settings
    // screen, else Settings itself. A panel is started for a result: it
    // shows only for a caller it can name. True when something opened, so
    // search and the drawer close behind it.
    fun openToggle(toggle: com.supernova.launcher.feed.QuickToggle): Boolean {
        if (toggle == com.supernova.launcher.feed.QuickToggle.TORCH) {
            if (!Torch.toggle(activity)) {
                android.widget.Toast.makeText(activity, R.string.toggle_torch_failed, android.widget.Toast.LENGTH_SHORT).show()
            }
            return false
        }
        val tries = com.supernova.launcher.feed.CardToggles.settingsActions(toggle, android.os.Build.VERSION.SDK_INT) +
            android.provider.Settings.ACTION_SETTINGS
        val opened = tries.any { action ->
            runCatching {
                val intent = android.content.Intent(action)
                if (com.supernova.launcher.feed.CardToggles.isPanel(action)) {
                    androidx.core.app.ActivityCompat.startActivityForResult(activity, intent, REQUEST_TOGGLE_PANEL, null)
                } else {
                    activity.startActivity(intent)
                }
            }.isSuccess
        }
        if (!opened) android.widget.Toast.makeText(activity, R.string.toggle_no_settings, android.widget.Toast.LENGTH_SHORT).show()
        return opened
    }

    // A saved place opens in whichever maps app takes geo: links. Nothing
    // is probed first (no <queries> entry): a refusal is told, and false.
    fun openPlace(place: com.supernova.launcher.feed.CardPlace): Boolean {
        val uri = com.supernova.launcher.feed.CardPlaces.geoUri(place) ?: return false
        val opened = runCatching {
            activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri.toUri()))
        }.isSuccess
        if (!opened) android.widget.Toast.makeText(activity, R.string.card_place_no_maps, android.widget.Toast.LENGTH_SHORT).show()
        return opened
    }

    // A countdowns card's own add, edit and delete, straight from the card:
    // Add countdown in its menu, a tap on a date. Each saves at once,
    // against the card as it is stored now. A delete offers Undo.
    private fun addCountdown(card: FeedCard) {
        CountdownDialog.show(activity, null) { countdown ->
            val stored = viewModel.feedCards().firstOrNull { it.id == card.id } ?: return@show
            val updated = com.supernova.launcher.feed.CardCountdowns.added(stored, countdown, java.time.LocalDate.now())
            if (updated == null) {
                android.widget.Toast.makeText(activity, R.string.card_countdowns_full, android.widget.Toast.LENGTH_SHORT).show()
            } else {
                viewModel.upsertFeedCard(updated)
            }
        }
    }

    private fun editCountdown(card: FeedCard, countdown: com.supernova.launcher.feed.CardCountdown) {
        fun stored() = viewModel.feedCards().firstOrNull { it.id == card.id }
        CountdownDialog.show(
            activity, countdown,
            onDelete = {
                val before = stored() ?: return@show
                viewModel.upsertFeedCard(com.supernova.launcher.feed.CardCountdowns.replaced(before, countdown, null))
                com.google.android.material.snackbar.Snackbar
                    .make(
                        activity.findViewById(android.R.id.content), R.string.card_countdown_deleted,
                        com.google.android.material.snackbar.Snackbar.LENGTH_LONG
                    )
                    .setAction(R.string.undo) {
                        // Back as the card was, if nothing else changed it meanwhile.
                        val now = stored() ?: return@setAction
                        if (now.countdowns.size < before.countdowns.size) {
                            viewModel.upsertFeedCard(now.copy(countdowns = before.countdowns))
                        }
                    }
                    .show()
            }
        ) { edited ->
            val now = stored() ?: return@show
            viewModel.upsertFeedCard(com.supernova.launcher.feed.CardCountdowns.replaced(now, countdown, edited))
        }
    }

    // A notes card's note, straight from the card: a tap on it (or Edit
    // note in its menu) opens the note sheet, which saves as it goes, each
    // save against the card as it is stored then. A tick on the card saves
    // at once; Clear ticked items offers Undo.
    private fun editNote(card: FeedCard) {
        fun stored() = viewModel.feedCards().firstOrNull { it.id == card.id }
        val current = stored() ?: card
        NoteSheet.show(
            activity,
            current.name.trim().ifEmpty { activity.getString(R.string.card_notes_label) },
            com.supernova.launcher.feed.CardNotes.of(current)
        ) { note ->
            // A card removed meanwhile stays removed.
            val now = stored() ?: return@show
            viewModel.upsertFeedCard(com.supernova.launcher.feed.CardNotes.withNote(now, note))
        }
    }

    // Applied to the card as stored when the write runs, not as last
    // shown: taps quicker than a save each keep the one before.
    private fun tickNote(card: FeedCard, index: Int, item: com.supernova.launcher.feed.CardCheckItem, done: Boolean) {
        viewModel.updateFeedCard(card.id) { com.supernova.launcher.feed.CardNotes.ticked(it, index, item, done) }
    }

    private fun clearTicked(card: FeedCard) {
        fun stored() = viewModel.feedCards().firstOrNull { it.id == card.id }
        val before = stored() ?: return
        val beforeNote = com.supernova.launcher.feed.CardNotes.of(before)
        val cleared = com.supernova.launcher.feed.CardNotes.clearedTicked(beforeNote)
        viewModel.upsertFeedCard(before.copy(note = cleared))
        com.google.android.material.snackbar.Snackbar
            .make(
                activity.findViewById(android.R.id.content), R.string.card_note_cleared,
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG
            )
            .setAction(R.string.undo) {
                // Back as the note was, if nothing else changed it meanwhile.
                val now = stored() ?: return@setAction
                if (com.supernova.launcher.feed.CardNotes.of(now) == cleared) {
                    viewModel.upsertFeedCard(now.copy(note = beforeNote))
                }
            }
            .show()
    }

    // One binder per surface: the look is shared, the after-launch step is
    // not (search and the drawer close themselves, the feed stays). In the
    // feed a long-press picks the card up and opens its menu at once
    // (FeedCardDrag); elsewhere the long-press is the menu. onResize is
    // the feed's own: only there can a widget be resized in place, so only
    // there does the menu offer it. moves is the feed's too: Move up, Move
    // down and Move to top, for the cards around it there.
    fun binder(
        afterLaunch: (() -> Unit)?,
        inFeed: Boolean = false,
        onResize: ((FeedCard, View) -> Unit)? = null,
        moves: (() -> FeedCardOrder)? = null
    ): CardViewBinder =
        CardViewBinder(
            CardViewBinder.Callbacks(
                onLaunchTarget = { type, target, _ ->
                    launchTarget(type, target)
                    afterLaunch?.invoke()
                },
                widgetView = { card -> widgets().cardWidgetView(card) },
                iconForTarget = ::iconForCardTarget,
                labelForTarget = ::labelForCardTarget,
                onMenu = { card, anchor, at -> showCardMenu(card, anchor, at, onResize, moves?.invoke()) },
                onOpenPlace = { place, _ -> if (openPlace(place)) afterLaunch?.invoke() },
                onCountdown = ::editCountdown,
                onNote = ::editNote,
                onNoteTick = ::tickNote,
                onToggle = { toggle, _ -> if (openToggle(toggle)) afterLaunch?.invoke() },
                yourWeek = viewModel::yourWeek
            ),
            longPressMenu = !inFeed
        )

    private fun appForCardTarget(target: String): LaunchableApp? {
        val (body, serial) = LaunchTarget.split(target)
        val pkg = if (body.contains('|')) body.substringBefore('|') else body.substringBefore('/')
        val cls = if (body.contains('|')) "" else body.substringAfter('/', "")
        if (pkg.isEmpty()) return null
        // Shortcut targets fall back to their app: the catalog resolves by
        // package when the class is absent.
        return viewModel.state.value.apps.firstOrNull {
            it.packageName == pkg && (cls.isEmpty() || it.className == cls) &&
                it.userSerial == serial
        } ?: LaunchableApp(pkg, cls, "", serial)
    }

    // A card's shortcut, its icon with it, looked up once: every bind of a
    // card (each feed rebuild, each letter typed in the card editor) asked
    // the shortcut service and decoded the icon again for each item. Kept
    // while the app list and the icons stay the same.
    private class CachedShortcut(val info: android.content.pm.ShortcutInfo?, val icon: Drawable?)
    private val shortcutCache = HashMap<String, CachedShortcut>()
    private var shortcutCacheToken: Pair<Any?, Int>? = null

    private fun cachedShortcut(app: LaunchableApp, id: String): CachedShortcut {
        val state = viewModel.state.value
        val token = state.apps to state.iconGeneration
        if (token != shortcutCacheToken) {
            shortcutCache.clear()
            shortcutCacheToken = token
        }
        return shortcutCache.getOrPut("${app.userSerial}/${app.packageName}|$id") {
            val info = viewModel.shortcutsFor(app.packageName, app.userSerial).firstOrNull { it.id == id }
            CachedShortcut(info, info?.let { viewModel.appCatalog().shortcutIcon(it) })
        }
    }

    private fun iconForCardTarget(target: String): Drawable? {
        val app = appForCardTarget(target) ?: return null
        val body = LaunchTarget.split(target).first
        if (body.contains('|')) {
            cachedShortcut(app, body.substringAfter('|')).icon?.let { return it }
        }
        return viewModel.appCatalog().iconFor(app)
    }

    // App label, or "App: shortcut" for a shortcut target; null when the
    // target no longer resolves (uninstalled).
    private fun labelForCardTarget(target: String): String? {
        val app = appForCardTarget(target) ?: return null
        val appLabel = app.label.takeIf { it.isNotBlank() }
            ?: viewModel.state.value.apps.firstOrNull {
                it.packageName == app.packageName && it.userSerial == app.userSerial
            }?.label
        val body = LaunchTarget.split(target).first
        if (!body.contains('|')) return appLabel
        val shortcut = cachedShortcut(app, body.substringAfter('|')).info
        val shortcutLabel = (shortcut?.shortLabel ?: shortcut?.longLabel)?.toString()
        return when {
            shortcutLabel != null && appLabel != null -> "$appLabel: $shortcutLabel"
            else -> shortcutLabel ?: appLabel
        }
    }

    // The card menu: Add card, Edit and Remove (with an Undo) for every
    // card; a widget card also resizes in the feed and goes fullscreen from
    // here, which is where its height used to live in the editor, and opens
    // its own settings. In the feed a card also moves from here, as well as
    // by dragging: the moves that apply to where it is.
    private fun showCardMenu(
        card: FeedCard,
        anchor: View,
        at: android.graphics.PointF,
        onResize: ((FeedCard, View) -> Unit)?,
        moves: FeedCardOrder?
    ) {
        val widget = com.supernova.launcher.feed.CardItems.isWidget(card)
        val rows = menuRows(
            widget = widget,
            countdowns = com.supernova.launcher.feed.CardCountdowns.isCountdowns(card),
            notes = com.supernova.launcher.feed.CardNotes.isNotes(card),
            notesTicked = com.supernova.launcher.feed.CardNotes.isNotes(card) &&
                com.supernova.launcher.feed.CardNotes.hasTicked(com.supernova.launcher.feed.CardNotes.of(card)),
            fillPage = card.fillPage,
            canResize = onResize != null,
            widgetSettings = widget && widgets().isReconfigurable(card.appWidgetId),
            steps = moves?.steps(card.id).orEmpty(),
            moveTo = moves?.places(card.id).orEmpty().isNotEmpty()
        )
        ChoiceMenu.showActions(
            anchor, viewModel.state.value.prefs, rows.map { activity.getString(it.label) }, at
        ) { which ->
            when (rows[which]) {
                MenuRow.ADD -> add()
                MenuRow.EDIT -> edit(card)
                MenuRow.ADD_COUNTDOWN -> addCountdown(card)
                MenuRow.EDIT_NOTE -> editNote(card)
                MenuRow.CLEAR_TICKED -> clearTicked(card)
                MenuRow.RESIZE -> onResize?.invoke(card, anchor)
                MenuRow.FULLSCREEN, MenuRow.FULLSCREEN_OFF ->
                    viewModel.upsertFeedCard(card.copy(fillPage = !card.fillPage))
                MenuRow.WIDGET_SETTINGS -> card.appWidgetId?.let { widgets().openWidgetSettings(it) }
                MenuRow.MOVE_UP -> moves?.move(card.id, FeedOrder.Step.UP, anchor)
                MenuRow.MOVE_DOWN -> moves?.move(card.id, FeedOrder.Step.DOWN, anchor)
                MenuRow.MOVE_TOP -> moves?.move(card.id, FeedOrder.Step.TOP, anchor)
                MenuRow.MOVE_TO -> moves?.showMoveTo(card.id, anchor)
                MenuRow.REMOVE -> remove(card, anchor)
            }
        }
    }

    // The card menu's rows, in order.
    internal enum class MenuRow(@androidx.annotation.StringRes val label: Int) {
        ADD(R.string.card_menu_add),
        EDIT(R.string.card_menu_edit),
        ADD_COUNTDOWN(R.string.card_countdown_add),
        EDIT_NOTE(R.string.card_note_edit),
        CLEAR_TICKED(R.string.card_note_clear_ticked),
        RESIZE(R.string.card_menu_resize),
        FULLSCREEN(R.string.card_menu_fullscreen),
        FULLSCREEN_OFF(R.string.card_menu_fullscreen_off),
        WIDGET_SETTINGS(R.string.widget_settings),
        MOVE_UP(R.string.move_up),
        MOVE_DOWN(R.string.move_down),
        MOVE_TOP(R.string.move_to_top),
        MOVE_TO(R.string.move_to_list),
        REMOVE(R.string.card_menu_remove)
    }

    companion object {
        // A quick toggles card's panel, started for a result that nothing
        // reads (the activity passes unknown codes by).
        private const val REQUEST_TOGGLE_PANEL = 4101

        // Adding another card is the feed's own doing rather than this
        // card's, but the long-press is where a hand already is - and it
        // leads the menu, where nothing can be hit by mistake. A widget card
        // resizes (only in the feed, and not while fullscreen), goes
        // fullscreen, and reopens the widget's own settings screen when the
        // widget offers it once placed. steps are the moves the card can
        // make in the feed (none elsewhere), just before Remove, and moveTo
        // a Move to… list after them (#109) when it has somewhere to go. A
        // countdowns card takes a new date from here, under Edit; a notes
        // card opens its note, and clears its ticked items while it has any.
        internal fun menuRows(
            widget: Boolean,
            countdowns: Boolean = false,
            notes: Boolean = false,
            notesTicked: Boolean = false,
            fillPage: Boolean,
            canResize: Boolean,
            widgetSettings: Boolean,
            steps: List<FeedOrder.Step> = emptyList(),
            moveTo: Boolean = false
        ): List<MenuRow> = buildList {
            add(MenuRow.ADD)
            add(MenuRow.EDIT)
            if (countdowns) add(MenuRow.ADD_COUNTDOWN)
            if (notes) add(MenuRow.EDIT_NOTE)
            if (notes && notesTicked) add(MenuRow.CLEAR_TICKED)
            if (widget && canResize && !fillPage) add(MenuRow.RESIZE)
            if (widget) add(if (fillPage) MenuRow.FULLSCREEN_OFF else MenuRow.FULLSCREEN)
            if (widget && widgetSettings) add(MenuRow.WIDGET_SETTINGS)
            steps.forEach {
                add(
                    when (it) {
                        FeedOrder.Step.UP -> MenuRow.MOVE_UP
                        FeedOrder.Step.DOWN -> MenuRow.MOVE_DOWN
                        FeedOrder.Step.TOP -> MenuRow.MOVE_TOP
                    }
                )
            }
            if (moveTo) add(MenuRow.MOVE_TO)
            add(MenuRow.REMOVE)
        }

        // Once the Undo bar after a removal goes without an Undo, a widget
        // card's host id is freed (B47).
        fun releaseWidgetUnlessUndone(viewModel: LauncherViewModel, card: FeedCard) =
            object : com.google.android.material.snackbar.BaseTransientBottomBar.BaseCallback<
                com.google.android.material.snackbar.Snackbar>() {
                override fun onDismissed(bar: com.google.android.material.snackbar.Snackbar?, event: Int) {
                    if (event != DISMISS_EVENT_ACTION) viewModel.releaseRemovedCardWidget(card)
                }
            }
    }

    // Undo puts the card back in the slot it had, not at the end.
    private fun remove(card: FeedCard, anchor: View) {
        val index = viewModel.feedCards().indexOfFirst { it.id == card.id }
        viewModel.removeFeedCard(card.id)
        com.google.android.material.snackbar.Snackbar
            .make(
                anchor.rootView, R.string.card_removed,
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG
            )
            .setAction(R.string.undo) { viewModel.restoreFeedCard(card, index.coerceAtLeast(0)) }
            .addCallback(releaseWidgetUnlessUndone(viewModel, card))
            .show()
    }
}
