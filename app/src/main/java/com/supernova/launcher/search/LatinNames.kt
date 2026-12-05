package com.supernova.launcher.search

import java.util.concurrent.ConcurrentHashMap

// The Latin form of app names written in another script, so typing Latin
// letters finds them: "wei xin" for 微信, "Telegram" for Телеграм, "kamera"
// for カメラ. The phone's own transliterator works them out (Android 10 and
// up; older phones keep matching names as written), off the main thread when
// the app list is read, and AppMatcher looks them up as it matches. Each Han
// character becomes a word of its own, so the matcher's runs across word
// starts give pinyin initials ("wx") and whole pinyin ("weixin") for free.
object LatinNames {

    // Keyed by the folded name (AppMatcher.fold), which is what the matcher
    // has in hand. Only names that needed it have an entry.
    private val forms = ConcurrentHashMap<String, String>()

    // The Latin form of a folded name, or null when it has none.
    fun of(folded: String): String? = forms[folded]

    // Works out the names not seen before, and says whether any came out: a
    // query already showing is then worth running again. `transliterate` is
    // the platform's own unless a test hands in fixed strings.
    fun warm(labels: Collection<String>, transliterate: (String) -> String? = ::platform): Boolean {
        var added = false
        for (label in labels) {
            if (!needsLatin(label)) continue
            val key = AppMatcher.fold(label)
            if (forms.containsKey(key)) continue
            val latin = transliterate(spaceHan(label))?.let(::tidy)
            // Nothing new to match against: leave it out.
            if (latin.isNullOrEmpty() || AppMatcher.fold(latin) == key) continue
            forms[key] = latin
            // The drawer matches the lower-cased label, which can fold to
            // something else: a final sigma, or İ with its dot kept apart.
            forms.putIfAbsent(AppMatcher.fold(label.lowercase()), latin)
            added = true
        }
        return added
    }

    internal fun clear() = forms.clear()

    // Whether a name has letters outside the Latin script: only those have
    // anything to gain, and a Latin name is never touched.
    internal fun needsLatin(label: String): Boolean {
        var i = 0
        while (i < label.length) {
            val cp = label.codePointAt(i)
            if (Character.isLetter(cp) && Character.UnicodeScript.of(cp) != Character.UnicodeScript.LATIN) return true
            i += Character.charCount(cp)
        }
        return false
    }

    // A space on each side of a Han character, so each syllable comes out as
    // its own word, apart from any letters next to it too: "QQ音乐" is
    // "QQ yin yue", which "yy" finds.
    internal fun spaceHan(label: String): String {
        val out = StringBuilder(label.length * 2)
        var i = 0
        while (i < label.length) {
            val cp = label.codePointAt(i)
            val han = Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN
            if (han && out.isNotEmpty() && !out.last().isWhitespace()) out.append(' ')
            out.appendCodePoint(cp)
            i += Character.charCount(cp)
            if (i < label.length && han) out.append(' ')
        }
        return out.toString()
    }

    // One space between words, none at the ends, and no apostrophes or quote
    // marks: the soft and hard signs come out as those ("al'fa-bank" for
    // Альфа-Банк), and "alfab" should find it as it is spelt in Latin.
    internal fun tidy(text: String): String = text.replace(MARKS, "").trim().replace(WHITESPACE, " ")

    private val WHITESPACE = Regex("\\s+")
    private val MARKS = Regex("['\"`´ʹʺʻʼʽ‘’“”′″]")

    // The transliterator is costly to make and not safe to share between
    // threads: one, made on first use and used under a lock.
    private var transliterator: Any? = null
    private var unavailable = false

    @Synchronized
    private fun platform(text: String): String? {
        if (unavailable) return null
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            return runCatching { icu(text) }.onFailure { unavailable = true }.getOrNull()
        }
        return null
    }

    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.Q)
    private fun icu(text: String): String {
        val t = (transliterator as? android.icu.text.Transliterator)
            ?: android.icu.text.Transliterator.getInstance(TRANSFORM).also { transliterator = it }
        return t.transliterate(text)
    }

    private const val TRANSFORM = "Any-Latin; Latin-ASCII"
}
