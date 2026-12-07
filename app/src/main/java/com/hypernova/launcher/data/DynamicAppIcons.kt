package com.hypernova.launcher.data

import android.content.pm.LauncherActivityInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable

// Date icons an app ships itself, as Google Calendar does (#266): the
// activity's "<package>.dynamic_icons" meta-data names an array of 31
// drawables, one per day of the month. Its plain launcher icon is a fixed
// date, so the day's drawable stands in for it.
class DynamicAppIcons(private val pm: PackageManager, private val iconDensity: Int) {

    // component -> the array's resource id, 0 for none. Cleared per package
    // on an update, so a lookup costs one package query per app, once.
    private val arrays = java.util.concurrent.ConcurrentHashMap<String, Int>()

    fun has(info: LauncherActivityInfo): Boolean = arrayId(info) != 0

    // The drawable for `dayOfMonth` (1..31), or null when the app ships none.
    fun forDay(info: LauncherActivityInfo, dayOfMonth: Int): Drawable? {
        val arrayId = arrayId(info).takeIf { it != 0 } ?: return null
        return runCatching {
            val res = pm.getResourcesForApplication(info.applicationInfo)
            val array = res.obtainTypedArray(arrayId)
            val id = try {
                array.getResourceId(dayOfMonth - 1, NO_RESOURCE)
            } finally {
                array.recycle()
            }
            if (id == NO_RESOURCE) null else res.getDrawableForDensity(id, iconDensity, null)
        }.getOrNull()
    }

    fun forget(packageName: String) {
        arrays.keys.filter { it.startsWith("$packageName/") }.forEach(arrays::remove)
    }

    // Labs' Reload app list: these apps asked again, each answer put in
    // place of the old one as it comes. Off the main thread: until an app's
    // turn, a render finds its old answer rather than asking on its own
    // thread, which costs a binder call and, for most apps, reading their
    // package file.
    fun reread(infos: Collection<LauncherActivityInfo>) {
        for (info in infos) arrays[keyOf(info)] = lookup(info)
    }

    private fun arrayId(info: LauncherActivityInfo): Int = arrays.getOrPut(keyOf(info)) { lookup(info) }

    // Per user: an app installed only in another profile isn't visible to
    // getActivityInfo, which answered for the first profile asked (B88).
    private fun keyOf(info: LauncherActivityInfo): String =
        "${info.componentName.flattenToString()}@${info.user.hashCode()}"

    private fun lookup(info: LauncherActivityInfo): Int {
        val component = info.componentName
        val key = component.packageName + META_SUFFIX
        return runCatching {
            pm.getActivityInfo(component, PackageManager.GET_META_DATA).metaData?.getInt(key, 0)
        }.getOrNull()?.takeIf { it != 0 }
            ?: info.applicationInfo.metaData?.getInt(key, 0)?.takeIf { it != 0 }
            ?: archiveMetaData(info, key)
            ?: 0
    }

    // The activity's meta-data read from the app's own package file, which
    // any profile's copy shares: the way to it for an app this user doesn't
    // have, where it showed its fixed "31" icon.
    private fun archiveMetaData(info: LauncherActivityInfo, key: String): Int? = runCatching {
        val source = info.applicationInfo.sourceDir ?: return@runCatching null
        @Suppress("DEPRECATION")
        val archive = pm.getPackageArchiveInfo(source, PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA)
        archive?.activities?.firstOrNull { it.name == info.componentName.className }?.metaData?.getInt(key, 0)
    }.getOrNull()?.takeIf { it != 0 }

    private companion object {
        const val META_SUFFIX = ".dynamic_icons"
        // Resources.ID_NULL, which lint holds to API 29 (minSdk is 28).
        const val NO_RESOURCE = 0
    }
}
