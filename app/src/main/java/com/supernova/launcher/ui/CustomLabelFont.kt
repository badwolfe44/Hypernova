package com.supernova.launcher.ui

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.runLogged
import java.io.File
import java.io.InputStream
import java.io.OutputStream

// Custom font... under Label font (#122): one .ttf/.otf the user picks with
// the system file picker, copied into the app's own files. Its file name is
// kept in the labelConfig setting (LabelConfig.customFont) and the choice is
// LabelFont.CUSTOM. The file stays out of every backup; a restore without
// it draws Default.
object CustomLabelFont {

    // Under the app's files; left out of Android's backup (backup_rules).
    const val DIR = "label_fonts"
    private const val PREFIX = "label_font_"
    private const val TEMP = "import.tmp"

    // A font file past this is not one meant for icon labels.
    internal const val MAX_BYTES = 30L * 1024 * 1024

    // What the picker offers: fonts, and the generic types file managers
    // give a .ttf or an .otf. Whatever is picked must still load as a font.
    val MIME_TYPES = arrayOf("font/*", "application/*")

    private val NAME = Regex("${PREFIX}[0-9]+")

    // Whether a stored name is one this launcher wrote: a plain file name,
    // never a path (a hand-edited backup can't point it anywhere else).
    fun isFontName(name: String?): Boolean = name != null && NAME.matches(name)

    internal fun nameFor(stamp: Long): String = PREFIX + stamp

    // Of the files in the font folder, those to delete when `keep` is the
    // font in use: older fonts and a copy an import left behind.
    internal fun leftovers(names: List<String>, keep: String?): List<String> =
        names.filter { it != keep && (isFontName(it) || it == TEMP) }

    // What a font row shows: Custom with no font file draws Default, so it
    // reads Default too.
    fun shown(font: LabelFont, installed: Boolean): LabelFont =
        if (font == LabelFont.CUSTOM && !installed) LabelFont.DEFAULT else font

    private fun dir(context: Context) = File(context.filesDir, DIR)

    private fun file(context: Context, name: String?): File? =
        name?.takeIf(::isFontName)?.let { File(dir(context), it) }

    // Whether the font the settings name is on this phone and reads as a
    // font. From the cache once the view model has read it (warm).
    fun installed(context: Context, prefs: LauncherPrefs): Boolean =
        LabelConfig.decode(prefs.labelConfig).customFont?.let { typeface(context, it) } != null

    // The font last read, by its file name. The view model reads it off the
    // main thread before its settings reach any screen (warm), so a label
    // bind or a settings row takes it from here rather than from the file.
    private val cache = NameCache<Typeface>()

    // Reads the named font into the cache. Blocking: call it off the main
    // thread.
    fun warm(context: Context, name: String?) {
        if (name != null) typeface(context, name)
    }

    // The font in the named file, or null when it is gone or unreadable.
    // Read now only when warm hasn't read it yet.
    fun typeface(context: Context, name: String): Typeface? = cache.get(name) { load(context, it) }

    private fun load(context: Context, name: String): Typeface? =
        file(context, name)?.takeIf(File::isFile)?.let(::load)

    private fun load(file: File): Typeface? =
        runCatching { Typeface.Builder(file).build() }.getOrNull()?.takeIf { it != Typeface.DEFAULT }

    // Copies the picked file in and checks that it loads as a font. The new
    // file's name, or null with nothing changed (not a font, too big, or
    // unreadable). Blocking: call it off the main thread.
    fun import(context: Context, uri: Uri): String? {
        val dir = dir(context)
        val temp = File(dir, TEMP)
        val name = runLogged("import a label font") {
            dir.mkdirs()
            val input = checkNotNull(context.contentResolver.openInputStream(uri))
            input.use { source -> temp.outputStream().use { copyCapped(source, it, MAX_BYTES) } }
            checkNotNull(load(temp))
            val name = nameFor(System.currentTimeMillis())
            check(temp.renameTo(File(dir, name)))
            name
        }.getOrNull()
        temp.delete()
        return name
    }

    // Deletes every font file but `keep` (null: all of them).
    fun removeExcept(context: Context, keep: String?) {
        val dir = dir(context)
        runLogged("delete old label fonts") {
            leftovers(dir.list().orEmpty().toList(), keep).forEach { File(dir, it).delete() }
        }
    }

    // Copies at most `max` bytes, failing past that or on an empty file.
    internal fun copyCapped(input: InputStream, output: OutputStream, max: Long): Long {
        val buffer = ByteArray(BUFFER)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            check(total <= max) { "font file too big" }
            output.write(buffer, 0, read)
        }
        check(total > 0) { "empty font file" }
        return total
    }

    private const val BUFFER = 8 * 1024
}

// One value kept by name: a new font is a new file name, so an entry is
// never stale. Absent is kept too (a font whose file is gone isn't looked
// for on every bind). Safe to read from any thread.
internal class NameCache<T : Any> {
    private class Entry<T : Any>(val name: String, val value: T?)

    @Volatile
    private var entry: Entry<T>? = null

    fun get(name: String, read: (String) -> T?): T? {
        entry?.takeIf { it.name == name }?.let { return it.value }
        return read(name).also { entry = Entry(name, it) }
    }
}
