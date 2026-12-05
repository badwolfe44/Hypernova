package com.supernova.launcher.data

import java.io.File
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Save APK's files for one app: its base APK alone, or, for an app
// installed as split APKs, the base and every split in one .apks archive
// (a zip of the APK files, which split-APK installers read). Base.apk alone
// is only part of a split app and doesn't install by itself.
object ApkArchive {

    const val APK_EXTENSION = "apk"
    const val ARCHIVE_EXTENSION = "apks"

    // The base first, then the splits, as the package lists them.
    fun files(sourceDir: String, splitSourceDirs: Array<String>?): List<String> =
        listOf(sourceDir) + splitSourceDirs.orEmpty().filter { it.isNotEmpty() && it != sourceDir }

    fun isArchive(files: List<String>): Boolean = files.size > 1

    fun fileName(packageName: String, files: List<String>): String =
        "$packageName.${if (isArchive(files)) ARCHIVE_EXTENSION else APK_EXTENSION}"

    // Each file under its own name (base.apk, split_config.arm64_v8a.apk...);
    // a name met twice gets a number, so no entry hides another.
    fun entryNames(files: List<String>): List<String> {
        val taken = HashSet<String>()
        return files.map { path ->
            val name = File(path).name.ifEmpty { "split.$APK_EXTENSION" }
            var unique = name
            var n = 2
            while (!taken.add(unique)) {
                unique = "${name.substringBeforeLast('.')}_$n.${name.substringAfterLast('.', APK_EXTENSION)}"
                n++
            }
            unique
        }
    }

    // Streams the files to output: a single APK as it is, several as one
    // zip. APKs are compressed already, so the zip stores them unsqueezed
    // (fast, and hardly any bigger).
    fun write(files: List<String>, output: OutputStream) {
        require(files.isNotEmpty()) { "no APK to save" }
        if (!isArchive(files)) {
            File(files.single()).inputStream().use { it.copyTo(output) }
            return
        }
        val zip = ZipOutputStream(output)
        zip.setLevel(Deflater.NO_COMPRESSION)
        files.zip(entryNames(files)).forEach { (path, name) ->
            val file = File(path)
            zip.putNextEntry(ZipEntry(name).apply { time = file.lastModified() })
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        zip.finish()
    }
}
