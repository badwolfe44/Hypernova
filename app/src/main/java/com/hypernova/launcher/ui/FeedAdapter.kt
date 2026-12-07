package com.hypernova.launcher.ui

import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.text.format.DateUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isNotEmpty
import androidx.recyclerview.widget.RecyclerView
import com.hypernova.launcher.R
import com.hypernova.launcher.databinding.ItemFeedCalendarBinding
import com.hypernova.launcher.databinding.ItemFeedContactsBinding
import com.hypernova.launcher.databinding.ItemFeedCustomBinding
import com.hypernova.launcher.databinding.ItemFeedEmptyBinding
import com.hypernova.launcher.databinding.ItemFeedGamesBinding
import com.hypernova.launcher.databinding.ItemFeedPicturesBinding
import com.hypernova.launcher.databinding.ItemFeedShortcutsBinding
import com.hypernova.launcher.databinding.ItemFeedMediaBinding
import com.hypernova.launcher.feed.CalendarCardSource
import com.hypernova.launcher.feed.ContactsCardSource
import com.hypernova.launcher.feed.FeedCard
import com.hypernova.launcher.feed.FeedOrder
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.feed.MediaCardSource
import com.hypernova.launcher.feed.PicturesCardSource
import com.hypernova.launcher.runLogged

// Renders the feed pane's card list. One view type per card kind; the list is
// tiny (a handful of cards), so submits rebuild wholesale and the pane's
// itemAnimator is null - no diffing, no cross-fades, no churn.
class FeedAdapter(
    private val callbacks: Callbacks,
    // Custom cards render through the shared binder (feed, drawer and search
    // draw the same card); its callbacks carry the launch and menu routes.
    private val cardBinder: CardViewBinder
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    class Callbacks(
        val onGrantCalendar: () -> Unit,
        val onGrantContacts: () -> Unit,
        val onOpenEvent: (com.hypernova.launcher.feed.CalendarCardSource.Event) -> Unit,
        val onOpenContact: (ContactsCardSource.Starred, View) -> Unit,
        // A starred contact's tile held: its Call and Message (#85).
        val onContactLongPress: (ContactsCardSource.Starred, View) -> Unit,
        val onGrantPictures: () -> Unit,
        val onOpenPicture: (android.net.Uri) -> Unit,
        // A pictures card's header: the gallery at this album (a folder
        // id), or the gallery app itself for null.
        val onOpenGallery: (Long?) -> Unit,
        val onLaunchGame: (LaunchableApp, View) -> Unit,
        val onLaunchShortcut: (SuggestedShortcuts.Pill, View) -> Unit,
        // A shortcut entry held (the card's or the strip's): its menu and a
        // drag.
        val onShortcutLongPress: (SuggestedShortcuts.Pill, View) -> Unit,
        val gameIcon: (LaunchableApp) -> android.graphics.drawable.Drawable?,
        // The top row's apps: a tap opens one, and its icon (greyed for a
        // paused work app).
        val onLaunchApp: (LaunchableApp, View) -> Unit,
        val appIcon: (LaunchableApp) -> android.graphics.drawable.Drawable?,
        // The footer's Add card (the add sheet) and Feed settings; the empty
        // page's two kinds of card, and a ready-made card turned on by its
        // order key.
        val onFeedSettings: () -> Unit,
        val onAddWidget: () -> Unit,
        val onAddShortcuts: () -> Unit,
        val onShowBuiltIn: (String) -> Unit
    )

    // key and group place a card in the user's order (FeedOrder); the
    // footer and the empty page have neither and never move.
    sealed class Row(val key: String?) {
        class Media(val state: MediaCardSource.MediaState) : Row(FeedOrder.MEDIA)
        class CalendarRow(val state: CalendarCardSource.CalendarState) : Row(FeedOrder.CALENDAR)
        class Contacts(val state: ContactsCardSource.ContactsState) : Row(FeedOrder.CONTACTS)
        // The latest photos or the latest screenshots, by key.
        class Pictures(key: String, val state: PicturesCardSource.PicturesState) : Row(key)
        class Games(val apps: List<LaunchableApp>) : Row(FeedOrder.GAMES)
        class Shortcuts(val pills: List<SuggestedShortcuts.Pill>) : Row(FeedOrder.SHORTCUTS)
        class Custom(val card: FeedCard) : Row(card.id)
        // Frequently used apps: the most launched apps in a row at the top of
        // the feed (feedShowFrequent). Not a card: it stays first, unmoved.
        class Frequent(val apps: List<LaunchableApp>) : Row(null)
        // Suggested shortcuts: pills for the most launched apps' shortcuts on
        // as many lines as feedShortcutRows says (feedShowShortcuts). Not a
        // card either: it stays under the Frequently used apps row, unmoved.
        class SuggestedPills(val pills: List<SuggestedShortcuts.Pill>, val lines: Int) : Row(null)
        // No card at all: the page explains itself. readyMade holds the
        // order keys of the built-in cards that are turned off.
        class Empty(val readyMade: List<String>) : Row(null)
    }

    private val rows = ArrayList<Row>()

    // The rows as shown, in order: what a move up or down is measured
    // against.
    val rowsShown: List<Row> get() = rows

    // A card dragged past a neighbour: the two change places on screen.
    // The order is stored when the card is let go.
    fun moveRow(from: Int, to: Int) {
        if (from !in rows.indices || to !in rows.indices || from == to) return
        rows.add(to, rows.removeAt(from))
        notifyItemMoved(from, to)
    }

    // Resolved style ints, applied at bind time (binds are rare: feed-open
    // and source emissions only).
    private var cardColor: Int = 0xF0202124.toInt()
    private var textColor: Int = Color.WHITE
    private var accentColor: Int = Color.WHITE
    // Add card sits on the pane's dim, not on a card.
    private var paneTextColor: Int = Color.WHITE

    // Shown rows are bound again, so a color picked while the pane stays
    // open (Settings over it) reaches the cards already on screen.
    @Suppress("NotifyDataSetChanged")
    fun setAppearance(card: Int, text: Int, accent: Int, paneText: Int) {
        val changed = listOf(card, text, accent, paneText) != listOf(cardColor, textColor, accentColor, paneTextColor)
        cardColor = card
        textColor = text
        accentColor = accent
        paneTextColor = paneText
        cardBinder.setAppearance(card, text, accent)
        if (changed && rows.isNotEmpty()) notifyDataSetChanged()
    }

    @Suppress("NotifyDataSetChanged")
    fun submit(newRows: List<Row>) {
        rows.clear()
        rows.addAll(newRows)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Media -> TYPE_MEDIA
        is Row.CalendarRow -> TYPE_CALENDAR
        is Row.Contacts -> TYPE_CONTACTS
        is Row.Pictures -> TYPE_PICTURES
        is Row.Games -> TYPE_GAMES
        is Row.Shortcuts -> TYPE_SHORTCUTS
        is Row.Custom -> TYPE_CUSTOM
        is Row.Frequent -> TYPE_FREQUENT
        is Row.SuggestedPills -> TYPE_SUGGESTED_PILLS
        is Row.Empty -> TYPE_EMPTY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        density = parent.resources.displayMetrics.density
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_MEDIA -> MediaHolder(ItemFeedMediaBinding.inflate(inflater, parent, false))
            TYPE_CALENDAR -> CalendarHolder(ItemFeedCalendarBinding.inflate(inflater, parent, false))
            TYPE_CONTACTS -> ContactsHolder(ItemFeedContactsBinding.inflate(inflater, parent, false))
            TYPE_PICTURES -> PicturesHolder(ItemFeedPicturesBinding.inflate(inflater, parent, false))
            TYPE_SHORTCUTS -> ShortcutsHolder(ItemFeedShortcutsBinding.inflate(inflater, parent, false))
            TYPE_GAMES -> GamesHolder(ItemFeedGamesBinding.inflate(inflater, parent, false))
            TYPE_CUSTOM -> CustomHolder(ItemFeedCustomBinding.inflate(inflater, parent, false))
            TYPE_FREQUENT -> FrequentHolder(
                FrequentAppsRowView(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
            )
            TYPE_SUGGESTED_PILLS -> SuggestedPillsHolder(
                FlowLayout(parent.context).apply {
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    setPadding(0, dp(4), 0, dp(4))
                }
            )
            else -> EmptyHolder(ItemFeedEmptyBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Media -> (holder as MediaHolder).bind(row.state)
            is Row.CalendarRow -> (holder as CalendarHolder).bind(row.state)
            is Row.Contacts -> (holder as ContactsHolder).bind(row.state)
            is Row.Pictures -> (holder as PicturesHolder).bind(row.key, row.state)
            is Row.Games -> (holder as GamesHolder).bind(row.apps)
            is Row.Shortcuts -> (holder as ShortcutsHolder).bind(row.pills)
            is Row.Custom -> (holder as CustomHolder).bind(row.card)
            is Row.Frequent -> (holder as FrequentHolder).bind(row.apps)
            is Row.SuggestedPills -> (holder as SuggestedPillsHolder).bind(row.pills, row.lines)
            is Row.Empty -> (holder as EmptyHolder).bind(row.readyMade)
        }
    }

    private fun tintCard(view: View) {
        (view.background?.mutate() as? GradientDrawable)?.setColor(cardColor)
    }

    private inner class MediaHolder(private val binding: ItemFeedMediaBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(state: MediaCardSource.MediaState) = MediaCardViews.bind(binding, state, cardColor, textColor)
    }

    private inner class CalendarHolder(private val binding: ItemFeedCalendarBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(state: CalendarCardSource.CalendarState) {
            tintCard(binding.root)
            binding.calendarHeader.setTextColor(accentColor)
            binding.calendarEvents.removeAllViews()
            when (state) {
                CalendarCardSource.CalendarState.NeedsPermission -> {
                    binding.calendarPermissionText.visibility = View.VISIBLE
                    binding.calendarPermissionText.setTextColor(textColor)
                    binding.calendarGrantButton.visibility = View.VISIBLE
                    binding.calendarGrantButton.setOnClickListener { callbacks.onGrantCalendar() }
                }
                is CalendarCardSource.CalendarState.Events -> {
                    binding.calendarPermissionText.visibility = View.GONE
                    binding.calendarGrantButton.visibility = View.GONE
                    val context = binding.root.context
                    // An event that began before today and is still running
                    // reads as today's, with no start time: its own start day
                    // as a weekday read like a coming one (B94).
                    val startOfToday = java.time.LocalDate.now()
                        .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    state.events.forEach { event ->
                        val running = event.beginMs < startOfToday
                        val row = FadingTextView(context).apply {
                            text = buildString {
                                append(dayLabel(maxOf(event.beginMs, startOfToday)))
                                if (!event.allDay && !running) {
                                    append("  ")
                                    append(
                                        DateUtils.formatDateTime(
                                            context, event.beginMs, DateUtils.FORMAT_SHOW_TIME
                                        )
                                    )
                                }
                                append("  ")
                                append(event.title)
                            }
                            setTextColor(textColor)
                            textSize = 14f
                            maxLines = 1
                            setPadding(0, dp(6), 0, dp(6))
                            setOnClickListener { callbacks.onOpenEvent(event) }
                        }
                        binding.calendarEvents.addView(row)
                    }
                }
            }
        }

        // Today / Tomorrow / weekday, like the spec's event labels.
        private fun dayLabel(timeMs: Long): String {
            val context = binding.root.context
            return when (com.hypernova.launcher.feed.CalendarDays.dayOf(timeMs)) {
                com.hypernova.launcher.feed.CalendarDays.Day.TODAY -> context.getString(R.string.today)
                com.hypernova.launcher.feed.CalendarDays.Day.TOMORROW -> context.getString(R.string.tomorrow)
                // Over a week away (a longer Days ahead): the weekday and date.
                com.hypernova.launcher.feed.CalendarDays.Day.LATER -> DateUtils.formatDateTime(
                    context, timeMs,
                    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR
                )
                else -> DateUtils.formatDateTime(
                    context, timeMs,
                    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
                )
            }
        }
    }

    private inner class ContactsHolder(private val binding: ItemFeedContactsBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun tileAt(rawX: Int, rawY: Int): Boolean {
            val row = binding.contactsRow
            return (0 until row.childCount).any { row.getChildAt(it).screenRect().contains(rawX, rawY) }
        }

        fun bind(state: ContactsCardSource.ContactsState) {
            tintCard(binding.root)
            binding.contactsHeader.setTextColor(accentColor)
            binding.contactsRow.removeAllViews()
            when (state) {
                ContactsCardSource.ContactsState.NeedsPermission -> {
                    binding.contactsPermissionText.visibility = View.VISIBLE
                    binding.contactsPermissionText.setTextColor(textColor)
                    binding.contactsGrantButton.visibility = View.VISIBLE
                    binding.contactsGrantButton.setOnClickListener { callbacks.onGrantContacts() }
                }
                is ContactsCardSource.ContactsState.Contacts -> {
                    binding.contactsPermissionText.visibility = View.GONE
                    binding.contactsGrantButton.visibility = View.GONE
                    val context = binding.root.context
                    val size = dp(48)
                    // As many as Starred contacts shown asks for: the tiles
                    // wrap onto more lines rather than run off the card.
                    binding.contactsRow.horizontalGap = dp(10)
                    binding.contactsRow.verticalGap = dp(10)
                    state.contacts.forEach { contact ->
                        val tile: View = if (contact.photo != null) {
                            ImageView(context).apply {
                                setImageBitmap(contact.photo)
                                scaleType = ImageView.ScaleType.CENTER_CROP
                                outlineProvider = CircleOutline
                                clipToOutline = true
                            }
                        } else {
                            TextView(context).apply {
                                text = TabIcons.initialOf(contact.displayName)
                                gravity = Gravity.CENTER
                                textSizeOf(R.dimen.text_title)
                                setTextColor(textColor)
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.OVAL
                                    setColor((0x33 shl 24) or (accentColor and 0xFFFFFF))
                                }
                            }
                        }
                        tile.contentDescription = contact.displayName
                        tile.setOnClickListener { callbacks.onOpenContact(contact, it) }
                        // Held: Call and Message on its default number (#85).
                        tile.setOnLongClickListener {
                            callbacks.onContactLongPress(contact, it)
                            true
                        }
                        ViewCompat.replaceAccessibilityAction(
                            tile,
                            AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
                            context.getString(R.string.feed_contact_actions)
                        ) { view, _ ->
                            callbacks.onContactLongPress(contact, view)
                            true
                        }
                        binding.contactsRow.addView(tile, ViewGroup.LayoutParams(size, size))
                    }
                }
            }
        }
    }

    private inner class PicturesHolder(private val binding: ItemFeedPicturesBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(key: String?, state: PicturesCardSource.PicturesState) {
            tintCard(binding.root)
            binding.picturesHeader.setText(
                if (key == FeedOrder.SCREENSHOTS) R.string.feed_screenshots_title else R.string.feed_photos_title
            )
            binding.picturesHeader.setTextColor(accentColor)
            // The header opens the whole album in the gallery: the card's
            // own folder once it is known, else the gallery app.
            val album = (state as? PicturesCardSource.PicturesState.Pictures)?.album
            binding.picturesHeader.setOnClickListener { callbacks.onOpenGallery(album) }
            ViewCompat.replaceAccessibilityAction(
                binding.picturesHeader,
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                binding.root.context.getString(R.string.feed_pictures_open_gallery),
                null
            )
            binding.picturesRow.removeAllViews()
            // A fixed number of slots, so a picture or two keep the size of a full row's.
            binding.picturesRow.weightSum = com.hypernova.launcher.feed.PicturesQuery.MAX_PICTURES.toFloat()
            when (state) {
                PicturesCardSource.PicturesState.NeedsPermission -> {
                    binding.picturesPermissionText.setText(R.string.feed_pictures_permission)
                    binding.picturesPermissionText.visibility = View.VISIBLE
                    binding.picturesPermissionText.setTextColor(textColor)
                    binding.picturesGrantButton.setText(R.string.feed_grant_access)
                    binding.picturesGrantButton.visibility = View.VISIBLE
                    binding.picturesGrantButton.setOnClickListener { callbacks.onGrantPictures() }
                }
                is PicturesCardSource.PicturesState.Pictures -> {
                    // Only picked pictures readable: the same request opens
                    // the system's picker again, to change the picks (B158).
                    // Nothing picked at all, or picks that are all of the
                    // other card's kind (photos for Screenshots, or the reverse).
                    // Photos limited to chosen albums that hold none (of
                    // the picks, or at all) says so rather than stay blank.
                    binding.picturesPermissionText.setText(
                        when {
                            !state.anyChosen -> R.string.feed_pictures_none_chosen
                            key == FeedOrder.SCREENSHOTS -> R.string.feed_pictures_none_screenshots
                            state.filtered -> R.string.feed_pictures_none_in_albums
                            else -> R.string.feed_pictures_none_photos
                        }
                    )
                    binding.picturesPermissionText.setTextColor(textColor)
                    binding.picturesPermissionText.visibility =
                        if ((state.partial || state.filtered) && state.pictures.isEmpty()) View.VISIBLE else View.GONE
                    binding.picturesGrantButton.setText(R.string.feed_pictures_choose)
                    binding.picturesGrantButton.setOnClickListener { callbacks.onGrantPictures() }
                    binding.picturesGrantButton.visibility = if (state.partial) View.VISIBLE else View.GONE
                    val context = binding.root.context
                    state.pictures.forEachIndexed { index, picture ->
                        val tile = ImageView(context).apply {
                            setImageBitmap(picture.thumbnail)
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            contentDescription = context.getString(R.string.feed_picture_desc)
                            // Rounded, and a quiet tint behind a picture that is still loading or gone.
                            background = GradientDrawable().apply {
                                cornerRadius = dp(8).toFloat()
                                setColor((0x33 shl 24) or (accentColor and 0xFFFFFF))
                            }
                            outlineProvider = ViewOutlineProvider.BACKGROUND
                            clipToOutline = true
                            setOnClickListener { callbacks.onOpenPicture(picture.uri) }
                        }
                        binding.picturesRow.addView(
                            tile,
                            LinearLayout.LayoutParams(0, dp(64), 1f).apply { if (index > 0) marginStart = dp(6) }
                        )
                    }
                }
            }
        }
    }

    // Whether a press at this screen point is on one of the Frequent
    // shortcuts card's entries, which a long-press holds for their own menu
    // and drag, or on a starred contact's tile, held for its Call and
    // Message: there the card is not picked up as well (FeedCardDrag). The
    // card's header and edges still pick it up.
    fun pressOnShortcutEntry(holder: RecyclerView.ViewHolder?, rawX: Int, rawY: Int): Boolean =
        (holder as? ShortcutsHolder)?.entryAt(rawX, rawY) == true ||
            (holder as? ContactsHolder)?.tileAt(rawX, rawY) == true

    private inner class ShortcutsHolder(private val binding: ItemFeedShortcutsBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun entryAt(rawX: Int, rawY: Int): Boolean {
            val row = binding.shortcutsRow
            return (0 until row.childCount).any { row.getChildAt(it).screenRect().contains(rawX, rawY) }
        }

        fun bind(pills: List<SuggestedShortcuts.Pill>) {
            tintCard(binding.root)
            binding.shortcutsHeader.setTextColor(accentColor)
            val entries = pills.map { pill ->
                FrequentAppsRowView.Entry(
                    pill.label, pill.icon,
                    onLongPress = { view -> callbacks.onShortcutLongPress(pill, view) }
                ) { view -> callbacks.onLaunchShortcut(pill, view) }
            }
            // A fixed number of slots, so one or two keep the size of a full row's.
            binding.shortcutsRow.bindLabeled(entries, textColor, columns = SHORTCUT_SLOTS, sidePaddingDp = 0)
        }
    }

    private inner class GamesHolder(private val binding: ItemFeedGamesBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(apps: List<LaunchableApp>) {
            tintCard(binding.root)
            binding.gamesHeader.setTextColor(accentColor)
            binding.gamesRow.removeAllViews()
            binding.gamesRow.weightSum = com.hypernova.launcher.feed.FeedGames.MAX_GAMES.toFloat()
            val context = binding.root.context
            apps.forEach { app ->
                val tile = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    contentDescription = app.label
                    setOnClickListener { callbacks.onLaunchGame(app, it) }
                }
                // A copy for this view: the catalog's drawable is shared.
                val drawable = callbacks.gameIcon(app)
                tile.addView(
                    ImageView(context).apply {
                        setImageDrawable(drawable?.constantState?.newDrawable(context.resources)?.mutate() ?: drawable)
                    },
                    LinearLayout.LayoutParams(dp(48), dp(48))
                )
                tile.addView(
                    TextView(context).apply {
                        text = app.label
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                        setTextColor(textColor)
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { topMargin = dp(2) }
                )
                binding.gamesRow.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
        }
    }

    // The top row sits on the page itself, not on a card, so its labels
    // wear the page's text colour, in as many cells as the shortcuts card.
    private inner class FrequentHolder(private val view: FrequentAppsRowView) : RecyclerView.ViewHolder(view) {

        fun bind(apps: List<LaunchableApp>) {
            val entries = apps.map { app ->
                FrequentAppsRowView.Entry(app.label, callbacks.appIcon(app)) { anchor ->
                    callbacks.onLaunchApp(app, anchor)
                }
            }
            view.bindLabeled(entries, paneTextColor, columns = FREQUENT_SLOTS, sidePaddingDp = 0)
        }
    }

    // The strip sits on the page too: pills in the page's text colour,
    // wrapping onto at most `lines` lines; the FlowLayout hides the rest.
    private inner class SuggestedPillsHolder(private val flow: FlowLayout) : RecyclerView.ViewHolder(flow) {

        fun bind(pills: List<SuggestedShortcuts.Pill>, lines: Int) {
            flow.maxLines = lines
            flow.removeAllViews()
            pills.forEach { pill ->
                flow.addView(
                    CardViewBinder.pill(
                        flow.context, pill.icon, pill.label, paneTextColor,
                        onLongPress = { view -> callbacks.onShortcutLongPress(pill, view) }
                    ) { view ->
                        callbacks.onLaunchShortcut(pill, view)
                    }
                )
            }
        }
    }

    // A custom card's own menu (its ⋮'s), for a card put down unmoved;
    // false for any other row, whose menu the feed builds itself.
    fun openCardMenu(holder: RecyclerView.ViewHolder, at: android.graphics.PointF?): Boolean {
        val custom = holder as? CustomHolder
        val card = custom?.card
        return card != null && cardBinder.openMenu(custom.binding, card, at)
    }

    private inner class CustomHolder(val binding: ItemFeedCustomBinding) :
        RecyclerView.ViewHolder(binding.root) {

        var card: FeedCard? = null
            private set

        fun bind(card: FeedCard) {
            this.card = card
            cardBinder.bind(binding, card)
        }
    }

    private inner class EmptyHolder(private val binding: ItemFeedEmptyBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(readyMade: List<String>) {
            val muted = (0xD9 shl 24) or (paneTextColor and 0xFFFFFF)
            binding.feedEmptyTitle.setTextColor(paneTextColor)
            binding.feedEmptyText.setTextColor(muted)
            binding.feedEmptyReadyLabel.setTextColor(muted)
            binding.feedEmptySettings.setTextColor(paneTextColor)
            binding.feedEmptySettings.setOnClickListener { callbacks.onFeedSettings() }
            // The two choices sit on card plates, in the cards' colours.
            for (choice in listOf(binding.feedEmptyWidget, binding.feedEmptyShortcuts)) tintCard(choice)
            binding.feedEmptyWidgetTitle.setTextColor(textColor)
            binding.feedEmptyShortcutsTitle.setTextColor(textColor)
            val cardMuted = (0xB3 shl 24) or (textColor and 0xFFFFFF)
            binding.feedEmptyWidgetText.setTextColor(cardMuted)
            binding.feedEmptyShortcutsText.setTextColor(cardMuted)
            binding.feedEmptyWidget.setOnClickListener { callbacks.onAddWidget() }
            binding.feedEmptyShortcuts.setOnClickListener { callbacks.onAddShortcuts() }
            val flow = binding.feedEmptyReady
            val context = binding.root.context
            flow.removeAllViews()
            readyMade.forEach { key ->
                val label = BUILT_IN_LABELS[key] ?: return@forEach
                flow.addView(
                    CardViewBinder.pill(context, null, context.getString(label), paneTextColor) {
                        callbacks.onShowBuiltIn(key)
                    }
                )
            }
            val any = flow.isNotEmpty()
            binding.feedEmptyReadyLabel.visibility = if (any) View.VISIBLE else View.GONE
            flow.visibility = if (any) View.VISIBLE else View.GONE
        }
    }

    private object CircleOutline : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setOval(0, 0, view.width, view.height)
        }
    }

    private var density = 1f

    private fun dp(value: Int): Int = (value * density).toInt()

    companion object {
        private const val TYPE_MEDIA = 0
        private const val TYPE_CALENDAR = 1
        private const val TYPE_CONTACTS = 2
        private const val TYPE_CUSTOM = 3
        private const val TYPE_EMPTY = 5
        private const val TYPE_PICTURES = 6
        private const val TYPE_GAMES = 7
        private const val TYPE_SHORTCUTS = 8
        private const val TYPE_FREQUENT = 9
        private const val TYPE_SUGGESTED_PILLS = 10
        const val SHORTCUT_SLOTS = 5
        // How many apps the Frequently used apps row holds.
        const val FREQUENT_SLOTS = 5

        // The ready-made cards as the empty page names them.
        val BUILT_IN_LABELS = mapOf(
            FeedOrder.MEDIA to R.string.cards_media_title,
            FeedOrder.CALENDAR to R.string.feed_calendar_title,
            FeedOrder.CONTACTS to R.string.feed_contacts_title,
            FeedOrder.PHOTOS to R.string.feed_photos_title,
            FeedOrder.SCREENSHOTS to R.string.feed_screenshots_title,
            FeedOrder.GAMES to R.string.feed_games_title,
            FeedOrder.SHORTCUTS to R.string.feed_shortcuts_title
        )
    }
}
