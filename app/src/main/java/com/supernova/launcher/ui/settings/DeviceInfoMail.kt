package com.supernova.launcher.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.core.net.toUri
import com.supernova.launcher.R
import com.supernova.launcher.SupernovaApp
import com.supernova.launcher.data.LauncherPrefs
import java.net.URLEncoder

// About > Send device info (#36): the person's mail app opens on a draft
// with no recipient, its body holding what a report needs - the versions,
// the phone, its screen, the grid and the icon pack. Nothing personal (no
// apps, contacts or accounts), and Supernova itself sends nothing: the
// person picks who it goes to, reads it and sends it, or not.
object DeviceInfoMail {

    // Everything the body says, read off the phone and the prefs; kept
    // apart from Android so the body can be checked in a unit test.
    data class Details(
        val version: String,
        val androidRelease: String,
        val apiLevel: Int,
        val device: String,
        val widthPx: Int,
        val heightPx: Int,
        val densityDpi: Int,
        val gridRows: Int,
        val gridCols: Int,
        // The pack's label, or null for the system's own icons.
        val iconPackLabel: String?,
        val iconPackPackage: String?
    )

    // Android's density bucket for a dpi, as resources name them.
    fun densityBucket(dpi: Int): String = when {
        dpi <= DisplayMetrics.DENSITY_LOW -> "ldpi"
        dpi <= DisplayMetrics.DENSITY_MEDIUM -> "mdpi"
        dpi <= DisplayMetrics.DENSITY_HIGH -> "hdpi"
        dpi <= DisplayMetrics.DENSITY_XHIGH -> "xhdpi"
        dpi <= DisplayMetrics.DENSITY_XXHIGH -> "xxhdpi"
        else -> "xxxhdpi"
    }

    // The pack as the body names it: its label with the package it comes
    // from, the package alone when the label is just that, the system's
    // icons when none is applied.
    fun iconPack(details: Details, systemIcons: String): String {
        val pkg = details.iconPackPackage?.takeIf { it.isNotEmpty() } ?: return systemIcons
        val label = details.iconPackLabel?.takeIf { it.isNotEmpty() && it != pkg } ?: return pkg
        return "$label ($pkg)"
    }

    // Two empty lines on top for the person's own words, then one
    // "Label: value" line per detail. string looks up a resource with its
    // format arguments (Context.getString in the app).
    fun body(details: Details, string: (Int, Array<out Any>) -> String): String {
        fun s(id: Int, vararg args: Any) = string(id, args)
        val lines = listOf(
            R.string.device_info_app to s(R.string.device_info_app_value, details.version),
            R.string.device_info_android to
                s(R.string.device_info_android_value, details.androidRelease, details.apiLevel),
            R.string.device_info_device to details.device,
            R.string.device_info_screen to s(
                R.string.device_info_screen_value,
                details.widthPx, details.heightPx, details.densityDpi, densityBucket(details.densityDpi)
            ),
            R.string.device_info_grid to s(R.string.grid_value, details.gridRows, details.gridCols),
            R.string.device_info_icon_pack to iconPack(details, s(R.string.icon_pack_system))
        )
        return "\n\n" + s(R.string.device_info_heading) + "\n" +
            lines.joinToString("\n") { (label, value) -> s(R.string.device_info_line, s(label), value) } + "\n"
    }

    // A mailto: link with no recipient that carries the subject and body
    // itself (RFC 6068), each percent-encoded as UTF-8 with spaces as %20.
    // Some mail apps read only the link and ignore a SENDTO's extras.
    fun mailtoUri(subject: String, body: String): String {
        fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        return "mailto:?subject=${enc(subject)}&body=${enc(body)}"
    }

    // The row's tap: the mail app on a fresh draft, or a short note when
    // the phone has none. The subject and body go both in the link and in
    // the extras, so a mail app that reads either one fills the draft.
    fun send(context: Context, prefs: LauncherPrefs, packLabel: (String) -> String) {
        val body = body(details(context, prefs, packLabel)) { id, args -> context.getString(id, *args) }
        val subject = context.getString(R.string.device_info_subject)
        val draft = Intent(Intent.ACTION_SENDTO, mailtoUri(subject, body).toUri())
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, body)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(draft)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.device_info_no_mail_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun details(context: Context, prefs: LauncherPrefs, packLabel: (String) -> String): Details {
        val (width, height) = screenPixels(context)
        val pack = prefs.iconPack.ifEmpty { null }
        return Details(
            version = SupernovaApp.versionLabel(context).orEmpty(),
            androidRelease = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            widthPx = width,
            heightPx = height,
            densityDpi = context.resources.displayMetrics.densityDpi,
            gridRows = prefs.gridRows,
            gridCols = prefs.gridCols,
            iconPackLabel = pack?.let { runCatching { packLabel(it) }.getOrNull() },
            iconPackPackage = pack
        )
    }

    // The whole display, bars included, not just this window.
    private fun screenPixels(context: Context): Pair<Int, Int> {
        val windows = context.getSystemService(WindowManager::class.java)
        if (windows != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = windows.maximumWindowMetrics.bounds
                return bounds.width() to bounds.height()
            }
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windows.defaultDisplay.getRealMetrics(metrics)
            return metrics.widthPixels to metrics.heightPixels
        }
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }
}
