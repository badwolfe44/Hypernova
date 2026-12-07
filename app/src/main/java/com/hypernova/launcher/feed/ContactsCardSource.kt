package com.hypernova.launcher.feed

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.ContactsContract
import com.hypernova.launcher.runLogged
import com.hypernova.launcher.search.ContactNumbers
import com.hypernova.launcher.search.ContactPhoneQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Starred-contacts card: a row of circular photo/letter tiles. READ_CONTACTS
// is already in the manifest (Phase 3 contact search) but stays runtime-gated
// here with the same in-card grant state the calendar card uses. One query on
// show; no observer - the starred set changes rarely and re-queries on every
// feed open anyway. The card shows as many as Starred contacts shown says
// (feedContactsCount, eight until changed); each comes with its phone
// numbers, the default first, for a held tile's Call and Message (#85).
class ContactsCardSource(
    private val context: Context,
    private val scope: CoroutineScope,
    private val limit: () -> Int = { DEFAULT_LIMIT }
) : CardSource<ContactsCardSource.ContactsState> {

    sealed class ContactsState {
        object NeedsPermission : ContactsState()
        data class Contacts(val contacts: List<Starred>) : ContactsState()
    }

    data class Starred(
        val contactId: Long,
        val lookupKey: String,
        val displayName: String,
        // Thumbnail decoded and held at tile size; null renders a letter tile.
        val photo: Bitmap?,
        // ContactNumbers.ordered: the default number first; empty for none.
        val numbers: List<ContactNumbers.Phone> = emptyList()
    )

    override val state = MutableStateFlow<ContactsState?>(null)

    private var shown = false
    private var queryJob: Job? = null

    private fun granted(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    override fun onShown() {
        if (shown) return
        shown = true
        refresh()
    }

    override fun onHidden() {
        if (!shown) return
        shown = false
        queryJob?.cancel()
        queryJob = null
        state.value = null
    }

    fun refresh() {
        if (!shown) return
        if (!granted()) {
            state.value = ContactsState.NeedsPermission
            return
        }
        queryJob?.cancel()
        queryJob = scope.launch {
            val starred = withContext(Dispatchers.IO) { queryStarred() }
            if (shown) state.value = ContactsState.Contacts(starred)
        }
    }

    private fun queryStarred(): List<Starred> = runLogged("read starred contacts") {
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
        )
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            "${ContactsContract.Contacts.STARRED} = 1",
            null,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
        )?.use { cursor ->
            val max = limit().coerceIn(1, com.hypernova.launcher.data.Pref.FEED_CONTACTS_MAX)
            val contacts = ArrayList<Starred>()
            while (cursor.moveToNext() && contacts.size < max) {
                val id = cursor.getLong(0)
                contacts.add(
                    Starred(
                        contactId = id,
                        lookupKey = cursor.getString(1).orEmpty(),
                        displayName = cursor.getString(2).orEmpty(),
                        photo = loadThumbnail(id),
                        numbers = ContactPhoneQuery.numbers(context, id)
                    )
                )
            }
            contacts
        }
    }.getOrNull().orEmpty()

    private fun loadThumbnail(contactId: Long): Bitmap? = runCatching {
        val contactUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, contactUri)
            ?.use(BitmapFactory::decodeStream)
    }.getOrNull()

    private companion object {
        const val DEFAULT_LIMIT = 8
    }
}
