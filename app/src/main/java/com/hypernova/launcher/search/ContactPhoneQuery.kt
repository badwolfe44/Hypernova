package com.hypernova.launcher.search

import android.content.Context
import android.provider.ContactsContract
import com.hypernova.launcher.runLogged

// A contact's phone numbers from the contacts provider, the default first
// (ContactNumbers.ordered). Read off the main thread, with READ_CONTACTS
// granted: by contact search's card view (#72) and the feed's starred
// contacts card (#85). The provider's rows come in the order they were
// added, which is what decides when no number is the default or a primary.
object ContactPhoneQuery {

    fun numbers(context: Context, contactId: Long): List<ContactNumbers.Phone> = runLogged("read contact numbers") {
        val phones = mutableListOf<ContactNumbers.Phone>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            PROJECTION,
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            "${ContactsContract.CommonDataKinds.Phone._ID} ASC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                phones.add(
                    ContactNumbers.Phone(
                        number = cursor.getString(NUMBER).orEmpty(),
                        type = cursor.getInt(TYPE),
                        label = cursor.getString(LABEL),
                        primary = cursor.getInt(PRIMARY) != 0,
                        superPrimary = cursor.getInt(SUPER_PRIMARY) != 0,
                        normalized = cursor.getString(NORMALIZED)
                    )
                )
            }
        }
        ContactNumbers.ordered(phones)
    }.getOrNull().orEmpty()

    private val PROJECTION = arrayOf(
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.TYPE,
        ContactsContract.CommonDataKinds.Phone.LABEL,
        ContactsContract.CommonDataKinds.Phone.IS_PRIMARY,
        ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
        ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER
    )
    private const val NUMBER = 0
    private const val TYPE = 1
    private const val LABEL = 2
    private const val PRIMARY = 3
    private const val SUPER_PRIMARY = 4
    private const val NORMALIZED = 5
}
