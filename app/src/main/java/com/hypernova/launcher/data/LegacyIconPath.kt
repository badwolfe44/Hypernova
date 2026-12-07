package com.hypernova.launcher.data

// Older app icons (the legacyIcons pref): an app that ships an adaptive
// icon (res/mipmap-anydpi-v26/ic_launcher.xml) usually still ships the
// bitmap it drew before Android 8 under the same name, in its density
// folders (res/mipmap-xxxhdpi/ic_launcher.png). This finds that bitmap among
// the app's package entries; LegacyAppIcons reads it. No Android types, so it
// is tested on its own.
object LegacyIconPath {

    // The best pre-adaptive bitmap for the icon resource whose file is
    // `resolved`, among a package's `entries`: the same name (or, failing
    // that, its "_round" one), in a folder of the same type with no qualifier
    // but a density and an API level below 26. The densest wins. Null when
    // there is none, or when the resource's own path doesn't name it (a
    // package whose resource paths were shortened).
    fun pick(resolved: String, entries: Iterable<String>): String? {
        val (type, stem) = target(resolved) ?: return null
        val candidates = entries.toList()
        return best(type, stem, candidates) ?: best(type, stem + ROUND_SUFFIX, candidates)
    }

    // The entries pick could choose for `resolved`, so a package's files are
    // asked for each by name instead of read through (a large app has tens of
    // thousands). Empty when the resource's path doesn't name the icon (a
    // shortened one), so no file is opened for it. A folder whose density is
    // given in dpi ("mipmap-420dpi") isn't among them.
    fun candidates(resolved: String): List<String> {
        val (type, stem) = target(resolved) ?: return emptyList()
        val densities = listOf(null) + DENSITIES.keys
        val versions = listOf(null) + (1 until ADAPTIVE_API).map { "v$it" }
        val folders = densities.flatMap { density ->
            versions.map { version -> listOfNotNull(type, density, version).joinToString("-") }
        }
        return listOf(stem, stem + ROUND_SUFFIX).flatMap { name ->
            folders.flatMap { folder -> BITMAP_EXTENSIONS.map { "$RES/$folder/$name.$it" } }
        }
    }

    // The resource type (mipmap or drawable) and file name `resolved` names,
    // or null when its path doesn't name them.
    private fun target(resolved: String): Pair<String, String>? {
        val parts = resolved.split('/')
        if (parts.size != PATH_PARTS || parts[0] != RES) return null
        val type = parts[1].substringBefore('-')
        if (type != MIPMAP && type != DRAWABLE) return null
        val stem = parts[2].substringBefore('.').takeIf { it.isNotEmpty() } ?: return null
        return type to stem
    }

    // The density a picked entry was drawn for, as Bitmap.density takes it.
    fun densityOf(entry: String): Int {
        val dir = entry.split('/').getOrNull(1) ?: return DEFAULT_DENSITY
        return legacyDensity(dir, dir.substringBefore('-')) ?: DEFAULT_DENSITY
    }

    private fun best(type: String, stem: String, entries: List<String>): String? {
        var best: String? = null
        var bestDensity = -1
        for (entry in entries) {
            val parts = entry.split('/')
            if (parts.size != PATH_PARTS || parts[0] != RES) continue
            val file = parts[2]
            if (!file.startsWith("$stem.") || file.substring(stem.length + 1) !in BITMAP_EXTENSIONS) continue
            val density = legacyDensity(parts[1], type) ?: continue
            if (density > bestDensity) {
                best = entry
                bestDensity = density
            }
        }
        return best
    }

    // The density a folder of `type` holds bitmaps for, or null when it isn't
    // a plain pre-adaptive one: anydpi, v26 and up, or any other qualifier
    // (night, a locale, a screen size) that only some phones would pick.
    private fun legacyDensity(dir: String, type: String): Int? {
        val qualifiers = dir.split('-')
        if (qualifiers.first() != type) return null
        var density = DEFAULT_DENSITY
        for (qualifier in qualifiers.drop(1)) {
            val version = VERSION.matchEntire(qualifier)?.groupValues?.get(1)?.toIntOrNull()
            val dpi = DPI.matchEntire(qualifier)?.groupValues?.get(1)?.toIntOrNull()
            when {
                version != null -> if (version >= ADAPTIVE_API) return null
                qualifier in DENSITIES -> density = DENSITIES.getValue(qualifier)
                dpi != null -> density = dpi
                else -> return null
            }
        }
        return density
    }

    private const val RES = "res"
    private const val MIPMAP = "mipmap"
    private const val DRAWABLE = "drawable"
    private const val ROUND_SUFFIX = "_round"
    private const val PATH_PARTS = 3
    // Android 8, where adaptive icons came in.
    private const val ADAPTIVE_API = 26
    private const val DEFAULT_DENSITY = 160
    private val VERSION = Regex("v(\\d+)")
    private val DPI = Regex("(\\d+)dpi")
    private val BITMAP_EXTENSIONS = setOf("png", "webp", "jpg", "jpeg")
    private val DENSITIES = mapOf(
        "ldpi" to 120,
        "mdpi" to 160,
        "tvdpi" to 213,
        "hdpi" to 240,
        "xhdpi" to 320,
        "xxhdpi" to 480,
        "xxxhdpi" to 640,
        "nodpi" to DEFAULT_DENSITY
    )
}
