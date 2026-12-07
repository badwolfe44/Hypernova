package com.supernova.launcher.search

// The apps of one kind (SMS or phone) that aren't the phone's default for
// it: search leaves out their shortcuts (SmsApps.others, PhoneApps.others).
object NonDefaultApps {
    // With no default of the kind, there's no telling which app is in use,
    // so none is left out. An app that does both jobs stays when it's the
    // default for either (otherKindDefault).
    fun of(installed: Set<String>, default: String?, otherKindDefault: String?): Set<String> =
        if (default == null) emptySet() else installed - setOfNotNull(default, otherKindDefault)
}
