package com.hypernova.launcher.data

// Backups made before the rename to Hypernova name the app by its old
// package and use its old prefixes: home icons for the launcher's own
// screens (com.supernova.launcher, or .debug, with its class names),
// launcher actions placed as icons ("supernova://action/..."), icons picked
// from another app ("supernova:app") and the launcher's own intent actions
// and extras. Restored as they are, those icons would point at an app that
// isn't installed. adopt rewrites them to this app before the backup is
// read, so an old Supernova backup restores whole. It works on the file's
// text, where JSON may write '/' as "\/".
object LegacyBrand {

    private const val OLD = "com.supernova.launcher"
    private const val NEW = "com.hypernova.launcher"

    // A component in its short form, "pkg/.Class": the class is relative to
    // the old release package, so it is spelled out against the new names.
    private val shortComponent = Regex("""com\.supernova\.launcher(?:\.debug)?(\\?/)\.""")

    // The old package where a package stands alone: before a quote, a '/',
    // an escaping backslash or an intent URI's ';'.
    private val packageName = Regex("""com\.supernova\.launcher(?:\.debug)?(?=["/\\;])""")

    private val actionPrefix = Regex("""supernova:(?=(?:\\?/){2}action)""")
    private val appIconPack = Regex("""supernova:app\b""")

    // ownPackage: this install's package, with its debug suffix if any.
    fun adopt(raw: String, ownPackage: String): String {
        if (!raw.contains("supernova")) return raw
        return raw
            .replace(shortComponent) { "$ownPackage${it.groupValues[1]}$NEW." }
            .replace(packageName, ownPackage)
            .replace("$OLD.", "$NEW.")
            .replace(actionPrefix, "hypernova:")
            .replace(appIconPack, AppIconSource.PACK)
    }
}
