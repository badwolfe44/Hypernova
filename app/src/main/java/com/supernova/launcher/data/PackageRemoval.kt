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
        val removed = current.items.filter { item ->
            when (item.itemType) {
                ItemType.APP,
                ItemType.SHORTCUT -> item.packageName == packageName && item.userSerial == userSerial
                // A widget goes with its own profile's copy of the app: the
                // work copy going takes the work widgets and leaves the
                // personal ones (B26). Widgets saved before their profile
                // was kept say 0, which is the launcher's own user.
                ItemType.WIDGET -> item.widgetProvider?.substringBefore('/') == packageName &&
                    (item.userSerial == userSerial || (item.userSerial == 0L && userSerial == ownUserSerial))
                ItemType.FOLDER -> false
            }
        }
        // With no icon of it anywhere its overrides stay, as they always
        // have, but a pop-up widget it had (#129) goes: the system has
        // dropped the widget, and the id is given back.
        if (removed.isEmpty()) return withoutPopupWidgets(current, "$userSerial/$packageName/")
        val removedIds = removed.mapTo(HashSet()) { it.id }
        val touchedFolders = removed.mapNotNullTo(LinkedHashSet()) { it.folderId }

        var next = current.copy(
            items = current.items.filterNot { it.id in removedIds },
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
