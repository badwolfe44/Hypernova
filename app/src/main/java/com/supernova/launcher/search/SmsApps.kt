package com.supernova.launcher.search

import android.content.Context
import android.content.Intent
import android.provider.Telephony

// The SMS apps: apps that can receive texts, which is what makes an app one
// Android can make the SMS app. Apps that only open sms: links (WhatsApp)
// don't count.
object SmsApps {
    // The SMS apps installed besides the phone's SMS app (and its Phone app,
    // should one app do both jobs). Empty when the phone has no SMS app, as
    // on a tablet: there's no telling which one is in use.
    fun others(context: Context): Set<String> =
        NonDefaultApps.of(installed(context), default(context), PhoneApps.default(context))

    // Null when the phone has none, as on a tablet.
    fun default(context: Context): String? =
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.ifEmpty { null }

    fun installed(context: Context): Set<String> = runCatching {
        context.packageManager.queryBroadcastReceivers(Intent(Telephony.Sms.Intents.SMS_DELIVER_ACTION), 0)
    }.getOrDefault(emptyList()).mapTo(HashSet()) { it.activityInfo.packageName }
}
