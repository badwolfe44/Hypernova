package com.supernova.launcher.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ApkArchiveTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun singleApkAppSavesAPlainApk() {
        val files = ApkArchive.files("/data/app/a/base.apk", null)
        assertEquals(listOf("/data/app/a/base.apk"), files)
        assertFalse(ApkArchive.isArchive(files))
        assertEquals("com.a.apk", ApkArchive.fileName("com.a", files))
        // An empty split list is no split app.
        assertFalse(ApkArchive.isArchive(ApkArchive.files("/data/app/a/base.apk", emptyArray())))
    }

    @Test
    fun splitAppSavesAnApksArchiveBaseFirst() {
        val files = ApkArchive.files(
            "/data/app/a/base.apk",
            arrayOf("/data/app/a/split_config.arm64_v8a.apk", "/data/app/a/split_config.en.apk")
        )
        assertEquals("/data/app/a/base.apk", files.first())
        assertEquals(3, files.size)
        assertTrue(ApkArchive.isArchive(files))
        assertEquals("com.a.apks", ApkArchive.fileName("com.a", files))
        assertEquals(
            listOf("base.apk", "split_config.arm64_v8a.apk", "split_config.en.apk"),
            ApkArchive.entryNames(files)
        )
    }

    @Test
    fun repeatedNamesStayApart() {
        val names = ApkArchive.entryNames(listOf("/x/base.apk", "/y/base.apk", "/z/base.apk"))
        assertEquals(listOf("base.apk", "base_2.apk", "base_3.apk"), names)
    }

    @Test
    fun singleApkIsCopiedAsItIs() {
        val bytes = ByteArray(10_000) { (it % 251).toByte() }
        val base = temp.newFile("base.apk").apply { writeBytes(bytes) }
        val out = ByteArrayOutputStream()
        ApkArchive.write(listOf(base.path), out)
        assertArrayEquals(bytes, out.toByteArray())
    }

    @Test
    fun archiveHoldsTheBaseAndEverySplit() {
        val base = temp.newFile("base.apk").apply { writeBytes(ByteArray(5_000) { 1 }) }
        val split = temp.newFile("split_config.en.apk").apply { writeBytes(ByteArray(300) { 2 }) }
        val out = ByteArrayOutputStream()
        ApkArchive.write(listOf(base.path, split.path), out)

        val read = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                read[entry.name] = zip.readBytes()
            }
        }
        assertEquals(listOf("base.apk", "split_config.en.apk"), read.keys.toList())
        assertArrayEquals(base.readBytes(), read.getValue("base.apk"))
        assertArrayEquals(split.readBytes(), read.getValue("split_config.en.apk"))
    }
}
