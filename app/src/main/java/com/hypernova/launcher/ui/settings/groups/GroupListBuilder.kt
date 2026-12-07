package com.hypernova.launcher.ui.settings.groups

import android.content.Context
import androidx.annotation.StringRes
import com.hypernova.launcher.R
import com.hypernova.launcher.data.DrawerGroup
import com.hypernova.launcher.data.DrawerGroupOrder
import com.hypernova.launcher.data.DrawerGroupType
import com.hypernova.launcher.data.LabelOrder
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.TabFolders
import com.hypernova.launcher.ui.DrawerTabBar
import com.hypernova.launcher.ui.LauncherViewModel

// The Drawer groups page's list from what is stored: the tab bar preview,
// the Tabs card, the Folders card, each with its New row; or, with no group
// yet, what tabs and folders are.
class GroupListBuilder(private val context: Context, private val viewModel: LauncherViewModel) {

    fun rows(): List<GroupListRow> {
        val groups = viewModel.drawerGroups()
        if (groups.isEmpty()) {
            return listOf(
                GroupListRow.Caption(R.string.groups_intro),
                GroupListRow.Empty(DrawerGroupType.TAB),
                GroupListRow.Empty(DrawerGroupType.FOLDER)
            )
        }
        val apps = LabelOrder.sorted(viewModel.visibleApps()) { it.label }
        val tabs = groups.filter { it.type == DrawerGroupType.TAB }
        val folders = groups.filter { it.type == DrawerGroupType.FOLDER }
        val defaultTab = viewModel.state.value.prefs.drawerDefaultTab
        return buildList {
            if (tabs.isNotEmpty()) add(preview(tabs, apps))
            add(header(R.string.group_tabs_header, DrawerGroupType.TAB, groups))
            tabs.forEach { add(row(it, apps, TabFolders.inTab(it, folders).size, it.id == defaultTab)) }
            add(GroupListRow.Add(DrawerGroupType.TAB))
            if (tabs.size > 1) add(GroupListRow.Caption(R.string.group_tab_hint))
            add(header(R.string.group_folders_header, DrawerGroupType.FOLDER, groups))
            folders.forEach { add(row(it, apps, 0, false)) }
            add(GroupListRow.Add(DrawerGroupType.FOLDER))
            if (folders.isNotEmpty()) add(GroupListRow.Caption(R.string.group_folder_hint))
        }
    }

    // "3 tabs · 2 folders", the Drawer groups row's value on the App drawer
    // page; null with no group.
    fun summary(): CharSequence? {
        val groups = viewModel.drawerGroups()
        val tabs = groups.count { it.type == DrawerGroupType.TAB }
        val folders = groups.size - tabs
        val resources = context.resources
        return listOfNotNull(
            tabs.takeIf { it > 0 }?.let { resources.getQuantityString(R.plurals.group_tabs_count, it, it) },
            folders.takeIf { it > 0 }?.let { resources.getQuantityString(R.plurals.group_folders_count, it, it) }
        ).joinToString(SEPARATOR).ifEmpty { null }
    }

    // A card's label, with its Sort A to Z once there are two groups to sort.
    private fun header(@StringRes title: Int, type: DrawerGroupType, groups: List<DrawerGroup>): GroupListRow.Header {
        val sortable = groups.count { it.type == type } > 1
        return GroupListRow.Header(
            title = title,
            sort = type.takeIf { sortable },
            sorted = sortable && DrawerGroupOrder.inNameOrder(groups, type)
        )
    }

    private fun row(group: DrawerGroup, apps: List<LaunchableApp>, folders: Int, isDefault: Boolean) =
        GroupListRow.Group(
            group = group,
            members = apps.filter { viewModel.hiddenKey(it) in group.members },
            folders = folders,
            kept = !viewModel.leavesMainList(group),
            isDefault = isDefault
        )

    // The bar's tabs as the drawer builds them (DrawerController.rebuildTabs):
    // All unless it is hidden, Work while the work tab is on, then the groups.
    private fun preview(tabs: List<DrawerGroup>, apps: List<LaunchableApp>): GroupListRow.Preview {
        val prefs = viewModel.state.value.prefs
        val work = viewModel.workTabActive()
        val builtIn = buildList {
            if (!prefs.drawerHideAllTab) add(com.hypernova.launcher.ui.AllTab.name(context, prefs))
            if (work) add(context.getString(R.string.drawer_work))
        }
        val opensOn = tabs.firstOrNull { it.id == prefs.drawerDefaultTab }
            ?: tabs.first().takeIf { builtIn.isEmpty() }
        val shown = when {
            opensOn != null -> apps.filter { viewModel.hiddenKey(it) in opensOn.members }
            prefs.drawerHideAllTab -> apps.filter { it.work }
            else -> mainList(apps, work)
        }
        return GroupListRow.Preview(
            builtIn = builtIn,
            tabs = tabs.map { it.name },
            tabIds = tabs.map { it.id },
            defaultTab = prefs.drawerDefaultTab,
            apps = shown.take(PREVIEW_APPS),
            barHidden = prefs.drawerTabBar == DrawerTabBar.NONE
        )
    }

    // The All list: without the apps a tab took out of it, and without the
    // work apps while they have a tab of their own.
    private fun mainList(apps: List<LaunchableApp>, work: Boolean): List<LaunchableApp> {
        val isolated = viewModel.isolatedTabKeys()
        return apps.filter { viewModel.hiddenKey(it) !in isolated && !(work && it.work) }
    }

    private companion object {
        const val PREVIEW_APPS = 5
        const val SEPARATOR = " · "
    }
}
