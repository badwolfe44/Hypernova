package com.hypernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NonDefaultAppsTest {
    private val smsApps = setOf("texts", "stock.texts", "both")
    private val phoneApps = setOf("dialer", "stock.phone", "both")

    @Test
    fun onlyTheDefaultIsKept() {
        assertEquals(setOf("stock.texts", "both"), NonDefaultApps.of(smsApps, "texts", "dialer"))
        assertEquals(setOf("stock.phone", "both"), NonDefaultApps.of(phoneApps, "dialer", "texts"))
    }

    @Test
    fun anAppThatDoesBothStaysAsEitherDefault() {
        assertEquals(setOf("stock.texts"), NonDefaultApps.of(smsApps, "texts", otherKindDefault = "both"))
        assertFalse("both" in NonDefaultApps.of(smsApps, "texts", otherKindDefault = "both"))
        assertFalse("both" in NonDefaultApps.of(phoneApps, "dialer", otherKindDefault = "both"))
    }

    @Test
    fun noDefaultLeavesNothingOut() {
        assertEquals(emptySet<String>(), NonDefaultApps.of(phoneApps, null, "texts"))
        assertEquals(emptySet<String>(), NonDefaultApps.of(smsApps, null, null))
        assertEquals(setOf("stock.texts", "both"), NonDefaultApps.of(smsApps, "texts", null))
    }

    @Test
    fun otherPhoneAppsContactsAreHiddenInOurOwnProfileOnly() {
        val others = setOf("stock.phone")
        assertTrue(ShortcutSearchProvider.hidesContact("stock.phone", manifest = false, ownProfile = true, others))
        assertFalse(ShortcutSearchProvider.hidesContact("stock.phone", manifest = true, ownProfile = true, others))
        assertFalse(ShortcutSearchProvider.hidesContact("stock.phone", manifest = false, ownProfile = false, others))
        assertFalse(ShortcutSearchProvider.hidesContact("dialer", manifest = false, ownProfile = true, others))
        assertFalse(ShortcutSearchProvider.hidesContact("whatsapp", manifest = false, ownProfile = true, others))
    }

    @Test
    fun aPhoneAppDialsAndHasACallScreen() {
        val phoneApps = PhoneApps.of(
            dial = setOf("dialer", "voip", "oem.phone", "phonebook", "half"),
            dialNumber = setOf("dialer", "voip", "oem.phone", "phonebook", "links"),
            callScreen = setOf("dialer", "phonebook", "half", "links", "oem.callscreen"),
            system = "oem.phone",
            contacts = setOf("phonebook", "contacts")
        )
        assertEquals(setOf("dialer", "oem.phone"), phoneApps)
    }

    @Test
    fun theSystemDialerMustDialToo() {
        val none = emptySet<String>()
        assertEquals(none, PhoneApps.of(none, none, none, system = "oem.phone", contacts = none))
        assertEquals(none, PhoneApps.of(setOf("voip"), setOf("voip"), none, system = null, contacts = none))
    }
}
