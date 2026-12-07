package com.supernova.launcher.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.UserHandle

// Apps that came with the phone and so can't be uninstalled (upstream #402).
// An updated one is still one: only its updates can go, which App info
// offers.
object SystemApps {

    // Looked up in the app's own profile (B34): an app only in a work, clone
    // or private profile isn't installed for the launcher's own user. Null
    // when it isn't there.
    fun isSystem(context: Context, packageName: String, user: UserHandle): Boolean? =
        runCatching {
            context.getSystemService(LauncherApps::class.java).getApplicationInfo(packageName, 0, user)
        }.getOrNull()?.let { isSystem(it.flags) }

    fun isSystem(flags: Int): Boolean = flags and ApplicationInfo.FLAG_SYSTEM != 0
}
