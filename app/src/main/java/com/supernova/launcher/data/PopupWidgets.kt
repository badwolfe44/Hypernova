package com.supernova.launcher.data

// Widget pop-ups from icons (#129): an app icon's swipe set to Show widget
// pops up that app's widget in a card over the icon, never placed on a page.
// The widget picked is kept per app on the drawer entry's override
// (AppOverride.popupWidgetProvider and popupWidgetId), so every icon of the
// app shows the same one. A backup carries the provider; the host id only
// means something on the install that bound it, and a new one is bound to
// the provider when it is gone. Pure, for tests.
internal object PopupWidgets {

    // What a swipe does with the app's choice.
    enum class Step {
        // Its widget is bound: it pops up.
        SHOW,
        // Picked once, but its id is gone (a restore, a cleared id): a new
        // one is bound to the same provider through the add flow.
        REBIND,
        // Nothing picked, or the provider is no longer installed: the
        // widget picker, narrowed to the app.
        PICK
    }

    fun step(edit: AppOverride?, bound: Boolean, providerInstalled: Boolean): Step = when {
        edit?.popupWidgetProvider == null -> Step.PICK
        edit.popupWidgetId != null && bound -> Step.SHOW
        providerInstalled -> Step.REBIND
        else -> Step.PICK
    }

    // Every pop-up widget's host id the layout holds.
    fun ids(model: LauncherModel): Set<Int> =
        model.appOverrides.values.mapNotNullTo(LinkedHashSet()) { it.popupWidgetId }

    // The ids a layout change let go: held before, not now, and not used by
    // anything else either. Those are given back to the widget host.
    fun released(before: Set<Int>, after: Set<Int>, referenced: Set<Int>): Set<Int> =
        before.filterTo(LinkedHashSet()) { it !in after && it !in referenced }

    // The app's override with this widget picked; an older id it held is
    // let go by the change (released).
    fun picked(edit: AppOverride, appWidgetId: Int, provider: String): AppOverride =
        edit.copy(popupWidgetProvider = provider, popupWidgetId = appWidgetId)
}
