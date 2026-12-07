package com.hypernova.launcher.search

// Decides whether what was typed in search is a web address or an IP address
// to open, and says which URL that is. Deliberately conservative: a query is
// a link only when it plainly is one, so ordinary typing, app names and
// package names never grow an "Open" row.
//
//   https://example.org/a?b=c   as typed (http or https only)
//   example.org, example.org/x  a domain whose ending is a known one: https
//   192.168.1.1, 10.0.0.2:8080  an IPv4 address, with a port or a path: http
//
// Nothing else is accepted: no spaces, no other scheme (javascript:, intent:,
// file: and the like never become a link), no user info before the host.
object LinkParser {

    // Endings a bare domain must have. A short list on purpose: "google.android"
    // or "com.example.app" read as package names, not as sites, and words typed
    // without a space ("log.in", "do.it", "hello.me") are not sites either.
    private val ENDINGS = setOf(
        "com", "org", "net", "edu", "gov", "io", "dev", "app", "info", "co", "uk", "de",
        "fr", "ca", "au", "tv", "ru", "jp", "cn", "br", "es", "nl", "se", "ch", "xyz"
    )

    private const val MAX_LENGTH = 2048
    private const val MAX_PORT = 65535

    private val EXPLICIT = Regex("^(?i)(https?)://([^/?#:@\\s]+)(:\\d{1,5})?([/?#]\\S*)?$")
    private val BARE = Regex("^([^/?#:@\\s]+)(:\\d{1,5})?([/?#]\\S*)?$")
    private val LABEL = Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$")

    // The URL to open for a query, or null when it is not a link.
    fun parse(query: String): String? {
        val q = query.trim()
        if (q.isEmpty() || q.length > MAX_LENGTH || q.any { it.isWhitespace() }) return null

        EXPLICIT.matchEntire(q)?.let { m ->
            val host = m.groupValues[2]
            if (!validPort(m.groupValues[3])) return null
            // After a scheme any real-looking host is meant: a domain of any
            // letters-only ending, localhost, or an address.
            if (!(isIpv4(host) || host.equals("localhost", ignoreCase = true) || isDomain(host, anyEnding = true))) return null
            return m.groupValues[1].lowercase() + q.substring(m.groupValues[1].length)
        }

        BARE.matchEntire(q)?.let { m ->
            val host = m.groupValues[1]
            if (!validPort(m.groupValues[2])) return null
            return when {
                isIpv4(host) -> "http://$q"
                isDomain(host, anyEnding = false) -> "https://$q"
                else -> null
            }
        }
        return null
    }

    // ":8080" or "": a port stands for 1 to 65535.
    private fun validPort(group: String): Boolean {
        if (group.isEmpty()) return true
        val port = group.removePrefix(":").toIntOrNull() ?: return false
        return port in 1..MAX_PORT
    }

    private fun isIpv4(host: String): Boolean {
        val parts = host.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } && part.toInt() <= 255
        }
    }

    private fun isDomain(host: String, anyEnding: Boolean): Boolean {
        if (host.length > 253) return false
        val labels = host.split('.')
        if (labels.size < 2 || !labels.all { LABEL.matches(it) }) return false
        val ending = labels.last().lowercase()
        return if (anyEnding) ending.length >= 2 && ending.all { it.isLetter() } else ending in ENDINGS
    }
}
