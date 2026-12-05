package com.supernova.launcher.ui

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserManager
import android.util.LruCache
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.supernova.launcher.R
import com.supernova.launcher.data.ActivityApp
import com.supernova.launcher.data.ActivityCatalog
import com.supernova.launcher.data.ActivityChoice
import com.supernova.launcher.databinding.ItemWidgetPickerHeaderBinding
import com.supernova.launcher.databinding.ItemWidgetPickerShortcutBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The Activities list, apart from the sheet it sits in: the Activities
// picker's, and the action picker's Activities tab. Every app as the widget
// sheet's collapsible cards with its count of activities; a card opens into
// the activities, each with its icon, its name and its class. A search
// (filter) narrows it, and a tap on an activity hands it to onPick.
//
// onListChanged: the rows were replaced; newQuery when a new search did it.
internal class ActivityListAdapter(
    context: Context,
    private val scope: CoroutineScope,
    private val icons: WidgetPickerIcons,
    private val onPick: (ActivityApp, ActivityChoice) -> Unit,
    private val onListChanged: (newQuery: Boolean) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val pm = context.packageManager
    private val mySerial = runCatching {
        context.getSystemService(UserManager::class.java)?.getSerialNumberForUser(Process.myUserHandle())
    }.getOrNull() ?: 0L
    private val iconCache = LruCache<String, Drawable>(ICON_CACHE_SIZE)

    private var search = ActivityRows.Search(emptyList())
    // The search typed so far; the list shows what it left.
    var query = ""
        private set
    // What the list shows: every app, or what the search left of them.
    private var apps: List<ActivityApp> = emptyList()
    // Cards opened while browsing; and cards closed while searching,
    // where every match starts open, as in the widget sheet. A new query
    // opens them all again.
    private val expanded = mutableSetOf<String>()
    private val closedInSearch = mutableSetOf<String>()
    var rows: List<ActivityRows.Row> = emptyList()
        private set

    // Whether the apps have arrived (submit), so an empty list can say
    // "loading" until then.
    var loaded = false
        private set

    private var pending: Job? = null

    // The whole list arrives at once, after the load.
    fun submit(list: List<ActivityApp>) {
        search = ActivityRows.Search(list)
        loaded = true
        rebuild(newQuery = false)
    }

    fun filter(text: String) {
        val q = text.trim()
        if (q == query) return
        query = q
        closedInSearch.clear()
        rebuild(newQuery = true)
    }

    // The match runs off the main thread, so typing stays smooth over a
    // few thousand activities; a newer keystroke's match replaces an
    // older one still running.
    @SuppressLint("NotifyDataSetChanged")
    private fun rebuild(newQuery: Boolean) {
        pending?.cancel()
        val search = search
        val q = query
        val browseOpen = expanded.toSet()
        val searchClosed = closedInSearch.toSet()
        pending = scope.launch {
            val (matched, flat) = withContext(Dispatchers.Default) {
                val matched = search.matching(q)
                matched to ActivityRows.flatten(matched, openCards(q, matched, browseOpen, searchClosed))
            }
            apps = matched
            rows = flat
            notifyDataSetChanged()
            onListChanged(newQuery)
        }
    }

    private fun openCards(q: String, shown: List<ActivityApp>, browseOpen: Set<String>, searchClosed: Set<String>) =
        if (q.isEmpty()) browseOpen else shown.mapTo(HashSet()) { it.packageName } - searchClosed

    private fun flatten(): List<ActivityRows.Row> =
        ActivityRows.flatten(apps, openCards(query, apps, expanded, closedInSearch))

    // Opens or closes one card, its activities sliding in or out under it.
    // A tap while a match is still running waits for its list.
    private fun toggle(position: Int) {
        if (pending?.isActive == true) return
        val row = rows.getOrNull(position) as? ActivityRows.Row.App ?: return
        val count = row.app.activities.size
        val flipped = if (query.isEmpty()) expanded else closedInSearch
        if (!flipped.remove(row.app.packageName)) flipped += row.app.packageName
        rows = flatten()
        notifyItemChanged(position)
        if (row.expanded) {
            notifyItemRangeRemoved(position + 1, count)
        } else {
            notifyItemRangeInserted(position + 1, count)
        }
    }

    // An app's icon as the launcher draws it, or the system's for a package
    // with no drawer icon; an activity's own icon through the same shape and
    // glass, and its app's when it has none.
    private fun loadIcon(app: ActivityApp, choice: ActivityChoice?): Drawable? {
        if (choice != null && choice.hasOwnIcon) {
            runCatching { pm.getActivityIcon(ComponentName(app.packageName, choice.className)) }
                .getOrNull()?.let { return icons.render(it) }
        }
        return icons.app(app.packageName, mySerial)
            ?: runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull()
    }

    private fun bindIcon(view: ImageView, app: ActivityApp, choice: ActivityChoice?) {
        val key = if (choice != null && choice.hasOwnIcon) "${app.packageName}/${choice.className}" else app.packageName
        view.tag = key
        iconCache.get(key)?.let {
            view.setImageDrawable(it)
            return
        }
        // Icons decode off the main thread, as the widget sheet's previews
        // do, so scrolling the long list or opening a card doesn't wait on
        // them.
        view.setImageDrawable(null)
        iconLoader.execute {
            // A row scrolled past before its turn needs nothing: a fling
            // queued every row it passed, and the rows on screen waited
            // behind them (E33).
            if (view.tag != key) return@execute
            val icon = loadIcon(app, choice)
            mainHandler.post {
                if (icon != null) iconCache.put(key, icon)
                // The row may show another app by now.
                if (view.tag == key) view.setImageDrawable(icon)
            }
        }
    }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is ActivityRows.Row.App -> TYPE_APP
        is ActivityRows.Row.Activity -> TYPE_ACTIVITY
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_APP) {
            AppHolder(ItemWidgetPickerHeaderBinding.inflate(inflater, parent, false))
        } else {
            ActivityHolder(ItemWidgetPickerShortcutBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is ActivityRows.Row.App -> (holder as AppHolder).bind(row)
            is ActivityRows.Row.Activity -> (holder as ActivityHolder).bind(row)
        }
    }

    inner class AppHolder(private val binding: ItemWidgetPickerHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(row: ActivityRows.Row.App) {
            val count = row.app.activities.size
            binding.headerLabel.text = row.app.label
            binding.headerCount.text =
                binding.root.resources.getQuantityString(R.plurals.activity_count, count, count)
            binding.headerChevron.rotation = if (row.expanded) EXPANDED_CHEVRON else 0f
            bindIcon(binding.headerIcon, row.app, null)
            binding.root.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }?.let(::toggle)
            }
        }
    }

    inner class ActivityHolder(private val binding: ItemWidgetPickerShortcutBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(row: ActivityRows.Row.Activity) {
            binding.shortcutLabel.text = row.choice.label
            binding.shortcutSubtitle.text =
                ActivityCatalog.shortClassName(row.app.packageName, row.choice.className)
            bindIcon(binding.shortcutIcon, row.app, row.choice)
            binding.root.setOnClickListener { onPick(row.app, row.choice) }
        }
    }

    companion object {
        private const val TYPE_APP = 0
        private const val TYPE_ACTIVITY = 1
        private const val EXPANDED_CHEVRON = 180f
        private const val ICON_CACHE_SIZE = 120

        // One background thread for the list's icons, in the order the
        // rows asked for them.
        private val iconLoader: java.util.concurrent.ExecutorService by lazy {
            java.util.concurrent.Executors.newSingleThreadExecutor { task ->
                Thread(task, "activity-icons").apply { isDaemon = true }
            }
        }
        private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    }
}
