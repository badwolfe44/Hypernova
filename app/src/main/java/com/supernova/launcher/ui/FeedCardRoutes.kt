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

    fun edit(card: FeedCard?, newPlaces: Boolean = false) {
        CustomCardEditorSheet.show(activity, viewModel, card, widgetFlow = widgetFlow, newPlaces = newPlaces)
    }

    // Add card: the add sheet.
    fun add() {
        FeedAddSheet.show(
            activity, viewModel,
            onWidget = ::addWidget,
            onShortcuts = { edit(null) },
            onPlaces = { edit(null, newPlaces = true) },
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
            FeaturedType.WIDGET, FeaturedType.PLACES -> Unit
        }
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

    // One binder per surface: the look is shared, the after-launch step is
    // not (search and the drawer close themselves, the feed stays). In the
    // feed a long-press picks the card up and opens its menu at once
    // (FeedCardDrag); elsewhere the long-press is the menu. onResize is
    // the feed's own: only there can a widget be resized in place, so only
    // there does the menu offer it.
    fun binder(
        afterLaunch: (() -> Unit)?,
        inFeed: Boolean = false,
        onResize: ((FeedCard, View) -> Unit)? = null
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
                onMenu = { card, anchor, at -> showCardMenu(card, anchor, at, onResize) },
                onOpenPlace = { place, _ -> if (openPlace(place)) afterLaunch?.invoke() }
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

    // The card menu: Edit, Pin to top (or Unpin), Remove with an Undo. Cards
    // move by dragging.
    // Add card, Edit and Remove for every card; a widget card also
    // resizes in the feed and goes fullscreen from here, which is where
    // its height used to live in the editor.
    private fun showCardMenu(
        card: FeedCard,
        anchor: View,
        at: android.graphics.PointF,
        onResize: ((FeedCard, View) -> Unit)?
    ) {
        val widget = com.supernova.launcher.feed.CardItems.isWidget(card)
        val entries = ArrayList<Pair<Int, () -> Unit>>()
        // Adding another card is the feed's own doing rather than this
        // card's, but the long-press is where a hand already is - and it
        // leads the menu, where nothing can be hit by mistake.
        entries.add(R.string.card_menu_add to { add() })
        entries.add(R.string.card_menu_edit to { edit(card) })
        if (widget && onResize != null && !card.fillPage) {
            entries.add(R.string.card_menu_resize to { onResize(card, anchor) })
        }
        if (widget) {
            val label = if (card.fillPage) R.string.card_menu_fullscreen_off else R.string.card_menu_fullscreen
            entries.add(label to { viewModel.upsertFeedCard(card.copy(fillPage = !card.fillPage)) })
        }
        entries.add(R.string.card_menu_remove to { remove(card, anchor) })
        ChoiceMenu.showActions(
            anchor, viewModel.state.value.prefs, entries.map { activity.getString(it.first) }, at
        ) { which -> entries[which].second() }
    }

    companion object {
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
