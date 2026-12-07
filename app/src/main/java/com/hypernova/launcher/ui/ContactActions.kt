package com.hypernova.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.runLogged
import com.hypernova.launcher.search.ContactNumbers

// A contact's Call and Message, shared by contact search's card (#72) and
// the feed's starred-contacts card (#85). Call opens the dialer with the
// number filled in (ACTION_DIAL), so it places no call by itself; Message
// opens the messaging app at that number.
object ContactActions {

    fun dial(context: Context, number: String) {
        runLogged("dial contact") {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
        }
    }

    fun message(context: Context, number: String) {
        runLogged("message contact") {
            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
        }
    }

    // The contact's numbers with their types (Mobile, Work), in the order
    // given (the default first). They were read off the main thread; only
    // the type's words are looked up here.
    fun chooseNumber(
        context: Context,
        name: String,
        numbers: List<ContactNumbers.Phone>,
        onPick: (String) -> Unit
    ) {
        if (numbers.isEmpty()) return
        val rows = numbers.map { phone ->
            val type = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                context.resources, phone.type, phone.label
            )
            // A number reads left to right in a right-to-left list too.
            val number = androidx.core.text.BidiFormatter.getInstance()
                .unicodeWrap(phone.number, androidx.core.text.TextDirectionHeuristicsCompat.LTR)
            context.getString(R.string.contact_number_row, type, number)
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(name)
            .setItems(rows.toTypedArray()) { _, which -> onPick(numbers[which].number) }
            .setNegativeButton(R.string.cancel, null)
            .showTracked()
    }
}
