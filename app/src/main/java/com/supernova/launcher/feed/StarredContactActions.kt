package com.supernova.launcher.feed

import com.supernova.launcher.search.ContactNumbers

// What a held tile on the feed's starred-contacts card offers (#85). Call
// and Message use the contact's default number, as contact search's card
// does (#72): the one set as default in the contacts app, else its account's
// primary, else the first added. A contact with more than one number also
// offers Call another number and Message another number, which list them
// all with their types. A contact with no number offers nothing. Call opens
// the dialer with the number filled in (ACTION_DIAL); it never places the
// call itself.
object StarredContactActions {

    enum class Action { CALL, MESSAGE, CALL_OTHER, MESSAGE_OTHER }

    fun of(numbers: List<ContactNumbers.Phone>): List<Action> {
        val ordered = ContactNumbers.ordered(numbers)
        return when {
            ordered.isEmpty() -> emptyList()
            ordered.size == 1 -> listOf(Action.CALL, Action.MESSAGE)
            else -> listOf(Action.CALL, Action.MESSAGE, Action.CALL_OTHER, Action.MESSAGE_OTHER)
        }
    }

    // The number Call and Message use; null when the contact has none.
    fun defaultNumber(numbers: List<ContactNumbers.Phone>): String? =
        ContactNumbers.default(numbers)?.number
}
