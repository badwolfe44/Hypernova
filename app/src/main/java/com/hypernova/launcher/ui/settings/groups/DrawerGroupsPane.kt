package com.hypernova.launcher.ui.settings.groups

import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.hypernova.launcher.R
import com.hypernova.launcher.data.DrawerGroup
import com.hypernova.launcher.data.DrawerGroupCopy
import com.hypernova.launcher.data.DrawerGroupType
import com.hypernova.launcher.databinding.PaneDrawerGroupsBinding
import com.hypernova.launcher.ui.GroupChecklist
import com.hypernova.launcher.ui.ItemIcons
import com.hypernova.launcher.ui.LauncherViewModel
import com.hypernova.launcher.ui.followLauncherAnimations

// The Drawer groups page: the tabs and folders in two cards under a preview
// of the tab bar, each group opening on a page of its own. It stands in for
// the settings list inside SettingsActivity, which keeps the toolbar, Back
// and the page's place in the settings; this holds everything under them.
//
// Nothing here keeps a copy of a group. Every edit is written at once and
// the page is drawn again from what was stored (refresh, on each state the
// activity collects), so it cannot drift from the drawer.
class DrawerGroupsPane(
    private val activity: AppCompatActivity,
    private val container: ViewGroup,
    private val viewModel: LauncherViewModel,
    private val itemIcons: ItemIcons,
    // The toolbar's title follows the page: a group's name on its own page.
    private val onTitleChanged: () -> Unit,
    // A group's icon: a drawer folder's Edit sheet, or a tab's icon picker.
    // The folder sheet can rename the folder too; the page follows the
    // name from the state.
    private val editFolderIcon: (DrawerGroup) -> Unit
) : GroupListAdapter.Listener {

    private val binding = PaneDrawerGroupsBinding.inflate(activity.layoutInflater, container, true)
    private val icons = GroupIcons(activity, viewModel, itemIcons)
    private val builder = GroupListBuilder(activity, viewModel)
    private val adapter = GroupListAdapter(icons, this)
    private val cards = GroupsCardDecoration(activity, adapter)
    private val editPage = GroupEditPage(binding.groupEdit, viewModel, icons, editActions())

    // A drag holds the list: a state arriving mid-drag would put the rows
    // back under the finger.
    private var dragging = false
    private val touchHelper = ItemTouchHelper(
        GroupReorder(adapter, onDragging = { dragging = it }) { moved -> if (moved) dropped() else refresh() }
    )

    // The group whose page is open (null: the list), by its id.
    var editing: String? = null
        private set

    // The open group's name, for the toolbar: a rename shows at once, before
    // the state has it.
    var title: String? = null
        private set

    // A new group's id, that the state has yet to show: the page waits for
    // it rather than taking the group for deleted.
    private var awaiting: String? = null

    // A new group opens on its Select apps, once.
    private var pickAppsFor: String? = null

    var cardColor: Int = 0
        set(value) {
            field = value
            cards.cardColor = value
            adapter.cardColor = value
            editPage.cardColor = value
            binding.groupsList.invalidateItemDecorations()
        }

    init {
        binding.groupsList.layoutManager = LinearLayoutManager(activity)
        binding.groupsList.adapter = adapter
        binding.groupsList.addItemDecoration(cards)
        touchHelper.attachToRecyclerView(binding.groupsList)
    }

    // On the page, or off it. A group's page restored after a recreate comes
    // back by its id.
    fun show(visible: Boolean, group: String? = editing) {
        container.isVisible = visible
        if (!visible) return
        editing = group
        refresh()
    }

    fun refresh() {
        if (!container.isVisible || dragging) return
        binding.groupsList.followLauncherAnimations(viewModel.state.value.prefs)
        val id = editing
        val group = id?.let { wanted -> viewModel.drawerGroups().firstOrNull { it.id == wanted } }
        val onGroup = binding.groupEdit.root.isVisible
        when {
            group != null -> showGroup(group)
            id != null && id == awaiting -> if (!onGroup) adapter.submit(builder.rows())
            else -> {
                // On the list, or the open group was deleted.
                editing = null
                title = null
                binding.groupEdit.root.isVisible = false
                binding.groupsList.isVisible = true
                adapter.submit(builder.rows())
                if (onGroup) onTitleChanged()
            }
        }
    }

    private fun showGroup(group: DrawerGroup) {
        awaiting = null
        if (!binding.groupEdit.root.isVisible) {
            binding.groupEdit.root.scrollTo(0, 0)
            binding.groupEdit.root.isVisible = true
            binding.groupsList.isVisible = false
            // The page, not its name field, has focus as it opens.
            binding.groupEdit.groupEditContent.requestFocus()
        }
        editPage.bind(group)
        // A name still being typed stays the title until it is saved.
        if (!editPage.typing()) title = group.name
        onTitleChanged()
        if (pickAppsFor == group.id) {
            pickAppsFor = null
            selectApps(group)
        }
    }

    // Back from a group's page to the list, its typed name saved on the
    // way; false on the list, which Back leaves as any settings page.
    fun handleBack(): Boolean {
        if (editing == null) return false
        editPage.commitName()
        activity.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(binding.root.windowToken, 0)
        editing = null
        title = null
        awaiting = null
        refresh()
        return true
    }

    override fun open(group: DrawerGroup) {
        editing = group.id
        title = group.name
        refresh()
    }

    override fun add(type: DrawerGroupType) {
        NewGroupSheet.show(activity, viewModel, type) { created ->
            editing = created.id
            title = created.name
            awaiting = created.id
            pickAppsFor = created.id
            refresh()
        }
    }

    // Both cards' order stored, and a group dragged onto the other card
    // turned into a tab or a folder there (#267).
    private fun dropped() =
        viewModel.arrangeGroups(adapter.ids(DrawerGroupType.TAB), adapter.ids(DrawerGroupType.FOLDER))

    override fun startDrag(holder: RecyclerView.ViewHolder) = touchHelper.startDrag(holder)

    override fun step(group: DrawerGroup, delta: Int) = viewModel.moveGroup(group.id, delta)

    private fun editActions() = GroupEditPage.Actions(
        renamed = ::followRename,
        selectApps = ::selectApps,
        editIcon = editFolderIcon,
        duplicate = ::duplicate,
        delete = ::delete
    )

    // A copy under the first free "<name> copy" name, opened on its own page
    // to be renamed or changed; Undo deletes it again. The name is cut to
    // fit the name field, "copy" and its number kept whole.
    private fun duplicate(group: DrawerGroup) {
        val max = activity.resources.getInteger(R.integer.label_max_length)
        val name = DrawerGroupCopy.name(viewModel.drawerGroups().map { it.name }) { number ->
            DrawerGroupCopy.fitted(group.name, max) { base ->
                if (number == 1) {
                    activity.getString(R.string.group_copy_name, base)
                } else {
                    activity.getString(R.string.group_copy_name_numbered, base, number)
                }
            }
        }
        val copy = viewModel.duplicateGroup(group, name)
        editing = copy.id
        title = copy.name
        awaiting = copy.id
        refresh()
        onTitleChanged()
        // Its name, at the top, is what to change first.
        binding.groupEdit.root.smoothScrollTo(0, 0)
        Snackbar.make(container, activity.getString(R.string.group_duplicated, copy.name), Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { viewModel.removeGroup(copy) }
            .show()
    }

    // One card's groups by name, with Undo: their order as it stood goes
    // with the snackbar.
    override fun sort(type: DrawerGroupType) {
        val before = viewModel.drawerGroups().filter { it.type == type }.map { it.id }
        viewModel.sortGroupsByName(type)
        val done = if (type == DrawerGroupType.TAB) R.string.group_tabs_sorted else R.string.group_folders_sorted
        Snackbar.make(container, done, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { viewModel.setGroupOrder(type, before) }
            .show()
    }

    // The open group goes by a new name, which the state has yet to show.
    private fun followRename(name: String) {
        if (editing == null) return
        title = name
        onTitleChanged()
    }

    // Its name can be typed over in the checklist's title, too.
    private fun selectApps(group: DrawerGroup) =
        GroupChecklist(activity, viewModel, itemIcons).show(group, viewModel.visibleApps())

    // Deleted at once, with Undo: the list as it stood goes with the
    // snackbar, to bring the group and its place in its tabs back.
    private fun delete(group: DrawerGroup) {
        val before = viewModel.drawerGroups()
        viewModel.removeGroup(group)
        editing = null
        title = null
        awaiting = null
        refresh()
        Snackbar.make(container, activity.getString(R.string.group_deleted, group.name), Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { viewModel.restoreGroup(before, group.id) }
            .show()
    }
}
