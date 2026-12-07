package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.withStyledAttributes
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.supernova.launcher.R
import com.supernova.launcher.data.ActivityCatalog
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.search.AppMatcher
import com.supernova.launcher.ui.settings.EnumLabels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What the action picker hands back. A Legacy pick still has to run the
// app's own shortcut screen (ACTION_CREATE_SHORTCUT) for the intent it makes,
// which needs an activity result, so that part is the caller's.
sealed class ActionPick {
    data object None : ActionPick()
    data class Action(val action: GestureAction, val label: String) : ActionPick()
    data class Page(val index: Int, val label: String) : ActionPick()
    // A place among the apps of the folder the swiped icon is; index is
    // 0-based (GestureAction.LAUNCH_FOLDER_ITEM).
    data class FolderItem(val index: Int, val label: String) : ActionPick()
    data class App(val app: LaunchableApp) : ActionPick()
    data class Shortcut(val app: LaunchableApp, val shortcutId: String, val label: String) : ActionPick()
    data class Legacy(val component: ComponentName, val label: String) : ActionPick()

    // Any exported activity of any app, from the Activities tab.
    data class Activity(val component: ComponentName, val label: String) : ActionPick() {
        // The intent that opens it, stored as a gesture's or a swipe's target
        // the way an app's own shortcut screen's intent is.
        val intentUri: String
            get() = Intent().setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .toUri(Intent.URI_INTENT_SCHEME)
    }
}

// The action picker for gestures and icon swipes: four tabs, each a list
// with icons - the launcher's own actions, every app (hidden ones too; an app
// kept out of the drawer is exactly the one a gesture should reach), the
// apps' shortcut screens (a direct dial, a Maps route, a Gmail label), and
// every activity any app exports, under a card per app.
class ActionPickerSheet private constructor(
    private val context: Context,
    private val viewModel: LauncherViewModel,
    private val actions: List<GestureAction>,
    // Only the Apps list, with no tabs: a feed card's apps and shortcuts.
    private val appsOnly: Boolean,
    private val onPick: (ActionPick) -> Unit
) {

    // keys: what a search matches - the label, plus the app's name for a
    // shortcut screen.
    private class Row(
        val icon: Drawable?,
        val label: CharSequence,
        val keys: List<String> = listOf(label.toString()),
        val onClick: () -> Unit
    )

    private val sheet = Sheets.open(context)
    private val adapter = RowAdapter(context.getColor(R.color.textPrimary))
    private val list by lazy {
        RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = this@ActionPickerSheet.adapter
        }
    }

    // What the list's space says when it has no rows.
    private val empty by lazy {
        TextView(context).apply {
            setTextColor(context.getColor(R.color.textSecondary))
            textSize = LABEL_SP
            gravity = Gravity.CENTER
            val gutter = context.dp(ROW_GUTTER_DP)
            setPadding(gutter, 0, gutter, 0)
            visibility = View.GONE
        }
    }

    // The Activities tab: every app's exported activities under the
    // Activities picker's collapsible app cards, which the search above
    // narrows by app name, activity name or class (B14). The apps, their
    // names and icons load off the main thread, the first time the tab
    // shows. None without an activity to load them in.
    private val activityList: ActivityListAdapter? by lazy {
        val host = context as? androidx.activity.ComponentActivity ?: return@lazy null
        ActivityListAdapter(
            host,
            host.lifecycleScope,
            WidgetPickerIcons.of(viewModel.appCatalog()),
            onPick = { app, choice ->
                picked(ActionPick.Activity(ComponentName(app.packageName, choice.className), choice.label))
            },
            onListChanged = { newQuery ->
                // Only while the tab shows: another tab has its own rows.
                (list.adapter as? ActivityListAdapter)?.let { shown ->
                    if (newQuery) list.scrollToPosition(0)
                    showActivitiesEmpty(shown)
                }
            }
        ).also { activities ->
            host.lifecycleScope.launch {
                val apps = withContext(Dispatchers.IO) { ActivityCatalog.load(host.packageManager, host.packageName) }
                if (sheet.isShowing) activities.submit(apps)
            }
        }
    }

    private fun picked(pick: ActionPick) {
        sheet.dismiss()
        onPick(pick)
    }

    private fun show(title: CharSequence) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, context.dp(BOTTOM_PADDING_DP))
        }
        LayoutInflater.from(context).inflate(R.layout.sheet_handle, root, true)
        root.addView(TextView(context, null, 0, R.style.SheetTitle).apply { text = title })
        val search = LayoutInflater.from(context).inflate(R.layout.sheet_picker_search, root, false) as EditText
        root.addView(search)
        if (appsOnly) {
            // Built once: each keystroke filters this list, where it used to
            // build and sort every app again (E31).
            val apps = appRows()
            showSearchable(root, search) { apps }
            return
        }
        // The search sits over the tabs and narrows whichever one is showing;
        // a tab switch keeps the query. Each tab's rows are built once.
        search.setHint(R.string.search_hint)
        val tabs = TabLayout(context).apply {
            // Four tabs no longer share the width evenly: SUPERNOVA and
            // SHORTCUTS wrapped onto two lines. Each takes the width its name
            // needs, and the bar scrolls if they outgrow the screen.
            tabMode = TabLayout.MODE_SCROLLABLE
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setTabTextColors(context.getColor(R.color.textSecondary), context.getColor(R.color.textPrimary))
            setSelectedTabIndicatorColor(com.supernova.launcher.ui.theme.CustomAccent.of(this))
            addTab(newTab().setText(R.string.app_name))
            addTab(newTab().setText(R.string.picker_tab_apps))
            addTab(newTab().setText(R.string.picker_tab_shortcuts))
            addTab(newTab().setText(R.string.picker_tab_activities))
        }
        root.addView(tabs)
        val built = arrayOfNulls<List<Row>>(TAB_COUNT)
        // The Shortcuts tab asks every app's shortcut screen for its name and
        // icon, which stalled the tap that opened it: built off the main
        // thread, shown empty for that moment, then filled in.
        var shortcutsLoading = false
        lateinit var refilterLater: () -> Unit
        val refilter = showSearchable(
            root,
            search,
            activities = { if (tabs.selectedTabPosition == ACTIVITIES_TAB) activityList else null }
        ) {
            val tab = tabs.selectedTabPosition.coerceAtLeast(0)
            built[tab] ?: if (tab == SHORTCUTS_TAB) {
                if (!shortcutsLoading) {
                    shortcutsLoading = true
                    com.supernova.launcher.data.IconThread.compute({ shortcutRows() }) { rows ->
                        built[SHORTCUTS_TAB] = rows
                        if (tabs.selectedTabPosition == SHORTCUTS_TAB) refilterLater()
                    }
                }
                emptyList()
            } else {
                rowsFor(tab).also { built[tab] = it }
            }
        }
        refilterLater = refilter
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = refilter()

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    // Rows under a search field, as Select apps has: typing narrows the list
    // with the drawer's matching, clearing brings every row back. The
    // keyboard waits for a tap on the field, and the window shrinks over it
    // with the list, as the Activities picker's does. Returns the re-filter,
    // for when the rows themselves change (a tab switch).
    // activities: the Activities tab's list while that tab shows; it runs
    // the search itself, off the main thread.
    private fun showSearchable(
        root: LinearLayout,
        search: EditText,
        activities: () -> ActivityListAdapter? = { null },
        rows: () -> List<Row>
    ): () -> Unit {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val frame = FrameLayout(context).apply {
            addView(list, FrameLayout.LayoutParams(match, match))
            addView(empty, FrameLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        val listHeight = context.dp(LIST_HEIGHT_DP)
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listHeight))
        val refilter = {
            val query = search.text?.toString()?.trim().orEmpty()
            val activityList = activities()
            if (activityList != null) {
                if (list.adapter !== activityList) list.adapter = activityList
                activityList.filter(query)
                showActivitiesEmpty(activityList)
            } else {
                if (list.adapter !== adapter) list.adapter = adapter
                val all = rows()
                adapter.rows = if (query.isEmpty()) all else AppMatcher.filterAny(all, query) { it.keys }
                list.scrollToPosition(0)
                empty.text = context.getString(R.string.widget_search_no_matches, query)
                empty.visibility = if (adapter.rows.isEmpty()) View.VISIBLE else View.GONE
            }
        }
        search.doAfterTextChanged { refilter() }
        // The keyboard's Search key just puts it away: the list is the answer.
        search.setOnEditorActionListener { view, _, _ ->
            view.hideKeyboardForWindow()
            true
        }
        refilter()
        sheet.setContentView(root)
        fitAboveKeyboard(root, frame, listHeight)
        sheet.show()
        return refilter
    }

    private fun fitAboveKeyboard(root: View, frame: View, listHeight: Int) {
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val parent = sheet.findViewById<View>(com.google.android.material.R.id.coordinator) ?: return
        parent.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top == oldBottom - oldTop) return@addOnLayoutChangeListener
            val chrome = root.height - frame.height
            val fits = (bottom - top - chrome - context.dp(KEYBOARD_GAP_DP))
                .coerceIn(context.dp(MIN_TYPING_LIST_DP), listHeight)
            if (frame.layoutParams.height != fits) frame.post { frame.updateLayoutParams { height = fits } }
        }
    }

    // The Activities tab has a list of its own (activityList); rows for it
    // come only where there is none to load.
    private fun rowsFor(tab: Int): List<Row> = when (tab) {
        0 -> launcherRows()
        1 -> appRows()
        2 -> shortcutRows()
        else -> emptyList()
    }

    // The Activities tab's empty space: loading, none at all, or nothing
    // matching the search.
    private fun showActivitiesEmpty(activities: ActivityListAdapter) {
        val state = ActivityRows.empty(activities.loaded, activities.query, activities.itemCount)
        empty.text = when (state) {
            ActivityRows.Empty.LOADING -> context.getString(R.string.picker_activities_loading)
            ActivityRows.Empty.NONE -> context.getString(R.string.no_activities)
            ActivityRows.Empty.NO_MATCHES -> context.getString(R.string.widget_search_no_matches, activities.query)
            null -> ""
        }
        empty.visibility = if (state == null) View.GONE else View.VISIBLE
    }

    private fun launcherRows(): List<Row> {
        val none = Row(null, context.getString(R.string.swipe_none)) { picked(ActionPick.None) }
        val offered = com.supernova.launcher.gesture.ActionShortcut.offered(
            actions, viewModel.appCatalog().hasPrivateSpace()
        )
        return listOf(none) + offered.map { action ->
            val label = context.getString(EnumLabels.of(action))
            // The same shaped tile the action gets as a home icon.
            val tile = AppCompatResources.getDrawable(context, ActionIcons.of(action))
                ?.let { viewModel.appCatalog().renderActionTile(it) }
            Row(tile, label) {
                when (action) {
                    // A folder's own swipe opens its first app; the payload
                    // leaves room for other places.
                    GestureAction.LAUNCH_FOLDER_ITEM -> picked(ActionPick.FolderItem(0, label))
                    GestureAction.JUMP_TO_PAGE ->
                        pickPage { index, pageLabel -> picked(ActionPick.Page(index, pageLabel)) }
                    else -> picked(ActionPick.Action(action, label))
                }
            }
        }
    }

    private fun appRows(): List<Row> =
        com.supernova.launcher.data.LabelOrder.sorted(viewModel.appsForPicking()) { it.label }.map { app ->
            Row(viewModel.appCatalog().iconFor(app), app.label) { pickAppOrShortcut(app) }
        }

    // The app itself, or one of its own shortcuts when it has any.
    private fun pickAppOrShortcut(app: LaunchableApp) {
        val shortcuts = viewModel.appCatalog().appShortcuts(app.packageName, app.userSerial)
        if (shortcuts.isEmpty()) {
            picked(ActionPick.App(app))
            return
        }
        val names = shortcuts.map { (it.shortLabel ?: it.longLabel ?: it.id).toString() }
        MaterialAlertDialogBuilder(context)
            .setTitle(app.label)
            .setItems((listOf(app.label) + names).toTypedArray()) { _, which ->
                if (which == 0) {
                    picked(ActionPick.App(app))
                } else {
                    val label = "${app.label}: ${names[which - 1]}"
                    picked(ActionPick.Shortcut(app, shortcuts[which - 1].id, label))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
    }

    private fun shortcutRows(): List<Row> {
        val pm = context.packageManager
        val screens = runCatching { pm.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0) }
            .getOrDefault(emptyList())
            .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
        return screens
            .map { info -> info to runCatching { info.loadLabel(pm).toString() }.getOrDefault(info.activityInfo.name) }
            .let { labelled -> com.supernova.launcher.data.LabelOrder.sorted(labelled) { (_, label) -> label } }
            .map { (info, label) ->
                val component = ComponentName(info.activityInfo.packageName, info.activityInfo.name)
                val appName = runCatching { info.activityInfo.applicationInfo.loadLabel(pm).toString() }.getOrNull()
                Row(runCatching { info.loadIcon(pm) }.getOrNull(), label, listOfNotNull(label, appName)) {
                    picked(ActionPick.Legacy(component, label))
                }
            }
    }

    // Jump to page: one row per home page, 0-based.
    private fun pickPage(onPage: (Int, String) -> Unit) {
        val pageCount = viewModel.state.value.model.pageCount.coerceAtLeast(1)
        val labels = (1..pageCount).map { context.getString(R.string.page_number, it) }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.action_jump_to_page)
            .setItems(labels.toTypedArray()) { _, which -> onPage(which, labels[which]) }
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
    }

    private class RowAdapter(private val textColor: Int) : RecyclerView.Adapter<RowAdapter.Holder>() {

        // A tab switch replaces every row at once.
        @SuppressLint("NotifyDataSetChanged")
        var rows: List<Row> = emptyList()
            set(value) {
                field = value
                notifyDataSetChanged()
            }

        class Holder(val root: LinearLayout, val icon: ImageView, val label: TextView) : RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val context = parent.context
            val icon = ImageView(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            val label = TextView(context).apply {
                textSize = LABEL_SP
                setTextColor(textColor)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                // An app icon's shadow falls outside it.
                clipChildren = false
                clipToPadding = false
                minimumHeight = context.dp(ROW_MIN_HEIGHT_DP)
                val gutter = context.dp(ROW_GUTTER_DP)
                val inset = context.dp(ROW_INSET_DP)
                setPadding(gutter, inset, gutter, inset)
                context.withStyledAttributes(attrs = intArrayOf(android.R.attr.selectableItemBackground)) {
                    background = getDrawable(0)
                }
                val side = context.dp(ICON_DP)
                addView(icon, LinearLayout.LayoutParams(side, side))
                addView(
                    label,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = context.dp(LABEL_GAP_DP)
                    }
                )
            }
            root.layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            return Holder(root, icon, label)
        }

        override fun getItemCount(): Int = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position]
            holder.label.text = row.label
            holder.icon.setImageDrawable(row.icon)
            holder.root.setOnClickListener { row.onClick() }
        }
    }

    companion object {
        // The Shortcuts and Activities tabs' places in the bar (rowsFor).
        private const val SHORTCUTS_TAB = 2
        private const val ACTIVITIES_TAB = 3

        private const val LIST_HEIGHT_DP = 440
        private const val BOTTOM_PADDING_DP = 8
        private const val ROW_MIN_HEIGHT_DP = 56
        private const val ROW_GUTTER_DP = 24
        private const val ROW_INSET_DP = 6
        private const val ICON_DP = 40
        private const val LABEL_GAP_DP = 20
        private const val LABEL_SP = 16f
        private const val KEYBOARD_GAP_DP = 24
        private const val MIN_TYPING_LIST_DP = 120
        private const val TAB_COUNT = 4

        fun show(
            context: Context,
            viewModel: LauncherViewModel,
            title: CharSequence,
            actions: List<GestureAction>,
            onPick: (ActionPick) -> Unit
        ) = ActionPickerSheet(context, viewModel, actions, appsOnly = false, onPick).show(title)

        // Apps alone, with icons: tapping one offers it or one of its own
        // shortcuts, as the gesture picker's Apps tab does.
        fun showApps(
            context: Context,
            viewModel: LauncherViewModel,
            title: CharSequence,
            onPick: (ActionPick) -> Unit
        ) = ActionPickerSheet(context, viewModel, emptyList(), appsOnly = true, onPick).show(title)
    }
}
