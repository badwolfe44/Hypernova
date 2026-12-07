package com.hypernova.launcher.data

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import android.util.TypedValue
import java.util.zip.ZipFile

// An app's older, non-adaptive icon (the legacyIcons pref), read from its
// own package files: the bitmap its icon resource had before Android 8, when
// it still ships one (see LegacyIconPath). Null when it doesn't, and the
// adaptive icon stays. Read only on a cache miss.
class LegacyAppIcons(private val context: Context, private val pm: PackageManager) {

    // Where each app's older bitmap is, or that it has none, by its package
    // files and icon resource: an app is looked for once, not again on every
    // icon cache miss (each settings change drops the cache). An update
    // installs new files, so it is looked for afresh.
    private val found = LruCache<String, Found>(FOUND_APPS)

    fun iconFor(info: LauncherActivityInfo, adaptive: AdaptiveIconDrawable): Drawable? =
        runCatching { load(info, adaptive) }.getOrNull()

    private fun load(info: LauncherActivityInfo, adaptive: AdaptiveIconDrawable): Drawable? {
        val app = info.applicationInfo
        val id = launcherIconResource(pm, info).takeIf { it != 0 } ?: return null
        val value = TypedValue()
        pm.getResourcesForApplication(app).getValue(id, value, true)
        val resolved = value.string?.toString() ?: return null
        // A density's bitmaps may be in a split of their own (an app
        // installed from a bundle): the base and every split are searched.
        val archives = listOfNotNull(app.sourceDir) + app.splitSourceDirs.orEmpty()
        val key = (archives + resolved).joinToString("|")
        val place = found.get(key) ?: locate(resolved, archives).also { found.put(key, it) }
        val archive = place.archive ?: return null
        val entry = place.entry ?: return null
        val bitmap = ZipFile(archive).use { zip ->
            val stored = zip.getEntry(entry) ?: return null
            zip.getInputStream(stored).use(BitmapFactory::decodeStream)
        } ?: return null
        bitmap.density = LegacyIconPath.densityOf(entry)
        return OlderAppIcon(context.resources, bitmap, adaptive)
    }

    // The archive and entry of the older bitmap. A path that doesn't name the
    // icon (a shortened one) opens no file; else only the names it could
    // have are asked for.
    private fun locate(resolved: String, archives: List<String>): Found {
        val candidates = LegacyIconPath.candidates(resolved)
        if (candidates.isEmpty()) return Found(null, null)
        val owners = HashMap<String, String>()
        for (archive in archives) {
            ZipFile(archive).use { zip ->
                candidates.filter { it !in owners && zip.getEntry(it) != null }
                    .forEach { owners[it] = archive }
            }
        }
        val entry = LegacyIconPath.pick(resolved, owners.keys) ?: return Found(null, null)
        return Found(owners.getValue(entry), entry)
    }

    private class Found(val archive: String?, val entry: String?)

    private companion object {
        const val FOUND_APPS = 512
    }
}

// The icon resource of a launcher entry: the activity's own icon, else its
// app's, as the entry shows. Also read by OriginalAppIcons.
internal fun launcherIconResource(pm: PackageManager, info: LauncherActivityInfo): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        info.activityInfo.iconResource
    } else {
        // An app only in another profile isn't visible here: its app icon.
        runCatching { pm.getActivityInfo(info.componentName, 0).iconResource }.getOrNull()
            ?: info.applicationInfo.icon
    }

// An app's older bitmap, standing in for its adaptive icon. The adaptive
// icon is kept: a themed look is drawn from it (its monochrome layer), and
// the older picture is drawn as it is, never reshaped to look adaptive.
class OlderAppIcon(
    resources: Resources,
    bitmap: Bitmap,
    val adaptive: AdaptiveIconDrawable
) : BitmapDrawable(resources, bitmap)
