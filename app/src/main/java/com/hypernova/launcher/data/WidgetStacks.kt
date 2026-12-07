package com.hypernova.launcher.data

// Widget stacks (#130): several widgets share one spot on the home screen and
// a vertical swipe on it changes which one shows. A stack is one widget item:
// the widget showing is the item's own (appWidgetId, widgetProvider, label,
// userSerial, widgetColors), so everything that reads a placed widget reads
// the one in view, and the others wait in LauncherItem.stackWidgets, each
// with its own host id, bound and listening. stackIndex is where the one
// showing sits in the stack's order. A widget saved before stacks has none
// and is a stack of one. Pure, for tests.
object WidgetStacks {

    fun isStack(item: LauncherItem): Boolean =
        item.itemType == ItemType.WIDGET && item.stackWidgets.isNotEmpty()

    // How many widgets share the spot: 1 for a plain widget.
    fun size(item: LauncherItem): Int = if (item.itemType == ItemType.WIDGET) item.stackWidgets.size + 1 else 1

    // The place of the widget showing, from 0, whatever was stored.
    fun position(item: LauncherItem): Int = item.stackIndex.coerceIn(0, item.stackWidgets.size)

    // The widget showing, as a member of the stack.
    fun shownMember(item: LauncherItem): StackedWidget = StackedWidget(
        appWidgetId = item.appWidgetId,
        widgetProvider = item.widgetProvider,
        label = item.label,
        userSerial = item.userSerial,
        widgetColors = item.widgetColors
    )

    // Every widget of the stack in its order, the one showing included.
    fun members(item: LauncherItem): List<StackedWidget> {
        val at = position(item)
        return item.stackWidgets.take(at) + shownMember(item) + item.stackWidgets.drop(at)
    }

    // The item holding these widgets in this order, `shown` the one in view.
    // One widget left is a plain widget again.
    fun withMembers(item: LauncherItem, members: List<StackedWidget>, shown: Int): LauncherItem {
        if (members.isEmpty()) return item
        val at = shown.coerceIn(0, members.lastIndex)
        val showing = members[at]
        return item.copy(
            appWidgetId = showing.appWidgetId,
            widgetProvider = showing.widgetProvider,
            label = showing.label,
            userSerial = showing.userSerial,
            widgetColors = showing.widgetColors,
            stackWidgets = members.filterIndexed { i, _ -> i != at },
            stackIndex = if (members.size > 1) at else 0
        )
    }

    // The stack showing the widget at `index` of its order.
    fun showing(item: LauncherItem, index: Int): LauncherItem {
        if (!isStack(item) || index !in 0 until size(item) || index == position(item)) return item
        return withMembers(item, members(item), index)
    }

    // The next (+1) or previous (-1) widget, round from the last to the first.
    fun stepped(item: LauncherItem, delta: Int): LauncherItem {
        val count = size(item)
        if (!isStack(item) || count < 2) return item
        return showing(item, Math.floorMod(position(item) + delta, count))
    }

    // A widget joins the stack at its end, and shows.
    fun added(item: LauncherItem, member: StackedWidget): LauncherItem {
        if (item.itemType != ItemType.WIDGET) return item
        val all = members(item) + member
        return withMembers(item, all, all.lastIndex)
    }

    // `dragged`'s widgets join `target`'s stack after its own, and the one
    // dragged keeps showing.
    fun merged(target: LauncherItem, dragged: LauncherItem): LauncherItem =
        withMembers(target, members(target) + members(dragged), size(target) + position(dragged))

    // A widget of the stack moved from one place in its order to another;
    // the one showing stays in view.
    fun moved(item: LauncherItem, from: Int, to: Int): LauncherItem {
        val list = members(item).toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return item
        val shown = position(item)
        list.add(to, list.removeAt(from))
        val nowShown = when {
            shown == from -> to
            from < shown && to >= shown -> shown - 1
            from > shown && to <= shown -> shown + 1
            else -> shown
        }
        return withMembers(item, list, nowShown)
    }

    // The stack without the widget at `index`, and that widget, for its host
    // id to be given back. A removed widget that was showing hands over to
    // the one after it (or before, at the end). Null for no stack.
    fun removed(item: LauncherItem, index: Int): Pair<LauncherItem, StackedWidget>? {
        val list = members(item)
        if (!isStack(item) || index !in list.indices) return null
        val shown = position(item)
        val rest = list.filterIndexed { i, _ -> i != index }
        val nowShown = when {
            index < shown -> shown - 1
            index == shown -> shown.coerceAtMost(rest.lastIndex)
            else -> shown
        }
        return withMembers(item, rest, nowShown) to list[index]
    }

    // Every host id the stack holds, the one showing included.
    fun ids(item: LauncherItem): List<Int> =
        if (item.itemType == ItemType.WIDGET) members(item).mapNotNull { it.appWidgetId } else emptyList()

    // The host ids of every widget waiting in a stack, out of view. With the
    // items' own ids, what the layout holds.
    fun waitingIds(model: LauncherModel): List<Int> =
        model.items.flatMap { item -> item.stackWidgets.mapNotNull { it.appWidgetId } }

    // What the page's rebind follows: the place shown, the stack's size and
    // the widgets waiting.
    fun key(item: LauncherItem): String =
        if (!isStack(item)) "" else "${position(item)}/${item.stackWidgets.joinToString(",") { "${it.appWidgetId}" }}"

    // The placed widget on `page` that a widget dropped on `rect` stacks
    // onto: one exactly there, so of the same size, other than the widget
    // itself.
    fun dropTarget(
        model: LauncherModel,
        page: Int,
        rect: WorkspaceGeometry.CellRect,
        cols: Int,
        rows: Int,
        excludeId: String?
    ): LauncherItem? = model.items.lastOrNull {
        it.itemType == ItemType.WIDGET && it.container == ContainerType.WORKSPACE && it.page == page &&
            it.id != excludeId && WorkspaceGeometry.itemRect(it, cols, rows) == rect
    }

    // The layout with `draggedId`'s widgets stacked onto `targetId`'s, and the
    // dragged item gone. Unchanged unless both are placed home screen widgets.
    fun mergedModel(model: LauncherModel, targetId: String, draggedId: String): LauncherModel {
        if (targetId == draggedId) return model
        val target = model.items.firstOrNull { it.id == targetId && placed(it) } ?: return model
        val dragged = model.items.firstOrNull { it.id == draggedId && placed(it) } ?: return model
        val stacked = merged(target, dragged)
        return model.copy(
            items = model.items.mapNotNull {
                when (it.id) {
                    draggedId -> null
                    targetId -> stacked
                    else -> it
                }
            }
        )
    }

    // Unstack: the widget showing stays where the stack was, and each of the
    // others becomes a widget of its own the same size, at the first free
    // spot from the stack's page on (a new page after the last when none
    // has room). Any that find no room at all stay stacked with it.
    fun unstackedModel(
        model: LauncherModel,
        itemId: String,
        cols: Int,
        rows: Int,
        newId: () -> String
    ): LauncherModel {
        val item = model.items.firstOrNull { it.id == itemId && placed(it) && isStack(it) } ?: return model
        val single = item.copy(stackWidgets = emptyList(), stackIndex = 0)
        val (spanX, spanY) = WorkspaceGeometry.wholeSpans(WorkspaceGeometry.itemRect(item, cols, rows))
        var next = model.copy(items = model.items.map { if (it.id == itemId) single else it })
        val left = mutableListOf<StackedWidget>()
        item.stackWidgets.forEach { member ->
            val spot = WorkspaceGeometry.firstRoomFrom(next, item.page, spanX, spanY, cols, rows)
            if (spot == null) {
                left += member
            } else {
                val widget = LauncherItem(
                    id = newId(),
                    itemType = ItemType.WIDGET,
                    container = ContainerType.WORKSPACE,
                    page = spot.page,
                    cellX = spot.cellX,
                    cellY = spot.cellY,
                    spanX = spanX,
                    spanY = spanY,
                    appWidgetId = member.appWidgetId,
                    widgetProvider = member.widgetProvider,
                    label = member.label,
                    userSerial = member.userSerial,
                    widgetColors = member.widgetColors,
                    widgetPadding = item.widgetPadding
                )
                next = next.copy(items = next.items + widget)
            }
        }
        if (left.isEmpty()) return next
        val kept = withMembers(single, listOf(shownMember(single)) + left, 0)
        return next.copy(items = next.items.map { if (it.id == itemId) kept else it })
    }

    // The stack without the widgets `gone` matches (an uninstalled app's),
    // the one showing handing over as a removal does. Null when none is
    // left, and the item itself when nothing matched.
    fun without(item: LauncherItem, gone: (StackedWidget) -> Boolean): LauncherItem? {
        val list = members(item)
        if (list.none(gone)) return item
        val shown = position(item)
        val rest = list.filterNot(gone)
        if (rest.isEmpty()) return null
        // The first widget kept from the one showing on, else the last.
        val nowShown = list.indices.drop(shown).firstOrNull { !gone(list[it]) }
            ?.let { at -> list.take(at).count { !gone(it) } }
            ?: rest.lastIndex
        return withMembers(item, rest, nowShown)
    }

    private fun placed(item: LauncherItem): Boolean =
        item.itemType == ItemType.WIDGET && item.container == ContainerType.WORKSPACE
}
