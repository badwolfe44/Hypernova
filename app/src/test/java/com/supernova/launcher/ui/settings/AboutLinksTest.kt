package com.supernova.launcher.ui.settings

import java.io.File
import java.net.URLEncoder
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

// About > Source code and About > Report an issue open this fork's
// repository, not upstream's (#37).
class AboutLinksTest {

    private fun string(name: String): String {
        val strings = File("src/main/res/values/strings.xml")
        assertTrue(strings.exists(), "run from the app module")
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(strings)
            .getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .single { it.getAttribute("name") == name }.textContent.trim()
    }

    @Test
    fun `source code opens the fork's repository`() {
        assertEquals("https://github.com/badwolfe44/Supernova", string("about_source_url"))
    }

    @Test
    fun `report an issue opens a new issue on the fork with its fields filled in`() {
        val url = AboutLinks.newIssueUrl(
            string("about_source_url"), "v0.3.0 (42)", "Google Pixel 8, Android 14 (API 34)"
        ) { URLEncoder.encode(it, "UTF-8") }
        assertEquals(
            "https://github.com/badwolfe44/Supernova/issues/new?template=bug_report.yml" +
                "&version=v0.3.0+%2842%29&device=Google+Pixel+8%2C+Android+14+%28API+34%29",
            url
        )
    }

    @Test
    fun `a trailing slash on the repository does not double up`() {
        val url = AboutLinks.newIssueUrl("https://github.com/badwolfe44/Supernova/", "v", "d") { it }
        assertEquals("https://github.com/badwolfe44/Supernova/issues/new?template=bug_report.yml&version=v&device=d", url)
    }
}
