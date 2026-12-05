package com.supernova.launcher.data

// A new empty page put in at a place in the page order (#79, the page
// overview's small "+" between two pages): the pages from that place on move
// one along, their items and the home page with them. Pure, for tests.
object PageInsertion {

    // Null at the page limit. A place past the last page adds the page at the
    // end; one before the first, at the front.
    fun inserted(model: LauncherModel, at: Int): LauncherModel? {
        // The pager shows a page for every item, whatever pageCount says.
        val shown = maxOf(
            model.pageCount,
            (model.items.filter { it.container == ContainerType.WORKSPACE }.maxOfOrNull { it.page } ?: -1) + 1
        )
        if (shown >= LauncherRepository.MAX_PAGES) return null
        val place = at.coerceIn(0, shown)
        return model.copy(
            pageCount = shown + 1,
            defaultPage = if (model.defaultPage >= place) model.defaultPage + 1 else model.defaultPage,
            items = model.items.map {
                if (it.container == ContainerType.WORKSPACE && it.page >= place) it.copy(page = it.page + 1) else it
            }
        )
    }

    // The page in view once a page went in at `at`: the same page, one along
    // when the new page went in before it or in its place (#79 review), so
    // the overview and the home screen stay on it, not on the empty page.
    fun pageInViewAfter(inView: Int, at: Int): Int = if (at <= inView) inView + 1 else inView
}
