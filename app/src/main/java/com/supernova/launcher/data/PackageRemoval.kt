package com.supernova.launcher.data

// An uninstalled app's items go. A folder that lost members to it
// gives way as one an app was dragged out of does: one app left
// takes its place, none and it goes. Only a real uninstall comes
// here - an update or an app out of reach for a while never does.
internal object PackageRemoval {
    fun applied(
        current: LauncherModel,
        packageName: String,
        userSerial: Long,
        ownUserSerial: Long
    ): LauncherModel {
        // A widget goes with its own profile's copy of the app: the work
        // copy going takes the work widgets and leaves the personal ones
        // (B26). Widgets saved before their profile was kept say 0, which
        // is the launcher's own user.
        fun goneWidget(widget: StackedWidget) = widget.widgetProvider?.substringBefore('/') == packageName &&
            (widget.userSerial == userSerial || (widget.userSerial == 0L && userSerial == ownUserSerial))
        // A stack (#130) loses only the app's widgets, and goes once none
        // of its widgets is left.
        val unstacked = current.items.associate { item ->
            item.id to if (WidgetStacks.isStack(item)) WidgetStacks.without(item, ::goneWidget) else item
        }
        val removed = current.items.filter { item ->
            when (item.itemType) {
                ItemType.APP,
                ItemType.SHORTCUT -> item.packageName == packageName && item.userSerial == userSerial
                ItemType.WIDGET -> if (WidgetStacks.isStack(item)) {
                    unstacked[item.id] == null
                } else {
                    goneWidget(WidgetStacks.shownMember(item))
                }
                ItemType.FOLDER -> false
            }
        }
        // With no icon of it anywhere its overrides stay, as they always
        // have, but a pop-up widget it had (#129) goes: the system has
        // dropped the widget, and the id is given back.
        if (removed.isEmpty()) {
            val thinned = current.items.any { unstacked[it.id] !== it }
            val kept = if (thinned) current.copy(items = current.items.map { unstacked[it.id] ?: it }) else current
            return withoutPopupWidgets(kept, "$userSerial/$packageName/")
        }
        val removedIds = removed.mapTo(HashSet()) { it.id }
        val touchedFolders = removed.mapNotNullTo(LinkedHashSet()) { it.folderId }

        var next = current.copy(
            items = current.items.filterNot { it.id in removedIds }.map { unstacked[it.id] ?: it },
            // Overrides for the removed app would otherwise accrete forever.
            appOverrides = current.appOverrides.filterKeys {
                !it.startsWith("$userSerial/$packageName/")
            }
        )
        // Innermost first: a folder inside another that gives way changes
        // what the outer one holds (#369).
        touchedFolders.sortedByDescending { NestedFolders.holders(next.items, it).size }
            .forEach { next = LauncherRepository.withSparseFolderDissolved(next, it) }
        // Any other folder found empty goes too, as it always has, and so
        // does one that held nothing but such folders.
        return next.copy(items = NestedFolders.withEmptyFoldersRemoved(next.items))
    }

    private fun withoutPopupWidgets(current: LauncherModel, keyPrefix: String): LauncherModel {
        val held = current.appOverrides.filter { (key, edit) ->
            key.startsWith(keyPrefix) && (edit.popupWidgetProvider != null || edit.popupWidgetId != null)
        }
        if (held.isEmpty()) return current
        val cleared = held.mapValues { it.value.withoutPopupWidget() }
        return current.copy(
            appOverrides = (current.appOverrides + cleared).filter { (key, edit) -> key !in held || !edit.isEmpty() }
        )
    }
}
