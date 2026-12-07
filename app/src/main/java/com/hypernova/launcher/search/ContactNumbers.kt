package com.hypernova.launcher.search

// A contact's phone numbers as the search card offers them (#72). Call and
// Message use the default number: the one set as default in the contacts app
// (super-primary), else the primary one of its account, else the first
// added. A long press on either lists them all, the default first. The same
// number saved twice (the phone's account and a messaging app's, say) is
// listed once, under the first of its rows in that order, even when one row
// has the country code and the other does not.
object ContactNumbers {

    // One row of the contacts provider's Phone table. type and label are the
    // provider's own (Phone.TYPE, Phone.LABEL), turned into words such as
    // Mobile or Work only when shown. normalized is the provider's own E.164
    // form of the number (Phone.NORMALIZED_NUMBER, "+15551234567"), null when
    // it could not work one out; it is only used to spot repeats.
    data class Phone(
        val number: String,
        val type: Int = 0,
        val label: String? = null,
        val primary: Boolean = false,
        val superPrimary: Boolean = false,
        val normalized: String? = null
    )

    // Default first, then primaries, then the rest in the order given; blank
    // numbers dropped and repeats kept once.
    fun ordered(numbers: List<Phone>): List<Phone> =
        numbers
            .filter { it.number.isNotBlank() }
            .sortedWith(compareByDescending<Phone> { it.superPrimary }.thenByDescending { it.primary })
            .distinctBy { matchKey(it) }

    fun default(numbers: List<Phone>): Phone? = ordered(numbers).firstOrNull()

    // Two spellings of one number ("555 123-4567", "(555) 1234567") match:
    // spaces, dashes, dots, slashes and brackets don't count, while a +, a *
    // or a # (a service code) does.
    fun key(number: String): String =
        number.filterNot { it.isWhitespace() || it in SEPARATORS }

    // What two rows are compared by: the provider's E.164 form when it has
    // one, so "555-123-4567" and "+1 555 123 4567" match, else the number as
    // saved.
    fun matchKey(phone: Phone): String =
        key(phone.normalized?.takeIf { it.isNotBlank() } ?: phone.number)

    private const val SEPARATORS = "-.()/"
}
