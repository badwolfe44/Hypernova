package com.hypernova.launcher.ui

import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.data.StackedWidget
import com.hypernova.launcher.data.WidgetStacks

// Edit stack (#130): a stack's widgets in its order, the one showing marked.
// A widget's row offers Show, Move up, Move down and Remove from stack;
// Unstack gives each widget a spot of its own. After a change the list comes
// back as it now is, until it is closed.
object WidgetStackDialog {

    interface Actions {
        fun show(itemId: String, index: Int)
        fun move(itemId: String, from: Int, to: Int)

        // The widget goes, and its host id is given back.
        fun remove(itemId: String, index: Int)
        fun unstack(itemId: String)
    }

    fun show(context: Context, item: LauncherItem, actions: Actions) {
        if (!WidgetStacks.isStack(item)) return
        val members = WidgetStacks.members(item)
        val shown = WidgetStacks.position(item)
        val rows = members.mapIndexed { i, member ->
            val name = nameOf(context, member)
            if (i == shown) context.getString(R.string.widget_stack_showing, name) else name
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.widget_stack_edit)
            .setItems(rows.toTypedArray()) { _, which -> showWidget(context, item, which, actions) }
            .setNeutralButton(R.string.widget_stack_unstack) { _, _ -> actions.unstack(item.id) }
            .setNegativeButton(R.string.widget_stack_close, null)
            .showTracked()
    }

    // One widget's choices; each comes back to the list as it now is.
    private fun showWidget(context: Context, item: LauncherItem, index: Int, actions: Actions) {
        val members = WidgetStacks.members(item)
        val member = members.getOrNull(index) ?: return
        val choices = buildList<Pair<Int, () -> Unit>> {
            if (index != WidgetStacks.position(item)) {
                add(R.string.widget_stack_show to {
                    actions.show(item.id, index)
                    show(context, WidgetStacks.showing(item, index), actions)
                })
            }
            if (index > 0) {
                add(R.string.move_up to {
                    actions.move(item.id, index, index - 1)
                    show(context, WidgetStacks.moved(item, index, index - 1), actions)
                })
            }
            if (index < members.lastIndex) {
                add(R.string.move_down to {
                    actions.move(item.id, index, index + 1)
                    show(context, WidgetStacks.moved(item, index, index + 1), actions)
                })
            }
            add(R.string.widget_stack_remove to { confirmRemove(context, item, index, actions) })
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(nameOf(context, member))
            .setItems(choices.map { context.getString(it.first) }.toTypedArray()) { _, which -> choices[which].second() }
            .setNegativeButton(R.string.cancel) { _, _ -> show(context, item, actions) }
            .showTracked()
    }

    // A widget taken out is gone, its setup with it, so it is asked first.
    private fun confirmRemove(context: Context, item: LauncherItem, index: Int, actions: Actions) {
        val member = WidgetStacks.members(item).getOrNull(index) ?: return
        MaterialAlertDialogBuilder(context)
            .setMessage(context.getString(R.string.widget_stack_remove_confirm, nameOf(context, member)))
            .setPositiveButton(R.string.remove) { _, _ ->
                actions.remove(item.id, index)
                WidgetStacks.removed(item, index)?.first?.let { show(context, it, actions) }
            }
            .setNegativeButton(R.string.cancel) { _, _ -> show(context, item, actions) }
            .showTracked()
    }

    private fun nameOf(context: Context, member: StackedWidget): String =
        member.label.ifBlank { context.getString(R.string.widget) }
}
