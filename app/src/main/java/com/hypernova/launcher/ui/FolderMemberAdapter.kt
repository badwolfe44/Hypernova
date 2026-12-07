package com.hypernova.launcher.ui

import android.annotation.SuppressLint
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.hypernova.launcher.R
import com.hypernova.launcher.data.AppCatalog
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.databinding.ItemIconBinding

class FolderMemberAdapter(
    private val appCatalog: AppCatalog,
    private val showLabels: Boolean,
    private val labelPrefs: LauncherPrefs? = null,
    // folderIconScale (or iconScale when folderMatchDesktop), resolved by the
    // caller like the drawer's scale. FolderPopup widens its cells with it.
    val iconScale: Float = 1f,
    private val onClick: (LauncherItem) -> Unit,
    private val onLongPress: (View, LauncherItem) -> Unit
) : RecyclerView.Adapter<FolderMemberAdapter.MemberViewHolder>() {

    private val items = mutableListOf<LauncherItem>()

    // The host's notification badge, as on the home screen and in the
    // drawer; set before the first bind.
    var decorateIcon: (Drawable?, LauncherItem) -> Drawable? = { icon, _ -> icon }

    // A member shortcut's own stored picture, as the home screen draws it;
    // null falls back to its app's icon. Set before the first bind.
    var shortcutIcon: (LauncherItem) -> Drawable? = { null }

    // Tile width in px, set by FolderPopup from the grid width and column
    // count. A fixed width (not match_parent) keeps horizontal paging at
    // `columns` tiles per page; 0 falls back to match_parent.
    var cellWidthPx: Int = 0

    // A home or dock folder's member swipes (#224): the host attaches its
    // icon-swipe listener to each tile it binds. Unset elsewhere (drawer
    // folders, the private space), where tiles have no swipes.
    var attachSwipe: ((View, LauncherItem) -> Unit)? = null

    // A folder whose order can change (home, dock and drawer folders): each
    // tile offers Move earlier and Move later to a screen reader or a
    // switch, the reorder a drag does (#76). Handed the members' new order
    // of ids. Unset (the private space), the tiles offer neither. canReorder
    // is asked each time, so a desktop locked while the card is open counts.
    var onReordered: ((List<String>) -> Unit)? = null
    var canReorder: () -> Boolean = { true }

    // Rebinds the members in place (a badge moved), keeping the list.
    fun refreshIcons() = notifyItemRangeChanged(0, itemCount)

    fun submit(list: List<LauncherItem>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    // The member being moved inside the folder (FolderReorderDrag): its tile
    // is the empty place the picture will settle into, whichever view
    // happens to hold it.
    var hiddenItemId: String? = null

    val members: List<LauncherItem> get() = items.toList()

    fun positionOf(itemId: String): Int = items.indexOfFirst { it.id == itemId }

    // One member to a new place; the others shift toward the gap, animated.
    fun move(from: Int, to: Int) {
        val reordered = FolderReorderMath.moved(items, from, to)
        if (reordered === items) return
        items.clear()
        items.addAll(reordered)
        notifyItemMoved(from, to)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MemberViewHolder {
        val binding = ItemIconBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        // Fill the grid cell so the tile centres in it; the shared item_icon
        // layout wraps its content for the workspace and dock.
        binding.root.layoutParams = binding.root.layoutParams.apply {
            width = if (cellWidthPx > 0) cellWidthPx else ViewGroup.LayoutParams.MATCH_PARENT
        }
        // The grid stretches every tile in a row to the tallest one, and
        // item_icon centres its content: a one-line label's icon sat lower
        // than a two-line neighbour's (#346). Icons share the row's top and
        // labels hang below them, as in the dock.
        binding.root.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        return MemberViewHolder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: MemberViewHolder, position: Int) {
        holder.bind(items[position])
    }

    inner class MemberViewHolder(private val binding: ItemIconBinding) : RecyclerView.ViewHolder(binding.root) {
        // The box item_icon declares, before a bind has sized it.
        private val baseIconPx = binding.icon.layoutParams.width

        // Only clears a recycled tile's touch listener; the swipe listener
        // attachSwipe sets leaves clicks to the click listener.
        @SuppressLint("ClickableViewAccessibility")
        fun bind(item: LauncherItem) {
            binding.root.alpha = if (item.id == hiddenItemId) 0f else 1f
            IconPress.apply(binding.root, binding.icon, labelPrefs)
            // An app's own name and hidden label, from its Edit here; a
            // folder's hidden label leaves its line blank (shownLabel).
            val own = item.appEdit
            val label = own?.customLabel ?: item.label
            binding.label.text = own?.customLabel ?: item.shownLabel
            labelPrefs?.let { LabelStyler.apply(binding.label, it, onWallpaper = false, context = LabelContext.FOLDER) }
            binding.label.visibility = if (showLabels && own?.hideLabel != true) View.VISIBLE else View.GONE
            // A placeholder (#103) says its app is not installed; a folder
            // has words even when its name is blank.
            val context = binding.root.context
            binding.root.contentDescription = when {
                item.placeholder -> context.getString(R.string.placeholder_desc, label)
                item.itemType == ItemType.FOLDER -> context.shownFolderName(label)
                else -> label
            }
            binding.icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            // Sized, not scaled, as on the desktop: scaleX/scaleY drew a big
            // icon out past its box, where the tile's padding cut it square
            // and the label, drawn after it, covered its bottom. The tile now
            // measures what it draws, so the label sits below the icon. The
            // box stays inside the tile, so more columns than the icons fit
            // shrink them instead of clipping them.
            var box = (baseIconPx * iconScale).toInt()
            val room = cellWidthPx - binding.root.paddingLeft - binding.root.paddingRight
            if (cellWidthPx > 0 && room > 0) box = box.coerceAtMost(room)
            binding.icon.updateLayoutParams { width = box; height = box }
            val app = item.packageName?.let { pkg ->
                item.className?.let { cls -> LaunchableApp(pkg, cls, item.label, item.userSerial) }
            }
            binding.icon.setImageDrawable(
                (shortcutIcon(item) ?: app?.let { appCatalog.iconFor(it, item.appEdit) })
                    ?.let { decorateIcon(it, item) }
                    ?: binding.root.context.getDrawable(com.hypernova.launcher.R.drawable.ic_folder)
            )
            binding.icon.foreground = swipeMark(item)
            binding.root.setOnClickListener { onClick(item) }
            binding.root.setOnLongClickListener {
                onLongPress(it, item)
                true
            }
            // A recycled tile drops the last member's swipe first.
            binding.root.setOnTouchListener(null)
            bindMoveActions(item)
            attachSwipe?.invoke(binding.root, item)
        }

        // Move earlier / Move later, offered by where the member stands
        // when asked: a drag moves tiles without binding them again. Set
        // before the swipe actions, which keep the delegate set here.
        private fun bindMoveActions(item: LauncherItem) {
            val reordered = onReordered ?: return
            ViewCompat.setAccessibilityDelegate(binding.root, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    if (!canReorder()) return
                    MOVES.forEach { (action, step, label) ->
                        if (target(item, step) >= 0) {
                            info.addAction(AccessibilityActionCompat(action, host.context.getString(label)))
                        }
                    }
                }

                override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                    val step = MOVES.firstOrNull { it.first == action }?.second
                        ?: return super.performAccessibilityAction(host, action, args)
                    val from = positionOf(item.id)
                    val to = target(item, step)
                    if (!canReorder() || to < 0) return false
                    move(from, to)
                    reordered(members.map { it.id })
                    host.announceForAccessibility(host.context.getString(R.string.a11y_moved))
                    return true
                }
            })
        }

        private fun target(item: LauncherItem, step: Int): Int =
            FolderReorderMath.stepped(positionOf(item.id), step, itemCount)

        // The same mark a home icon with a swipe shows, in the folder's
        // label color. A swipe-to-open folder inside has a swipe too.
        private fun swipeMark(item: LauncherItem): Drawable? {
            val swipes = item.swipeAction != null || item.swipeActionDown != null ||
                (item.itemType == ItemType.FOLDER && item.swipeToOpen)
            if (!swipes || attachSwipe == null || labelPrefs?.iconSwipeIndicator == false) return null
            return SwipeIndicatorDrawable(binding.root.resources.displayMetrics.density, binding.label.currentTextColor)
        }
    }

    private companion object {
        // Each move's action id, its step in the order, and its name.
        val MOVES = listOf(
            Triple(R.id.a11y_move_earlier, -1, R.string.a11y_move_earlier),
            Triple(R.id.a11y_move_later, 1, R.string.a11y_move_later)
        )
    }
}
