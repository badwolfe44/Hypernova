package com.hypernova.launcher.data

// A layout read from a backup or the store, held to what the home screen can
// show: at most MAX_PAGES pages, home items on one of them, and the default
// page among them. A hand-edited or damaged file with pageCount 2000000 would
// otherwise freeze the home screen at every start, as every page is built.
// Home items on a page out of range go: there is nowhere to show them.
internal object ModelBounds {

    fun clamped(model: LauncherModel): LauncherModel {
        val max = LauncherRepository.MAX_PAGES
        val outside = model.items.filter {
            it.container == ContainerType.WORKSPACE && it.page !in 0 until max
        }
        val items = if (outside.isEmpty()) model.items else model.items - outside.toSet()
        val pageCount = model.pageCount.coerceIn(1, max)
        val defaultPage = model.defaultPage.coerceIn(0, pageCount - 1)
        if (items === model.items && pageCount == model.pageCount && defaultPage == model.defaultPage) return model
        return model.copy(items = items, pageCount = pageCount, defaultPage = defaultPage)
    }
}
