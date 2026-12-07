package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {

    private val release = """
        {
          "tag_name": "v1.0.1",
          "html_url": "https://github.com/badwolfe44/Hypernova/releases/tag/v1.0.1",
          "draft": false,
          "prerelease": false,
          "body": "### What's new\r\n- **Faster** drawer\r\n- See [the docs](https://example.org)",
          "assets": [
            { "name": "checksums.txt", "state": "uploaded", "size": 90,
              "browser_download_url": "https://github.com/badwolfe44/Hypernova/releases/download/v1.0.1/checksums.txt" },
            { "name": "other.apk", "state": "uploaded", "size": 10,
              "browser_download_url": "https://github.com/badwolfe44/Hypernova/releases/download/v1.0.1/other.apk" },
            { "name": "Hypernova-v1.0.1.apk", "state": "uploaded", "size": 6234515,
              "browser_download_url": "https://github.com/badwolfe44/Hypernova/releases/download/v1.0.1/Hypernova-v1.0.1.apk" }
          ]
        }
    """.trimIndent()

    @Test
    fun `parse picks the app's APK and keeps the release details`() {
        val update = UpdateRelease.parse(release)
        assertNotNull(update)
        update!!
        assertEquals("v1.0.1", update.version)
        assertEquals(
            "https://github.com/badwolfe44/Hypernova/releases/download/v1.0.1/Hypernova-v1.0.1.apk",
            update.apkUrl
        )
        assertEquals(6234515L, update.apkSize)
        assertEquals("https://github.com/badwolfe44/Hypernova/releases/tag/v1.0.1", update.pageUrl)
        assertTrue(update.notes.startsWith("### What's new"))
    }

    @Test
    fun `parse falls back to any APK, and gives up without one`() {
        val onlyOther = release.replace("Hypernova-v1.0.1.apk", "zzz.bin")
        assertEquals(
            "https://github.com/badwolfe44/Hypernova/releases/download/v1.0.1/other.apk",
            UpdateRelease.parse(onlyOther)?.apkUrl
        )
        val noApk = """
            {"tag_name":"v2.0.0","assets":[{"name":"notes.txt","browser_download_url":"https://github.com/x"}]}
        """.trimIndent()
        assertNull(UpdateRelease.parse(noApk))
    }

    @Test
    fun `parse refuses drafts, pre-releases, missing tags and junk`() {
        assertNull(UpdateRelease.parse(release.replace("\"draft\": false", "\"draft\": true")))
        assertNull(UpdateRelease.parse(release.replace("\"prerelease\": false", "\"prerelease\": true")))
        assertNull(UpdateRelease.parse(release.replace("\"tag_name\": \"v1.0.1\",", "")))
        assertNull(UpdateRelease.parse("not json"))
        assertNull(UpdateRelease.parse("[]"))
        assertNull(UpdateRelease.parse("""{"message":"Not Found"}"""))
    }

    @Test
    fun `parse skips an asset still uploading`() {
        val uploading = release.replace(
            "\"name\": \"Hypernova-v1.0.1.apk\", \"state\": \"uploaded\"",
            "\"name\": \"Hypernova-v1.0.1.apk\", \"state\": \"new\""
        )
        assertEquals(
            "https://github.com/badwolfe44/Hypernova/releases/download/v1.0.1/other.apk",
            UpdateRelease.parse(uploading)?.apkUrl
        )
    }

    @Test
    fun `versions compare by their numbers`() {
        assertTrue(UpdateRelease.isNewer("v1.0.1", "v1.0.0"))
        assertTrue(UpdateRelease.isNewer("v1.10.0", "v1.9.9"))
        assertTrue(UpdateRelease.isNewer("2", "v1.99"))
        assertFalse(UpdateRelease.isNewer("v1.0.0", "v1.0.0"))
        assertFalse(UpdateRelease.isNewer("v1.0", "1.0.0"))
        assertFalse(UpdateRelease.isNewer("v0.9.9", "v1.0.0"))
        assertFalse(UpdateRelease.isNewer("v1.0.0-beta", "v1.0.0"))
        assertEquals(0, UpdateRelease.compareVersions("V1.2.3+build5", "1.2.3"))
    }

    @Test
    fun `only GitHub over HTTPS is allowed`() {
        assertTrue(UpdateRelease.isAllowedHost(UpdateRelease.LATEST_URL))
        assertTrue(UpdateRelease.isAllowedHost("https://github.com/badwolfe44/Hypernova/releases/download/v1/a.apk"))
        assertTrue(UpdateRelease.isAllowedHost("https://objects.githubusercontent.com/release-asset/1"))
        assertTrue(UpdateRelease.isAllowedHost("https://release-assets.githubusercontent.com/x"))
        assertFalse(UpdateRelease.isAllowedHost("http://github.com/badwolfe44/Hypernova"))
        assertFalse(UpdateRelease.isAllowedHost("https://github.com.evil.example/x"))
        assertFalse(UpdateRelease.isAllowedHost("https://evilgithubusercontent.com/x"))
        assertFalse(UpdateRelease.isAllowedHost("https://example.org/a.apk"))
        assertFalse(UpdateRelease.isAllowedHost("not a url"))
    }

    @Test
    fun `a check is owed daily while on, an hour after a failure`() {
        val day = UpdateCheck.DAY_MS
        val hour = UpdateCheck.RETRY_MS
        val now = 100 * day
        assertFalse(UpdateCheck(enabled = false).isDue(now))
        assertTrue(UpdateCheck(enabled = true).isDue(now))
        val ok = UpdateCheck(enabled = true, lastCheckAt = now - 2 * hour, outcome = UpdateOutcome.UP_TO_DATE)
        assertFalse(ok.isDue(now))
        assertTrue(ok.isDue(now + day - UpdateCheck.EARLY_MS - 2 * hour))
        val failed = UpdateCheck(enabled = true, lastCheckAt = now - hour / 2, outcome = UpdateOutcome.FAILED)
        assertFalse(failed.isDue(now))
        assertTrue(failed.isDue(now + hour))
        // A clock set back.
        assertTrue(UpdateCheck(enabled = true, lastCheckAt = now + day, outcome = UpdateOutcome.UP_TO_DATE).isDue(now))
    }

    @Test
    fun `notes lose their Markdown for the dialog`() {
        val plain = UpdateRelease.plainNotes(UpdateRelease.parse(release)!!.notes)
        assertEquals("What's new\n- Faster drawer\n- See the docs", plain)
        assertEquals("a\n\nb", UpdateRelease.plainNotes("a\n\n\n\nb"))
        assertEquals("Use `x` and **y**".let(UpdateRelease::plainNotes), "Use x and y")
    }
}
