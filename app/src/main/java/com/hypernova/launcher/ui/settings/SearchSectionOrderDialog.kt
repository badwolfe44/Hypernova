package com.hypernova.launcher.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.databinding.ItemSearchSectionBinding
import com.hypernova.launcher.search.SearchSection
import com.hypernova.launcher.ui.dp
import com.hypernova.launcher.ui.showTracked

// Result order (#73): the search results' groups in a list, dragged into
// the order wanted by a handle or a hold, or moved with Move up and Move
// down (TalkBack, Switch Access, keyboards). OK stores it; Reset puts the
// order the list always had back.
//
// start: the order the list opens with, the stored one or the unsaved one a
// recreate closed; onChange hears the order after every move, so the screen
// can keep it for that (B126).
object SearchSectionOrderDialog {

    fun show(
        context: Context,
        start: List<SearchSection>,
        onChange: (List<SearchSection>) -> Unit,
        onSave: (String) -> Unit
    ): AlertDialog {
        val order = start.toMutableList()
        val list = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            setPadding(0, dp(8), 0, 0)
            clipToPadding = false
            // A row rebound for its new place keeps its view: a change
            // crossfade would swap in a new one, and TalkBack's focus would
            // go with the old after every Move up or Move down.
            (itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        }
        val adapter = SectionAdapter(order) { onChange(order.toList()) }
        val touch = ItemTouchHelper(Reorder(adapter))
        adapter.startDrag = touch::startDrag
        list.adapter = adapter
        touch.attachToRecyclerView(list)

        // Tracked, so it goes with its screen rather than leak (B126).
        return MaterialAlertDialogBuilder(context)
            .setTitle(R.string.search_section_order)
            .setView(list)
            .setPositiveButton(R.string.ok) { _, _ -> onSave(SearchSection.encode(order)) }
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.reset) { _, _ -> onSave("") }
            .showTracked()
    }

    private class Holder(val binding: ItemSearchSectionBinding) : RecyclerView.ViewHolder(binding.root) {
        var moveActions: List<Int> = emptyList()
    }

    private class SectionAdapter(
        val order: MutableList<SearchSection>,
        val changed: () -> Unit
    ) : RecyclerView.Adapter<Holder>() {

        var startDrag: (RecyclerView.ViewHolder) -> Unit = {}

        override fun getItemCount(): Int = order.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemSearchSectionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        @SuppressLint("ClickableViewAccessibility")
        override fun onBindViewHolder(holder: Holder, position: Int) {
            val binding = holder.binding
            binding.sectionName.setText(EnumLabels.of(order[position]))
            binding.sectionHandle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) startDrag(holder)
                false
            }
            holder.moveActions.forEach { ViewCompat.removeAccessibilityAction(binding.root, it) }
            val resources = binding.root.resources
            holder.moveActions = listOf(R.string.move_up to -1, R.string.move_down to 1).mapNotNull { (label, delta) ->
                if (position + delta !in order.indices) return@mapNotNull null
                ViewCompat.addAccessibilityAction(binding.root, resources.getString(label)) { view, _ ->
                    val from = holder.bindingAdapterPosition
                    val moved = SearchSection.step(order, from, delta)
                    if (moved == order) return@addAccessibilityAction false
                    order.clear()
                    order.addAll(moved)
                    notifyItemMoved(from, from + delta)
                    // Both rows' actions change with their places.
                    notifyItemRangeChanged(minOf(from, from + delta), 2)
                    changed()
                    com.hypernova.launcher.ui.LegacyApis.announce(view, resources.getString(label))
                    true
                }
            }
        }

        fun move(from: Int, to: Int) {
            order.add(to, order.removeAt(from))
            notifyItemMoved(from, to)
            changed()
        }
    }

    // Up and down by a hold or the handle; the row lifts while it is held.
    private class Reorder(private val adapter: SectionAdapter) : ItemTouchHelper.Callback() {

        override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int =
            makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder
        ): Boolean {
            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from < 0 || to < 0) return false
            adapter.move(from, to)
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                viewHolder.itemView.setBackgroundResource(R.drawable.bg_group_lifted)
            }
        }

        override fun onChildDraw(
            c: Canvas,
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            dX: Float,
            dY: Float,
            actionState: Int,
            isCurrentlyActive: Boolean
        ) {
            super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            if (isCurrentlyActive) viewHolder.itemView.elevation = recyclerView.dp(LIFT_DP).toFloat()
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.background = null
            viewHolder.itemView.elevation = 0f
            // The Move up and Move down actions follow the new places.
            recyclerView.post { adapter.notifyItemRangeChanged(0, adapter.itemCount) }
        }

        private companion object {
            const val LIFT_DP = 8
        }
    }
}
