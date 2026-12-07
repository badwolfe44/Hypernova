package com.hypernova.launcher.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URI

// Settings > About > Check for updates: the one thing Hypernova goes online
// for. Off until the user turns it on; then, once a day, it asks GitHub for
// the newest release of this repository and says when one is newer than
// the version installed. Nothing is sent but the request itself.
//
// Device-local like Scheduled export: never a LauncherPrefs field and so
// never in the launcher's own backup file, so restoring a backup can't turn
// it on. Every key is optional; a store without them reads as off.

// How the last check went. NONE until one has run.
enum class UpdateOutcome { NONE, UP_TO_DATE, AVAILABLE, FAILED }

// A release newer than the installed version, as GitHub described it.
data class AvailableUpdate(
    // "v1.0.1", the release's tag.
    val version: String,
    val apkUrl: String,
    // The APK's size in bytes, 0 when GitHub didn't say.
    val apkSize: Long,
    // The release notes, as written (Markdown).
    val notes: String,
    // The release's page, for reading it in the browser.
    val pageUrl: String
)

data class UpdateCheck(
    val enabled: Boolean = false,
    // When the last check ran, whatever came of it, 0 for never.
    val lastCheckAt: Long = 0L,
    val outcome: UpdateOutcome = UpdateOutcome.NONE,
    // What went wrong, for FAILED.
    val error: String = "",
    // The newer release found, for AVAILABLE.
    val available: AvailableUpdate? = null,
    // The release a notification was last posted for, so each is told once.
    val notifiedVersion: String = ""
) {
    // Whether the daily check is owed at `now`. A launcher is opened at all
    // hours, so a little early counts, or each check would land later than
    // the one before. A failed check (no connection, say) tries again after
    // an hour, not at every return to the home screen. A clock set back (a
    // last check in the future) counts as due.
    fun isDue(now: Long): Boolean {
        if (!enabled) return false
        if (lastCheckAt == 0L || lastCheckAt > now) return true
        val wait = if (outcome == UpdateOutcome.FAILED) RETRY_MS else DAY_MS - EARLY_MS
        return now - lastCheckAt >= wait
    }

    companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val EARLY_MS = 60 * 60 * 1000L
        const val RETRY_MS = 60 * 60 * 1000L

        fun read(values: Preferences): UpdateCheck {
            val outcome = values[Keys.outcome]
                ?.let { name -> UpdateOutcome.entries.firstOrNull { it.name == name } }
                ?: UpdateOutcome.NONE
            val version = values[Keys.version].orEmpty()
            val apkUrl = values[Keys.apkUrl].orEmpty()
            return UpdateCheck(
                enabled = values[Keys.enabled] ?: false,
                lastCheckAt = values[Keys.lastCheckAt] ?: 0L,
                outcome = outcome,
                error = values[Keys.error].orEmpty(),
                available = if (outcome == UpdateOutcome.AVAILABLE && version.isNotEmpty() && apkUrl.isNotEmpty()) {
                    AvailableUpdate(
                        version = version,
                        apkUrl = apkUrl,
                        apkSize = values[Keys.apkSize] ?: 0L,
                        notes = values[Keys.notes].orEmpty(),
                        pageUrl = values[Keys.pageUrl].orEmpty()
                    )
                } else {
                    null
                },
                notifiedVersion = values[Keys.notifiedVersion].orEmpty()
            )
        }

        fun writeEnabled(target: MutablePreferences, on: Boolean) {
            target[Keys.enabled] = on
        }

        fun writeResult(
            target: MutablePreferences,
            at: Long,
            outcome: UpdateOutcome,
            update: AvailableUpdate?,
            error: String = ""
        ) {
            target[Keys.lastCheckAt] = at
            target[Keys.outcome] = outcome.name
            target[Keys.error] = error
            if (update != null) {
                target[Keys.version] = update.version
                target[Keys.apkUrl] = update.apkUrl
                target[Keys.apkSize] = update.apkSize
                target[Keys.notes] = update.notes
                target[Keys.pageUrl] = update.pageUrl
            } else if (outcome != UpdateOutcome.FAILED) {
                // Up to date: a release found before is no longer owed. A
                // failed check keeps what the last good one found.
                listOf(Keys.version, Keys.apkUrl, Keys.notes, Keys.pageUrl).forEach { target.remove(it) }
                target.remove(Keys.apkSize)
            }
        }

        fun writeNotified(target: MutablePreferences, version: String) {
            target[Keys.notifiedVersion] = version
        }
    }

    // The store keys. Device-local state: never written by
    // LauncherPreferences.writeAll, so a restore or a reset leaves them be.
    internal object Keys {
        val enabled = booleanPreferencesKey("update_check_enabled")
        val lastCheckAt = longPreferencesKey("update_last_check_at")
        val outcome = stringPreferencesKey("update_outcome")
        val error = stringPreferencesKey("update_error")
        val version = stringPreferencesKey("update_version")
        val apkUrl = stringPreferencesKey("update_apk_url")
        val apkSize = longPreferencesKey("update_apk_size")
        val notes = stringPreferencesKey("update_notes")
        val pageUrl = stringPreferencesKey("update_page_url")
        val notifiedVersion = stringPreferencesKey("update_notified_version")
    }
}

// Reading GitHub's answer, comparing versions, and the hosts an update may
// come from. No Android in here, so the unit tests cover all of it.
object UpdateRelease {
    // The repository's newest published release (never a draft or a
    // pre-release: GitHub leaves those out of "latest").
    const val LATEST_URL = "https://api.github.com/repos/badwolfe44/Hypernova/releases/latest"

    // The release build. Other builds (the debug one, with its own package)
    // can't install a release over themselves, so they aren't offered it.
    const val RELEASE_PACKAGE = "com.hypernova.launcher"

    private val json = Json { ignoreUnknownKeys = true }

    // The newest release from GitHub's JSON, or null when it has no APK
    // attached (or isn't a release at all). An asset named after the app
    // wins over any other APK.
    fun parse(body: String): AvailableUpdate? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        if (root.flag("draft") || root.flag("prerelease")) return null
        val tag = root.text("tag_name").orEmpty().trim()
        if (tag.isEmpty()) return null
        val assets = runCatching { root["assets"]?.jsonArray }.getOrNull().orEmpty()
            .mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            .filter { asset ->
                asset.text("name").orEmpty().endsWith(".apk", ignoreCase = true) &&
                    (asset.text("state") ?: "uploaded") == "uploaded" &&
                    !asset.text("browser_download_url").isNullOrEmpty()
            }
        val apk = assets.firstOrNull { it.text("name").orEmpty().startsWith("Hypernova", ignoreCase = true) }
            ?: assets.firstOrNull()
            ?: return null
        return AvailableUpdate(
            version = tag,
            apkUrl = apk.text("browser_download_url").orEmpty(),
            apkSize = runCatching { apk["size"]?.jsonPrimitive?.longOrNull }.getOrNull() ?: 0L,
            notes = root.text("body").orEmpty().trim(),
            pageUrl = root.text("html_url").orEmpty()
        )
    }

    // "v1.2.3", "1.2", "v1.10.0-beta": the numbers before any '-' or '+',
    // compared one by one, a missing one counting as 0.
    fun compareVersions(a: String, b: String): Int {
        val left = numbers(a)
        val right = numbers(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val compared = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
            if (compared != 0) return compared
        }
        return 0
    }

    fun isNewer(release: String, installed: String): Boolean = compareVersions(release, installed) > 0

    // Where an update may be fetched from: GitHub's API and site, and the
    // servers GitHub sends release downloads to. HTTPS only.
    fun isAllowedHost(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "github.com" || host == "api.github.com" ||
            host == "githubusercontent.com" || host.endsWith(".githubusercontent.com")
    }

    // The notes as plain text for a dialog: headings, emphasis, code marks
    // and link targets taken out.
    fun plainNotes(notes: String): String = notes
        .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
        .replace(Regex("""(?m)^#{1,6}\s*"""), "")
        .replace("**", "")
        .replace("`", "")
        .replace("\r\n", "\n")
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()

    private fun numbers(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
            .split('.')
            .map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    private fun JsonObject.text(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.flag(key: String): Boolean =
        runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: false
}
