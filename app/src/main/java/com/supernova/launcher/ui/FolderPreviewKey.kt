package com.supernova.launcher.ui

import com.supernova.launcher.data.FolderCover
import com.supernova.launcher.data.ItemType
import com.supernova.launcher.data.NestedFolders

// What a home or dock folder's icon is drawn from beyond the folder itself:
// its members, and for a folder inside it (#369) that folder's own icon and
// members, as the preview draws them. A page or the dock rebinds a folder
// whose key changed.
object FolderPreviewKey {

    fun of(state: LauncherUiState, folderId: String, depth: Int = 0): String {
        // A folder cover (#127) draws one member's icon and name instead.
        val cover = if (depth == 0) FolderCover.key(state.model, folderId) else ""
        return cover + NestedFolders.members(state.model.items, folderId)
            .sortedBy { it.rank }
            .joinToString(",", prefix = "[", postfix = "]") {
                // Any member's own picked icon changes its tile in the
                // preview: a launcher action's picked icon too, which the
                // key missed (B73), not only a shortcut's or an app's Edit.
                "${it.id}:${it.packageName}/${it.className}" +
                    FolderIconDrawable.customIconKey(it) +
                    PausedIcon.mark(state, it) +
                    if (it.itemType == ItemType.FOLDER && depth == 0) of(state, it.id, depth + 1) else ""
            }
    }
}
