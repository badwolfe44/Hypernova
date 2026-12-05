package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.TypedValue
import androidx.core.graphics.drawable.toDrawable
import java.util.zip.ZipFile

// An app's older, non-adaptive icon (the legacyIcons pref), read from its
// own package files: the bitmap its icon resource had before Android 8, when
// it still ships one (see LegacyIconPath). Null when it doesn't, and the
// adaptive icon stays. Read only on a cache miss, off the main thread.
class LegacyAppIcons(private val context: Context, private val pm: PackageManager) {

    fun iconFor(info: LauncherActivityInfo): Drawable? = runCatching { load(info) }.getOrNull()

    private fun load(info: LauncherActivityInfo): Drawable? {
        val app = info.applicationInfo
        val id = iconResource(info).takeIf { it != 0 } ?: return null
        val value = TypedValue()
        pm.getResourcesForApplication(app).getValue(id, value, true)
        val resolved = value.string?.toString() ?: return null
        // A density's bitmaps may be in a split of their own (an app
        // installed from a bundle): the base and every split are searched.
        val archives = listOfNotNull(app.sourceDir) + app.splitSourceDirs.orEmpty()
        val owners = HashMap<String, String>()
        for (archive in archives) {
            ZipFile(archive).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith(RES_PREFIX)) owners.putIfAbsent(name, archive)
                }
            }
        }
        val entry = LegacyIconPath.pick(resolved, owners.keys) ?: return null
        val bitmap = ZipFile(owners.getValue(entry)).use { zip ->
            val found = zip.getEntry(entry) ?: return null
            zip.getInputStream(found).use(BitmapFactory::decodeStream)
        } ?: return null
        bitmap.density = LegacyIconPath.densityOf(entry)
        return bitmap.toDrawable(context.resources)
    }

    // The activity's own icon, else its app's, as the launcher entry shows.
    private fun iconResource(info: LauncherActivityInfo): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            info.activityInfo.iconResource
        } else {
            // An app only in another profile isn't visible here: its app icon.
            runCatching { pm.getActivityInfo(info.componentName, 0).iconResource }.getOrNull()
                ?: info.applicationInfo.icon
        }

    private companion object {
        const val RES_PREFIX = "res/"
    }
}
