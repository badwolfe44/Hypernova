package com.supernova.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Labs' Export icons: every launchable app's own icon, before any
// icon pack or shape, as a PNG, and an appfilter.xml mapping each component
// to its drawable - the file an icon pack is built around - so an icon
// theme maker starts from the phone's real apps.
object IconExporter {

    private const val ICON_PX = 192

    // How many apps it wrote.
    fun export(context: Context, out: OutputStream): Int {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val density = context.resources.displayMetrics.densityDpi
        val activities = launcherApps.getActivityList(null, Process.myUserHandle())
            .let { activities -> LabelOrder.sorted(activities) { it.label } }
        val taken = mutableSetOf<String>()
        return writePack(out) { add ->
            for (activity in activities) {
                val icon = runCatching { activity.getIcon(density) }.getOrNull() ?: continue
                val component = activity.componentName
                val name = drawableName(activity.label.toString(), component.packageName, taken)
                add(name, render(icon), "${component.packageName}/${component.className}")
            }
        }
    }

    // With "Export icons as shown": each app the way the launcher draws it
    // - its shape, themed colours, glass and shadow, and its Edit - rendered
    // by the launcher's own catalog at the launcher's size. Work apps are
    // included and keep the briefcase exactly when the home screen shows it
    // (the Work profile badge setting), named with "_work" after the name.
    // The private space is left out: it is kept out of sight on purpose.
    // How many apps it wrote.
    fun exportAsShown(catalog: AppCatalog, out: OutputStream): Int {
        val plan = asShownPlan(catalog.listLaunchableApps())
        return writePack(out) { add ->
            for (entry in plan) {
                val icon = runCatching { catalog.iconFor(entry.app) }.getOrNull() ?: continue
                val component = "${entry.app.packageName}/${entry.app.className}".takeIf { entry.inFilter }
                add(entry.name, shown(icon), component)
            }
        }
    }

    // The zip: icons/<name>.png for each icon added, and appfilter.xml with a
    // line for each one given a component ("package/class"). How many icons
    // went in.
    private inline fun writePack(
        out: OutputStream,
        icons: (add: (name: String, picture: Bitmap, component: String?) -> Unit) -> Unit
    ): Int {
        val filter = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
        var written = 0
        ZipOutputStream(out.buffered()).use { zip ->
            icons { name, picture, component ->
                zip.putNextEntry(ZipEntry("icons/$name.png"))
                picture.compress(Bitmap.CompressFormat.PNG, 100, zip)
                zip.closeEntry()
                if (component != null) {
                    filter.append("    <item component=\"ComponentInfo{").append(component)
                        .append("}\" drawable=\"").append(name).append("\" />\n")
                }
                written++
            }
            filter.append("</resources>\n")
            zip.putNextEntry(ZipEntry("appfilter.xml"))
            zip.write(filter.toString().toByteArray())
            zip.closeEntry()
        }
        return written
    }

    // One app to export as shown: its file's name, and whether appfilter.xml
    // maps its component to it.
    data class Planned(val app: LaunchableApp, val name: String, val inFilter: Boolean)

    // The personal apps first, in the order given, then the work apps, each
    // named "<name>_work"; no private space app. A component is mapped once,
    // to its first icon: an icon pack draws the work copy from the same
    // entry, so the personal app's icon wins and a work-only app still gets
    // its own line.
    fun asShownPlan(apps: List<LaunchableApp>): List<Planned> {
        val taken = mutableSetOf<String>()
        val mapped = mutableSetOf<String>()
        val shown = apps.filterNot { it.privateSpace }
        return (shown.filterNot { it.work } + shown.filter { it.work }).map { app ->
            val name = drawableName(app.label, app.packageName, taken, if (app.work) "_work" else "")
            Planned(app, name, mapped.add("${app.packageName}/${app.className}"))
        }
    }

    // An icon pack's drawable names are resource names: lowercase letters,
    // digits and underscores, starting with a letter, never a Java keyword
    // (the resource compiler rejects "switch" or "new"), and each one
    // unique. A label with no Latin letters to keep falls back to the
    // package's last segment.
    // `suffix` (lowercase, from "_[a-z0-9]+") goes after the name, before
    // any number that makes it unique.
    fun drawableName(label: String, packageName: String, taken: MutableSet<String>, suffix: String = ""): String {
        fun clean(raw: String) = raw.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val base = clean(label).ifEmpty { clean(packageName.substringAfterLast('.')) }
            .let { if (it.firstOrNull()?.isLetter() == true && it !in RESERVED) it else "app_$it".trimEnd('_') }
            .plus(suffix)
        var name = base
        var suffix = 2
        while (!taken.add(name)) name = "${base}_${suffix++}"
        return name
    }

    // Java's keywords and literals, which R.java can't name a field after.
    private val RESERVED = setOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const",
        "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float",
        "for", "goto", "if", "implements", "import", "instanceof", "int", "interface", "long", "native",
        "new", "package", "private", "protected", "public", "return", "short", "static", "strictfp",
        "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try", "void",
        "volatile", "while", "true", "false", "null"
    )

    // A rendered icon's own pixels: a shadowed one's with the shadow round
    // it, as the home screen shows it; else drawn at its own size.
    private fun shown(icon: Drawable): Bitmap {
        (icon as? ShadowedIconDrawable)?.let { return it.bitmap }
        (icon as? BitmapDrawable)?.bitmap?.let { return it }
        val width = icon.intrinsicWidth.takeIf { it > 0 } ?: ICON_PX
        val height = icon.intrinsicHeight.takeIf { it > 0 } ?: ICON_PX
        return androidx.core.graphics.createBitmap(width, height).also { bitmap ->
            icon.setBounds(0, 0, width, height)
            icon.draw(Canvas(bitmap))
        }
    }

    private fun render(icon: Drawable): Bitmap =
        Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888).also { bitmap ->
            icon.setBounds(0, 0, ICON_PX, ICON_PX)
            icon.draw(Canvas(bitmap))
        }
}
