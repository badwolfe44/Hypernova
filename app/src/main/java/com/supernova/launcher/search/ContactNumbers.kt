package com.supernova.launcher.search

// A contact's phone numbers as the search card offers them (#72). Call and
// Message use the default number: the one set as default in the contacts app
// (super-primary), else the primary one of its account, else the first
// added. A long press on either lists them all, the default first. The same
// number saved twice (the phone's account and a messaging app's, say) is
// listed once, under the first of its rows in that order.
object ContactNumbers {

    // One row of the contacts provider's Phone table. type and label are the
    // provider's own (Phone.TYPE, Phone.LABEL), turned into words such as
    // Mobile or Work only when shown.
    data class Phone(
        val number: String,
        val type: Int = 0,
        val label: String? = null,
        val primary: Boolean = false,
        val superPrimary: Boolean = false
    )

    // Default first, then primaries, then the rest in the order given; blank
    // numbers dropped and repeats kept once.
    fun ordered(numbers: List<Phone>): List<Phone> =
        numbers
            .filter { it.number.isNotBlank() }
            .sortedWith(compareByDescending<Phone> { it.superPrimary }.thenByDescending { it.primary })
            .distinctBy { key(it.number) }

    fun default(numbers: List<Phone>): Phone? = ordered(numbers).firstOrNull()

    // Two spellings of one number ("555 123-4567", "(555) 1234567") match:
    // spaces, dashes, dots, slashes and brackets don't count, while a +, a *
    // or a # (a service code) does.
    fun key(number: String): String =
        number.filterNot { it.isWhitespace() || it in SEPARATORS }

    private const val SEPARATORS = "-.()/"
}
