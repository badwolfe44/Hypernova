package com.google.android.material.tabs

// App drawer's Tab text size (com.hypernova.launcher.ui.AllTab). TabLayout
// reads its text size from its text appearance once, when it is made, and
// every tab puts it back as it measures, so a tab's own TextView can't be
// sized. The size lives in fields TabLayout keeps for its package, which is
// why this sits in TabLayout's package: no reflection, and R8 renames both
// sides together.
object TabTextSizes {

    // The bar's text size as it came from its text appearance, before any
    // change, so Default can put it back.
    private val original = java.util.WeakHashMap<TabLayout, Float>()

    // `px` for every tab, or the appearance's own size for 0. The tabs
    // measure again with it.
    fun apply(tabs: TabLayout, px: Float) {
        val base = original.getOrPut(tabs) { tabs.tabTextSize }
        val size = if (px > 0f) px else base
        if (tabs.tabTextSize == size) return
        if (tabs.selectedTabTextSize == tabs.tabTextSize) tabs.selectedTabTextSize = size
        tabs.tabTextSize = size
        tabs.tabTextMultiLineSize = size
        for (i in 0 until tabs.tabCount) tabs.getTabAt(i)?.view?.requestLayout()
    }
}
