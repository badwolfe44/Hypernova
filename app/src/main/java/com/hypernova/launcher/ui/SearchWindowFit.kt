package com.hypernova.launcher.ui

// The floating search window's (WINDOW mode) card: inset from the window's
// edges and sized by its list, which is capped where the keyboard - or the
// card's own bottom gap - begins, so a short list leaves a short card.
object SearchWindowFit {
    // The card's distance from the window's sides, top and bottom.
    const val SIDE_DP = 14f
    const val TOP_DP = 48f
    const val BOTTOM_DP = 160f

    // The room the search pill takes: 48dp tall, 8dp above and 4dp below.
    const val PILL_DP = 60f

    // The gap the card keeps above the keyboard.
    const val IME_GAP_DP = 8f

    // Under the card's last row, near its side margins.
    const val FOOT_DP = 8f

    // The card starts below the status bar already (its top margin clears
    // it), so it pads only by what the margin leaves.
    fun topPadding(statusBarPx: Int, density: Float): Int =
        (statusBarPx - px(TOP_DP, density)).coerceAtLeast(0)

    // The tallest the card's list may grow in a window [screenPx] tall: what
    // is left under the top margin, the padding and the pill, above the
    // bottom gap or the keyboard, whichever rises higher. Never negative: a
    // window with no room gets no list.
    fun listCap(screenPx: Int, statusBarPx: Int, imePx: Int, density: Float): Int {
        val reserve = maxOf(px(BOTTOM_DP, density), imePx + px(IME_GAP_DP, density))
        val above = px(TOP_DP, density) + topPadding(statusBarPx, density) + px(PILL_DP, density)
        return (screenPx - above - reserve).coerceAtLeast(0)
    }

    // The empty window stops after the recent apps: it is not a second
    // drawer. The full-screen sheet goes on to the folders and every app.
    fun listsDrawerApps(windowMode: Boolean): Boolean = !windowMode

    private fun px(dp: Float, density: Float): Int = (dp * density).toInt()
}
