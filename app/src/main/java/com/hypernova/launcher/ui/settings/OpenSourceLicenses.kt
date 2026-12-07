package com.hypernova.launcher.ui.settings

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R

// About > Open-source licenses: Hypernova's own AGPL-3.0 notice and the
// upstream credit, then each library the app ships with, its license and
// that license's full text. All of it is bundled (res/raw); nothing is
// fetched. When a dependency is added to app/build.gradle.kts, add it here
// too: OpenSourceLicensesTest fails until every one is listed.
object OpenSourceLicenses {

    enum class License(@StringRes val title: Int, @RawRes val text: Int) {
        APACHE_2_0(R.string.license_apache_2_0, R.raw.license_apache_2_0),
        BSD_3_CLAUSE(R.string.license_bsd_3_clause, R.raw.license_bsd_3_clause)
    }

    // One entry in the list. [modules] are the Maven coordinates it covers
    // (group:name); [detail] an optional line on what it is or where it comes
    // from; [debugOnly] for what only debug builds carry. [copyright] is the
    // library's own copyright line, shown just above a license text that asks
    // for "the above copyright notice" (BSD) but does not carry one itself.
    data class Library(
        @StringRes val name: Int,
        @StringRes val author: Int,
        val license: License,
        val modules: List<String>,
        @StringRes val detail: Int = 0,
        val debugOnly: Boolean = false,
        @StringRes val copyright: Int = 0
    )

    private val ANDROIDX = R.string.license_author_aosp
    private val JETBRAINS = R.string.license_author_jetbrains

    val libraries: List<Library> = listOf(
        Library(R.string.lib_androidx_core, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.core:core", "androidx.core:core-ktx")),
        Library(R.string.lib_androidx_appcompat, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.appcompat:appcompat", "androidx.appcompat:appcompat-resources")),
        Library(R.string.lib_material, ANDROIDX, License.APACHE_2_0,
            listOf("com.google.android.material:material")),
        Library(R.string.lib_androidx_activity, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.activity:activity", "androidx.activity:activity-ktx")),
        Library(R.string.lib_androidx_fragment, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.fragment:fragment", "androidx.fragment:fragment-ktx")),
        Library(R.string.lib_androidx_lifecycle, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.lifecycle:lifecycle-runtime-ktx", "androidx.lifecycle:lifecycle-viewmodel-ktx")),
        Library(R.string.lib_androidx_datastore, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.datastore:datastore-preferences")),
        Library(R.string.lib_androidx_recyclerview, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.recyclerview:recyclerview")),
        Library(R.string.lib_androidx_viewpager2, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.viewpager2:viewpager2")),
        Library(R.string.lib_androidx_constraintlayout, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.constraintlayout:constraintlayout", "androidx.constraintlayout:constraintlayout-core")),
        Library(R.string.lib_androidx_coordinatorlayout, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.coordinatorlayout:coordinatorlayout")),
        Library(R.string.lib_androidx_gridlayout, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.gridlayout:gridlayout")),
        Library(R.string.lib_androidx_profileinstaller, ANDROIDX, License.APACHE_2_0,
            listOf("androidx.profileinstaller:profileinstaller")),
        Library(R.string.lib_androidx_other, ANDROIDX, License.APACHE_2_0,
            emptyList(), detail = R.string.lib_androidx_other_detail),
        Library(R.string.lib_kotlin_stdlib, R.string.license_author_kotlin, License.APACHE_2_0,
            listOf("org.jetbrains.kotlin:kotlin-stdlib")),
        Library(R.string.lib_kotlinx_coroutines, JETBRAINS, License.APACHE_2_0,
            listOf("org.jetbrains.kotlinx:kotlinx-coroutines-android", "org.jetbrains.kotlinx:kotlinx-coroutines-core")),
        Library(R.string.lib_kotlinx_serialization, JETBRAINS, License.APACHE_2_0,
            listOf("org.jetbrains.kotlinx:kotlinx-serialization-json", "org.jetbrains.kotlinx:kotlinx-serialization-core")),
        Library(R.string.lib_jetbrains_annotations, JETBRAINS, License.APACHE_2_0,
            listOf("org.jetbrains:annotations")),
        Library(R.string.lib_okio, R.string.license_author_square, License.APACHE_2_0,
            listOf("com.squareup.okio:okio"), detail = R.string.lib_detail_in_datastore),
        Library(R.string.lib_protobuf, R.string.license_author_google, License.BSD_3_CLAUSE,
            listOf("androidx.datastore:datastore-preferences-external-protobuf"),
            detail = R.string.lib_detail_in_datastore, copyright = R.string.license_copyright_protobuf),
        Library(R.string.lib_guava_listenablefuture, R.string.license_author_guava, License.APACHE_2_0,
            listOf("com.google.guava:listenablefuture")),
        Library(R.string.lib_error_prone_annotations, R.string.license_author_error_prone, License.APACHE_2_0,
            listOf("com.google.errorprone:error_prone_annotations")),
        Library(R.string.lib_jspecify, R.string.license_author_jspecify, License.APACHE_2_0,
            listOf("org.jspecify:jspecify")),
        Library(R.string.lib_leakcanary, R.string.license_author_square, License.APACHE_2_0,
            listOf("com.squareup.leakcanary:leakcanary-android"), debugOnly = true),
        Library(R.string.lib_curtains, R.string.license_author_square, License.APACHE_2_0,
            listOf("com.squareup.curtains:curtains"), detail = R.string.lib_detail_in_leakcanary, debugOnly = true)
    )

    // A license file's hard-wrapped lines joined into paragraphs, so a phone
    // wraps them to its own width: a blank line keeps a paragraph break, and
    // a line that starts a bullet ("* ") starts a new line.
    fun reflow(text: String): String {
        val paragraphs = mutableListOf<StringBuilder>()
        var current: StringBuilder? = null
        for (raw in text.replace("\r\n", "\n").lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> current = null
                current == null -> current = StringBuilder(line).also { paragraphs += it }
                line.startsWith("* ") -> current.append('\n').append(line)
                else -> current.append(' ').append(line)
            }
        }
        return paragraphs.joinToString("\n\n")
    }

    // The list: Hypernova first, then each library with its license under
    // its name. A tap opens that entry's notice or license text, whose Back
    // button returns here.
    fun show(context: Context) {
        val rows = buildList {
            add(row(context.getString(R.string.app_name), context.getString(R.string.about_license_name)))
            libraries.forEach { library ->
                val license = context.getString(library.license.title)
                val under = if (library.debugOnly) context.getString(R.string.license_debug_only, license) else license
                add(row(context.getString(library.name), under))
            }
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.about_license)
            .setItems(rows.toTypedArray()) { _, which ->
                if (which == 0) showHypernova(context) else showLibrary(context, libraries[which - 1])
            }
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun row(title: String, under: String): CharSequence = SpannableStringBuilder(title).apply {
        append('\n')
        val start = length
        append(under)
        setSpan(RelativeSizeSpan(SECONDARY_SIZE), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun showHypernova(context: Context) {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.app_name)
            .setMessage(
                context.getString(R.string.about_license_text) + "\n\n" +
                    context.getString(R.string.about_license_upstream)
            )
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.back) { _, _ -> show(context) }
            .show()
    }

    private fun showLibrary(context: Context, library: Library) {
        val text = runCatching {
            context.resources.openRawResource(library.license.text).bufferedReader().use { it.readText() }
        }.getOrDefault("")
        val message = buildString {
            append(context.getString(R.string.license_by, context.getString(library.author)))
            if (library.detail != 0) append('\n').append(context.getString(library.detail))
            if (library.modules.isNotEmpty()) append('\n').append(library.modules.joinToString("\n"))
            append("\n\n").append(context.getString(library.license.title))
            if (library.copyright != 0) append("\n\n").append(context.getString(library.copyright))
            if (text.isNotBlank()) append("\n\n").append(reflow(text))
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(library.name)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.back) { _, _ -> show(context) }
            .show()
    }

    private const val SECONDARY_SIZE = 0.85f
}
