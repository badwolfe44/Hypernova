package com.hypernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkParserTest {

    // A full address is opened as typed, with its scheme in lower case.
    @Test
    fun aFullAddressIsOpenedAsTyped() {
        assertEquals("https://example.org/a?b=c", LinkParser.parse("https://example.org/a?b=c"))
        assertEquals("http://example.org", LinkParser.parse("http://example.org"))
        assertEquals("https://Example.org/Path", LinkParser.parse("HTTPS://Example.org/Path"))
        assertEquals("http://localhost:3000", LinkParser.parse("http://localhost:3000"))
        assertEquals("http://192.168.0.1:8080/admin", LinkParser.parse("http://192.168.0.1:8080/admin"))
    }

    // A bare domain with a known ending gets https; surrounding spaces do not matter.
    @Test
    fun aBareDomainGetsHttps() {
        assertEquals("https://example.org", LinkParser.parse("example.org"))
        assertEquals("https://www.google.com", LinkParser.parse("www.google.com"))
        assertEquals("https://example.org/path?x=1#top", LinkParser.parse("example.org/path?x=1#top"))
        assertEquals("https://sub.domain.example.com:8443/x", LinkParser.parse("sub.domain.example.com:8443/x"))
        assertEquals("https://example.dev", LinkParser.parse("  example.dev "))
    }

    // An IPv4 address gets http, with a port or a path if it has them.
    @Test
    fun anIpAddressGetsHttp() {
        assertEquals("http://192.168.1.1", LinkParser.parse("192.168.1.1"))
        assertEquals("http://10.0.0.2:8080", LinkParser.parse("10.0.0.2:8080"))
        assertEquals("http://192.168.1.1/admin", LinkParser.parse("192.168.1.1/admin"))
        assertEquals("http://255.255.255.255", LinkParser.parse("255.255.255.255"))
    }

    // Package names and everyday typing are not links.
    @Test
    fun packageNamesAndPlainTypingAreNotLinks() {
        for (q in listOf(
            "google.android", "com.google.android.apps.maps", "org.mozilla.firefox", "app.olauncher",
            "chrome", "hello world.com", "log.in", "do.it", "hello.me", "3.14", "1.5", "2+2"
        )) assertNull("'$q'", LinkParser.parse(q))
    }

    // Only http and https are ever opened; no other scheme becomes a link.
    @Test
    fun otherSchemesAreNeverLinks() {
        for (q in listOf(
            "javascript:alert(1)", "intent://x#Intent;end", "file:///etc/passwd", "ftp://example.org",
            "content://contacts", "tel:5551234", "mailto:a@example.org", "data:text/html,hi"
        )) assertNull("'$q'", LinkParser.parse(q))
    }

    // Anything with user info, spaces or a malformed host or port is refused.
    @Test
    fun malformedAddressesAreRefused() {
        for (q in listOf(
            "user@example.com", "http://user:pw@example.org", "example..com", "-bad.com", "bad-.com",
            "256.1.1.1", "1.2.3", "1.2.3.4.5", "example.com:0", "example.com:99999", "example.com:abc",
            "http://", "https://nodot", ".", "", "   ", "example.org/a b"
        )) assertNull("'$q'", LinkParser.parse(q))
    }

    @Test
    fun portsAtTheEdgesAreAccepted() {
        assertEquals("https://example.com:1", LinkParser.parse("example.com:1"))
        assertEquals("https://example.com:65535", LinkParser.parse("example.com:65535"))
    }

    // A bare "localhost" is a word, not an address; it needs its scheme.
    @Test
    fun bareLocalhostNeedsItsScheme() {
        assertNull(LinkParser.parse("localhost"))
        assertNull(LinkParser.parse("localhost:3000"))
    }

    @Test
    fun theProviderReturnsOneLinkRowOrNothing() {
        val provider = LinkSearchProvider()
        assertEquals(listOf<SearchResult>(SearchResult.Link("https://example.org")), provider.search("example.org"))
        assertEquals(emptyList<SearchResult>(), provider.search("chrome"))
        assertEquals(emptyList<SearchResult>(), provider.search(""))
    }
}
