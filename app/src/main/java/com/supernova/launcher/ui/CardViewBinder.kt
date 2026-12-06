package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.supernova.launcher.R
import com.supernova.launcher.databinding.ItemFeedCustomBinding
import com.supernova.launcher.widget.SupernovaWidgetHostView
import com.supernova.launcher.feed.FeaturedType
import com.supernova.launcher.feed.FeedCard
import com.supernova.launcher.feed.QuickToggle

// Renders a custom card into item_feed_custom: its name (none for an
// unnamed card), a large featured tile (or hosted widget), then
// wrapping icon+label action pills. The menu is a long-press. One binder per
// surface (feed, drawer, search, editor preview) so each can route launches
// and the menu its own way; the look is identical everywhere.
class CardViewBinder(
    private val callbacks: Callbacks,
    // Whether a long-press on the card opens its menu. The feed says no:
    // there a long-press picks the card up to move it, and the menu opens
    // when it is let go where it was (FeedCardOrder).
    private val longPressMenu: Boolean = true
) {

    class Callbacks(
        // type APP/SHORTCUT; target uses the gesture payload encodings.
        val onLaunchTarget: (FeaturedType, String, View) -> Unit,
        // Hosted widget view for a WIDGET featured card, or null when the id
        // is unbound (post-restore) - the card then shows nothing featured.
        val widgetView: (Int) -> View?,
        val iconForTarget: (String) -> Drawable?,
        // App / shortcut label for a target, used for the featured tile and
        // as the header fallback for an unnamed card.
        val labelForTarget: (String) -> String?,
        // The long-press menu; null for none (the previews).
        // The card's menu, at the point it was asked for (window
        // coordinates), or null for a surface that has none.
        val onMenu: ((FeedCard, View, android.graphics.PointF) -> Unit)?,
        // A places card's place tapped: open it in the maps app. Null for
        // none (the editor's preview).
        val onOpenPlace: ((com.supernova.launcher.feed.CardPlace, View) -> Unit)? = null,
        // A countdowns card's date tapped: edit or delete it. Null for none
        // (the editor's preview).
        val onCountdown: ((FeedCard, com.supernova.launcher.feed.CardCountdown) -> Unit)? = null,
        // A notes card's note tapped: open it in the note sheet. Null for
        // none (the editor's preview).
        val onNote: ((FeedCard) -> Unit)? = null,
        // A notes card's checklist item ticked or unticked on the card: its
        // place in the stored list, the item as shown, and whether the box
        // is now ticked. Null for none (the editor's preview), where the
        // boxes only show.
        val onNoteTick: ((FeedCard, Int, com.supernova.launcher.feed.CardCheckItem, Boolean) -> Unit)? = null,
        // A quick toggles card's button tapped: the flashlight, or a panel.
        // Null for none (the editor's preview), where the buttons only show.
        val onToggle: ((com.supernova.launcher.feed.QuickToggle, View) -> Unit)? = null,
        // A Your week card's figures (#131), worked out as it binds. Null
        // for none: the card then says there is nothing to show yet.
        val yourWeek: (() -> com.supernova.launcher.feed.YourWeek.Summary)? = null
    )

    // The room one card has on this surface (the list's whole box and its
    // padding), for a "Fullscreen" widget card. Only the feed sets it;
    // everywhere else such a card keeps its stepper height. Null or empty
    // (not laid out yet) also means the stepper height; the feed binds again
    // once it has a size.
    var fillSpace: (() -> com.supernova.launcher.feed.CardFill.Box?)? = null

    private var cardColor: Int = 0xF0202124.toInt()
    private var textColor: Int = Color.WHITE
    private var accentColor: Int = Color.WHITE

    fun setAppearance(card: Int, text: Int, accent: Int) {
        cardColor = card
        textColor = text
        accentColor = accent
    }

    fun inflate(parent: ViewGroup): ItemFeedCustomBinding =
        ItemFeedCustomBinding.inflate(LayoutInflater.from(parent.context), parent, false)

    fun bind(binding: ItemFeedCustomBinding, card: FeedCard) {
        val context = binding.root.context
        val featuredLabel = card.featuredTarget?.let { target ->
            if (FeaturedType.fromName(card.featuredType) == FeaturedType.WIDGET) null
            else callbacks.labelForTarget(target)
        }
        bindHeader(binding, card)
        val hasFeatured = bindFeatured(binding, card, featuredLabel)
        bindLongPress(binding, card)
        val hasActions = bindActions(binding, card)
        binding.customActions.visibility = if (hasActions) View.VISIBLE else View.GONE
        // A name with nothing under it needs no gap below it.
        (binding.cardHeader.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin =
            if (hasFeatured || hasActions) context.resources.getDimensionPixelSize(R.dimen.space_ms) else 0
        (binding.customActions.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin =
            if (hasFeatured) context.resources.getDimensionPixelSize(R.dimen.space_ms) else 0
        applyFill(binding, card)
    }

    // "Fullscreen": the widget is the whole screen. The row drops its
    // plate, its header and its gaps, reaches back over the list's
    // horizontal padding and takes the list's whole height, and the
    // featured box takes whatever is left of the row - so the widget is
    // the screen, the list's padding and the system bars under it
    // included. A row reused by a normal card gets its own size back.
    private fun applyFill(binding: ItemFeedCustomBinding, card: FeedCard) {
        val root = binding.root
        val margins = root.layoutParams as? ViewGroup.MarginLayoutParams
        val featured = binding.customFeatured
        val hosted = featured.getChildAt(0) as? android.appwidget.AppWidgetHostView
        val box = fillSpace?.takeIf { card.fillPage }?.invoke()?.takeIf { it.width > 0 && it.height > 0 }
        (hosted as? SupernovaWidgetHostView)?.let {
            it.squareCorners = box != null
            // Whatever the pull left on it: the feed sets it again on the
            // next layout if this card is still the fullscreen one.
            it.cardInset = SupernovaWidgetHostView.CardInset()
        }
        if (hosted == null || box == null) {
            val gap = root.context.dp(CARD_GAP_DP)
            margins?.setMargins(0, gap, 0, gap)
            margins?.height = ViewGroup.LayoutParams.WRAP_CONTENT
            root.layoutParams = margins ?: root.layoutParams
            (featured.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.height = ViewGroup.LayoutParams.WRAP_CONTENT
                it.weight = 0f
                featured.layoutParams = it
            }
            return
        }
        (root.background?.mutate() as? GradientDrawable)?.setColor(Color.TRANSPARENT)
        root.setPadding(0, 0, 0, 0)
        binding.cardHeader.visibility = View.GONE
        // Nothing but the widget: shortcuts a card kept from before it
        // went fullscreen are not drawn over the page.
        binding.customActions.visibility = View.GONE
        margins?.let {
            it.setMargins(-box.left, 0, -box.right, 0)
            // The list's own height. MATCH_PARENT would not do: a row's
            // match is the list less its decorations, and the first row's
            // decoration is the room it leaves for the search pill.
            // FeedFillPages keeps this true through every later layout.
            it.height = box.height
            root.layoutParams = it
        }
        (featured.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.height = 0
            it.weight = 1f
            featured.layoutParams = it
        }
        hosted.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    // The card's menu, against the card. False when this surface has none.
    // `at` is where the press that asked for the menu landed, in window
    // coordinates; without one the last press on this card is used, which
    // is what a long-press on another surface leaves behind.
    fun openMenu(
        binding: ItemFeedCustomBinding,
        card: FeedCard,
        at: android.graphics.PointF? = null
    ): Boolean {
        val menu = callbacks.onMenu ?: return false
        menu(card, binding.root, at ?: press)
        return true
    }

    // Where the card was last pressed, in window coordinates.
    private val press = android.graphics.PointF()

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun trackPress(view: View) {
        view.setOnTouchListener { pressed, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                val location = IntArray(2).also(pressed::getLocationInWindow)
                press.set(location[0] + event.x, location[1] + event.y)
            }
            false
        }
    }

    // A long-press opens the menu where this surface wants it to. A hosted
    // widget performs the long-click itself, not the card, so it gets the
    // card's too; one widget view serves the feed and search in turn, so it
    // is set (or cleared) on every bind.
    private fun bindLongPress(binding: ItemFeedCustomBinding, card: FeedCard) {
        val longPress = if (longPressMenu && callbacks.onMenu != null) {
            View.OnLongClickListener { openMenu(binding, card) }
        } else {
            null
        }
        val hosted = binding.customFeatured.getChildAt(0) as? android.appwidget.AppWidgetHostView
        for (view in listOfNotNull(binding.root, hosted)) {
            view.setOnLongClickListener(longPress)
            if (longPress == null) view.isLongClickable = false
            trackPress(view)
        }
    }

    // The plate, and a header only for a named card (its name).
    // A card with its background off is its content alone, edge to edge,
    // like a widget on the home screen. Set both ways on every bind, since
    // rows are reused.
    private fun bindHeader(binding: ItemFeedCustomBinding, card: FeedCard) {
        val framed = card.showFrame
        (binding.root.background?.mutate() as? GradientDrawable)
            ?.setColor(if (framed) cardColor else Color.TRANSPARENT)
        val pad = if (framed) binding.root.resources.getDimensionPixelSize(R.dimen.space_md) else 0
        binding.root.setPadding(pad, pad, pad, pad)
        // A Your week card (#131) without a name of its own says what it is.
        val name = card.name.trim()
            .ifEmpty {
                if (com.supernova.launcher.feed.YourWeek.isWeek(card)) {
                    binding.root.context.getString(R.string.card_week_label)
                } else {
                    ""
                }
            }
            .takeIf { framed && it.isNotEmpty() }
        binding.cardHeader.visibility = if (name != null) View.VISIBLE else View.GONE
        binding.customName.setTextColor(textColor)
        binding.customName.text = name
    }

    private fun bindFeatured(
        binding: ItemFeedCustomBinding,
        card: FeedCard,
        featuredLabel: String?
    ): Boolean {
        val container = binding.customFeatured
        container.removeAllViews()
        val context = container.context
        val type = FeaturedType.fromName(card.featuredType)
        val shown: Boolean = when (type) {
            FeaturedType.APP, FeaturedType.SHORTCUT -> {
                val target = card.featuredTarget
                if (target == null) {
                    false
                } else {
                    val tile = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        foreground = context.getDrawable(R.drawable.ripple_icon)
                        // The icon's shadow falls below it, past the tile.
                        clipChildren = false
                        setOnClickListener { callbacks.onLaunchTarget(type, target, it) }
                        contentDescription = featuredLabel ?: card.name
                    }
                    val icon = ImageView(context).apply {
                        setImageDrawable(copied(callbacks.iconForTarget(target)))
                    }
                    val size = context.dp(56)
                    tile.addView(icon, LinearLayout.LayoutParams(size, size))
                    val label = FadingTextView(context).apply {
                        text = featuredLabel
                            ?: com.supernova.launcher.data.LaunchTarget.split(target).first.substringBefore('/')
                        setTextColor(textColor)
                        textSizeOf(R.dimen.text_title)
                        typeface = MEDIUM
                        maxLines = 1
                        setPaddingRelative(context.dp(16), 0, 0, 0)
                    }
                    tile.addView(
                        label,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    )
                    container.clipChildren = false
                    container.addView(
                        tile,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                    true
                }
            }
            FeaturedType.WIDGET -> {
                val hosted = card.appWidgetId?.let(callbacks.widgetView)
                if (hosted == null) {
                    // The stand-in where the widget can't be hosted: the
                    // settings rendering, or an id left unbound by a restore.
                    container.addView(
                        TextView(context).apply {
                            setText(R.string.card_widget_unavailable)
                            setTextColor((0xB3 shl 24) or (textColor and 0xFFFFFF))
                            textSizeOf(R.dimen.text_body)
                            setPadding(0, context.dp(14), 0, context.dp(14))
                        },
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                    true
                } else {
                    (hosted.parent as? ViewGroup)?.removeView(hosted)
                    container.addView(
                        hosted,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, context.dp(card.widgetHeight)
                        )
                    )
                    true
                }
            }
            FeaturedType.PLACES -> {
                val list = placesList(context, card)
                if (list == null) {
                    false
                } else {
                    container.addView(
                        list,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                    true
                }
            }
            FeaturedType.COUNTDOWNS -> {
                container.addView(
                    countdownsList(context, card),
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
                true
            }
            FeaturedType.NOTES -> {
                container.addView(
                    notesView(context, card),
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
                true
            }
            FeaturedType.TOGGLES -> {
                container.addView(
                    togglesView(context, card),
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
                true
            }
            FeaturedType.WEEK -> {
                container.addView(
                    weekView(context),
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
                true
            }
            null -> false
        }
        container.visibility = if (shown) View.VISIBLE else View.GONE
        return shown
    }

    // A places card: one row per place, a pin, its name and under it the
    // address or coordinates, the whole row opening it. Null with no place.
    private fun placesList(context: Context, card: FeedCard): View? {
        val places = card.places.take(com.supernova.launcher.feed.CardPlaces.MAX)
            .filter { it.name.isNotBlank() || it.address.isNotBlank() }
        if (places.isEmpty()) return null
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        places.forEach { place ->
            val name = place.name.trim()
            val address = place.address.trim()
            val shownAddress = com.supernova.launcher.feed.CardPlaces.displayAddress(address)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = context.dp(PLACE_ROW_MIN_DP)
                foreground = androidx.appcompat.content.res.AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
                contentDescription = listOf(name, address).filter { it.isNotEmpty() }.joinToString(", ")
                setOnClickListener { view -> callbacks.onOpenPlace?.invoke(place, view) }
            }
            val pinSize = context.dp(PLACE_PIN_DP)
            row.addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_place)
                    imageTintList = android.content.res.ColorStateList.valueOf(textColor)
                },
                LinearLayout.LayoutParams(pinSize, pinSize).apply { marginEnd = context.dp(PLACE_PIN_GAP_DP) }
            )
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, context.dp(PLACE_ROW_PAD_DP), 0, context.dp(PLACE_ROW_PAD_DP))
            }
            texts.addView(
                FadingTextView(context).apply {
                    text = name.ifEmpty { shownAddress }
                    setTextColor(textColor)
                    textSizeOf(R.dimen.text_body)
                    typeface = MEDIUM
                    maxLines = 1
                }
            )
            if (name.isNotEmpty() && address.isNotEmpty()) {
                texts.addView(
                    FadingTextView(context).apply {
                        text = shownAddress
                        setTextColor((PLACE_SECONDARY_ALPHA shl 24) or (textColor and 0xFFFFFF))
                        textSizeOf(R.dimen.text_secondary)
                        maxLines = 1
                    }
                )
            }
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            list.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        return list
    }

    // A countdowns card: one row per date to come, the soonest first, its
    // title and under it the day (and time), how far off it is at the end
    // ("In 12 days", "Tomorrow", "Today"). A one-off date is gone once its
    // day is over. With none to come, a line says so; Add countdown is in
    // the card's menu. Counted from today: the feed binds again at midnight.
    private fun countdownsList(context: Context, card: FeedCard): View {
        val today = java.time.LocalDate.now()
        val upcoming = com.supernova.launcher.feed.CardCountdowns.upcoming(card.countdowns, today)
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val dim = (PLACE_SECONDARY_ALPHA shl 24) or (textColor and 0xFFFFFF)
        if (upcoming.isEmpty()) {
            list.addView(
                TextView(context).apply {
                    setText(R.string.card_countdowns_none)
                    setTextColor(dim)
                    textSizeOf(R.dimen.text_body)
                    setPadding(0, context.dp(PLACE_ROW_PAD_DP), 0, context.dp(PLACE_ROW_PAD_DP))
                }
            )
            return list
        }
        upcoming.forEach { entry ->
            val countdown = entry.countdown
            val title = countdown.title.trim()
            val whenText = countdownDateText(context, entry.date, com.supernova.launcher.feed.CardCountdowns.minute(countdown))
            val away = countdownAwayText(context, entry.days)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = context.dp(PLACE_ROW_MIN_DP)
                contentDescription = listOf(title, away, whenText).filter { it.isNotEmpty() }.joinToString(", ")
                callbacks.onCountdown?.let { onTap ->
                    foreground = androidx.appcompat.content.res.AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
                    setOnClickListener { onTap(card, countdown) }
                }
            }
            val iconSize = context.dp(PLACE_PIN_DP)
            row.addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_search_event)
                    imageTintList = android.content.res.ColorStateList.valueOf(textColor)
                },
                LinearLayout.LayoutParams(iconSize, iconSize).apply { marginEnd = context.dp(PLACE_PIN_GAP_DP) }
            )
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, context.dp(PLACE_ROW_PAD_DP), 0, context.dp(PLACE_ROW_PAD_DP))
            }
            texts.addView(
                FadingTextView(context).apply {
                    text = title.ifEmpty { whenText }
                    setTextColor(textColor)
                    textSizeOf(R.dimen.text_body)
                    typeface = MEDIUM
                    maxLines = 1
                }
            )
            if (title.isNotEmpty()) {
                texts.addView(
                    FadingTextView(context).apply {
                        text = whenText
                        setTextColor(dim)
                        textSizeOf(R.dimen.text_secondary)
                        maxLines = 1
                    }
                )
            }
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(
                TextView(context).apply {
                    text = away
                    setTextColor(textColor)
                    textSizeOf(R.dimen.text_body)
                    typeface = MEDIUM
                    maxLines = 1
                    setPaddingRelative(context.dp(PLACE_PIN_GAP_DP), 0, 0, 0)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            list.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        return list
    }

    // A notes card: the note, then its checklist, each item a tick box that
    // ticks on the card itself (a ticked one struck through and dimmed). A
    // tap on the note opens it in the note sheet; with nothing written yet
    // a dim line asks for one. Edit note and Clear ticked items are in the
    // card's menu.
    private fun notesView(context: Context, card: FeedCard): View {
        val note = com.supernova.launcher.feed.CardNotes.of(card)
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val dim = (PLACE_SECONDARY_ALPHA shl 24) or (textColor and 0xFFFFFF)
        val onNote = callbacks.onNote
        val text = note.text.trimEnd()
        val blank = com.supernova.launcher.feed.CardNotes.isBlank(note)
        if (text.isNotBlank() || blank) {
            list.addView(
                TextView(context).apply {
                    if (blank) {
                        setText(R.string.card_notes_empty)
                        setTextColor(dim)
                    } else {
                        this.text = text
                        setTextColor(textColor)
                    }
                    textSizeOf(R.dimen.text_body)
                    maxLines = NOTE_MAX_LINES
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    minHeight = context.dp(PLACE_ROW_MIN_DP)
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, context.dp(PLACE_ROW_PAD_DP), 0, context.dp(PLACE_ROW_PAD_DP))
                    if (onNote != null) {
                        foreground = androidx.appcompat.content.res.AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
                        setOnClickListener { onNote(card) }
                    }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        val onTick = callbacks.onNoteTick
        com.supernova.launcher.feed.CardNotes.shownItems(note).forEach { (index, item) ->
            list.addView(
                android.widget.CheckBox(context).apply {
                    this.text = item.text.trim()
                    isChecked = item.done
                    setTextColor(if (item.done) dim else textColor)
                    textSizeOf(R.dimen.text_body)
                    buttonTintList = android.content.res.ColorStateList.valueOf(textColor)
                    minHeight = context.dp(PLACE_ROW_MIN_DP)
                    if (item.done) paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                    if (onTick != null) {
                        setOnClickListener { onTick(card, index, item, isChecked) }
                    } else {
                        isClickable = false
                        isFocusable = false
                    }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        return list
    }

    // A quick toggles card: its buttons in rows of up to four, each a round
    // icon with its name under it. The flashlight's circle fills while the
    // light is on, whoever turned it on; the rest open the phone's own
    // panels. With no button to show on this phone, a dim line says so.
    // Whether there is a flash is looked up off the main thread the first
    // time (Torch); the buttons are laid out again once it is known.
    private fun togglesView(context: Context, card: FeedCard): View {
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fillToggles(context, card, list)
        Torch.whenKnown(context) {
            list.removeAllViews()
            fillToggles(context, card, list)
        }
        return list
    }

    private fun fillToggles(context: Context, card: FeedCard, list: LinearLayout) {
        val toggles = com.supernova.launcher.feed.CardToggles.shown(card, Torch.available(context), hasNfc(context))
        if (toggles.isEmpty()) {
            list.addView(
                TextView(context).apply {
                    setText(R.string.card_toggles_none)
                    setTextColor((PLACE_SECONDARY_ALPHA shl 24) or (textColor and 0xFFFFFF))
                    textSizeOf(R.dimen.text_body)
                    setPadding(0, context.dp(PLACE_ROW_PAD_DP), 0, context.dp(PLACE_ROW_PAD_DP))
                }
            )
            return
        }
        toggles.chunked(TOGGLES_PER_ROW).forEach { rowToggles ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            rowToggles.forEach { toggle ->
                row.addView(toggleButton(context, toggle), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            // A short last row keeps to the columns of the rows above it.
            repeat(TOGGLES_PER_ROW - rowToggles.size) {
                row.addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            }
            list.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
    }

    private fun toggleButton(context: Context, toggle: QuickToggle): View {
        val name = context.getString(toggleLabel(toggle))
        val circle = ImageView(context).apply {
            setImageResource(toggleIcon(toggle))
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = context.dp(TOGGLE_ICON_PAD_DP)
            setPadding(pad, pad, pad, pad)
        }
        val button = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, context.dp(PLACE_ROW_PAD_DP), 0, context.dp(PLACE_ROW_PAD_DP))
            contentDescription = name
            val onToggle = callbacks.onToggle
            if (onToggle != null) {
                foreground = androidx.appcompat.content.res.AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
                setOnClickListener { onToggle(toggle, it) }
            }
        }
        val size = context.dp(TOGGLE_CIRCLE_DP)
        button.addView(circle, LinearLayout.LayoutParams(size, size))
        button.addView(
            FadingTextView(context).apply {
                text = name
                setTextColor(textColor)
                textSizeOf(R.dimen.text_secondary)
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(context.dp(2), context.dp(TOGGLE_LABEL_GAP_DP), context.dp(2), 0)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        // Off: a tint of the text color behind the icon. The flashlight on:
        // the circle filled with the text color, the icon in the card's.
        val cardInk = cardColor or (0xFF shl 24)
        fun paint(on: Boolean) {
            circle.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (on) textColor else (TOGGLE_FILL_ALPHA shl 24) or (textColor and 0xFFFFFF))
            }
            circle.imageTintList = android.content.res.ColorStateList.valueOf(if (on) cardInk else textColor)
        }
        if (toggle == QuickToggle.TORCH) {
            val follow = {
                paint(Torch.isOn)
                button.isActivated = Torch.isOn
                // On or off for TalkBack on every version, not only 11 on.
                androidx.core.view.ViewCompat.setStateDescription(
                    button,
                    context.getString(if (Torch.isOn) R.string.toggle_state_on else R.string.toggle_state_off)
                )
            }
            follow()
            Torch.watch(button, follow)
        } else {
            paint(false)
        }
        return button
    }

    // A Your week card (#131): this week's opens from the launcher, how
    // they compare with last week's, the busiest day, then the apps opened
    // most, each with its icon and its opens, a tap opening it. With no
    // opens this week, a dim line says what will show. Counted as it binds:
    // the feed binds again as it opens and after a launch from it.
    private fun weekView(context: Context): View {
        val week = callbacks.yourWeek?.invoke()
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val dim = (PLACE_SECONDARY_ALPHA shl 24) or (textColor and 0xFFFFFF)
        fun line(text: CharSequence, color: Int, @androidx.annotation.DimenRes size: Int, medium: Boolean = false) =
            TextView(context).apply {
                this.text = text
                setTextColor(color)
                textSizeOf(size)
                if (medium) typeface = MEDIUM
            }
        if (week == null || week.isEmpty) {
            list.addView(
                line(context.getString(R.string.card_week_none), dim, R.dimen.text_body).apply {
                    setPadding(0, context.dp(PLACE_ROW_PAD_DP), 0, context.dp(PLACE_ROW_PAD_DP))
                }
            )
            return list
        }
        val resources = context.resources
        list.addView(
            line(
                resources.getQuantityString(R.plurals.card_week_total, week.thisWeek, week.thisWeek),
                textColor, R.dimen.text_body, medium = true
            )
        )
        val change = week.change
        list.addView(
            line(
                when {
                    change == null -> context.getString(R.string.card_week_no_last)
                    change > 0 -> context.getString(R.string.card_week_up, change)
                    change < 0 -> context.getString(R.string.card_week_down, -change)
                    else -> context.getString(R.string.card_week_same)
                },
                dim, R.dimen.text_secondary
            )
        )
        week.busiestDay?.let { day ->
            val today = java.time.LocalDate.now().toEpochDay()
            val dayName = if (day == today) {
                context.getString(R.string.today)
            } else {
                java.time.LocalDate.ofEpochDay(day).dayOfWeek
                    .getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
            }
            list.addView(
                line(
                    context.getString(
                        R.string.card_week_busiest, dayName,
                        resources.getQuantityString(R.plurals.card_week_opens, week.busiestCount, week.busiestCount)
                    ),
                    dim, R.dimen.text_secondary
                )
            )
        }
        week.top.forEach { (key, count) ->
            val target = com.supernova.launcher.feed.YourWeek.targetOf(key) ?: return@forEach
            val label = callbacks.labelForTarget(target) ?: return@forEach
            val opens = resources.getQuantityString(R.plurals.card_week_opens, count, count)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = context.dp(PLACE_ROW_MIN_DP)
                contentDescription = "$label, $opens"
                foreground = androidx.appcompat.content.res.AppCompatResources.getDrawable(context, R.drawable.ripple_icon)
                setOnClickListener { view -> callbacks.onLaunchTarget(FeaturedType.APP, target, view) }
            }
            val iconSize = context.dp(PLACE_PIN_DP)
            row.addView(
                ImageView(context).apply { setImageDrawable(callbacks.iconForTarget(target)) },
                LinearLayout.LayoutParams(iconSize, iconSize).apply { marginEnd = context.dp(PLACE_PIN_GAP_DP) }
            )
            row.addView(
                FadingTextView(context).apply {
                    text = label
                    setTextColor(textColor)
                    textSizeOf(R.dimen.text_body)
                    maxLines = 1
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            row.addView(
                TextView(context).apply {
                    text = java.text.NumberFormat.getIntegerInstance().format(count.toLong())
                    setTextColor(textColor)
                    textSizeOf(R.dimen.text_body)
                    typeface = MEDIUM
                    maxLines = 1
                    setPaddingRelative(context.dp(PLACE_PIN_GAP_DP), 0, 0, 0)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            list.addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }
        return list
    }

    private fun bindActions(binding: ItemFeedCustomBinding, card: FeedCard): Boolean {
        val flow = binding.customActions
        flow.removeAllViews()
        val context = flow.context
        var count = 0
        card.actions.take(FeedCard.MAX_ACTIONS).forEach { action ->
            val type = FeaturedType.fromName(action.type) ?: return@forEach
            if (type == FeaturedType.WIDGET || type == FeaturedType.PLACES || type == FeaturedType.COUNTDOWNS ||
                type == FeaturedType.NOTES || type == FeaturedType.TOGGLES || type == FeaturedType.WEEK
            ) {
                return@forEach
            }
            val label = action.label.ifBlank {
                callbacks.labelForTarget(action.target)
                    ?: com.supernova.launcher.data.LaunchTarget.split(action.target).first.substringBefore('/')
            }
            flow.addView(
                pill(context, callbacks.iconForTarget(action.target), label, textColor, tall = true) { view ->
                    callbacks.onLaunchTarget(type, action.target, view)
                }
            )
            count++
        }
        return count > 0
    }

    companion object {
        // The gap above and below a card, as item_feed_custom sets it. A
        // full-page card has none of its own; the feed gives it this much
        // above instead, so it stands off the card before it like any
        // other (FeedFillPages).
        const val CARD_GAP_DP = 6

        // A places card's rows: a full touch target each, the pin beside
        // the text, the address dimmer than the name.
        private const val PLACE_ROW_MIN_DP = 48
        private const val PLACE_ROW_PAD_DP = 6
        private const val PLACE_PIN_DP = 24
        private const val PLACE_PIN_GAP_DP = 14
        private const val PLACE_SECONDARY_ALPHA = 0xB3

        // A notes card's note shows this many lines; the sheet has it all.
        private const val NOTE_MAX_LINES = 12

        // A quick toggles card's buttons: four to a row, each a circle with
        // its icon and its name under it.
        private const val TOGGLES_PER_ROW = 4
        private const val TOGGLE_CIRCLE_DP = 48
        private const val TOGGLE_ICON_PAD_DP = 12
        private const val TOGGLE_LABEL_GAP_DP = 6
        private const val TOGGLE_FILL_ALPHA = 0x26

        // Whether this phone has NFC, so its button shows.
        fun hasNfc(context: Context): Boolean =
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_NFC)

        // A quick toggles button's name and icon, on the card and in its
        // editor.
        fun toggleLabel(toggle: QuickToggle): Int = when (toggle) {
            QuickToggle.TORCH -> R.string.toggle_torch
            QuickToggle.WIFI -> R.string.toggle_wifi
            QuickToggle.INTERNET -> R.string.toggle_internet
            QuickToggle.BLUETOOTH -> R.string.toggle_bluetooth
            QuickToggle.VOLUME -> R.string.toggle_volume
            QuickToggle.NFC -> R.string.toggle_nfc
            QuickToggle.DISPLAY -> R.string.toggle_display
        }

        fun toggleIcon(toggle: QuickToggle): Int = when (toggle) {
            QuickToggle.TORCH -> R.drawable.ic_toggle_torch
            QuickToggle.WIFI -> R.drawable.ic_toggle_wifi
            QuickToggle.INTERNET -> R.drawable.ic_toggle_internet
            QuickToggle.BLUETOOTH -> R.drawable.ic_toggle_bluetooth
            QuickToggle.VOLUME -> R.drawable.ic_toggle_volume
            QuickToggle.NFC -> R.drawable.ic_toggle_nfc
            QuickToggle.DISPLAY -> R.drawable.ic_toggle_brightness
        }

        // An icon + label pill; also the feed's suggested-shortcut chip, so
        // both read as one family. The fill is a tint of the text color and
        // the icon is a per-view copy (cached drawables share bounds).
        fun pill(
            context: Context,
            icon: Drawable?,
            label: CharSequence,
            textColor: Int,
            // Search's shortcut pills: menu and drag. Cards leave it off.
            onLongPress: ((View) -> Unit)? = null,
            // A card's actions: a full 44dp touch target, the icon larger.
            tall: Boolean = false,
            onTap: (View) -> Unit
        ): View {
            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = (context.getDrawable(R.drawable.bg_card_chip)?.mutate() as? GradientDrawable)
                    ?.apply { setColor((0x26 shl 24) or (textColor and 0xFFFFFF)) }
                foreground = context.getDrawable(R.drawable.ripple_icon)
                val pad = context.dp(if (tall) 8 else 6)
                setPaddingRelative(if (icon != null) context.dp(8) else context.dp(14), pad, context.dp(14), pad)
                if (tall) minimumHeight = context.dp(44)
                // An app icon's shadow falls outside it, into the padding.
                clipChildren = false
                clipToPadding = false
                contentDescription = label
                setOnClickListener { onTap(it) }
                onLongPress?.let { longPress ->
                    setOnLongClickListener {
                        longPress(it)
                        true
                    }
                }
            }
            if (icon != null) {
                val iconView = ImageView(context).apply { setImageDrawable(copied(icon)) }
                val size = context.dp(if (tall) 28 else 22)
                pill.addView(iconView, LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = context.dp(8)
                })
            }
            pill.addView(
                FadingTextView(context).apply {
                    text = label
                    setTextColor(textColor)
                    textSize = 14f
                    maxLines = 1
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            return pill
        }

        // "Today", "Tomorrow" or "In 12 days".
        fun countdownAwayText(context: Context, days: Long): String = when {
            days <= 0L -> context.getString(R.string.card_countdown_today)
            days == 1L -> context.getString(R.string.card_countdown_tomorrow)
            else -> days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt().let {
                context.resources.getQuantityString(R.plurals.card_countdown_in_days, it, it)
            }
        }

        // The day in the phone's own words ("Sat, 19 Dec 2026"), and the
        // time after it in its own 12- or 24-hour clock when one is set.
        fun countdownDateText(context: Context, date: java.time.LocalDate, minute: Int?): String {
            val day = java.time.format.DateTimeFormatter
                .ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
                .withLocale(java.util.Locale.getDefault())
                .format(date)
            if (minute == null) return day
            val time = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, minute / 60)
                set(java.util.Calendar.MINUTE, minute % 60)
            }
            return context.getString(
                R.string.card_countdown_date_time, day, android.text.format.DateFormat.getTimeFormat(context).format(time.time)
            )
        }

        private val MEDIUM = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)

        private fun copied(icon: Drawable?): Drawable? =
            icon?.constantState?.newDrawable()?.mutate() ?: icon

    }
}
