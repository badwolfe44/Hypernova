package com.hypernova.launcher.search

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.InCallService
import android.telecom.TelecomManager

// The phone apps: what Android asks of one it can make the Phone app, a
// dialer with its own call screen. Apps that only open tel: links (VoIP and
// chat apps) don't count.
object PhoneApps {
    // The phone apps installed besides the phone's Phone app (and its SMS
    // app, should one app do both jobs). Empty when the phone has no Phone
    // app, as on a tablet. Each publishes its own shortcuts for the same
    // people, and an unused one's contacts open an app its owner doesn't
    // call with (upstream #418).
    fun others(context: Context): Set<String> =
        NonDefaultApps.of(installed(context), default(context), SmsApps.default(context))

    // Null when the phone has none. Reading it needs no permission.
    fun default(context: Context): String? =
        runCatching { telecom(context)?.defaultDialerPackage }.getOrNull()?.ifEmpty { null }

    fun installed(context: Context): Set<String> = runCatching {
        val pm = context.packageManager
        fun activities(intent: Intent) =
            pm.queryIntentActivities(intent, 0).mapTo(HashSet()) { it.activityInfo.packageName }
        of(
            dial = activities(Intent(Intent.ACTION_DIAL)),
            dialNumber = activities(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "", null))),
            callScreen = pm
                .queryIntentServices(Intent(InCallService.SERVICE_INTERFACE), PackageManager.GET_META_DATA)
                .map { it.serviceInfo }
                .filter { it.metaData?.getBoolean(TelecomManager.METADATA_IN_CALL_SERVICE_UI) == true }
                .mapTo(HashSet()) { it.packageName },
            // The phone's own dialer can leave the call screen to another package.
            system = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) telecom(context)?.systemDialerPackage else null,
            contacts = activities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS))
        )
    }.getOrDefault(emptySet())

    // An app that is the phone's contacts app too is left out: its shortcuts
    // may be contacts, wherever calls are made.
    fun of(
        dial: Set<String>,
        dialNumber: Set<String>,
        callScreen: Set<String>,
        system: String?,
        contacts: Set<String>
    ): Set<String> =
        (dial intersect dialNumber).filterTo(HashSet()) { it in callScreen || it == system } - contacts

    private fun telecom(context: Context) = context.getSystemService(TelecomManager::class.java)
}
